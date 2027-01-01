package me.rerere.awara.worker

import android.Manifest
import android.net.Uri
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadRangeStore
import me.rerere.awara.data.entity.DownloadTaskStatus
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 单个 [DownloadWorker] 的下载、入库、失败重试、换链和中断。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DownloadWorkerTest : DownloadWorkerTestBase() {
    @Test
    fun missingNotificationPermissionFailsTheTask() = runBlocking {
        shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val task = addTask("video")

        downloadManager.schedule()

        waitUntil("任务失败") { currentTask(task)?.status == DownloadTaskStatus.FAILED }
        assertEquals("Missing notification permission", currentTask(task)?.error)
    }

    @Test
    fun downloadsPublishesAndCleansUp() = runBlocking {
        val task = addTask("video")

        downloadManager.schedule()
        waitUntil("下完入库") { currentTask(task) == null }

        val item = database.downloadDao().getDownloadItem("video")!!
        assertEquals(12345L, item.durationMs)
        assertEquals(videos.payload("video").size.toLong(), item.sizeBytes)
        assertEquals("source", item.quality)
        assertFalse(mediaStore.isPending(Uri.parse(item.uri)))
        assertArrayEquals(videos.payload("video"), downloadedBytes("video"))
        assertFalse(partFile(task).exists())
        assertFalse(DownloadRangeStore.hasState(partFile(task)))
    }

    @Test
    fun transferErrorSchedulesARetryUntilTheCapIsReached() = runBlocking {
        videos.broken += listOf("first", "exhausted")
        val first = addTask("first")
        val exhausted = addTask("exhausted", retryCount = DownloadManager.MAX_SILENT_DOWNLOAD_RETRIES)

        downloadManager.schedule()

        waitUntil("等待重试") { currentTask(first)?.status == DownloadTaskStatus.RETRYING }
        assertEquals(1, currentTask(first)?.retryCount)
        waitUntil("安排重试作业") {
            WorkManager.getInstance(application)
                .getWorkInfosForUniqueWork("download_retry_${first.taskId}")
                .await()
                .any { it.state == WorkInfo.State.ENQUEUED }
        }
        waitUntil("重试用完后失败") { currentTask(exhausted)?.status == DownloadTaskStatus.FAILED }
    }

    /** 排队等了很久，加入时的链接已经过期。 */
    @Test
    fun expiredLinkIsRenewedBeforeTransfer() = runBlocking {
        videos.renewedLinks["video"] = downloadLink("video", signature = "fresh")
        val task = addTask("video", link = downloadLink("video", signature = "expired"))

        downloadManager.schedule()

        waitUntil("下完入库") { currentTask(task) == null }
        assertArrayEquals(videos.payload("video"), downloadedBytes("video"))
    }

    /** 作者重新传过文件，旧分块拼上新文件会坏。 */
    @Test
    fun replacedFileIsDownloadedFromTheStart() = runBlocking {
        videos.renewedLinks["video"] = downloadLink("video", file = "reuploaded")
        val task = addTask("video")
        partFile(task).writeBytes(videos.payload("video").copyOf(1024))

        downloadManager.schedule()

        waitUntil("下完入库") { currentTask(task) == null }
        assertArrayEquals(videos.payload("reuploaded"), downloadedBytes("video"))
    }

    /** 系统停掉作业后会自己重跑，任务要留在队列里，不能变成要用户来继续的「已暂停」。 */
    @Test
    fun systemInterruptionKeepsTheTaskQueuedAndTheRerunContinues() = runBlocking {
        holdDownloads = true
        videos.slow += "video"
        addTask("video")
        downloadManager.schedule()
        val task = database.downloadTaskDao().findByResourceId("video")!!

        val running = async(Dispatchers.Default) { createWorker(task).doWork() }
        waitUntil("传了一部分") { partFile(task).length() > 0 }
        running.cancelAndJoin()

        val interrupted = currentTask(task)!!
        assertEquals(DownloadTaskStatus.QUEUED, interrupted.status)
        assertEquals(task.workId, interrupted.workId)
        assertNull(interrupted.error)
        assertTrue(interrupted.downloadedBytes > 0)

        videos.slow.clear()
        assertEquals(ListenableWorker.Result.success(), createWorker(task).doWork())
        assertArrayEquals(videos.payload("video"), downloadedBytes("video"))
        assertTrue(videos.bodyRequests.last().start > 0)
    }

    /** 应用在后台时新开不了前台服务，普通作业又有时长限制：分段下，每段接着上一段。 */
    @Test
    fun withoutAForegroundServiceItDownloadsInSlices() = runBlocking {
        holdDownloads = true
        foregroundAllowed = false
        backgroundRunLimit = 1500.milliseconds
        videos.slow += "video"
        addTask("video")
        downloadManager.schedule()
        val task = database.downloadTaskDao().findByResourceId("video")!!

        assertEquals(ListenableWorker.Result.retry(), createWorker(task).doWork())
        val sliced = currentTask(task)!!
        assertEquals(DownloadTaskStatus.QUEUED, sliced.status)
        assertEquals(task.workId, sliced.workId)
        assertTrue(sliced.downloadedBytes > 0)

        videos.slow.clear()
        assertEquals(ListenableWorker.Result.success(), createWorker(task).doWork())
        assertArrayEquals(videos.payload("video"), downloadedBytes("video"))
        assertTrue(videos.bodyRequests.last().start > 0)
    }
}
