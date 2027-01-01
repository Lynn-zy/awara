package me.rerere.awara.worker

import android.annotation.SuppressLint
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.impl.utils.futures.SettableFuture
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 队列里的任务一个接一个地真下载。开头调一次 `schedule` 之后，接续全靠作业自己，没有界面参与。 */
@SuppressLint("RestrictedApi")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DownloadHandoverTest : DownloadWorkerTestBase() {
    @Test
    fun eachTaskStartsTheNextWhenItFinishes() = runBlocking {
        concurrentLimit = 1
        listOf("a", "b", "c").forEach { addTask(it) }

        downloadManager.schedule()

        waitUntil("全部下完") { database.downloadTaskDao().getAllTasksList().isEmpty() }
        assertEquals(listOf("a", "b", "c"), videos.bodyRequests.map { it.file })
        for (name in listOf("a", "b", "c")) {
            assertArrayEquals(videos.payload(name), downloadedBytes(name))
        }
    }

    @Test
    fun aFailedTaskMakesWayForTheNext() = runBlocking {
        concurrentLimit = 1
        automaticRetryEnabled = false
        videos.broken += "a"
        val failing = addTask("a")
        addTask("b")

        downloadManager.schedule()

        waitUntil("后一个下完") { downloadedBytes("b") != null }
        assertEquals(DownloadTaskStatus.FAILED, currentTask(failing)?.status)
    }

    /** 名额有几个就真的有几个在传，不会显示在下载却等着别人的连接。 */
    @Test
    fun everyTaskWithASlotIsActuallyTransferring() = runBlocking {
        concurrentLimit = 3
        val arrived = ConcurrentHashMap.newKeySet<String>()
        val allArrived = CountDownLatch(3)
        val metTheOthers = ConcurrentHashMap<String, Boolean>()
        // 每个都扣着不给数据，直到三个都来了；有人在等别人的连接就会等到超时
        videos.onBodyRequest = { file ->
            if (arrived.add(file)) allArrived.countDown()
            metTheOthers[file] = allArrived.await(3, TimeUnit.SECONDS)
        }
        listOf("a", "b", "c").forEach { addTask(it) }

        downloadManager.schedule()

        waitUntil("全部下完") { database.downloadTaskDao().getAllTasksList().isEmpty() }
        assertEquals(mapOf("a" to true, "b" to true, "c" to true), metTheOthers.toMap())
    }

    @Test
    fun aDisplacedTaskContinuesFromWhereItStopped() = runBlocking {
        concurrentLimit = 1
        videos.slow += "a"
        val displaced = addTask("a")
        val urgent = addTask("b")
        downloadManager.schedule()
        waitUntil("前一个传了一部分") { partFile(displaced).length() > 0 }

        videos.slow.clear()
        var displacedMeanwhile: DownloadTask? = null
        videos.onBodyRequest = { file ->
            if (file == "b") displacedMeanwhile = runBlocking { currentTask(displaced) }
        }
        downloadManager.startNow(urgent.taskId)

        waitUntil("全部下完") { database.downloadTaskDao().getAllTasksList().isEmpty() }
        assertEquals(DownloadTaskStatus.QUEUED, displacedMeanwhile?.status)
        assertTrue(displacedMeanwhile!!.downloadedBytes > 0)
        assertEquals(listOf("a", "b", "a"), videos.bodyRequests.map { it.file })
        assertTrue(videos.bodyRequests.last().start > 0)
        assertArrayEquals(videos.payload("a"), downloadedBytes("a"))
        assertArrayEquals(videos.payload("b"), downloadedBytes("b"))
    }

    /** 应用在后台时，前台服务只能趁上一个还没退出时接上，退早了后面的就只能当普通后台作业。 */
    @Test
    fun aFinishedWorkWaitsForTheNextToEnterTheForeground() = runBlocking {
        concurrentLimit = 1
        addTask("a")
        val next = addTask("b")
        val nextEnters = SettableFuture.create<Void>()
        beforeForeground = { taskId -> nextEnters.takeIf { taskId == next.taskId } }
        val workIdRead = CountDownLatch(1)
        videos.onBodyRequest = { workIdRead.await(5, TimeUnit.SECONDS) }
        downloadManager.schedule()
        val firstWorkId = UUID.fromString(database.downloadTaskDao().findByResourceId("a")!!.workId)
        workIdRead.countDown()
        suspend fun firstWorkState(): WorkInfo.State? =
            WorkManager.getInstance(application).getWorkInfoById(firstWorkId).await()?.state

        waitUntil("前一个下完") { downloadedBytes("a") != null }
        val waitedUntil = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(500)
        waitUntil("等一会儿") { System.nanoTime() > waitedUntil }
        assertEquals(WorkInfo.State.RUNNING, firstWorkState())

        nextEnters.set(null)
        waitUntil("前一个结束") { firstWorkState() == WorkInfo.State.SUCCEEDED }
        waitUntil("后一个下完") { downloadedBytes("b") != null }
    }

    /** 断网不会把整个队列烧成失败：没开始的都留着，网回来自己接着下。 */
    @Test
    fun theQueueWaitsOutANetworkOutage() = runBlocking {
        concurrentLimit = 1
        setOnline(false)
        listOf("a", "b").forEach { addTask(it) }

        downloadManager.schedule()
        val waitedUntil = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(500)
        waitUntil("等一会儿") { System.nanoTime() > waitedUntil }
        assertEquals(
            listOf(DownloadTaskStatus.QUEUED, DownloadTaskStatus.QUEUED),
            database.downloadTaskDao().getAllTasksList().map { it.status },
        )

        setOnline(true)
        waitUntil("全部下完") { database.downloadTaskDao().getAllTasksList().isEmpty() }
        assertEquals(listOf("a", "b"), videos.bodyRequests.map { it.file })
    }
}
