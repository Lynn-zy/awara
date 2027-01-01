package me.rerere.awara.worker

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.ForegroundServiceStartNotAllowedException
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.ProgressUpdater
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.utils.SynchronousExecutor
import androidx.work.impl.utils.futures.SettableFuture
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import androidx.work.workDataOf
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.io.FileNotFoundException
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import javax.net.ServerSocketFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import me.rerere.awara.R
import me.rerere.awara.data.download.DEFAULT_DOWNLOAD_NAME_TEMPLATE
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.download.DownloadTaskId
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.di.AppDatabase
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowMediaMetadataRetriever

/** 真的跑 [DownloadWorker] 的测试环境：服务器在本机 127.0.0.1，成品写进假的媒体库。 */
@SuppressLint("RestrictedApi")
abstract class DownloadWorkerTestBase {
    protected lateinit var application: Application
    protected lateinit var database: AppDatabase
    protected lateinit var downloadManager: DownloadManager
    protected lateinit var mediaStore: FakeMediaStoreProvider
    protected val videos = VideoServer()
    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private val connections = CopyOnWriteArrayList<Socket>()

    protected var autoResumeEnabled = true
    protected var automaticRetryEnabled = true
    protected var concurrentLimit = 2
    /** 关掉就像应用在后台：系统不让新开前台服务 */
    protected var foregroundAllowed = true
    /** 进入前台服务前要等它，给测试卡住某个任务用；参数是任务编号 */
    protected var beforeForeground: (String) -> ListenableFuture<Void>? = { null }
    protected var backgroundRunLimit: Duration = 1.minutes
    /** 断过网以后要稳住多久才接着下 */
    protected var networkSettleTime: Duration = 250.milliseconds
    /** WorkManager 派出的下载作业只占着不运行，测试自己用 [createWorker] 跑同一个作业 */
    protected var holdDownloads = false

    @Before
    fun setUpEnvironment() {
        stopKoin()
        ShadowMediaMetadataRetriever.reset()
        application = RuntimeEnvironment.getApplication()
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        context = wrapTestResourcesContext(application)
        database =
            Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        val storage = DownloadStorage(context) { DEFAULT_DOWNLOAD_NAME_TEMPLATE }

        mediaStore =
            FakeMediaStoreProvider(
                File(application.cacheDir, "worker_mediastore_test").apply { deleteRecursively() }
            )
        mediaStore.attachInfo(
            application,
            android.content.pm.ProviderInfo().apply { authority = MediaStore.AUTHORITY },
        )
        ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, mediaStore)

        WorkManagerImpl.setDelegate(
            WorkManagerImpl(
                application,
                Configuration.Builder()
                    .setMinimumLoggingLevel(Log.ERROR)
                    .setExecutor(SynchronousExecutor())
                    .setTaskExecutor(SynchronousExecutor())
                    .setWorkerFactory(TestWorkerFactory())
                    .build(),
                WorkManagerTaskExecutor(SynchronousExecutor()),
                true,
            )
        )

        server = MockWebServer()
        server.dispatcher = videos
        server.serverSocketFactory = RecordingServerSocketFactory()
        server.start(InetAddress.getByName("127.0.0.1"), 0)

        val api =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, args ->
                if (method.name == "getVideo") createVideo(args!![0] as String)
                else error("Unexpected API call: ${method.name}")
            } as IwaraAPI
        val loopbackClient =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    val url =
                        request.url
                            .newBuilder()
                            .scheme("http")
                            .host("127.0.0.1")
                            .port(server.port)
                            .build()
                    chain.proceed(request.newBuilder().url(url).build())
                }
                .build()
        downloadManager =
            DownloadManager(
                context = context,
                database = database,
                storage = storage,
                mediaRepo = MediaRepo(loopbackClient, api),
                readAutoResumeEnabled = { autoResumeEnabled },
                readAutomaticRetryEnabled = { automaticRetryEnabled },
                readConcurrentLimit = { concurrentLimit },
            )
        downloadManager.parts.taskIds().forEach(downloadManager.parts::delete)

        startKoin {
            modules(
                module {
                    single { database }
                    single { storage }
                    single { downloadManager }
                }
            )
        }
    }

    @After
    fun tearDownEnvironment() {
        videos.slow.clear()
        runBlocking { downloadManager.cancelAll() }
        stopKoin()
        ShadowMediaMetadataRetriever.reset()
        WorkManagerImpl.setDelegate(null)
        server.shutdown()
        database.close()
    }

    /** 往列表末尾放一个排队的视频任务，链接是 [link]；还没派出去，要另外调 `schedule`。 */
    protected suspend fun addTask(
        name: String,
        link: String = downloadLink(name),
        retryCount: Int = 0,
    ): DownloadTask {
        val task =
            DownloadTask(
                taskId = UUID.randomUUID().toString(),
                resourceId = name,
                title = name,
                url = link,
                thumbnail = "",
                directoryUri = "",
                quality = "source",
                retryCount = retryCount,
                status = DownloadTaskStatus.QUEUED,
                workId = UUID.randomUUID().toString(),
            )
        val partPath = partFile(task).absolutePath
        ShadowMediaMetadataRetriever.addMetadata(
            partPath,
            MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO,
            "yes",
        )
        ShadowMediaMetadataRetriever.addMetadata(
            partPath,
            MediaMetadataRetriever.METADATA_KEY_DURATION,
            "12345",
        )
        database.downloadTaskDao().insert(task)
        database.downloadTaskDao().moveToEnd(task.taskId)
        return task
    }

    protected fun downloadLink(name: String, file: String = name, signature: String = "ok"): String =
        "http://127.0.0.1:${server.port}/download?filename=$file.mp4&path=p&sig=$signature"

    protected fun partFile(task: DownloadTask): File =
        downloadManager.parts.file(DownloadTaskId.parse(task.taskId))

    protected suspend fun currentTask(task: DownloadTask): DownloadTask? =
        database.downloadTaskDao().getTask(task.taskId)

    /** 已下载列表里这个视频的文件内容，没下完时为 null */
    protected suspend fun downloadedBytes(name: String): ByteArray? =
        database.downloadDao().getDownloadItem(name)?.let {
            mediaStore.resolvePublishedFile(Uri.parse(it.uri))?.readBytes()
        }

    /** 直接建一个和 WorkManager 派出的同号的作业，可以在测试里运行、中断和重跑。 */
    protected fun createWorker(task: DownloadTask): DownloadWorker {
        val executor = SynchronousExecutor()
        return createDownloadWorker(
            WorkerParameters(
                UUID.fromString(task.workId),
                workDataOf(DownloadWorker.KEY_TASK_ID to task.taskId),
                emptyList(),
                WorkerParameters.RuntimeExtras(),
                0,
                0,
                executor,
                WorkManagerTaskExecutor(executor),
                WorkerFactory.getDefaultWorkerFactory(),
                ProgressUpdater { _, _, _ -> doneFuture() },
                ForegroundUpdater { _, _, _ -> doneFuture() },
            )
        )
    }

    protected suspend fun waitUntil(what: String, condition: suspend () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
        while (!condition()) {
            assertTrue("等不到：$what", System.nanoTime() < deadline)
            // WorkManager 在主线程上收作业的结果
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun createDownloadWorker(params: WorkerParameters) =
        DownloadWorker(
            appContext = context,
            params =
                WorkerParameters(
                    params.id,
                    params.inputData,
                    params.tags,
                    WorkerParameters.RuntimeExtras(),
                    params.runAttemptCount,
                    params.generation,
                    params.backgroundExecutor,
                    params.taskExecutor,
                    params.workerFactory,
                    params.progressUpdater,
                    ForegroundUpdater { _, _, _ ->
                        beforeForeground(params.inputData.getString(DownloadWorker.KEY_TASK_ID)!!)
                            ?: enterForeground()
                    },
                ),
            readMultiCdnEnabled = { false },
            backgroundRunLimit = backgroundRunLimit,
            network = DownloadNetwork(context, networkSettleTime),
        )

    private fun enterForeground(): ListenableFuture<Void> =
        if (foregroundAllowed) doneFuture()
        else
            SettableFuture.create<Void>().apply {
                setException(ForegroundServiceStartNotAllowedException("应用在后台"))
            }

    /** 断网和来网 */
    protected fun setOnline(online: Boolean) {
        shadowOf(application.getSystemService(ConnectivityManager::class.java))
            .setDefaultNetworkActive(online)
    }

    /** 把正在传的连接硬断开，和断网时一样；服务器正常收尾的是另一回事。 */
    protected fun breakConnections() {
        connections.forEach {
            runCatching { it.setSoLinger(true, 0) }
            it.close()
        }
        connections.clear()
    }

    protected fun isOnline(): Boolean =
        application.getSystemService(ConnectivityManager::class.java).activeNetwork != null

    private fun doneFuture(): ListenableFuture<Void> =
        SettableFuture.create<Void>().apply { set(null) }

    private inner class RecordingServerSocketFactory : ServerSocketFactory() {
        override fun createServerSocket(): ServerSocket =
            object : ServerSocket() {
                override fun accept(): Socket = super.accept().also(connections::add)
            }

        override fun createServerSocket(port: Int) = throw UnsupportedOperationException()

        override fun createServerSocket(port: Int, backlog: Int) =
            throw UnsupportedOperationException()

        override fun createServerSocket(port: Int, backlog: Int, ifAddress: InetAddress?) =
            throw UnsupportedOperationException()
    }

    private inner class TestWorkerFactory : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker =
            if (workerClassName == DownloadWorker::class.java.name && !holdDownloads) {
                createDownloadWorker(workerParameters)
            } else {
                HeldWorker(appContext, workerParameters)
            }
    }

    private class HeldWorker(appContext: Context, params: WorkerParameters) :
        ListenableWorker(appContext, params) {
        private val future = SettableFuture.create<Result>()

        override fun startWork(): ListenableFuture<Result> = future

        override fun onStopped() {
            future.set(Result.failure())
        }
    }

    /** 支持断点续传的视频服务器，文件内容由文件名决定。 */
    protected class VideoServer : Dispatcher() {
        /** 一次正文请求；探测用的 `bytes=0-0` 不算 */
        data class BodyRequest(val file: String, val start: Int)

        val bodyRequests = CopyOnWriteArrayList<BodyRequest>()
        /** 这些文件慢慢传，一兆要十秒 */
        val slow: MutableSet<String> = ConcurrentHashMap.newKeySet()
        /** 这些文件返回 500 */
        val broken: MutableSet<String> = ConcurrentHashMap.newKeySet()
        /** 换链接口给的新链接，没有就返回 404 */
        val renewedLinks = ConcurrentHashMap<String, String>()
        /** 收到正文请求时调用，返回 500 的也算，可以在里面等 */
        @Volatile var onBodyRequest: (String) -> Unit = {}

        fun payload(file: String): ByteArray =
            ByteArray(1024 * 1024) { ((it * 31 + file.hashCode()) % 251).toByte() }

        override fun dispatch(request: RecordedRequest): MockResponse {
            val url = request.requestUrl!!
            if (url.encodedPath.startsWith("/file/")) {
                val link = renewedLinks[url.pathSegments[1]] ?: return MockResponse().setResponseCode(404)
                return MockResponse()
                    .setBody(
                        """[{"id":"s","name":"Source","type":"video/mp4","src":{"view":"$link","download":"$link"}}]"""
                    )
            }
            val file = url.queryParameter("filename")!!.removeSuffix(".mp4")
            if (file in broken) {
                onBodyRequest(file)
                return MockResponse().setResponseCode(500)
            }
            if (url.queryParameter("sig") == "expired") return MockResponse().setResponseCode(403)
            val bytes = payload(file)
            val range = Regex("bytes=(\\d+)-(\\d*)").matchEntire(request.getHeader("Range").orEmpty())!!
            val start = range.groupValues[1].toInt()
            val end = range.groupValues[2].toIntOrNull() ?: bytes.lastIndex
            if (end > start) {
                bodyRequests += BodyRequest(file, start)
                onBodyRequest(file)
            }
            return MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("ETag", "\"$file\"")
                .setHeader("Content-Range", "bytes $start-$end/${bytes.size}")
                .setBody(Buffer().write(bytes, start, end - start + 1))
                .apply { if (file in slow) throttleBody(10 * 1024, 100, TimeUnit.MILLISECONDS) }
        }
    }

    private fun createVideo(id: String): Video =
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
            fileUrl = "https://filesq.iwara.tv/file/$id?expires=1",
            thumbnail = 1,
        )

    private fun wrapTestResourcesContext(base: Context): Context {
        val baseResources = base.resources
        @Suppress("DEPRECATION")
        val fallbackResources =
            object :
                Resources(
                    baseResources.assets,
                    baseResources.displayMetrics,
                    baseResources.configuration,
                ) {
                override fun getString(id: Int): String =
                    when (id) {
                        R.string.please_grant_notification_permission ->
                            "Missing notification permission"
                        R.string.download_quality_missing -> "Missing quality"
                        R.string.download_invalid_video -> "Invalid video"
                        else -> "res_$id"
                    }

                override fun getString(id: Int, vararg formatArgs: Any?): String = "res_$id"
            }
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = fallbackResources

            override fun getApplicationContext(): Context = this
        }
    }

    protected class FakeMediaStoreProvider(private val rootDir: File) : ContentProvider() {
        private var nextId = 1
        private val filesByUri = mutableMapOf<String, File>()
        private val pendingByUri = mutableMapOf<String, Boolean>()

        override fun onCreate(): Boolean = true

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            rootDir.mkdirs()
            val id = nextId++
            val displayName = values?.getAsString(MediaStore.MediaColumns.DISPLAY_NAME) ?: "$id.mp4"
            val file = File(rootDir, "${id}_$displayName")
            file.createNewFile()
            val insertedUri = Uri.withAppendedPath(uri, id.toString())
            filesByUri[insertedUri.toString()] = file
            pendingByUri[insertedUri.toString()] =
                (values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING) ?: 0) == 1
            return insertedUri
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val file = filesByUri[uri.toString()] ?: throw FileNotFoundException(uri.toString())
            if (!file.exists()) throw FileNotFoundException(uri.toString())
            val pfdMode =
                if (mode.contains("w")) ParcelFileDescriptor.MODE_READ_WRITE
                else ParcelFileDescriptor.MODE_READ_ONLY
            return ParcelFileDescriptor.open(file, pfdMode)
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            val key = uri.toString()
            if (key !in filesByUri) return 0
            values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING)?.let { pending ->
                pendingByUri[key] = pending == 1
            }
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            val file = filesByUri.remove(uri.toString()) ?: return 0
            pendingByUri.remove(uri.toString())
            return if (!file.exists() || file.delete()) 1 else 0
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String = "video/mp4"

        fun resolvePublishedFile(uri: Uri): File? = filesByUri[uri.toString()]

        fun isPending(uri: Uri): Boolean = pendingByUri[uri.toString()] ?: false
    }
}
