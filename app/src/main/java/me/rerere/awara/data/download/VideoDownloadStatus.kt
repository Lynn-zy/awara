package me.rerere.awara.data.download

import me.rerere.awara.data.entity.DownloadTaskStatus

/**
 * 一个视频的下载情况。
 *
 * @property taskStatus 在下载任务里的状态，暂停和失败的也算。不在任务里时为空
 * @property downloadedQuality 已下载的画质，没下载过时为空。旧记录可能不知道画质，是空字符串
 */
data class VideoDownloadStatus(
    val taskStatus: DownloadTaskStatus? = null,
    val downloadedQuality: String? = null,
) {
    /** 现在能不能下载 [quality] 这一档，规则和加入下载任务时一样。 */
    fun evaluate(quality: String): DownloadEnqueueAction =
        evaluateDownloadEnqueue(
            hasActiveTask = taskStatus != null,
            hasCompletedItem = downloadedQuality != null,
            existingQuality = downloadedQuality,
            newQuality = quality,
        )
}
