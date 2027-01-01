package me.rerere.awara.data.download

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.rerere.awara.R
import me.rerere.awara.data.diagnostics.CdnConnectionSnapshot
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.data.entity.DownloadTaskType
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.videoDownloadResourceKey
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.AppUpdateInfo
import me.rerere.awara.data.source.isTrustedReleaseAssetUrl
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.worker.DownloadRetryWorker
import me.rerere.compose_setting.preference.mmkvPreference
import okhttp3.Call

private const val TAG = "DownloadManager"

/**
 * 下载任务全局调度与生命周期协调器。
 *
 * 对上层 UI 与后台 Worker 提供统一的入队、暂停、恢复、排序、换源、取消、批量控制与启动孤儿对账接口；
 * 内部将下载顺序、并发锁/授权注册、WorkManager/产物清理、入队去重与孤儿核对分别委派给高内聚协作者。
 */
class DownloadManager(
    private val context: Context,
    private val database: AppDatabase,
    private val storage: DownloadStorage,
    mediaRepo: MediaRepo,
    private val readAutoResumeEnabled: () -> Boolean = {
        mmkvPreference.getBoolean(PREFERENCE_KEY_AUTO_RESUME, DEFAULT_AUTO_RESUME)
    },
    private val readAutomaticRetryEnabled: () -> Boolean = {
        mmkvPreference.getBoolean(PREFERENCE_KEY_AUTO_RETRY, DEFAULT_AUTO_RETRY)
    },
    private val readConcurrentLimit: () -> Int = ::concurrentLimit,
) {
    /** 全部下载任务，按下载顺序排：排在最前面的几个在下载，其余排队。 */
    val tasks: Flow<List<DownloadTask>> = database.downloadTaskDao().getAllTasks()

    /** 分块临时文件与区间日志目录管理器。 */
    val parts = DownloadParts(File(context.filesDir, "download_parts"))

    private val executionRegistry = DownloadExecutionRegistry()
    private val workCoordinator =
        DownloadWorkCoordinator(
            context = context,
            storage = storage,
            parts = parts,
            mediaRepo = mediaRepo,
        )
    private val queue =
        DownloadQueue(
            context = context,
            database = database,
            parts = parts,
            registry = executionRegistry,
            workCoordinator = workCoordinator,
            readAutoResumeEnabled = readAutoResumeEnabled,
            readConcurrentLimit = readConcurrentLimit,
        )
    private val enqueuer =
        DownloadEnqueuer(
            context = context,
            database = database,
            storage = storage,
            registry = executionRegistry,
            onResumeExistingTask = { existingId -> startNow(existingId) },
        )
    private val reconciler =
        DownloadReconciler(
            context = context,
            database = database,
            storage = storage,
            parts = parts,
            registry = executionRegistry,
            workCoordinator = workCoordinator,
        )

    /** 内存管理的下载活动连接注册中心（按任务及代次隔离）。 */
    val connectionRegistry: DownloadConnectionRegistry
        get() = executionRegistry.connectionRegistry

    /** 公开 StateFlow<Map<String, CdnConnectionSnapshot>> 供父 UI / 外部模块实时观察。 */
    val connectionSnapshots: StateFlow<Map<String, CdnConnectionSnapshot>>
        get() = connectionRegistry.connections

    /** 等待前台宿主拉起系统安装器的用户主动更新安装请求。 */
    val pendingAppUpdateInstall: StateFlow<CompletedAppUpdate?>
        get() = enqueuer.pendingAppUpdateInstall

    /** 提交用户主动触发的应用更新安装请求，交由主界面宿主处理权限引导与系统安装器拉起。 */
    fun requestAppUpdateInstall(update: CompletedAppUpdate) {
        enqueuer.requestAppUpdateInstall(update)
    }

    /** 消费指定 URI 对应的待安装更新请求，避免重复弹出系统安装器。 */
    fun consumePendingAppUpdateInstall(apkUriString: String) {
        enqueuer.consumePendingAppUpdateInstall(apkUriString)
    }

    /** 清理物理文件已不存在（例如用户执行设置页“清理缓存”后）的应用更新完成记录及关联通知。 */
    suspend fun pruneMissingCompletedAppUpdate(apkUriString: String) =
        withContext(Dispatchers.IO) { enqueuer.pruneMissingCompletedAppUpdate(apkUriString) }

    /** 读取是否在应用启动时自动恢复未完成下载的偏好设置。 */
    fun isAutoResumeEnabled(): Boolean = readAutoResumeEnabled()

    /** 读取传输失败后是否允许后台静默重试的偏好设置。 */
    fun isAutomaticRetryEnabled(): Boolean = readAutomaticRetryEnabled()

    /** 允许任务在这次运行期间自动开始，不受「自动开始未完成的下载任务」开关影响。 */
    fun authorizeExecution(taskId: String) {
        executionRegistry.authorizeExecution(taskId)
    }

    /** 任务这次运行期间是否允许自动开始。 */
    fun isExecutionAuthorized(taskId: String): Boolean =
        executionRegistry.isExecutionAuthorized(taskId)

    /** 作业进入了前台服务，或者不会再进了。 */
    fun markWorkStarted(workId: String) {
        executionRegistry.markWorkStarted(workId)
    }

    /** 按顺序和名额重新安排谁在下载。改任务的接口自己会调；作业开始和结束时、改了同时下载任务数之后要另外调。 */
    suspend fun schedule() = queue.schedule(restartWaiting = false)

    /**
     * 等刚派出去的作业进入前台服务。
     *
     * 应用在后台时不能新开前台服务，只能趁上一个还没退出时接上，所以下载作业要等后面的接上了再结束。
     */
    suspend fun awaitForegroundHandover() {
        executionRegistry.awaitStartingWorks(FOREGROUND_HANDOVER_TIMEOUT)
    }

    /** 获取指定任务的命令互斥锁。 */
    fun getCommandMutex(taskId: String): Mutex = executionRegistry.getCommandMutex(taskId)

    /** 获取指定任务的传输互斥锁。 */
    fun getTransferMutex(taskId: String): Mutex = executionRegistry.getTransferMutex(taskId)

    /** 在传输锁内开始新一代请求组，旧 Worker 完全退出后才能替换。 */
    fun beginActiveCalls(taskId: String) {
        executionRegistry.beginActiveCalls(taskId)
    }

    /** 登记指定任务的活跃 HTTP 请求。 */
    fun registerActiveCall(taskId: String, call: Call) {
        executionRegistry.registerActiveCall(taskId, call)
    }

    /** 注销指定的 HTTP 请求。 */
    fun unregisterActiveCall(taskId: String, call: Call) {
        executionRegistry.unregisterActiveCall(taskId, call)
    }

    /** 所有子传输已经退出后才释放请求组，避免取消状态被迟到请求绕过。 */
    fun finishActiveCalls(taskId: String) {
        executionRegistry.finishActiveCalls(taskId)
    }

    /** 取消指定任务当前的活跃请求并重置连接统计。 */
    fun cancelActiveCall(taskId: String) {
        executionRegistry.cancelActiveCall(taskId)
    }

    /** 一个视频的下载情况，加入、完成、取消和删除时都会变，进度变化时不发。 */
    fun observeVideoStatus(videoId: String): Flow<VideoDownloadStatus> =
        database.downloadDao().observeVideoStatus(videoId).distinctUntilChanged()

    /** 做完 [change] 就重新安排下载。[change] 失败或被取消时也安排，它可能已经改了一部分。 */
    private suspend fun <T> changeQueue(change: suspend () -> T): T =
        withContext(Dispatchers.IO) {
            try {
                change()
            } finally {
                queue.schedule(restartWaiting = true)
            }
        }

    /** 把视频的指定清晰度加到下载队列末尾。 */
    suspend fun enqueue(video: Video, source: VideoFile, directoryUri: String) = changeQueue {
        enqueuer.enqueueVideo(video, source, directoryUri)
    }

    /**
     * 把应用更新 APK 排到下载队列最前面，马上开始；同版本已有任务时按状态复用或断点续传。
     *
     * @param updateInfo 已解析的可用更新元数据（必须包含受信任的匹配设备 APK 资产）
     * @return 入队结果（新启动、断点恢复或已在进行中）
     */
    suspend fun enqueueAppUpdate(updateInfo: AppUpdateInfo): AppUpdateEnqueueOutcome = changeQueue {
        enqueuer.enqueueAppUpdate(updateInfo)
    }

    /**
     * 按 [orderedTaskIds] 调整下载顺序，给拖动排序用：传界面上松手后的整个顺序。
     *
     * 排到前面的排队任务马上开始，被挤出名额的退回排队、进度保留。没列出来的任务位置不动，已经不在的忽略。
     */
    suspend fun reorder(orderedTaskIds: List<String>) = changeQueue { queue.reorder(orderedTaskIds) }

    /** 立即开始：把任务排到最前面马上下载，暂停、失败和等待重试的一并继续。 */
    suspend fun startNow(taskId: String) = changeQueue {
        returnToQueue(taskId)
        database.downloadTaskDao().moveToFront(taskId)
    }

    /** 暂停指定排队、下载中或重试等待任务，并等待传输完全退出后同步已提交字节数。位置不变。 */
    suspend fun pause(taskId: String) = changeQueue { stopTask(taskId) }

    private suspend fun stopTask(taskId: String) {
        executionRegistry.getCommandMutex(taskId).withLock {
            val task = database.downloadTaskDao().getTask(taskId) ?: return@withLock
            when (task.status) {
                DownloadTaskStatus.PAUSED,
                DownloadTaskStatus.COMPLETED,
                DownloadTaskStatus.CANCELLING -> return@withLock
                DownloadTaskStatus.SAVING -> throw IllegalStateException("任务正在保存中，无法暂停")
                else -> Unit
            }

            val updated =
                database
                    .downloadTaskDao()
                    .updateStatusFromQueuedOrRunning(
                        taskId = taskId,
                        newStatus = DownloadTaskStatus.PAUSED,
                    )
            if (updated <= 0) {
                val latest = database.downloadTaskDao().getTask(taskId)
                if (latest?.status == DownloadTaskStatus.SAVING) {
                    throw IllegalStateException("任务正在保存中，无法暂停")
                }
                return@withLock
            }

            withContext(NonCancellable) {
                // 先取消活跃连接以阻断网络传输，再等待传输锁释放
                executionRegistry.revokeExecutionAuthorization(taskId)
                cancelActiveCall(taskId)
                DownloadNotifications.cancelTaskNotification(context, taskId)
                workCoordinator.cancelTaskWorks(taskId)

                val validTaskId = DownloadTaskId.parse(taskId)
                executionRegistry.getTransferMutex(taskId).withLock {
                    database
                        .downloadTaskDao()
                        .updateSettledBytes(
                            taskId,
                            task.workId,
                            parts.completedBytes(validTaskId),
                        )
                }
            }
        }
    }

    /**
     * 让暂停、失败或等待重试的任务回到原位置排队，轮到了才下载。已经在队列里的不变。
     *
     * @param expectedRetryWorkId 自动重试时传失败的那一代作业，任务已经换代或不在等待重试就什么也不做
     */
    suspend fun resume(taskId: String, expectedRetryWorkId: String? = null) = changeQueue {
        returnToQueue(taskId, expectedRetryWorkId)
    }

    private suspend fun returnToQueue(taskId: String, expectedRetryWorkId: String? = null) {
        executionRegistry.getCommandMutex(taskId).withLock {
            val task =
                database.downloadTaskDao().getTask(taskId) ?: throw IllegalStateException("任务不存在")
            val retryIsStale =
                expectedRetryWorkId != null &&
                    (task.status != DownloadTaskStatus.RETRYING ||
                        task.workId != expectedRetryWorkId)
            if (retryIsStale) return
            executionRegistry.authorizeExecution(taskId)
            if (
                task.status != DownloadTaskStatus.PAUSED &&
                    task.status != DownloadTaskStatus.FAILED &&
                    task.status != DownloadTaskStatus.RETRYING
            ) {
                return
            }
            if (task.quality.isBlank()) {
                throw IllegalStateException(context.getString(R.string.download_quality_missing))
            }
            if (task.taskType == DownloadTaskType.APP_UPDATE && !isTrustedReleaseAssetUrl(task.url)) {
                throw IOException(context.getString(R.string.update_no_compatible_apk))
            }

            withContext(NonCancellable) {
                // 上一代作业可能还在收尾，等它交出断点再算已经下了多少
                executionRegistry.getTransferMutex(taskId).withLock {
                    val returned =
                        database
                            .downloadTaskDao()
                            .returnToQueue(
                                taskId = taskId,
                                workId = task.workId,
                                expectedStatus = task.status,
                                newWorkId = DownloadTaskId.random().value,
                                downloadedBytes =
                                    parts.completedBytes(DownloadTaskId.parse(taskId)),
                                retryCount =
                                    if (task.status == DownloadTaskStatus.RETRYING) task.retryCount
                                    else 0,
                            )
                    check(returned > 0) { "任务状态已变化，请重试" }
                }
                DownloadNotifications.cancelTaskNotification(context, taskId)
            }
        }
    }

    /**
     * 开始传输前换一次签名链接：加入下载后可能排了很久，原来的链接多半过期了。
     *
     * 换不到就沿用原来的链接，说不定还没过期。文件已经换过的丢掉旧分块从头下。调用方要拿着传输锁。
     *
     * @return 换好链接的任务
     * @throws CancellationException 任务已经停止或换代
     */
    suspend fun renewSource(task: DownloadTask): DownloadTask {
        if (task.taskType == DownloadTaskType.APP_UPDATE) return task
        val renewed =
            try {
                workCoordinator.resolveVideoDownloadUrl(task.resourceId, task.quality)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "renewSource: 换链失败，沿用原链接 ${e.sanitizedDownloadErrorMessage()}")
                return task
            }
        val dao = database.downloadTaskDao()
        val updated =
            getCommandMutex(task.taskId).withLock {
                if (task.url.videoDownloadResourceKey() == renewed.videoDownloadResourceKey()) {
                    dao.updateActiveSource(task.taskId, task.workId, renewed)
                } else {
                    parts.delete(DownloadTaskId.parse(task.taskId))
                    dao.replaceActiveSource(task.taskId, task.workId, renewed)
                }
            }
        if (updated == 0) throw CancellationException("下载任务已停止或换代")
        return dao.getTask(task.taskId) ?: throw CancellationException("下载任务已删除")
    }

    /** 活动任务统一换链，沿用精确清晰度和文件定位；网络阶段不占命令锁。 */
    suspend fun refreshActiveSource(taskId: String, workId: String): String =
        withContext(Dispatchers.IO) {
            val task =
                database.downloadTaskDao().getTask(taskId) ?: throw CancellationException("下载任务已删除")
            if (task.workId != workId || task.status != DownloadTaskStatus.RUNNING) {
                throw CancellationException("下载任务已停止或换代")
            }
            if (task.taskType == DownloadTaskType.APP_UPDATE) {
                return@withContext task.url
            }
            val refreshed = workCoordinator.resolveVideoDownloadUrl(task.resourceId, task.quality)
            currentCoroutineContext().ensureActive()
            if (task.url.videoDownloadResourceKey() != refreshed.videoDownloadResourceKey()) {
                throw IOException("下载资源已变化，需要重新确认任务")
            }
            getCommandMutex(taskId).withLock {
                currentCoroutineContext().ensureActive()
                if (database.downloadTaskDao().updateActiveSource(taskId, workId, refreshed) == 0) {
                    throw CancellationException("下载任务已停止或换代")
                }
            }
            refreshed
        }

    /** 为处于 `RETRYING` 状态的任务安排延迟重试作业，第一次等 2 秒，之后每次多等 10 秒。 */
    suspend fun scheduleRetry(taskId: String) =
        withContext(Dispatchers.IO) {
            val task = database.downloadTaskDao().getTask(taskId) ?: return@withContext
            if (task.status != DownloadTaskStatus.RETRYING) return@withContext
            val request =
                OneTimeWorkRequestBuilder<DownloadRetryWorker>()
                    .setInputData(
                        workDataOf(
                            DownloadRetryWorker.KEY_TASK_ID to taskId,
                            DownloadRetryWorker.KEY_DOWNLOAD_WORK_ID to task.workId,
                        )
                    )
                    .setInitialDelay(
                        2L + 10L * (task.retryCount - 1).coerceAtLeast(0),
                        TimeUnit.SECONDS,
                    )
                    .addTag(taskId)
                    .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("download_retry_$taskId", ExistingWorkPolicy.REPLACE, request)
                .result
                .await()
        }

    /** 取消指定任务并彻底清理其目标文件、分块文件与数据库记录。 */
    suspend fun cancel(taskId: String) = changeQueue { removeTask(taskId) }

    private suspend fun removeTask(taskId: String) {
        executionRegistry.getCommandMutex(taskId).withLock {
            val existingTask = database.downloadTaskDao().getTask(taskId) ?: return@withLock

            withContext(NonCancellable) {
                database.downloadTaskDao().updateStatus(taskId, DownloadTaskStatus.CANCELLING)
                executionRegistry.revokeExecutionAuthorization(taskId)
                cancelActiveCall(taskId)
                DownloadNotifications.cancelTaskNotification(context, taskId)
                if (existingTask.taskType == DownloadTaskType.APP_UPDATE) {
                    DownloadNotifications.cancelSuccessNotification(
                        context,
                        existingTask.resourceId,
                    )
                }
                workCoordinator.cancelTaskWorks(taskId)
                executionRegistry.getTransferMutex(taskId).withLock {}

                val latestTask = database.downloadTaskDao().getTask(taskId)
                val cleanup =
                    workCoordinator.cleanupTaskArtifacts(
                        taskId = taskId,
                        destinationUri = latestTask?.destinationUri.orEmpty(),
                        deleteParts = true,
                    )

                // 仅在物理文件清理成功后删除库记录；失败时保留状态并抛出异常，通知 UI
                if (!cleanup.allSucceeded) {
                    database
                        .downloadTaskDao()
                        .updateStatus(
                            taskId = taskId,
                            newStatus = DownloadTaskStatus.CANCELLING,
                            error = cleanup.errorMessage,
                        )
                    throw IllegalStateException(cleanup.errorMessage ?: "清理文件失败")
                } else {
                    database.downloadTaskDao().delete(taskId)
                }
            }
        }
    }

    /** 核对所有挂起任务与 WorkManager 真实状态及磁盘分块，清理孤儿状态与无主分块，再重新安排下载。 */
    suspend fun reconcile() = changeQueue { reconciler.reconcile() }

    /** 查询启动弹窗需要用户决策的未完成任务清单。 */
    suspend fun getStartupUnfinishedTasks(): List<DownloadTask> =
        withContext(Dispatchers.IO) {
            filterStartupUnfinishedTasks(database.downloadTaskDao().getAllTasksList())
        }

    /** 批量恢复给定任务列表并收集逐项执行结果，按各自的位置排队。 */
    suspend fun resumeTasks(tasks: List<DownloadTask>): BatchResult = changeQueue {
        executeBatch(tasks) { task ->
            // 名单是启动弹窗出来时拍下的，等用户决定的这段时间里可能已经下完了
            if (database.downloadTaskDao().getTask(task.taskId) != null) returnToQueue(task.taskId)
        }
    }

    /** 批量暂停可暂停的进行中/排队/重试任务。 */
    suspend fun pauseAll(tasksToPause: List<DownloadTask>? = null): BatchResult =
        withContext(Dispatchers.IO) {
            val candidateTasks = tasksToPause ?: database.downloadTaskDao().getAllTasksList()
            val targets = filterPausableTasks(candidateTasks)
            // 全部停完再安排，不然停掉一个就会带起后面一个
            changeQueue { executeBatch(targets) { task -> stopTask(task.taskId) } }
        }

    /** 批量取消除已完成更新包外的所有任务。 */
    suspend fun cancelAll(tasksToCancel: List<DownloadTask>? = null): BatchResult =
        withContext(Dispatchers.IO) {
            val candidateTasks = tasksToCancel ?: database.downloadTaskDao().getAllTasksList()
            val targets = filterCancellableTasks(candidateTasks)
            changeQueue { executeBatch(targets) { task -> removeTask(task.taskId) } }
        }

    /** 同一代下载任务的活跃请求集合，保证取消信号与新请求登记原子互斥，阻止迟到请求逃逸。 */
    internal class ActiveCallGroup {
        private val calls = mutableSetOf<Call>()
        private var cancelled = false

        @Synchronized
        fun register(call: Call) {
            if (cancelled) call.cancel() else calls.add(call)
        }

        @Synchronized
        fun unregister(call: Call) {
            calls.remove(call)
        }

        @Synchronized
        fun cancel() {
            cancelled = true
            calls.forEach { it.cancel() }
            calls.clear()
        }
    }

    companion object {
        const val PREFERENCE_KEY_AUTO_RESUME = "setting.download_auto_resume"
        const val DEFAULT_AUTO_RESUME = false
        const val PREFERENCE_KEY_AUTO_RETRY = "setting.download_auto_retry"
        const val DEFAULT_AUTO_RETRY = false
        const val KEY_MULTI_CDN_ENABLED = "setting.download_multi_cdn_enabled"
        const val DEFAULT_MULTI_CDN_ENABLED = false
        const val MAX_SILENT_DOWNLOAD_RETRIES = 3
        const val KEY_CONCURRENT_LIMIT = "setting.download_concurrent_limit"
        const val DEFAULT_CONCURRENT_LIMIT = 2
        val CONCURRENT_LIMIT_RANGE = 1..5
        private val FOREGROUND_HANDOVER_TIMEOUT = 10.seconds

        /** 读取同时下载任务数。 */
        fun concurrentLimit(): Int =
            mmkvPreference
                .getInt(KEY_CONCURRENT_LIMIT, DEFAULT_CONCURRENT_LIMIT)
                .coerceIn(CONCURRENT_LIMIT_RANGE)

        /** 读取多 CDN 实验性并行下载开关快照（在任务启动或恢复时固定到当次执行）。 */
        fun isMultiCdnEnabled(): Boolean =
            mmkvPreference.getBoolean(KEY_MULTI_CDN_ENABLED, DEFAULT_MULTI_CDN_ENABLED)

        /** 计算下载失败后是否继续触发后台静默重试及下一轮重试次数。 */
        fun decideRetry(
            autoRetryEnabled: Boolean,
            receivedNewData: Boolean,
            retryCount: Int,
        ): DownloadRetryDecision {
            if (!autoRetryEnabled) {
                return DownloadRetryDecision(shouldRetry = false, nextRetryCount = 0)
            }
            val nextRetryCount = if (receivedNewData) 1 else retryCount + 1
            return DownloadRetryDecision(
                shouldRetry = nextRetryCount <= MAX_SILENT_DOWNLOAD_RETRIES,
                nextRetryCount = nextRetryCount,
            )
        }

        /** 判断状态是否属于应用启动弹窗中可恢复确认的未完成下载状态。 */
        fun isStartupUnfinishedStatus(status: DownloadTaskStatus): Boolean =
            status == DownloadTaskStatus.QUEUED ||
                status == DownloadTaskStatus.RUNNING ||
                status == DownloadTaskStatus.PAUSED ||
                status == DownloadTaskStatus.RETRYING

        /** 筛选应用启动阶段需要向用户确认恢复或暂停的未完成任务。 */
        fun filterStartupUnfinishedTasks(tasks: List<DownloadTask>): List<DownloadTask> =
            tasks.filter { isStartupUnfinishedStatus(it.status) }

        /** pauseAll 仅针对排队、下载中或重试等待任务，过滤保存中、已暂停、失败与取消中任务。 */
        fun filterPausableTasks(tasks: List<DownloadTask>): List<DownloadTask> {
            return tasks.filter {
                it.status == DownloadTaskStatus.QUEUED ||
                    it.status == DownloadTaskStatus.RUNNING ||
                    it.status == DownloadTaskStatus.RETRYING
            }
        }

        /** 筛选下载管理页用户手动“全部恢复”操作的目标任务（仅含已暂停任务）。 */
        fun filterManualResumableTasks(tasks: List<DownloadTask>): List<DownloadTask> {
            return tasks.filter { it.status == DownloadTaskStatus.PAUSED }
        }

        /** 筛选下载管理页“全部取消”的目标任务（排除已下载完成的应用更新安装包）。 */
        fun filterCancellableTasks(tasks: List<DownloadTask>): List<DownloadTask> {
            return tasks.filter { it.status != DownloadTaskStatus.COMPLETED }
        }

        /** 真实批量路径执行器，逐项执行，失败收集并不中断其他任务执行。 */
        suspend fun executeBatch(
            tasks: List<DownloadTask>,
            action: suspend (DownloadTask) -> Unit,
        ): BatchResult {
            var succeeded = 0
            val failures = mutableListOf<Pair<String, String>>()
            for (task in tasks) {
                try {
                    action(task)
                    succeeded++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg =
                        e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    failures.add(task.taskId to msg)
                }
            }
            return BatchResult(
                total = tasks.size,
                succeeded = succeeded,
                failed = failures.size,
                failures = failures,
            )
        }
    }
}
