package me.rerere.awara.ui.page.video

import android.os.Looper
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import coil.Coil
import coil.ImageLoader
import coil.request.ErrorResult
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Instant
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.common.DialogProvider
import me.rerere.awara.ui.component.common.MessageProvider
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.layout.VideoPageLocalLayout
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.VideoPageState
import me.rerere.awara.ui.page.video.layout.VideoPageTabletLayout
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.page.video.pager.VideoIntroPage
import me.rerere.awara.ui.page.video.pager.isRemovedOnline
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserStore
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.theme.LocalDarkMode
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.LocalKoinScope
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.HttpException

private const val VIDEO_ID = "abc"

/** 视频详情页拿不到东西时怎么显示、怎么重试，以及刷新时不打断播放。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class VideoDetailStatesTest {
    private val app = RuntimeEnvironment.getApplication()
    private val calls = mutableListOf<String>()
    private lateinit var db: AppDatabase

    /** 站上的视频信息：返回视频，或者抛出请求失败的原因 */
    private var video: () -> Any = { onlineVideo() }

    /** 作者的其他视频一直不返回 */
    private var holdsAuthorVideos = false

    /** 播放地址接口的状态码 */
    private var sourceStatus = 200

    /** 断网：所有接口都连不上 */
    private var isOffline = false
    private var comments = emptyList<Comment>()
    private var relatedVideos = emptyList<Video>()

    private val http =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls += "source"
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(sourceStatus)
                    .message("")
                    .body(SOURCES.toResponseBody("application/json".toMediaType()))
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
                if (isOffline) throw IOException("断网")
                when (method.name) {
                    "getVideo" -> video()
                    "getVideoComments" -> Pager(comments.size, 32, 0, comments)
                    "getRelatedVideo" -> Pager(relatedVideos.size, 32, 0, relatedVideos)
                    "getVideoList" ->
                        if (holdsAuthorVideos) COROUTINE_SUSPENDED
                        else Pager<Any>(0, 32, 0, emptyList())
                    "getProfile" -> ProfileDto(onlineVideo().user, header = null, updatedAt = Instant.EPOCH, body = "")
                    "getLightPlaylists" -> emptyList<Any>()
                    else -> Pager<Any>(0, 32, 0, emptyList())
                }
            } catch (failure: Exception) {
                @Suppress("UNCHECKED_CAST")
                (arguments.last() as Continuation<Any>).resumeWithException(failure)
                COROUTINE_SUSPENDED
            }
        } as IwaraAPI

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
                    single { UserBlocklist(readText = { "" }, writeText = {}) }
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

    private fun onlineVideo(title: String = "在线标题") =
        VideoPlaybackLoadTest.createDummyVideo(VIDEO_ID)
            .copy(title = title, fileUrl = "https://files.iwara.tv/file/$VIDEO_ID?expires=1&hash=x")

    private fun httpError(status: Int, body: String) =
        HttpException(
            retrofit2.Response.error<Any>(status, body.toResponseBody("application/json".toMediaType()))
        )

    /** 评论和类似视频都够长，两个标签页都能往下滚 */
    private fun fillBothTabs() {
        relatedVideos = List(20) { onlineVideo("类似视频 $it").copy(id = "related$it") }
        comments =
            List(30) {
                Comment("评论 $it", Instant.EPOCH, Instant.EPOCH, "c$it", 0, onlineVideo().user)
            }
    }

    private fun viewModel() =
        VideoVM(
            savedStateHandle = SavedStateHandle(mapOf("id" to VIDEO_ID)),
            mediaRepo = MediaRepo(http, api),
            userRepo = UserRepo(api),
            commentRepo = CommentRepo(api),
            appDatabase = db,
            downloadStorage = DownloadStorage(app),
        )

    private fun VideoVM.settled(): VideoDetailsState {
        val deadline = System.currentTimeMillis() + 5_000
        while (state.details.isLoading || state.details.onlineUrlsState.isLoading) {
            assertTrue("一直在加载：${state.details}", System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return state.details
    }

    private fun downloaded(): DownloadItem {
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

    @Composable
    private fun Page(vm: VideoVM) = Themed {
        val page = rememberVideoPageState()
        val size = PlayerState.VideoSize.UNKNOWN
        val details = vm.state.details
        val status =
            ((details as? VideoDetailsState.Local)?.metadata
                    as? VideoDetailsState.Local.Metadata.OfflineFallback)
                ?.status
        if (status?.isRemovedOnline == true) {
            VideoPageLocalLayout(vm, details.localDownload!!, status, page, size, isWide) {}
        } else {
            VideoPagePhoneLayout(vm, page, size) {}
        }
    }

    private lateinit var page: VideoPageState
    private var isWide by mutableStateOf(false)

    /** 竖屏视频的详情页，[isWide] 切换手机和宽屏的布局 */
    @Composable
    private fun PortraitVideoPage(vm: VideoVM) = Themed {
        page = rememberVideoPageState()
        val size = PlayerState.VideoSize(1080, 1920)
        if (isWide) VideoPageTabletLayout(vm, page, size) {} else VideoPagePhoneLayout(vm, page, size) {}
    }

    private fun ComposeTestScreen.playerHeight() =
        requireNotNull(findTestTag("video_page_player_container")).boundsInRoot.height

    private fun ComposeTestScreen.switchLayout(wide: Boolean) {
        isWide = wide
        settle()
    }

    @OptIn(KoinInternalApi::class)
    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            // Compose 会记住第一条测试的依赖容器，后面的测试要自己传现在这个
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope,
            LocalDarkMode provides false,
            LocalRouterProvider provides (rememberNavController() as NavHostController),
            LocalUserStore provides UserStore(),
        ) {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = true) {
                DialogProvider {
                    MessageProvider { content() }
                }
            }
        }
    }

    @Test
    fun aVideoThatFailsToLoadSaysWhyAndCanBeRetried() {
        video = { throw IOException("连接超时") }
        val vm = viewModel()
        vm.settled()
        assertEquals(PlayerCover.Blank, playerCoverOf(vm.state.details))
        runCompose(content = { Page(vm) }) { screen ->
            screen.settle()
            assertNotNull(screen.findText("加载失败"))
            assertNotNull("要写明原因", screen.findText("连接超时"))

            video = { onlineVideo() }
            screen.clickText("重试")
            vm.settled()
            screen.settle()
            assertNotNull("重试成功后显示视频信息", screen.findText("在线标题"))
            assertNull(screen.findText("加载失败"))
        }
    }

    @Test
    fun aPrivateVideoShowsItsAuthor() {
        val author =
            """{"id":"u1","username":"hidden","name":"私享作者","createdAt":"2026-01-01T00:00:00.000Z",
            "updatedAt":"2026-01-01T00:00:00.000Z","deletedAt":null,"followedBy":false,"following":false,
            "friend":false,"premium":false,"role":"user","seenAt":null,"status":"","avatar":null}"""
        video = {
            throw httpError(403, """{"message":"errors.privateVideo","data":{"user":$author}}""")
        }
        val vm = viewModel()
        vm.settled()
        runCompose(content = { Page(vm) }) { screen ->
            screen.settle()
            assertNotNull(screen.findText("私享作者"))
            assertNotNull(screen.findText("这是一个私人视频"))
        }
    }

    @Test
    fun aMissingPlaybackAddressIsRetriedOnItsOwn() {
        sourceStatus = 500
        val vm = viewModel()
        val failed = vm.settled()
        assertTrue("$failed", playerCoverOf(failed) is PlayerCover.SourceFailed)
        assertEquals("视频信息照常显示", "在线标题", failed.displayVideo?.title)

        sourceStatus = 200
        calls.clear()
        vm.requestOnlineUrls()
        val loaded = vm.settled()
        assertNull("可以播放了", playerCoverOf(loaded))
        assertTrue("不重新拿视频信息", "getVideo" !in calls)
        assertTrue("补上作者的其他视频", "getVideoList" in calls)
        val deadline = System.currentTimeMillis() + 5_000
        while (historyIds().isEmpty() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertEquals("能播放了就要进历史", listOf(VIDEO_ID), historyIds())
    }

    private fun historyIds() = buildList {
        db.query("SELECT resourceId FROM history_items", null).use { while (it.moveToNext()) add(it.getString(0)) }
    }

    @Test
    fun refreshingAfterComingBackFromCommentsKeepsTheIntroOnScreen() {
        val vm = viewModel()
        vm.settled()
        runCompose(
            content = {
                val grid = rememberLazyStaggeredGridState(initialFirstVisibleItemIndex = 1)
                Themed { VideoIntroPage(vm, grid) }
            }
        ) { screen ->
            screen.settle()
            assertNotNull(screen.findText("在线作者名"))
            holdsAuthorVideos = true
            vm.loadUserMoreVideos()
            screen.settle()
            assertTrue(vm.state.userMoreVideosLoading)
            assertNotNull("刷新时不能换回占位", screen.findText("在线作者名"))
        }
    }

    @Test
    fun refreshingTheIntroKeepsPlaying() {
        val vm = viewModel()
        val sources = vm.settled().urls
        assertTrue(sources.isNotEmpty())

        video = { onlineVideo(title = "改过的标题") }
        calls.clear()
        assertSame(RefreshResult.Success, runBlocking { vm.refreshDetails() })
        assertEquals("改过的标题", vm.state.details.displayVideo?.title)
        assertSame("播放地址不能换，换了会重新缓冲", sources, vm.state.details.urls)
        assertTrue("不重新拿播放地址", "source" !in calls)

        video = { throw IOException("断网") }
        assertTrue(runBlocking { vm.refreshDetails() } is RefreshResult.Failure)
        assertEquals("刷新失败保留原来的内容", "改过的标题", vm.state.details.displayVideo?.title)
        assertSame(sources, vm.state.details.urls)
    }

    @Test
    fun aRemovedVideoWithALocalFileShowsTheFileInstead() {
        downloaded()
        video = { throw httpError(404, """{"message":"errors.notFound"}""") }
        val vm = viewModel()
        assertTrue(vm.settled().isLocalPlayback)
        runCompose(content = { Page(vm) }) { screen ->
            screen.settle()
            listOf("本地标题", "原视频已被作者删除", "在线作者名", "文件", "画质", "大小", "下载日期")
                .forEach { assertNotNull("要有「$it」", screen.findText(it)) }
            assertNull("没有评论可看", screen.findText("评论"))
            assertNull(screen.findText("简介"))
        }
    }

    /** 手机横过来时播放器占满高度，文件信息要在旁边，放在下面就看不到了 */
    @Test
    fun aRemovedVideoShowsItsFileBesideThePlayerInTheWideLayout() {
        downloaded()
        video = { throw httpError(404, """{"message":"errors.notFound"}""") }
        val vm = viewModel()
        vm.settled()
        isWide = true
        runCompose(content = { Page(vm) }) { screen ->
            screen.settle()
            val player = requireNotNull(screen.findTestTag("video_page_player_container")).boundsInRoot
            assertEquals("播放器占满高度", 1720f, player.height)
            listOf("本地标题", "大小").forEach {
                val info = requireNotNull(screen.findText(it)) { "没有「$it」" }.boundsInRoot
                assertTrue("「$it」在播放器右边：$info", info.left >= player.right && info.height > 0)
            }
        }
    }

    @Test
    fun aLocalFileKeepsPlayingWhileTheOnlineInfoIsRetried() {
        downloaded()
        video = { throw IOException("断网") }
        val vm = viewModel()
        val offline = vm.settled()
        assertTrue(offline.isLocalPlayback)
        assertNull("本地文件能放，不能盖住播放器", playerCoverOf(offline))
        runCompose(content = { Page(vm) }) { screen ->
            screen.settle()
            assertNotNull(screen.findText("本地标题"))

            video = { onlineVideo() }
            screen.clickText("重试")
            assertTrue("重试时接着放本地文件", vm.state.details.isLocalPlayback)
            assertSame(offline.localDownload, vm.settled().localDownload)
            screen.settle()
            assertNotNull(screen.findText("在线标题"))
        }
    }

    /** 断网打开视频，连上网以后点「重试」，评论和播单也要跟着回来 */
    @Test
    fun retryingAfterBeingOfflineBringsEverythingBack() {
        for (hasLocalFile in listOf(false, true)) {
            if (hasLocalFile) downloaded()
            fillBothTabs()
            isOffline = true
            val vm = viewModel()
            vm.settled()
            assertNull(vm.state.commentState.stack.last().loadedPage)
            assertNotNull(vm.state.playlistLoadError)

            isOffline = false
            vm.retryDetails()
            vm.settled()
            val case = if (hasLocalFile) "有本地文件" else "只能在线看"
            assertEquals("$case，评论", 30, vm.state.commentState.stack.last().comments.size)
            assertNull("$case，播单", vm.state.playlistLoadError)

            calls.clear()
            vm.retryDetails()
            vm.settled()
            assertTrue("$case，评论已经有了就不重新加载", "getVideoComments" !in calls)
        }
    }

    /** 横屏时在右边往下看评论，竖回来还停在评论，播放器要收到底，不能把正在看的往下推 */
    @Test
    fun commentsReadInTheWideLayoutKeepThePlayerCollapsed() {
        fillBothTabs()
        val vm = viewModel()
        vm.settled()
        runCompose(content = { PortraitVideoPage(vm) }) { screen ->
            screen.settle()
            screen.clickText("评论 30")
            screen.settle()
            assertTrue("评论停在开头，播放器展开着", screen.playerHeight() > LANDSCAPE_HEIGHT + 100)

            screen.switchLayout(wide = true)
            screen.dragVertically(1500f, 500f)
            assertFalse("右边的评论往下滚了", page.comments.isAtStart)

            screen.switchLayout(wide = false)
            assertEquals(LANDSCAPE_HEIGHT, screen.playerHeight(), 1f)
            assertFalse(page.comments.isAtStart)
        }
    }

    /** 简介已经往下滚过，在评论里又把播放器拉出来一些；换成宽屏后左边是简介，播放器要收到底 */
    @Test
    fun aScrolledIntroKeepsThePlayerCollapsedInTheWideLayout() {
        fillBothTabs()
        val vm = viewModel()
        vm.settled()
        runCompose(content = { PortraitVideoPage(vm) }) { screen ->
            screen.settle()
            screen.dragVertically(1600f, 500f)
            assertTrue("简介往下滚了", page.intro.firstVisibleItemIndex > 0)
            screen.clickText("评论 30")
            screen.settle()
            screen.dragVertically(1000f, 1150f)
            assertTrue("拉出来一些", page.collapse.collapsed < 0.9f)

            screen.switchLayout(wide = true)
            assertEquals(1f, page.collapse.collapsed)
        }
    }

    @Test
    fun theWayBackIsThereWhateverThePlayerIsWaitingFor() {
        listOf(PlayerCover.Loading, PlayerCover.Blank, PlayerCover.SourceFailed("超时")).forEach { cover ->
            var backs = 0
            runCompose(
                content = {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = true) {
                        VideoPlayerCover(cover, onBack = { backs++ }, onRetrySource = {})
                    }
                },
                block = { screen ->
                    screen.settle()
                    screen.clickContentDescription("返回")
                    assertEquals("$cover", 1, backs)
                },
            )
        }
    }

    private companion object {
        /** 屏幕宽 800 像素时 16:9 的高度 */
        const val LANDSCAPE_HEIGHT = 450f
        const val SOURCES =
            """[{"id":"s","name":"Source","type":"video/mp4","src":{"view":"//files.iwara.tv/v","download":"//files.iwara.tv/d"}}]"""
    }
}
