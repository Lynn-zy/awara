package me.rerere.awara.ui.page.video

import android.os.Looper
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import java.io.IOException
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.entity.Playlist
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
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 视频详情页拿不到东西时怎么显示、怎么重试，以及刷新时不打断播放。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class VideoDetailStatesTest : VideoPageTestBase() {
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
        assertTrue("作者的其他视频不受影响", vm.state.authorVideos is VideoSection.Loaded)

        sourceStatus = 200
        calls.clear()
        vm.requestOnlineUrls()
        val loaded = vm.settled()
        assertNull("可以播放了", playerCoverOf(loaded))
        assertEquals("只重新拿播放地址", listOf("source"), calls)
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
                val grid = rememberLazyGridState(initialFirstVisibleItemIndex = 1)
                Themed { VideoIntroPage(vm, grid) }
            }
        ) { screen ->
            screen.settle()
            assertNotNull(screen.findText("在线作者名"))
            held += "getVideoList"
            vm.loadAuthor()
            screen.settle()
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

    /** 视频没了，作者还在，可以在这里关注他 */
    @Test
    fun theAuthorOfARemovedVideoCanBeFollowed() {
        downloaded()
        video = { throw httpError(404, """{"message":"errors.notFound"}""") }
        logIn()
        val vm = viewModel()
        vm.settled()
        runCompose(content = { Page(vm) }) { screen ->
            screen.settle()
            screen.clickContentDescription("关注")
            screen.settle()
            assertTrue("followUser" in calls)
            assertEquals(true, vm.state.details.offlineDeletedAuthor?.following)
            val button = requireNotNull(screen.findContentDescription("关注"))
            assertEquals("已关注", button.config[SemanticsProperties.StateDescription])
        }
    }

    /** 自己删掉的视频不用关注自己，拉黑的人也不能重新关注，和视频还在时一样 */
    @Test
    fun aRemovedVideoOffersNoFollowButtonForMyselfOrBlockedAuthors() {
        downloaded()
        video = { throw httpError(404, """{"message":"errors.notFound"}""") }
        val author = requireNotNull(onlineVideo().user)
        fun hasFollowButton(): Boolean {
            val vm = viewModel()
            vm.settled()
            var isShown = false
            runCompose(content = { Page(vm) }) { screen ->
                screen.settle()
                assertNotNull(screen.findText("在线作者名"))
                isShown = screen.findContentDescription("关注") != null
            }
            return isShown
        }
        logIn(id = author.id)
        assertFalse("自己", hasFollowButton())
        logIn()
        assertTrue("别人", hasFollowButton())
        blocklist.block(author)
        assertFalse("拉黑的人", hasFollowButton())
    }

    /** 点了喜欢还没答复，刷新发现视频已经被删了：答复回来就到此为止，不能一直重发 */
    @Test
    fun likingAVideoThatDisappearsMeanwhileStopsThere() {
        downloaded()
        logIn()
        val vm = viewModel()
        vm.settled()
        held += "likeVideo"
        vm.likeOrUnlike()
        video = { throw httpError(404, """{"message":"errors.notFound"}""") }
        runBlocking { vm.refreshDetails() }
        assertNull("$vm", vm.state.details.interactiveVideo)

        answer("likeVideo", retrofit2.Response.success(Unit))
        assertEquals(1, calls.count { it == "likeVideo" })
        assertNull(vm.state.wantedLike)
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
            playlists = listOf(Playlist("p", 1, "收藏", null, added = true))
            isOffline = true
            val vm = viewModel()
            vm.settled()
            assertNull(vm.comments.feed.loadedPage)
            assertTrue(vm.state.playlist.isEmpty())

            isOffline = false
            vm.retryDetails()
            vm.settled()
            val case = if (hasLocalFile) "有本地文件" else "只能在线看"
            assertEquals("$case，评论", 30, vm.comments.feed.items.size)
            assertEquals("$case，播单", listOf("p"), vm.state.playlist.map { it.id })

            calls.clear()
            vm.retryDetails()
            vm.settled()
            assertTrue("$case，评论已经有了就不重新加载", "getVideoComments" !in calls)
        }
    }

    /** 断网打开已下载的视频，连上网以后下拉刷新，评论也要跟着回来 */
    @Test
    fun refreshingAfterBeingOfflineBringsTheCommentsBackToo() {
        downloaded()
        fillBothTabs()
        isOffline = true
        val vm = viewModel()
        vm.settled()
        isOffline = false
        assertSame(RefreshResult.Success, runBlocking { vm.refreshDetails() })
        vm.settled()
        assertEquals(30, vm.comments.feed.items.size)

        calls.clear()
        runBlocking { vm.refreshDetails() }
        vm.settled()
        assertTrue("评论已经有了就不重新加载", "getVideoComments" !in calls)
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
    }
}
