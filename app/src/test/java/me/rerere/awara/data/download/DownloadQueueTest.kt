package me.rerere.awara.data.download

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.utils.SynchronousExecutor
import androidx.work.impl.utils.futures.SettableFuture
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import com.google.common.util.concurrent.ListenableFuture
import java.lang.reflect.Proxy
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.VideoSrc
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.AppUpdateApkAsset
import me.rerere.awara.data.source.AppUpdateInfo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.di.AppDatabase
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 下载顺序和同时下载任务数：谁派了作业、谁在排队。
 *
 * 作业只占着不真的下载；真的传输和前后接续在 `DownloadHandoverTest` 里测。
 */
@SuppressLint("RestrictedApi")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DownloadQueueTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var manager: DownloadManager
    private var limit = 2
    private var autoResumeEnabled = false

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        database =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        WorkManagerImpl.setDelegate(
            WorkManagerImpl(
                context,
                Configuration.Builder()
                    .setMinimumLoggingLevel(Log.ERROR)
                    .setExecutor(SynchronousExecutor())
                    .setTaskExecutor(SynchronousExecutor())
                    .setWorkerFactory(HoldingWorkerFactory())
                    .build(),
                WorkManagerTaskExecutor(SynchronousExecutor()),
                true,
            )
        )
        manager = createManager()
    }

    @After
    fun tearDown() {
        WorkManagerImpl.setDelegate(null)
        database.close()
    }

    @Test
    fun onlyTheFirstFewTasksAreDispatchedAndTheRestWait() = runBlocking {
        enqueueAll("a", "b", "c", "d")

        assertEquals(listOf("a", "b", "c", "d"), order())
        assertEquals(listOf("a", "b"), dispatched())
        assertEquals(setOf(DownloadTaskStatus.QUEUED), tasks().map { it.status }.toSet())
    }

    @Test
    fun loweringTheLimitSendsLaterTasksBackToTheQueueAndRaisingItBringsThemBack() = runBlocking {
        limit = 3
        enqueueAll("a", "b", "c", "d")
        pretendTransferring("b", downloadedBytes = 96)
        pretendTransferring("c", downloadedBytes = 64)

        limit = 1
        manager.schedule()

        assertEquals(listOf("a"), dispatched())
        // 退回排队，不是已暂停；已经下的还在
        assertEquals(DownloadTaskStatus.QUEUED, task("b").status)
        assertEquals(96L, task("b").downloadedBytes)
        assertEquals(DownloadTaskStatus.QUEUED, task("c").status)
        assertEquals(64L, task("c").downloadedBytes)
        assertTrue(manager.parts.file(DownloadTaskId.parse(task("c").taskId)).exists())

        limit = 4
        manager.schedule()
        assertEquals(listOf("a", "b", "c", "d"), dispatched())
    }

    @Test
    fun movingAQueuedTaskToTheFrontStartsItAndDisplacesTheLastOne() = runBlocking {
        enqueueAll("a", "b", "c", "d")
        pretendTransferring("b", downloadedBytes = 64)

        manager.reorder(ids("d", "a", "b", "c"))

        assertEquals(listOf("d", "a", "b", "c"), order())
        assertEquals(listOf("d", "a"), dispatched())
        assertEquals(DownloadTaskStatus.QUEUED, task("b").status)
        assertEquals(64L, task("b").downloadedBytes)

        // 前面的结束后，被挤下来的自动接上
        manager.cancel(task("d").taskId)
        assertEquals(listOf("a", "b"), dispatched())
    }

    @Test
    fun reorderKeepsTasksAddedMeanwhileInPlaceAndIgnoresFinishedOnes() = runBlocking {
        enqueueAll("a", "b", "c")
        val dropped = listOf(task("c").taskId, UUID.randomUUID().toString()) + ids("a", "b")
        enqueueAll("new")

        manager.reorder(dropped)

        assertEquals(listOf("c", "a", "b", "new"), order())
    }

    @Test
    fun pausingHandsTheSlotOverAndResumingReturnsToTheSamePlace() = runBlocking {
        enqueueAll("a", "b", "c", "d")

        manager.pause(task("a").taskId)
        assertEquals(listOf("a", "b", "c", "d"), order())
        assertEquals(listOf("b", "c"), dispatched())

        // 排在最前面，继续后马上轮到，挤下最后那个
        manager.resume(task("a").taskId)
        assertEquals(listOf("a", "b"), dispatched())
        assertEquals(DownloadTaskStatus.QUEUED, task("c").status)

        // 排在后面的继续后只是排队
        manager.pause(task("d").taskId)
        manager.resume(task("d").taskId)
        assertEquals(DownloadTaskStatus.QUEUED, task("d").status)
        assertEquals(listOf("a", "b"), dispatched())
    }

    @Test
    fun failedAndRetryingTasksReturnToTheirOwnPlace() = runBlocking {
        enqueueAll("a", "b", "c", "d")
        for ((name, status) in
            listOf("c" to DownloadTaskStatus.FAILED, "d" to DownloadTaskStatus.RETRYING)) {
            database.downloadTaskDao().updateStatus(task(name).taskId, status)
            manager.resume(task(name).taskId)
            assertEquals(DownloadTaskStatus.QUEUED, task(name).status)
        }

        assertEquals(listOf("a", "b", "c", "d"), order())
        assertEquals(listOf("a", "b"), dispatched())
    }

    @Test
    fun tasksWaitingToRetryDoNotOccupyASlot() = runBlocking {
        enqueueAll("a", "b", "c")
        database.downloadTaskDao().updateStatus(task("a").taskId, DownloadTaskStatus.RETRYING)

        manager.schedule()

        assertEquals(listOf("b", "c"), dispatched().filter { it != "a" })
    }

    @Test
    fun startNowMovesAnyUnfinishedTaskToTheFront() = runBlocking {
        enqueueAll("a", "b", "c", "d")

        manager.startNow(task("c").taskId)
        assertEquals(listOf("c", "a", "b", "d"), order())
        assertEquals(listOf("c", "a"), dispatched())

        manager.pause(task("d").taskId)
        manager.startNow(task("d").taskId)
        assertEquals(listOf("d", "c", "a", "b"), order())
        assertEquals(listOf("d", "c"), dispatched())
    }

    @Test
    fun appUpdateGoesFirst() = runBlocking {
        enqueueAll("a", "b", "c")

        manager.enqueueAppUpdate(appUpdate)
        assertEquals(listOf(UPDATE_ID, "a", "b", "c"), order())
        assertEquals(listOf(UPDATE_ID, "a"), dispatched())

        // 被用户挪到后面、暂停之后再点一次更新，还是最先下
        manager.reorder(ids("a", "b", "c", UPDATE_ID))
        manager.pause(task(UPDATE_ID).taskId)
        manager.enqueueAppUpdate(appUpdate)
        assertEquals(listOf(UPDATE_ID, "a"), dispatched())
    }

    @Test
    fun pausingAllStartsNothingElse() = runBlocking {
        enqueueAll("a", "b", "c", "d")

        manager.pauseAll()
        assertEquals(emptyList<String>(), dispatched())
        assertEquals(setOf(DownloadTaskStatus.PAUSED), tasks().map { it.status }.toSet())

        manager.resumeTasks(tasks())
        assertEquals(listOf("a", "b"), dispatched())
    }

    /** 进程重启后内存里的东西都没了，只剩数据库和 WorkManager 里的。 */
    @Test
    fun afterRestartTheQueueContinuesWhenAutoResumeIsOn() = runBlocking {
        enqueueAll("a", "b", "c", "d")
        pretendTransferring("a", downloadedBytes = 32)

        autoResumeEnabled = true
        manager = createManager()
        manager.schedule()
        assertEquals(listOf("a", "b"), dispatched())

        manager.cancel(task("a").taskId)
        assertEquals(listOf("b", "c"), dispatched())
    }

    @Test
    fun afterRestartNothingStaysQueuedWhenAutoResumeIsOff() = runBlocking {
        enqueueAll("a", "b", "c")

        manager = createManager()
        manager.schedule()
        assertEquals(setOf(DownloadTaskStatus.PAUSED), tasks().map { it.status }.toSet())

        // 启动弹窗里选「继续下载」
        manager.resumeTasks(manager.getStartupUnfinishedTasks())
        assertEquals(listOf("a", "b"), dispatched())
        assertEquals(DownloadTaskStatus.QUEUED, task("c").status)
    }

    /** 旧版本每个任务各排一个作业，更新应用后它们都会被系统拉起来。 */
    @Test
    fun surplusWorksLeftByTheOldVersionAreWithdrawn() = runBlocking {
        limit = 5
        enqueueAll("a", "b", "c", "d")
        assertEquals(listOf("a", "b", "c", "d"), dispatched())

        limit = 2
        autoResumeEnabled = true
        manager = createManager()
        manager.schedule()
        assertEquals(listOf("a", "b"), dispatched())
    }

    /** 作业丢了（例如写完数据库还没派出去就被杀掉）的任务不会一直停着。 */
    @Test
    fun tasksWithoutAWorkAreDispatchedAgain() = runBlocking {
        enqueueAll("a", "b", "c")
        pretendTransferring("a", downloadedBytes = 32)
        WorkManager.getInstance(context).cancelAllWork().result.await()
        assertEquals(emptyList<String>(), dispatched())

        manager.schedule()
        assertEquals(listOf("a", "b"), dispatched())
    }

    @Test
    fun savingIsNeverInterruptedAndKeepsItsSlotOnlyWhileInFront() = runBlocking {
        limit = 1
        enqueueAll("a", "b")
        database.downloadTaskDao().updateStatus(task("a").taskId, DownloadTaskStatus.SAVING)

        manager.schedule()
        assertEquals(listOf("a"), dispatched())

        manager.startNow(task("b").taskId)
        assertEquals(DownloadTaskStatus.SAVING, task("a").status)
        assertEquals(listOf("b", "a"), dispatched())
    }

    private fun createManager() =
        DownloadManager(
            context = context,
            database = database,
            storage = DownloadStorage(context),
            mediaRepo =
                MediaRepo(
                    OkHttpClient(),
                    Proxy.newProxyInstance(
                        IwaraAPI::class.java.classLoader,
                        arrayOf(IwaraAPI::class.java),
                    ) { _, method, _ ->
                        error("排队不该联网：${method.name}")
                    } as IwaraAPI,
                ),
            readAutoResumeEnabled = { autoResumeEnabled },
            readAutomaticRetryEnabled = { true },
            readConcurrentLimit = { limit },
        )

    private suspend fun enqueueAll(vararg names: String) {
        for (name in names) manager.enqueue(video(name), file, directoryUri = "")
    }

    private suspend fun tasks(): List<DownloadTask> = manager.tasks.first()

    private suspend fun task(name: String): DownloadTask = tasks().single { it.resourceId == name }

    private suspend fun ids(vararg names: String): List<String> = names.map { task(it).taskId }

    private suspend fun order(): List<String> = tasks().map { it.resourceId }

    /** 有作业在跑的任务，也就是占着名额的，按列表顺序。 */
    private suspend fun dispatched(): List<String> =
        tasks()
            .filter { task ->
                WorkManager.getInstance(context)
                    .getWorkInfosForUniqueWork("download_${task.taskId}")
                    .await()
                    .any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
            }
            .map { it.resourceId }

    /** 让任务看起来正在传输，已经下好 [downloadedBytes] 字节。 */
    private suspend fun pretendTransferring(name: String, downloadedBytes: Int) {
        val task = task(name)
        val part = manager.parts.file(DownloadTaskId.parse(task.taskId))
        part.parentFile?.mkdirs()
        part.writeBytes(ByteArray(downloadedBytes) { 7 })
        database
            .downloadTaskDao()
            .claimTask(
                task.taskId,
                DownloadTaskStatus.QUEUED,
                DownloadTaskStatus.RUNNING,
                task.workId,
            )
    }

    private val file =
        "https://cdn.iwara.tv/download?filename=v.mp4".let { url ->
            VideoFile(id = "source", name = "Source", type = "video/mp4", src = VideoSrc(url, url))
        }

    private val appUpdate =
        AppUpdateInfo(
            version = "v9.9.9",
            changes = "",
            apkAsset =
                AppUpdateApkAsset(
                    fileName = "Awara-9.9.9-arm64-v8a-release.apk",
                    downloadUrl =
                        "https://github.com/Lynn-zy/awara/releases/download/v9.9.9/Awara-9.9.9-arm64-v8a-release.apk",
                    sizeBytes = 1_000L,
                    abiLabel = "arm64-v8a",
                ),
        )

    private fun video(id: String) =
        Video(
            id = id,
            title = id,
            liked = false,
            numComments = 0,
            numLikes = 0,
            numViews = 0,
            body = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = null,
            tags = emptyList(),
            private = false,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = null,
            fileUrl = null,
            thumbnail = 1,
        )

    /** 作业占着不动，被停下才结束。 */
    private class HoldingWorkerFactory : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker =
            object : ListenableWorker(appContext, workerParameters) {
                private val future = SettableFuture.create<Result>()

                override fun startWork(): ListenableFuture<Result> = future

                override fun onStopped() {
                    future.set(Result.failure())
                }
            }
    }

    private companion object {
        const val UPDATE_ID = "app_update:v9.9.9"
    }
}
