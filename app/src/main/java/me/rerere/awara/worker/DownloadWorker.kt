package me.rerere.awara.worker

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.awara.data.cdn.CdnDirectory
import me.rerere.awara.data.diagnostics.CdnConnectionTracker
import me.rerere.awara.data.download.DownloadCdnBudget
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadNotifications
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.download.DownloadTaskId
import me.rerere.awara.data.download.RangeDownloader
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskType
import me.rerere.awara.di.AppDatabase
import okhttp3.OkHttpClient
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * 后台下载执行 Worker。
 *
 * 将执行生命周期委派给前置校验（[DownloadWorkerPreflight]）、进度汇报（[DownloadProgressReporter]）、
 * 落盘定稿（[DownloadTaskFinalizer]）与异常处理（[DownloadWorkerFailureHandler]），自身仅负责编排阶段流转与传输锁边界。
 */
class DownloadWorker
internal constructor(
    private val appContext: Context,
    params: WorkerParameters,
    private val readMultiCdnEnabled: () -> Boolean,
    private val backgroundRunLimit: Duration = BACKGROUND_RUN_LIMIT,
    private val network: DownloadNetwork = DownloadNetwork(appContext),
) : CoroutineWorker(appContext, params), KoinComponent {
    constructor(appContext: Context, params: WorkerParameters) : this(
        appContext = appContext,
        params = params,
        readMultiCdnEnabled = { DownloadManager.isMultiCdnEnabled() },
    )

    private val okHttpClient = OkHttpClient.Builder().build()
    private val cdnBudget = DownloadCdnBudget()
    private val appDatabase by inject<AppDatabase>()
    private val downloadStorage by inject<DownloadStorage>()
    private val downloadManager by inject<DownloadManager>()
    private val cdnDirectory by lazy {
        CdnDirectory(
            client = okHttpClient,
            cacheFile = File(appContext.cacheDir, "download_cdn_directory.json"),
            withNetworkPermit = { block -> cdnBudget.withPermit { block() } },
        )
    }

    private val preflight by lazy {
        DownloadWorkerPreflight(
            appContext = appContext,
            appDatabase = appDatabase,
            downloadStorage = downloadStorage,
        )
    }

    private val finalizer by lazy {
        DownloadTaskFinalizer(
            appContext = appContext,
            appDatabase = appDatabase,
            downloadStorage = downloadStorage,
            downloadManager = downloadManager,
        )
    }

    private val failureHandler by lazy {
        DownloadWorkerFailureHandler(
            appContext = appContext,
            appDatabase = appDatabase,
            downloadStorage = downloadStorage,
            downloadManager = downloadManager,
        )
    }

    /** 下载一个任务，做完由作业自己接上队列里的下一个，不依赖界面还开着。 */
    override suspend fun doWork(): Result {
        val workId = id.toString()
        val result =
            try {
                // 旧版本留下的、系统重新拉起的作业可能比名额多，先重新安排一遍，轮不到的会被撤掉
                downloadManager.schedule()
                runTask(workId)
            } finally {
                downloadManager.markWorkStarted(workId)
            }
        // 要在返回之前接上：这时进程被杀，系统会重跑这个作业，再接一次；返回之后被杀，队列就没人管了
        downloadManager.schedule()
        downloadManager.awaitForegroundHandover()
        return result
    }

    /** 执行视频或更新包分块下载、有效性校验、目标写入及数据库与通知状态收口。 */
    private suspend fun runTask(workId: String): Result {
        val startup =
            preflight.checkStartup(
                rawTaskId = inputData.getString(KEY_TASK_ID),
                workId = workId,
            )
        val (parsedTaskId, startupTask) =
            when (startup) {
                is WorkerStartupCheck.Proceed -> startup
                WorkerStartupCheck.Stop -> return Result.failure()
            }
        val taskId = parsedTaskId.value
        val progressReporter =
            DownloadProgressReporter(
                appContext = appContext,
                appDatabase = appDatabase,
                taskId = taskId,
                workId = workId,
                title = startupTask.title,
                taskType = startupTask.taskType,
            )
        val inForeground = enterForeground(progressReporter.createInitialForegroundInfo())
        downloadManager.markWorkStarted(workId)
        // 没网时任务留在队列里等，不算失败，不然断一次网整个队列都变成失败
        var lostNetwork = false
        while (network.awaitOnline(justLost = lostNetwork)) {
            val result = transfer(parsedTaskId, workId, progressReporter, inForeground)
            if (result != null) return result
            // 普通后台作业有时长限制，剩下的时间不一定够再下一段，退出去让系统重跑
            if (!inForeground) break
            lostNetwork = true
            progressReporter.showConnecting()
        }
        DownloadNotifications.cancelProgressNotification(appContext, taskId)
        return Result.retry()
    }

    /** @return 作业的结果；中途断了网、任务已经退回排队时为 null */
    private suspend fun transfer(
        parsedTaskId: DownloadTaskId,
        workId: String,
        progressReporter: DownloadProgressReporter,
        inForeground: Boolean,
    ): Result? {
        val taskId = parsedTaskId.value
        val transferMutex = downloadManager.getTransferMutex(taskId)
        val finalizeState = DownloadFinalizeState()
        val networkAtStart = network.current
        var receivedNewData = false
        var transferInProgress = false

        return withContext(Dispatchers.IO) {
            transferMutex.withLock {
                downloadManager.beginActiveCalls(taskId)
                val connectionTracker = downloadManager.connectionRegistry.registerWorker(taskId, workId)
                try {
                    val prepared =
                        when (val prep = preflight.prepareTransfer(taskId, workId)) {
                            is TransferPreparation.Ready -> prep.task
                            TransferPreparation.Stop -> return@withLock Result.failure()
                        }

                    val partFile = downloadManager.parts.file(parsedTaskId)
                    transferInProgress = true
                    val transferred =
                        withTimeoutOrNull(
                            if (inForeground) Duration.INFINITE else backgroundRunLimit
                        ) {
                            executeTransfer(
                                task = downloadManager.renewSource(prepared),
                                workId = workId,
                                partFile = partFile,
                                connectionTracker = connectionTracker,
                                progressReporter = progressReporter,
                                onNewData = { receivedNewData = true },
                            )
                            true
                        } ?: false
                    transferInProgress = false
                    if (!transferred) {
                        failureHandler.handleInterruption(taskId, workId, finalizeState)
                        return@withLock Result.retry()
                    }

                    finalizer.finalize(
                        task = prepared,
                        parsedTaskId = parsedTaskId,
                        partFile = partFile,
                        workId = workId,
                        state = finalizeState,
                    )
                } catch (e: CancellationException) {
                    failureHandler.handleInterruption(taskId, workId, finalizeState)
                    throw e
                } catch (e: Exception) {
                    // 别的错误碰巧赶上断网也没关系，有网后重来还会再出一次
                    if (transferInProgress && network.wasLostSince(networkAtStart)) {
                        Log.w(TAG, "transfer: 断网了，留在队列里等 taskId=$taskId")
                        failureHandler.handleInterruption(taskId, workId, finalizeState)
                        return@withLock null
                    }
                    failureHandler.handleFailure(
                        taskId = taskId,
                        workId = workId,
                        exception = e,
                        transferInProgress = transferInProgress,
                        receivedNewData = receivedNewData,
                        state = finalizeState,
                    )
                    Result.failure()
                } finally {
                    failureHandler.releaseExecution(taskId, parsedTaskId, workId)
                }
            }
        }
    }

    /**
     * 进入前台服务，下载才不受时长限制。
     *
     * @return Android 12 起应用在后台时系统可能不让新开，这时为 false，按普通后台作业继续
     */
    private suspend fun enterForeground(info: ForegroundInfo): Boolean {
        // 打开应用时，没下完的作业会比界面先跑起来，等界面露面再申请。被拒之后不能再申请：
        // WorkManager 2.8.1 第二次总是报成功，不管有没有真的进去
        withTimeoutOrNull(APP_OPENING_WAIT_LIMIT) {
            while (!canStartForegroundService()) delay(200.milliseconds)
        }
        return try {
            setForeground(info)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.w(TAG, "enterForeground: 应用在后台，不能新开前台服务", e)
            false
        }
    }

    /** 界面正露着，或者前一个下载的前台服务还在，就可以开 */
    private fun canStartForegroundService(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val process = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(process)
        return process.importance <=
            ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
    }

    private suspend fun executeTransfer(
        task: DownloadTask,
        workId: String,
        partFile: File,
        connectionTracker: CdnConnectionTracker,
        progressReporter: DownloadProgressReporter,
        onNewData: () -> Unit,
    ) {
        val taskId = task.taskId
        val isVideoTask = task.taskType == DownloadTaskType.VIDEO
        // 配置只在任务启动/恢复时读取，设置变化不会中断正在执行的传输。
        val multiCdnEnabled = isVideoTask && readMultiCdnEnabled()
        val downloader =
            RangeDownloader(
                okHttpClient = okHttpClient,
                multiCdnEnabled = multiCdnEnabled,
                cdnDirectory = if (multiCdnEnabled) cdnDirectory else null,
                refreshLink =
                    if (isVideoTask) {
                        { downloadManager.refreshActiveSource(taskId, workId) }
                    } else {
                        null
                    },
                networkIdentity = {
                    appContext
                        .getSystemService(ConnectivityManager::class.java)
                        .activeNetwork
                        ?.toString()
                        .orEmpty()
                },
                connectionTracker = connectionTracker,
                referer = if (isVideoTask) "https://www.iwara.tv/" else null,
                budget = cdnBudget,
            )

        downloader.download(
            url = task.url,
            targetFile = partFile,
            validator = task.validator,
            expectedTotalBytes = task.totalBytes,
            onBytesDownloaded = { onNewData() },
            onBindCall = { call -> downloadManager.registerActiveCall(taskId, call) },
            onUnbindCall = { call -> downloadManager.unregisterActiveCall(taskId, call) },
            onValidatorResolved = { validator ->
                appDatabase.downloadTaskDao().updateValidator(taskId, workId, validator)
            },
            onProgress = { downloadedBytes, totalBytes ->
                progressReporter.reportProgress(downloadedBytes, totalBytes)
            },
        )
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        private const val TAG = "DownloadWorker"

        // 普通后台作业满 10 分钟会被系统停掉，WorkManager 2.8.1 又收不到这个通知，只能自己提前收工、分段下载
        private val BACKGROUND_RUN_LIMIT = 8.minutes

        private val APP_OPENING_WAIT_LIMIT = 3.seconds
    }
}
