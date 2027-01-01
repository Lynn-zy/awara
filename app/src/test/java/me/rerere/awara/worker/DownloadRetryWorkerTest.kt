package me.rerere.awara.worker

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.ProgressUpdater
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.utils.SynchronousExecutor
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import com.google.common.util.concurrent.ListenableFuture
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.di.AppDatabase
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** [DownloadRetryWorker] 到时间后的去向：回到队列、停下或失败。下载作业只占着不运行。 */
@SuppressLint("RestrictedApi")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class DownloadRetryWorkerTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var workerFactory: HoldWorkerFactory
    private lateinit var downloadManager: DownloadManager

    private var autoResumeEnabled = true
    private var automaticRetryEnabled = true

    @Before
    fun setUp() {
        stopKoin()
        context = RuntimeEnvironment.getApplication()
        database =
            Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()

        workerFactory = HoldWorkerFactory()
        val config =
            Configuration.Builder()
                .setMinimumLoggingLevel(Log.ERROR)
                .setExecutor(SynchronousExecutor())
                .setTaskExecutor(SynchronousExecutor())
                .setWorkerFactory(workerFactory)
                .build()
        WorkManagerImpl.setDelegate(
            WorkManagerImpl(
                context,
                config,
                WorkManagerTaskExecutor(SynchronousExecutor()),
                true,
            )
        )

        val api =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, _ ->
                error("回到队列不该联网：${method.name}")
            } as IwaraAPI

        downloadManager =
            DownloadManager(
                context = context,
                database = database,
                storage = DownloadStorage(context),
                mediaRepo = MediaRepo(OkHttpClient(), api),
                readAutoResumeEnabled = { autoResumeEnabled },
                readAutomaticRetryEnabled = { automaticRetryEnabled },
                readConcurrentLimit = { 1 },
            )

        startKoin {
            modules(
                module {
                    single { database }
                    single { downloadManager }
                }
            )
        }
    }

    @After
    fun tearDown() {
        stopKoin()
        workerFactory.finishAll()
        WorkManagerImpl.setDelegate(null)
        database.close()
    }

    @Test
    fun doWorkSkipsWhenTaskMissingStatusNotRetryingOrWorkIdMismatch() = runBlocking {
        val missingResult =
            createWorker(
                    UUID.randomUUID(),
                    workDataOf(
                        DownloadRetryWorker.KEY_TASK_ID to UUID.randomUUID().toString(),
                        DownloadRetryWorker.KEY_DOWNLOAD_WORK_ID to "work-1",
                    ),
                )
                .doWork()
        assertEquals(ListenableWorker.Result.success(), missingResult)

        val taskId = UUID.randomUUID().toString()
        val workId = UUID.randomUUID().toString()
        database
            .downloadTaskDao()
            .insert(
                createTask(
                    taskId = taskId,
                    status = DownloadTaskStatus.PAUSED,
                    workId = workId,
                )
            )
        val nonRetryingResult =
            createWorker(
                    UUID.randomUUID(),
                    workDataOf(
                        DownloadRetryWorker.KEY_TASK_ID to taskId,
                        DownloadRetryWorker.KEY_DOWNLOAD_WORK_ID to workId,
                    ),
                )
                .doWork()
        assertEquals(ListenableWorker.Result.success(), nonRetryingResult)
        assertEquals(DownloadTaskStatus.PAUSED, database.downloadTaskDao().getTask(taskId)!!.status)

        // RETRYING 但 workId 不匹配时同样安全忽略
        database
            .downloadTaskDao()
            .update(
                database
                    .downloadTaskDao()
                    .getTask(taskId)!!
                    .copy(status = DownloadTaskStatus.RETRYING, workId = "new-gen")
            )
        val staleResult =
            createWorker(
                    UUID.randomUUID(),
                    workDataOf(
                        DownloadRetryWorker.KEY_TASK_ID to taskId,
                        DownloadRetryWorker.KEY_DOWNLOAD_WORK_ID to workId,
                    ),
                )
                .doWork()
        assertEquals(ListenableWorker.Result.success(), staleResult)
        assertEquals(
            DownloadTaskStatus.RETRYING,
            database.downloadTaskDao().getTask(taskId)!!.status,
        )
    }

    @Test
    fun doWorkPausesWhenAutoResumeDisabledWithoutAuthorizationAndFailsWhenAutoRetryDisabled() =
        runBlocking {
            // 1. 未开启自动恢复且无执行授权 -> 退避唤醒被拦截并转为 PAUSED
            autoResumeEnabled = false
            val taskA = UUID.randomUUID().toString()
            val workA = UUID.randomUUID().toString()
            database
                .downloadTaskDao()
                .insert(createTask(taskId = taskA, resourceId = "r_a", workId = workA))

            val pausedResult =
                createWorker(
                        UUID.randomUUID(),
                        workDataOf(
                            DownloadRetryWorker.KEY_TASK_ID to taskA,
                            DownloadRetryWorker.KEY_DOWNLOAD_WORK_ID to workA,
                        ),
                    )
                    .doWork()
            assertEquals(ListenableWorker.Result.success(), pausedResult)
            assertEquals(
                DownloadTaskStatus.PAUSED,
                database.downloadTaskDao().getTask(taskA)!!.status,
            )

            // 2. 已授权但自动重试开关已关闭 -> 转入 FAILED
            automaticRetryEnabled = false
            val taskB = UUID.randomUUID().toString()
            val workB = UUID.randomUUID().toString()
            val retryWorkerId = UUID.randomUUID()
            downloadManager.authorizeExecution(taskB)
            database
                .downloadTaskDao()
                .insert(createTask(taskId = taskB, resourceId = "r_b", workId = workB))

            val disabledResult =
                createWorker(
                        retryWorkerId,
                        workDataOf(
                            DownloadRetryWorker.KEY_TASK_ID to taskB,
                            DownloadRetryWorker.KEY_DOWNLOAD_WORK_ID to workB,
                        ),
                    )
                    .doWork()
            assertEquals(ListenableWorker.Result.success(), disabledResult)
            val failedTask = database.downloadTaskDao().getTask(taskB)!!
            assertEquals(DownloadTaskStatus.FAILED, failedTask.status)
            assertEquals("自动重试已关闭", failedTask.error)
        }

    @Test
    fun doWorkReturnsTheTaskToItsOwnPlaceAndDispatchesItWhenItsTurnComes() = runBlocking {
        val retrying = createTask(UUID.randomUUID().toString(), "vid_first", retryCount = 2)
        val running =
            createTask(
                UUID.randomUUID().toString(),
                "vid_second",
                status = DownloadTaskStatus.QUEUED,
            )
        for (task in listOf(retrying, running)) {
            database.downloadTaskDao().insert(task)
            database.downloadTaskDao().moveToEnd(task.taskId)
        }
        // 等待重试的不占名额，后面的先下
        downloadManager.schedule()
        assertTrue(hasActiveWork(running))

        assertEquals(ListenableWorker.Result.success(), createWorker(retrying).doWork())

        val returned = database.downloadTaskDao().getTask(retrying.taskId)!!
        assertEquals(DownloadTaskStatus.QUEUED, returned.status)
        assertEquals(2, returned.retryCount)
        assertTrue(hasActiveWork(retrying))
        assertFalse(hasActiveWork(running))
    }

    /** 上一次已经把任务放回队列，还没派出去进程就被杀了。 */
    @Test
    fun rerunDispatchesTheTaskThatWasAlreadyReturned() = runBlocking {
        val task = createTask(UUID.randomUUID().toString(), status = DownloadTaskStatus.QUEUED)
        database.downloadTaskDao().insert(task)

        createWorker(task).doWork()

        assertTrue(hasActiveWork(task))
    }

    private suspend fun hasActiveWork(task: DownloadTask): Boolean =
        WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork("download_${task.taskId}")
            .await()
            .any { !it.state.isFinished }

    private fun createWorker(task: DownloadTask): DownloadRetryWorker =
        createWorker(
            UUID.randomUUID(),
            workDataOf(
                DownloadRetryWorker.KEY_TASK_ID to task.taskId,
                DownloadRetryWorker.KEY_DOWNLOAD_WORK_ID to task.workId,
            ),
        )

    private fun createWorker(workerId: UUID, inputData: Data): DownloadRetryWorker {
        val executor = SynchronousExecutor()
        val params =
            WorkerParameters(
                workerId,
                inputData,
                emptyList(),
                WorkerParameters.RuntimeExtras(),
                1,
                0,
                executor,
                WorkManagerTaskExecutor(executor),
                WorkerFactory.getDefaultWorkerFactory(),
                ProgressUpdater { _, _, _ -> completedVoidFuture() },
                ForegroundUpdater { _, _, _ -> completedVoidFuture() },
            )
        return DownloadRetryWorker(context, params)
    }

    private fun createTask(
        taskId: String,
        resourceId: String = "res_$taskId",
        url: String = "https://cdn.iwara.tv/download?filename=$resourceId.mp4",
        status: DownloadTaskStatus = DownloadTaskStatus.RETRYING,
        workId: String = UUID.randomUUID().toString(),
        retryCount: Int = 0,
    ): DownloadTask =
        DownloadTask(
            taskId = taskId,
            resourceId = resourceId,
            title = "Retry $resourceId",
            url = url,
            thumbnail = "https://example.com/$resourceId.jpg",
            directoryUri = "",
            quality = "source",
            retryCount = retryCount,
            createdAt = 1000L,
            status = status,
            workId = workId,
        )

    private fun completedVoidFuture(): ListenableFuture<Void> {
        val future = CompletableFuture<Void>()
        future.complete(null)
        return future.asListenableFuture()
    }

    private class HoldWorkerFactory : WorkerFactory() {
        private val pending = CopyOnWriteArrayList<CompletableFuture<ListenableWorker.Result>>()

        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker {
            val future = CompletableFuture<ListenableWorker.Result>()
            pending.add(future)
            return object : ListenableWorker(appContext, workerParameters) {
                override fun startWork(): ListenableFuture<Result> = future.asListenableFuture()

                override fun onStopped() {
                    future.complete(Result.failure())
                }
            }
        }

        fun finishAll() {
            pending.forEach { it.complete(ListenableWorker.Result.failure()) }
            pending.clear()
        }
    }
}

private fun <T> CompletableFuture<T>.asListenableFuture(): ListenableFuture<T> {
    val source = this
    return object : ListenableFuture<T> {
        override fun addListener(listener: Runnable, executor: Executor) {
            source.whenComplete { _, _ -> executor.execute(listener) }
        }

        override fun cancel(mayInterruptIfRunning: Boolean): Boolean =
            source.cancel(mayInterruptIfRunning)

        override fun isCancelled(): Boolean = source.isCancelled

        override fun isDone(): Boolean = source.isDone

        override fun get(): T = source.get()

        override fun get(timeout: Long, unit: TimeUnit): T = source.get(timeout, unit)
    }
}
