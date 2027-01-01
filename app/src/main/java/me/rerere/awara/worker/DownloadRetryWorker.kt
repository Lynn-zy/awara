package me.rerere.awara.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadNotifications
import me.rerere.awara.data.download.sanitizedDownloadErrorMessage
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.di.AppDatabase
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** 等待自动重试的时间到了，让任务回到原位置排队，轮到了才下载。 */
class DownloadRetryWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params), KoinComponent {
    private val database by inject<AppDatabase>()
    private val downloadManager by inject<DownloadManager>()

    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            returnToQueue()
            // 任务回到队列之后、派出作业之前进程被杀的话，重跑时上面什么都不做，靠这里把它派出去
            downloadManager.schedule()
            Result.success()
        }

    private suspend fun returnToQueue() {
        val taskId = inputData.getString(KEY_TASK_ID) ?: return
        val task = database.downloadTaskDao().getTask(taskId) ?: return
        if (
            task.status != DownloadTaskStatus.RETRYING ||
                task.workId != inputData.getString(KEY_DOWNLOAD_WORK_ID)
        ) {
            return
        }
        if (
            !downloadManager.isAutoResumeEnabled() && !downloadManager.isExecutionAuthorized(taskId)
        ) {
            database
                .downloadTaskDao()
                .compareAndSetStatus(
                    taskId,
                    task.workId,
                    DownloadTaskStatus.RETRYING,
                    DownloadTaskStatus.PAUSED,
                )
            return
        }
        if (!downloadManager.isAutomaticRetryEnabled()) {
            fail(task, error = task.error ?: "自动重试已关闭")
            return
        }
        try {
            downloadManager.resume(taskId, expectedRetryWorkId = task.workId)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            fail(task, error = exception.sanitizedDownloadErrorMessage())
        }
    }

    private suspend fun fail(task: DownloadTask, error: String) {
        val updated = database.downloadTaskDao().failRetryingTask(task.taskId, task.workId, error)
        if (updated > 0) {
            DownloadNotifications.showFailureNotification(
                context = applicationContext,
                taskId = task.taskId,
                title = task.title,
                taskType = task.taskType,
            )
        }
    }

    companion object {
        const val KEY_TASK_ID = "download_retry_task_id"
        const val KEY_DOWNLOAD_WORK_ID = "download_retry_work_id"
    }
}
