package me.rerere.awara.ui.page.video

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.room.Room
import coil.Coil
import coil.ImageLoader
import coil.request.ErrorResult
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Instant
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.dto.CommentCreationDto
import me.rerere.awara.data.dto.PlaylistCreationDto
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoLike
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.common.DialogProvider
import me.rerere.awara.ui.component.common.MessageProvider
import me.rerere.awara.ui.component.image.ImagePreviewHost
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStore
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.RecordingHaptics
import me.rerere.awara.ui.theme.LocalDarkMode
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.koin.compose.LocalKoinScope
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import retrofit2.HttpException

internal const val VIDEO_ID = "abc"

/** 视频详情页测试共用的假网站和外层环境。接口返回什么、哪个断网、哪个一直不返回，都能在测试里改。 */
abstract class VideoPageTestBase {
    protected val app = RuntimeEnvironment.getApplication()
    protected val calls = mutableListOf<String>()
    protected lateinit var db: AppDatabase

    /** 站上的视频信息：返回视频，或者抛出请求失败的原因 */
    protected var video: () -> Any = { onlineVideo() }

    /** 这些接口断网，名字和 [IwaraAPI] 里的方法一样 */
    protected val failing = mutableSetOf<String>()

    /** 这些接口一直不返回，等 [answer] 给结果 */
    protected val held = mutableSetOf<String>()
    private val waiting = mutableMapOf<String, Continuation<Any>>()

    /** 播放地址接口的状态码 */
    protected var sourceStatus = 200

    /** 站上有哪几档画质 */
    protected var qualities = listOf("Source")

    /** 断网：所有接口都连不上 */
    protected var isOffline = false

    /** 一级评论，最早的在前，和真的网站一样 */
    protected var comments = emptyList<Comment>()

    /** 每条一级评论下面的回复，最早的在前 */
    protected val replies = mutableMapOf<String, List<Comment>>()
    protected var relatedVideos = emptyList<Video>()
    protected var authorVideos = emptyList<Video>()
    protected var playlists = emptyList<Playlist>()
    protected var videoLikesUsers = emptyList<User>()
    protected val failingPlaylistIds = mutableSetOf<String>()
    protected val playlistMutations = mutableListOf<String>()
    protected val createdPlaylistTitles = mutableListOf<String>()
    protected var followers = 1200

    /** 让一直没返回的 [method] 成功，返回默认结果；[failure] 不为空时失败。 */
    protected fun answer(method: String, result: Any, failure: Exception? = null) {
        val caller = requireNotNull(waiting.remove(method)) { "$method 没有在等" }
        held -= method
        if (failure == null) caller.resume(result) else caller.resumeWithException(failure)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private val http =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls += "source"
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(sourceStatus)
                    .message("")
                    .body(sourcesJson().toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    private val api =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                _,
                method,
                arguments ->
            calls += method.name
            try {
                if (isOffline || method.name in failing) throw IOException("断网")
                if (method.name in held) {
                    @Suppress("UNCHECKED_CAST")
                    waiting[method.name] = arguments.last() as Continuation<Any>
                    return@newProxyInstance COROUTINE_SUSPENDED
                }
                when (method.name) {
                    "getVideo" -> video()
                    "getVideoComments" -> commentPage(arguments[1] as Map<*, *>)
                    "postVideoComment" -> postComment(arguments[1] as CommentCreationDto)
                    "getRelatedVideo" -> Pager(relatedVideos.size, 32, 0, relatedVideos)
                    "getVideoList" -> Pager(authorVideos.size, 32, 0, authorVideos)
                    "getUserFollowers" -> Pager<Any>(followers, 1, 0, emptyList())
                    "updateComment",
                    "deleteComment",
                    "likeVideo",
                    "unlikeVideo",
                    "followUser",
                    "unfollowUser" -> retrofit2.Response.success(Unit)
                    "getProfile" -> ProfileDto(onlineVideo().user, header = null, updatedAt = Instant.EPOCH, body = "")
                    "getLightPlaylists" -> playlists
                    "addVideoToPlaylist" -> {
                        val playlistId = arguments[0] as String
                        playlistMutations += "add:$playlistId"
                        if (playlistId in failingPlaylistIds) throw IOException("播单写入失败")
                        playlists =
                            playlists.map {
                                if (it.id == playlistId) {
                                    it.copy(
                                        added = true,
                                        numVideos = it.numVideos + if (it.added == true) 0 else 1,
                                    )
                                } else {
                                    it
                                }
                            }
                        retrofit2.Response.success(Unit)
                    }
                    "removeVideoFromPlaylist" -> {
                        val playlistId = arguments[0] as String
                        playlistMutations += "remove:$playlistId"
                        if (playlistId in failingPlaylistIds) throw IOException("播单移除失败")
                        playlists =
                            playlists.map {
                                if (it.id == playlistId) {
                                    it.copy(
                                        added = false,
                                        numVideos =
                                            (it.numVideos - if (it.added == true) 1 else 0)
                                                .coerceAtLeast(0),
                                    )
                                } else {
                                    it
                                }
                            }
                        retrofit2.Response.success(Unit)
                    }
                    "createPlaylist" -> {
                        val dto = arguments[0] as PlaylistCreationDto
                        createdPlaylistTitles += dto.title
                        val created =
                            Playlist("pl_created_${createdPlaylistTitles.size}", 0, dto.title, null, added = false)
                        playlists = listOf(created) + playlists
                        created
                    }
                    "getVideoLikes" -> {
                        val page = arguments[1] as Int
                        val limit = arguments[2] as Int
                        val slice =
                            videoLikesUsers.drop(page * limit).take(limit).map { user ->
                                VideoLike(user = user)
                            }
                        Pager(videoLikesUsers.size, limit, page, slice)
                    }
                    else -> Pager<Any>(0, 32, 0, emptyList())
                }
            } catch (failure: Exception) {
                @Suppress("UNCHECKED_CAST")
                (arguments.last() as Continuation<Any>).resumeWithException(failure)
                COROUTINE_SUSPENDED
            }
        } as IwaraAPI

    private fun sourcesJson() =
        qualities.joinToString(",", "[", "]") {
            """{"id":"$it","name":"$it","type":"video/mp4","src":{"view":"//files.iwara.tv/v/$it","download":"//files.iwara.tv/d/$it"}}"""
        }

    private fun commentPage(query: Map<*, *>): Pager<Comment> {
        val parent = query["parent"]
        val page = query["page"].toString().toInt()
        val all =
            if (parent != null) replies[parent].orEmpty()
            else comments.map { it.copy(numReplies = replies[it.id].orEmpty().size) }
        return Pager(all.size, 32, page, all.drop(page * 32).take(32))
    }

    /** 返回的新评论不带作者 */
    private fun postComment(dto: CommentCreationDto): Comment {
        val created =
            Comment(dto.body, Instant.now(), Instant.now(), "new${calls.size}", 0, user = null)
        val parent = dto.parentId
        if (parent == null) comments = comments + created
        else replies[parent] = replies[parent].orEmpty() + created
        return created
    }

    protected fun comment(id: String, body: String, author: String = "someone") =
        Comment(
            body = body,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            id = id,
            numReplies = 0,
            user = onlineVideo().user?.copy(id = author, username = author, name = "名字$author"),
        )

    protected val blocklist = UserBlocklist(readText = { "" }, writeText = {})
    protected val browseMode = BrowseModeStore(readValue = { 0 }, writeValue = {})

    @Before
    fun setUp() {
        stopKoin()
        db =
            Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        val storage = DownloadStorage(app)
        val mediaRepo = MediaRepo(http, api)
        startKoin {
            modules(
                module {
                    single { blocklist }
                    single { UserBlocker(blocklist, UserRepo(api)) }
                    single { storage }
                    single { DownloadManager(app, db, storage, mediaRepo, { false }, { false }) }
                    single { TagI18NResolver(app) }
                }
            )
        }
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components {
                    add { chain -> ErrorResult(null, chain.request, IOException("测试不联网")) }
                }
                .build()
        )
    }

    @After
    fun tearDown() {
        Coil.reset()
        stopKoin()
        db.close()
    }

    protected fun onlineVideo(title: String = "在线标题") =
        VideoPlaybackLoadTest.createDummyVideo(VIDEO_ID)
            .copy(title = title, fileUrl = "https://files.iwara.tv/file/$VIDEO_ID?expires=1&hash=x")

    protected fun httpError(status: Int, body: String) =
        HttpException(
            retrofit2.Response.error<Any>(status, body.toResponseBody("application/json".toMediaType()))
        )

    /** 评论和类似视频都够长，两个标签页都能往下滚 */
    protected fun fillBothTabs() {
        relatedVideos = List(20) { onlineVideo("类似视频 $it").copy(id = "related$it") }
        comments =
            List(30) {
                Comment("评论 $it", Instant.EPOCH, Instant.EPOCH, "c$it", 0, onlineVideo().user)
            }
    }

    protected fun viewModel() =
        VideoVM(
            savedStateHandle = SavedStateHandle(mapOf("id" to VIDEO_ID)),
            mediaRepo = MediaRepo(http, api),
            userRepo = UserRepo(api),
            commentRepo = CommentRepo(api),
            appDatabase = db,
            downloadStorage = DownloadStorage(app),
            downloadManager = GlobalContext.get().get(),
            browseMode = browseMode,
            userBlocker = GlobalContext.get().get(),
        )

    protected fun VideoVM.settled(): VideoDetailsState {
        waitUntil({ "一直在加载：${state.details}" }) {
            !state.details.isLoading && !state.details.onlineUrlsState.isLoading
        }
        shadowOf(Looper.getMainLooper()).idle()
        return state.details
    }

    /** 等到 [isDone]。第一条测试要冷启动数据库，机器忙时超过 10 秒，所以上限放得很宽，只用来防止卡死 */
    protected fun waitUntil(failure: () -> String, isDone: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 60_000
        while (!isDone()) {
            assertTrue(failure(), System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    protected fun downloaded(): DownloadItem {
        val file = java.io.File(app.cacheDir, "local.mp4").apply { writeText("视频") }
        val item =
            DownloadItem(
                title = "本地标题",
                thumbnail = "",
                uri = file.toURI().toString(),
                type = DownloadType.VIDEO,
                resourceId = VIDEO_ID,
                time = Instant.parse("2026-12-01T00:00:00Z"),
                authorId = "online_user",
                authorName = "在线作者名",
                quality = "Source",
                sizeBytes = 5_000_000,
            )
        runBlocking { db.downloadDao().insertDownloadItem(item) }
        return item
    }

    protected val haptics = RecordingHaptics()
    protected lateinit var router: NavHostController
        private set

    /** 登录状态，换一个就是登录或退出 */
    private var userStore by mutableStateOf(UserStore(UserStoreState(refreshing = false)))

    protected fun logIn(id: String = "me") {
        val me = requireNotNull(onlineVideo().user).copy(id = id, username = id)
        userStore = UserStore(UserStoreState(false, UserSessionStatus.Authenticated, me))
    }

    /** 现在在哪一页，例如 `search?tag={tag}`，还有路由里的参数 */
    protected fun destination(): Pair<String?, String?> {
        val entry = requireNotNull(router.currentBackStackEntry)
        val arguments = entry.arguments
        return entry.destination.route to
            listOf("tag", "name", "id").firstNotNullOfOrNull { arguments?.getString(it) }
    }

    @OptIn(KoinInternalApi::class)
    @Composable
    protected fun Themed(reducedMotion: Boolean = true, content: @Composable () -> Unit) {
        router = rememberNavController()
        if (router.currentDestination == null) {
            router.graph =
                router.createGraph("home") {
                    ROUTES.forEach { route -> composable(route) {} }
                }
        }
        CompositionLocalProvider(
            // Compose 会记住第一条测试的依赖容器，后面的测试要自己传现在这个
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope,
            LocalDarkMode provides false,
            LocalRouterProvider provides router,
            LocalUserStore provides userStore,
            LocalHapticFeedback provides haptics,
        ) {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion) {
                DialogProvider {
                    MessageProvider { ImagePreviewHost(content = content) }
                }
            }
        }
    }

    private companion object {
        val ROUTES =
            listOf(
                "home",
                "login",
                "search?tag={tag}",
                "user/{name}",
                "video/{id}?width={width}&height={height}",
                "download/manager",
            )
    }
}
