package me.rerere.awara.data.download

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.di.AppDatabase

private const val TAG = "DownloadQueue"

/**
 * 下载队列：列表顺序就是下载顺序，排在最前面的几个在下载，其余排队。
 *
 * 「谁该下载」只在 [schedule] 里决定。改了任务的状态、位置或名额之后都调它，它自己看数据库和 WorkManager 的
 * 现状，把该停的停下、该开始的派出去，所以多调几次、中途被杀掉再调都没有关系。
 *
 * 锁的顺序是队列、命令、传输。拿着某个任务的命令锁或传输锁时不能调 [schedule]，否则会互相等死。
 */
internal class DownloadQueue(
    private val context: Context,
    private val database: AppDatabase,
    private val parts: DownloadParts,
    private val registry: DownloadExecutionRegistry,
    private val workCoordinator: DownloadWorkCoordinator,
    private val readAutoResumeEnabled: () -> Boolean,
    private val readConcurrentLimit: () -> Int,
) {
    private val scheduleMutex = Mutex()
    private val dao
        get() = database.downloadTaskDao()

    /**
     * 按现在的顺序和名额重新安排一遍。调用方的协程被取消也会做完，免得停在只停不启的半路上。
     *
     * @param restartWaiting 没网时先退出、隔一会儿再试的作业要不要马上重来。用户动了列表时传 true，不让人干等；
     *   作业自己调时传 false，不然断网时几个作业会互相叫醒，一直耗电
     */
    suspend fun schedule(restartWaiting: Boolean) =
        withContext(NonCancellable + Dispatchers.IO) {
            scheduleMutex.withLock {
                // 派不出去的任务会转为失败并让出名额，再安排一遍让后面的补上
                while (!arrange(restartWaiting)) Unit
            }
        }

    /** @return 是否都安排好了；有任务派不出去时为 false */
    private suspend fun arrange(restartWaiting: Boolean): Boolean {
        val queue =
            pauseUnauthorized(dao.getQueue()).filter {
                // 保存到一半作业没了的不占名额，留给启动核对收拾
                it.status != DownloadTaskStatus.SAVING || hasActiveWork(it)
            }
        val limit = readConcurrentLimit()
        // 先停后启，同时传输的始终不超过名额
        for (task in queue.drop(limit)) {
            if (task.status == DownloadTaskStatus.RUNNING || isWaitingToStart(task)) hold(task)
        }
        var allDispatched = true
        for (task in queue.take(limit)) {
            if (task.status == DownloadTaskStatus.SAVING) continue
            val waiting = restartWaiting && workCoordinator.isWaitingToRerun(task.workId)
            if (waiting || !hasActiveWork(task)) {
                allDispatched = dispatch(task) && allDispatched
            }
        }
        return allDispatched
    }

    private suspend fun hasActiveWork(task: DownloadTask): Boolean =
        workCoordinator.isWorkerActive(task.workId)

    /** 作业派出去了，还没轮到它改成下载中 */
    private suspend fun isWaitingToStart(task: DownloadTask): Boolean =
        task.status == DownloadTaskStatus.QUEUED && hasActiveWork(task)

    /** 「自动开始未完成的下载任务」关着时，上次运行留下的任务要用户同意才继续，先停下来。 */
    private suspend fun pauseUnauthorized(queue: List<DownloadTask>): List<DownloadTask> {
        if (readAutoResumeEnabled()) {
            // 这次运行期间一直有效，中途关掉开关不会让已经排上的任务停下
            queue.forEach { registry.authorizeExecution(it.taskId) }
            return queue
        }
        val (admitted, blocked) =
            queue.partition {
                it.status == DownloadTaskStatus.SAVING || registry.isExecutionAuthorized(it.taskId)
            }
        for (task in blocked) {
            dao.pauseQueuedOrRunningTask(task.taskId, task.workId)
            DownloadNotifications.cancelProgressNotification(context, task.taskId)
        }
        return admitted
    }

    /** 让任务停止传输、退回排队，断点日志和分块文件都留着，轮到时接着下。 */
    private suspend fun hold(task: DownloadTask) {
        val taskId = task.taskId
        registry.getCommandMutex(taskId).withLock {
            val waitingId = DownloadTaskId.random().value
            if (dao.requeue(taskId, task.workId, waitingId) == 0) return
            registry.cancelActiveCall(taskId)
            workCoordinator.cancelTaskWorks(taskId)
            registry.markWorkStarted(task.workId)
            registry.getTransferMutex(taskId).withLock {
                DownloadNotifications.cancelProgressNotification(context, taskId)
                dao.updateSettledBytes(
                    taskId,
                    waitingId,
                    parts.completedBytes(DownloadTaskId.parse(taskId)),
                )
            }
        }
    }

    /** @return 派不出去、任务已转为失败时为 false */
    private suspend fun dispatch(task: DownloadTask): Boolean {
        val taskId = task.taskId
        registry.getCommandMutex(taskId).withLock {
            val request = workCoordinator.buildDownloadWorkRequest(task)
            val workId = request.id.toString()
            if (dao.requeue(taskId, task.workId, workId) == 0) return true
            registry.markWorkStarting(workId)
            try {
                workCoordinator.enqueueDownloadWork(task, request)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "dispatch: 派出作业失败 taskId=$taskId", e)
                registry.markWorkStarted(workId)
                dao.updateStatus(
                    taskId = taskId,
                    newStatus = DownloadTaskStatus.FAILED,
                    error = "入队失败: ${e.sanitizedDownloadErrorMessage()}",
                )
                DownloadNotifications.showFailureNotification(
                    context = context,
                    taskId = taskId,
                    title = task.title,
                    taskType = task.taskType,
                )
                return false
            }
        }
    }

    /**
     * 按 [orderedTaskIds] 重排这些任务，它们占的还是原来那几个位置；没列出来的任务不动。
     *
     * 拖动期间下完的、新加进来的任务和传进来的对不上也没关系。
     */
    suspend fun reorder(orderedTaskIds: List<String>) =
        database.withTransaction {
            val current = dao.getAllTasksList().map { it.taskId }
            val existing = current.toSet()
            val reordered = orderedTaskIds.distinct().filter { it in existing }
            val moving = reordered.toSet()
            val next = reordered.iterator()
            current.forEachIndexed { index, taskId ->
                dao.updatePosition(if (taskId in moving) next.next() else taskId, index.toLong())
            }
        }
}
