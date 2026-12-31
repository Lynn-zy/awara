package me.rerere.awara.ui.page.video

import android.content.Intent
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import java.io.IOException
import java.time.Duration
import java.time.Instant
import me.rerere.awara.data.SettingKeys
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.component.iwara.VideoListLayout
import me.rerere.awara.ui.component.iwara.VideoWork
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 屏幕高 860dp，单位是像素 */
private const val SCREEN_HEIGHT = 1720f
private const val AUTHOR_SHELF = "作者的其他视频"
private const val RELATED = "类似视频"
private const val LONG_TITLE = "这个标题很长很长，一行放不下，要换到第二行去才能把它完整地显示出来，正好两行"
private const val LONG_BODY = "第一行简介\n第二行简介\n第三行简介\n第四行简介"

/** 视频详情页的「简介」：内容、喜欢和关注、作者的其他视频和类似视频。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class VideoIntroTest : VideoPageTestBase() {
    private var size by mutableStateOf(PlayerState.VideoSize.UNKNOWN)

    @After fun resetSettings() = DefaultSettingsMmkv.ints.clear()

    @Composable
    private fun Page(vm: VideoVM) = Themed {
        VideoPagePhoneLayout(vm, rememberVideoPageState(), size) {}
        VideoEventMessages(vm.events)
    }

    private fun onPage(vm: VideoVM = viewModel(), check: (ComposeTestScreen) -> Unit) {
        vm.settled()
        runCompose(content = { Page(vm) }) { screen ->
            screen.settle()
            check(screen)
        }
    }

    private fun fullVideo() =
        onlineVideo().copy(tags = listOf(Tag("tag_one", "general"), Tag("tag_two", "general")))

    private fun works(prefix: String, count: Int, authorId: String = "someone") =
        List(count) {
            onlineVideo("$prefix $it").run {
                copy(id = "$prefix$it", user = user?.copy(id = authorId, name = "$prefix 的作者"))
            }
        }

    private fun ComposeTestScreen.topOf(text: String) =
        requireNotNull(findText(text) ?: findContentDescription(text)) { "没有「$text」" }.boundsInRoot.top

    private fun ComposeTestScreen.likeButton() =
        requireNotNull(findContentDescription("喜欢，10") ?: findContentDescription("喜欢，11"))

    private fun ComposeTestScreen.clickLike() {
        likeButton().config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    private fun ComposeTestScreen.clickFollow() {
        clickContentDescription("关注")
        settle()
    }

    @Test
    fun theIntroGoesFromTheTitleDownToRelatedVideos() {
        val threeDaysAgo = Instant.now() - Duration.ofHours(3 * 24 + 1)
        video = { fullVideo().copy(createdAt = threeDaysAgo) }
        authorVideos = works("同作者", 3)
        relatedVideos = works("类似", 2)
        logIn()
        onPage { screen ->
            val order =
                listOf("在线标题", "10 人喜欢", "在线视频详情描述", "分享", "在线作者名", "tag one", AUTHOR_SHELF, RELATED)
                    .map { it to screen.topOf(it) }
            assertEquals("从上到下的顺序", order.sortedBy { it.second }, order)
            assertNotNull("播放数和发布时间", screen.findText("100 次播放\u20033 天前"))
            assertNotNull("粉丝数和作品数", screen.findText("1.2K 粉丝\u20033 个作品"))
            assertNotNull(screen.findText("同作者 0"))
            assertNotNull(screen.findText("类似 1"))
        }
    }

    /** 简介有几行、内容到没到，都不能让竖屏播放器变高变矮 */
    @Test
    fun thePortraitPlayerLeavesExactlyTheTitleAuthorAndOneRowOfTags() {
        size = PlayerState.VideoSize(1080, 1920)
        fun playerHeight(screen: ComposeTestScreen) =
            requireNotNull(screen.findTestTag("video_page_player_container")).boundsInRoot.height
        val heights = mutableMapOf<String, Float>()

        held += "getVideo"
        runCompose(content = { Page(viewModel()) }) { screen ->
            screen.settle()
            heights["还在加载"] = playerHeight(screen)
        }
        held.clear()
        listOf("没有简介" to "", "一行简介" to "短", "很长的简介" to LONG_BODY).forEach { (name, body) ->
            video = { fullVideo().copy(title = LONG_TITLE, body = body) }
            authorVideos = works("同作者", 3)
            onPage { screen ->
                heights[name] = playerHeight(screen)
                if (body == LONG_BODY) {
                    val tags = requireNotNull(screen.findText("tag two")).boundsInRoot
                    val below = (SCREEN_HEIGHT - tags.bottom) / screen.density()
                    assertEquals("标签的可点区域下面正好是骨架屏的底边距", 12f, below, 1f)
                    assertNull("再下面的不露出来", screen.findText(AUTHOR_SHELF))
                }
            }
        }
        assertEquals("$heights", 1, heights.values.toSet().size)
        assertTrue("比横屏高", heights.values.first() > 450f)
    }

    @Test
    fun likingShowsAtOnceAndComesBackWhenItFails() {
        logIn()
        onPage { screen ->
            held += "likeVideo"
            screen.clickLike()
            assertNotNull("还没答复就要变", screen.findContentDescription("喜欢，11"))
            assertNotNull("播放数据里也一起变", screen.findText("11 人喜欢"))
            assertEquals(listOf(HapticFeedbackType.ToggleOn), haptics.vibrations)

            answer("likeVideo", Unit, failure = IOException("断网"))
            screen.frames(5)
            assertNotNull("失败了变回来", screen.findContentDescription("喜欢，10"))
            assertNotNull("说明原因", screen.findText("喜欢失败：断网"))
            assertEquals("变回来不再震", 1, haptics.vibrations.size)
        }
    }

    /** 详情接口给的数字能旧几个小时，刚发布的视频一直是 0 和 1 */
    @Test
    fun theCountsAreNotTheStaleOnesFromTheDetails() {
        logIn()
        video = { fullVideo().copy(liked = true, numLikes = 0, numViews = 1) }
        authorVideos = listOf(onlineVideo().copy(liked = true, numLikes = 30, numViews = 276))
        likeTotal = 39
        onPage { screen ->
            assertNotNull(screen.findText("39 人喜欢"))
            assertNotNull(screen.findTextStartingWith("276 次播放"))
            screen.clickContentDescription("喜欢，39")
            screen.settle()
            assertNotNull("39 里有自己一个", screen.findText("38 人喜欢"))
        }

        held += "getVideoList"
        onPage { screen ->
            answer("getVideoList", Pager(1, 32, 0, authorVideos))
            screen.settle()
            assertNotNull("列表后到也不能盖掉名单的", screen.findText("39 人喜欢"))
        }

        failing += "getVideoLikes"
        onPage { assertNotNull("名单拿不到就用列表里的", it.findText("30 人喜欢")) }
        failing += "getVideoList"
        onPage { screen ->
            assertNotNull("都拿不到才用详情的", screen.findText("0 人喜欢"))
            assertNotNull(screen.findTextStartingWith("1 次播放"))
        }
    }

    /** 列表里的作品是点之前拿到的，退回去要已经变了 */
    @Test
    fun whatWasLikedHereShowsInTheListsToo() {
        logIn()
        fun listed(description: String) =
            runCompose(content = { Themed { VideoWork(onlineVideo(), isCard = true) } }) { screen ->
                assertNotNull(description, screen.findUnmergedContentDescription(description))
            }
        listed("10 人喜欢")
        failing += "likeVideo"
        onPage { it.clickLike() }
        listed("10 人喜欢")
        failing.clear()
        onPage { it.clickLike() }
        listed("11 人喜欢，包括你")
        video = { fullVideo().copy(liked = true, numLikes = 11) }
        onPage { it.clickLike() }
        listed("10 人喜欢")
    }

    /** 请求还没回来又点了两下，等它回来以后只补发最后想要的 */
    @Test
    fun tappingAgainWhileWaitingEndsUpWithTheLastChoice() {
        logIn()
        onPage { screen ->
            held += "likeVideo"
            calls.clear()
            screen.clickLike()
            screen.clickLike()
            assertNotNull(screen.findContentDescription("喜欢，10"))
            assertEquals(listOf("likeVideo"), calls)

            answer("likeVideo", retrofit2.Response.success(Unit))
            screen.settle()
            assertEquals(listOf("likeVideo", "unlikeVideo"), calls)
            assertNotNull(screen.findContentDescription("喜欢，10"))

            calls.clear()
            screen.clickLike()
            assertEquals("之后还能接着点", listOf("likeVideo"), calls)
        }
    }

    /** 点了喜欢又取消，第一下的请求失败了：界面已经是他要的样子，不用再提示 */
    @Test
    fun aFailureTheUserNoLongerCaresAboutStaysQuiet() {
        logIn()
        onPage { screen ->
            held += "likeVideo"
            screen.clickLike()
            screen.clickLike()
            answer("likeVideo", Unit, failure = IOException("断网"))
            screen.frames(5)
            assertNotNull(screen.findContentDescription("喜欢，10"))
            assertNull(screen.findText("喜欢失败：断网"))
        }
    }

    /** 登录回来会自动刷新一次，用户马上去点喜欢和关注。刷新拿到的是点之前的样子，不能盖回去 */
    @Test
    fun aRefreshDoesNotUndoWhatWasTappedMeanwhile() {
        val vm = viewModel()
        vm.syncLogin(isLoggedIn = false)
        logIn()
        onPage(vm) { screen ->
            held += "getVideo"
            vm.syncLogin(isLoggedIn = true)
            screen.clickLike()
            screen.clickFollow()
            likeTotal = 11 // 喜欢名单里已经有刚点的这一个
            answer("getVideo", onlineVideo("刷新后的标题"))
            screen.settle()
            assertNotNull("刷新照常生效", screen.findText("刷新后的标题"))
            assertEquals("已喜欢", screen.stateOf("喜欢，11"))
            assertEquals("已关注", screen.stateOf("关注"))
        }
    }

    /**
     * 应用被系统回收后回来，登录还没恢复好就先加载了视频。恢复好以后要换成这个账号的，
     * 恢复得比视频还快时也一样，那时正在加载的还是没带账号的请求。
     */
    @Test
    fun aRestoredLoginReplacesWhatWasLoadedWithoutIt() {
        for (isVideoFirst in listOf(true, false)) {
            held += "getVideo"
            val vm = viewModel()
            vm.syncLogin(isLoggedIn = false)
            runCompose(content = { Page(vm) }) { screen ->
                waitUntil({ "没有去拿视频信息" }) { "getVideo" in calls }
                if (isVideoFirst) {
                    answer("getVideo", onlineVideo())
                    vm.settled()
                }
                logIn()
                video = { onlineVideo().copy(liked = true, numLikes = 11) }
                vm.syncLogin(isLoggedIn = true)
                if (!isVideoFirst) answer("getVideo", onlineVideo())
                vm.settled()
                screen.settle()
                assertEquals("视频先到=$isVideoFirst", true, vm.state.shownVideo?.liked)
            }
            calls.clear()
        }
    }

    /** 视频信息已经显示，下面的还在加载时往下滚，再进出一次全屏：接着显示，不能换回整页骨架屏 */
    @Test
    fun comingBackFromFullscreenKeepsWhatWasAlreadyShown() {
        held += "getVideoList"
        var isFullscreen by mutableStateOf(false)
        val vm = viewModel()
        vm.settled()
        runCompose(
            content = {
                Themed {
                    val page = rememberVideoPageState()
                    if (!isFullscreen) VideoPagePhoneLayout(vm, page, size) {}
                }
            }
        ) { screen ->
            screen.settle()
            screen.dragVertically(1600f, 900f)
            assertNull("视频信息已经滚出去了", screen.findText("在线标题"))
            val related = screen.topOf(RELATED)

            isFullscreen = true
            screen.settle()
            isFullscreen = false
            screen.settle()
            assertEquals("还在原来的位置", related, screen.topOf(RELATED), 1f)
        }
    }

    /** 「N 人喜欢」只有一行字高，点偏了一点也要算 */
    @Test
    fun theLikerCountDoesNotNeedAPreciseTap() {
        logIn()
        for (offset in listOf(-20, 14)) {
            onPage { screen ->
                val link = requireNotNull(screen.findText("10 人喜欢")).boundsInRoot
                calls.clear()
                screen.tap(link.center.x, link.center.y + offset * screen.density())
                assertTrue("偏了 $offset dp：$calls", "getVideoLikes" in calls)
            }
        }
    }

    @Test
    fun followingShowsAtOnceAndCountsTheNewFollower() {
        followers = 42
        logIn()
        onPage { screen ->
            held += "followUser"
            screen.clickFollow()
            assertEquals("已关注", screen.stateOf("关注"))
            answer("followUser", Unit, failure = IOException("断网"))
            screen.settle()
            assertEquals("未关注", screen.stateOf("关注"))

            screen.clickFollow()
            assertEquals("已关注", screen.stateOf("关注"))
            assertNotNull("粉丝数加一", screen.findText("${followers + 1} 粉丝\u20030 个作品"))
            assertEquals(List(2) { HapticFeedbackType.ToggleOn }, haptics.vibrations)
        }
    }

    private fun ComposeTestScreen.stateOf(description: String) =
        requireNotNull(findContentDescription(description)).config[SemanticsProperties.StateDescription]

    /** 没登录时喜欢、关注和播单都去登录页。登录完回来，这些要换成这个账号的 */
    @Test
    fun guestsGoToLoginAndSeeTheirOwnStateAfterwards() {
        val vm = viewModel()
        vm.syncLogin(isLoggedIn = false)
        onPage(vm) { screen ->
            assertTrue(
                "没登录看不了是谁喜欢了",
                SemanticsActions.OnClick !in requireNotNull(screen.findText("10 人喜欢")).config,
            )
            val taps =
                listOf(
                    { screen.clickLike() },
                    { screen.clickFollow() },
                    { screen.clickContentDescription("播单") },
                )
            for (tap in taps) {
                tap()
                assertEquals("login", destination().first)
                router.popBackStack()
            }
            assertTrue("没有账号就不发请求", calls.none { it == "likeVideo" || it == "followUser" })
            assertTrue(haptics.vibrations.isEmpty())

            video = { onlineVideo().copy(liked = true, numLikes = 11) }
            playlists = listOf(Playlist("p", 1, "收藏", null, added = true))
            logIn()
            vm.syncLogin(isLoggedIn = false)
            assertNotNull("还在恢复登录，先不动", screen.findContentDescription("喜欢，10"))
            vm.syncLogin(isLoggedIn = true)
            screen.settle()
            assertEquals("已喜欢", screen.stateOf("喜欢，11"))
            assertEquals("已加入播单", screen.stateOf("播单"))
        }
    }

    /** 哪一段没加载出来就只在那一段说明，别的照常，重试也只重试那一段 */
    @Test
    fun aSectionThatFailsSaysSoOnItsOwn() {
        authorVideos = works("同作者", 2)
        relatedVideos = works("类似", 2)
        failing += "getVideoList"
        onPage { screen ->
            assertNotNull(screen.findText("加载失败：断网"))
            assertNotNull("别的段照常", screen.findText("类似 0"))
            assertNotNull("作者卡片照常，缺的数字用横线", screen.findText("1.2K 粉丝\u2003— 个作品"))

            failing.clear()
            held += "getVideoList"
            calls.clear()
            screen.clickText("重试")
            screen.settle()
            assertNotNull("重试时别的段还在", screen.findText("类似 0"))
            answer("getVideoList", Pager(2, 32, 0, authorVideos))
            screen.settle()
            assertNotNull(screen.findText("同作者 0"))
            assertTrue("$calls", "getRelatedVideo" !in calls && "getVideo" !in calls)
        }

        failing += "getRelatedVideo"
        onPage { screen ->
            assertNotNull(screen.findText("同作者 0"))
            assertNotNull(screen.findText("加载失败：断网"))
            failing.clear()
            screen.clickText("重试")
            screen.settle()
            assertNotNull(screen.findText("类似 0"))
        }
    }

    /** 作者那一段后到，会把下面的往下推，所以下面的要等它 */
    @Test
    fun relatedVideosDoNotShowUpBeforeTheSectionAboveThem() {
        authorVideos = works("同作者", 2)
        relatedVideos = works("类似", 2)
        held += "getVideoList"
        onPage { screen ->
            assertNotNull("视频信息先显示", screen.findText("在线标题"))
            assertNull(screen.findText("类似 0"))
            val placeholder = screen.topOf(RELATED)

            answer("getVideoList", Pager(2, 32, 0, authorVideos))
            screen.settle()
            assertEquals("骨架屏和内容一样高", placeholder, screen.topOf(RELATED), 1f)
            assertNotNull(screen.findText("类似 0"))
        }
    }

    @Test
    fun blockedAuthorsAreLeftOut() {
        val author = requireNotNull(onlineVideo().user)
        blocklist.block(author)
        blocklist.block(author.copy(id = "blocked"))
        authorVideos = works("同作者", 2)
        relatedVideos = works("类似", 1) + works("拉黑", 1, authorId = "blocked")
        logIn()
        onPage { screen ->
            assertNull(screen.findText(AUTHOR_SHELF))
            assertNotNull(screen.findText("类似 0"))
            assertNull(screen.findText("拉黑 0"))
            assertNull("拉黑的人不能重新关注", screen.findContentDescription("关注"))
            assertNotNull("正在看的这个照常显示", screen.findText("在线标题"))
        }
    }

    @Test
    fun anAuthorWithNothingElseHasNoShelf() {
        authorVideos = listOf(onlineVideo())
        relatedVideos = works("类似", 1)
        onPage { screen ->
            assertNull(screen.findText(AUTHOR_SHELF))
            assertNotNull(screen.findText("类似 0"))
            assertNotNull("正在看的这个也算作品", screen.findText("1.2K 粉丝\u20031 个作品"))
        }
    }

    @Test
    fun relatedVideosFollowTheListLayoutSetting() {
        relatedVideos = works("类似", 2)
        onPage { screen -> assertEquals("双列", screen.topOf("类似 0"), screen.topOf("类似 1"), 1f) }

        DefaultSettingsMmkv.ints[SettingKeys.VIDEO_LIST_LAYOUT] = VideoListLayout.Rows.value
        onPage { screen -> assertTrue("单列", screen.topOf("类似 1") > screen.topOf("类似 0") + 100) }
    }

    @Test
    fun everythingLeadsWhereItShould() {
        video = { fullVideo() }
        authorVideos = works("同作者", 2)
        relatedVideos = works("类似", 1)
        onPage { screen ->
            fun leadsTo(route: String?, argument: String?, tap: () -> Unit) {
                tap()
                assertEquals(route to argument, destination())
                router.popBackStack()
            }
            val videoRoute = "video/{id}?width={width}&height={height}"
            leadsTo("search?tag={tag}", "tag_one") { screen.clickText("tag one") }
            leadsTo("user/{name}", "online_user") { screen.clickText("在线作者名") }
            leadsTo("user/{name}", "online_user") { screen.clickText(AUTHOR_SHELF) }
            leadsTo(videoRoute, "同作者1") { screen.clickText("同作者 1") }
            leadsTo(videoRoute, "类似0") { screen.clickText("类似 0") }
            leadsTo("user/{name}", "online_user") { screen.clickText("类似 的作者") }

            screen.clickContentDescription("分享")
            shadowOf(Looper.getMainLooper()).idle()
            val chooser = shadowOf(app).nextStartedActivity
            assertEquals(Intent.ACTION_CHOOSER, chooser.action)
            @Suppress("DEPRECATION")
            val shared = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            assertEquals("https://www.iwara.tv/video/$VIDEO_ID", shared?.getStringExtra(Intent.EXTRA_TEXT))
        }
    }

    @Test
    fun anAuthorWhoLeftIsShownAsUnavailable() {
        video = { onlineVideo().copy(user = null) }
        onPage { screen ->
            assertNotNull(screen.findText("作者账号不可用"))
            assertNull(screen.findText(AUTHOR_SHELF))
        }
    }
}
