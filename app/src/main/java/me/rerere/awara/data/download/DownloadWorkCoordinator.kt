package me.rerere.awara.data.download

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.fixUrl
import me.rerere.awara.data.entity.requireDownloadQuality
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.worker.DownloadWorker

private const val TAG = "DownloadWorkCoordinator"

internal data class ArtifactCleanupOutcome(
    val targetDeleted: Boolean,
    val errorMessage: String?,
) {
    val allSucceeded: Boolean
        get() = targetDeleted && errorMessage == null
}

/**
 * WorkManager 作业收发、物理产物清理与视频源链接解析的共享基础设施协作者。
 *
 * 只负责把作业交给系统和撤回来，谁该有作业由 [DownloadQueue] 决定。
 */
internal class DownloadWorkCoordinator(
    private val context: Context,
    private val storage: DownloadStorage,
    private val parts: DownloadParts,
    private val mediaRepo: MediaRepo,
) {
    /** 构建携带任务 ID 与唯一标签的 [DownloadWorker] 一次性工作请求。 */
    fun buildDownloadWorkRequest(task: DownloadTask): OneTimeWorkRequest =
        // 不加「要联网」的约束：系统要网络通过验证才算联网，国内网络和代理下常常通不过，作业会一直不开始
        OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_TASK_ID to task.taskId))
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10L, TimeUnit.SECONDS)
            .addTag(task.resourceId)
            .addTag(task.taskId)
            .build()

    /** 把 [task] 的作业交给 WorkManager，同时挂出准备下载的通知；交不出去时撤回通知并抛出原因。 */
    suspend fun enqueueDownloadWork(task: DownloadTask, request: OneTimeWorkRequest) {
        DownloadNotifications.showStartingNotification(
            context = context,
            taskId = task.taskId,
            title = task.title,
            taskType = task.taskType,
        )
        try {
            WorkManager.getInstance(context)
                .enqueueUniqueWork("download_${task.taskId}", ExistingWorkPolicy.REPLACE, request)
                .result
                .await()
        } catch (e: Exception) {
            DownloadNotifications.cancelTaskNotification(context, task.taskId)
            throw e
        }
    }

    /** 取消指定任务对应的主下载与后台退避重试两个 WorkManager 唯一作业。 */
    suspend fun cancelTaskWorks(taskId: String) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork("download_$taskId").result.await()
        workManager.cancelUniqueWork("download_retry_$taskId").result.await()
    }

    /** 查询指定 workId 当前是否仍处于未完成状态。 */
    suspend fun isWorkerActive(workId: String): Boolean {
        val info = getWorkInfo(workId) ?: return false
        return !info.state.isFinished
    }

    /** 作业是不是跑过一次、正等着 WorkManager 隔一会儿再跑。 */
    suspend fun isWaitingToRerun(workId: String): Boolean {
        val info = getWorkInfo(workId) ?: return false
        return info.state == WorkInfo.State.ENQUEUED && info.runAttemptCount > 0
    }

    /** 根据 workId 查询 WorkManager 当前执行状态。 */
    suspend fun getWorkInfo(workId: String): WorkInfo? {
        val uuid = DownloadTaskId.parseOrNull(workId)?.toUuid() ?: return null
        return WorkManager.getInstance(context).getWorkInfoById(uuid).await()
    }

    /** 判断指定任务是否仍挂有未结束的延迟重试作业。 */
    suspend fun hasActiveRetryWork(taskId: String): Boolean {
        val retryWorks =
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork("download_retry_$taskId")
                .await()
        return retryWorks.any { !it.state.isFinished }
    }

    /** 统一清理任务的目标成品与（可选）分块临时文件，并聚合返回目标是否已删除及首个错误提示。 */
    suspend fun cleanupTaskArtifacts(
        taskId: String,
        destinationUri: String,
        deleteParts: Boolean,
    ): ArtifactCleanupOutcome {
        var targetDeleted = true
        var errorMessage: String? = null
        if (destinationUri.isNotBlank()) {
            try {
                storage.delete(Uri.parse(destinationUri))
            } catch (e: Exception) {
                targetDeleted = false
                errorMessage = "清理目标文件失败: ${e.sanitizedDownloadErrorMessage()}"
                Log.e(TAG, "cleanupTaskArtifacts: 清理目标文件失败 taskId=$taskId", e)
            }
        }
        if (deleteParts) {
            try {
                parts.delete(DownloadTaskId.parse(taskId))
            } catch (_: Exception) {
                if (errorMessage == null) {
                    errorMessage = "清理临时文件失败"
                }
            }
        }
        return ArtifactCleanupOutcome(targetDeleted = targetDeleted, errorMessage = errorMessage)
    }

    /** 联网重新解析指定视频与清晰度对应的最新签名下载地址。 */
    suspend fun resolveVideoDownloadUrl(resourceId: String, quality: String): String {
        val video = mediaRepo.getVideo(resourceId)
        val files = mediaRepo.parseVideoUrl(video)
        return files.requireDownloadQuality(quality).src.download.fixUrl()
    }
}
