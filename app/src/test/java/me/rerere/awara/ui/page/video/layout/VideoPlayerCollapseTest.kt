package me.rerere.awara.ui.page.video.layout

import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.common.MessageProvider
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.theme.LocalDarkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 竖屏视频的播放器随内容滚动收起和展开，两个标签共用收起的程度。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class VideoPlayerCollapseTest {
    private lateinit var page: VideoPageState
    private var videoSize by mutableStateOf(PORTRAIT)
    private var refreshes = 0

    @Composable
    private fun DetailPage() = Themed {
        MessageProvider {
            page = rememberVideoPageState()
            val tabs = @Composable { AwaraTabRow(listOf("简介", "评论"), page.pager) }
            VideoPlayerSizeBox(
                videoSize = videoSize,
                collapse = page.collapse,
                modifier = Modifier.fillMaxSize(),
                turnCollapse = page::turnCollapse,
                tabs = tabs,
            ) { playerHeight ->
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().then(playerHeight).testTag("player"))
                    tabs()
                    AwaraPager(
                        page.pager,
                        isListMoving = { page.isMoving(page.pager.currentPage) },
                        Modifier.weight(1f),
                    ) { tab ->
                        if (tab == VIDEO_INTRO_TAB) Intro() else Comments()
                    }
                }
            }
        }
    }

    /** 量高度用的旧卡片要知道现在是深色还是浅色 */
    @Composable
    private fun Themed(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalDarkMode provides false) {
            AwaraStyleProvider(
                AwaraStyle.Material3,
                darkTheme = false,
                reducedMotion = false,
                content = content,
            )
        }

    @Composable
    private fun Intro() {
        AwaraPullToRefresh(
            onRefresh = {
                refreshes++
                RefreshResult.Success
            },
            listState = page.intro,
        ) {
            LazyVerticalStaggeredGrid(
                StaggeredGridCells.Fixed(1),
                Modifier.fillMaxSize().collapsesPlayer(page.collapse),
                page.intro,
            ) {
                items(60) { Text("简介 $it", Modifier.fillMaxWidth().height(60.dp)) }
            }
        }
    }

    @Composable
    private fun Comments() {
        LazyColumn(
            Modifier.fillMaxSize().collapsesPlayer(page.collapse),
            page.comments.listFor(null),
        ) {
            items(60) { Text("评论 $it", Modifier.fillMaxWidth().height(60.dp)) }
        }
    }

    private fun onPage(block: (ComposeTestScreen) -> Unit) =
        runCompose(content = { DetailPage() }, block = block)

    private fun ComposeTestScreen.playerHeight() =
        requireNotNull(findTestTag("player")).boundsInRoot.height

    private fun ComposeTestScreen.top(text: String) =
        requireNotNull(findUnmergedText(text)) { "屏幕上没有「$text」" }.boundsInRoot.top

    private fun ComposeTestScreen.selectTab(name: String) {
        clickText(name)
        settle()
    }

    private fun assertNear(message: String, expected: Float, actual: Float, tolerance: Float = 2f) =
        assertTrue("$message：应为 $expected，实际 $actual", abs(expected - actual) <= tolerance)

    @Test
    fun aKnownPortraitVideoStartsTall() = onPage { screen ->
        val first = screen.playerHeight()
        assertTrue("第一帧就要比 16:9 高，实际 $first", first > LANDSCAPE_HEIGHT + 100)
        screen.settle()
        assertEquals("之后不能再跳", first, screen.playerHeight())
    }

    @Test
    fun aVideoFoundToBePortraitLaterGrowsSmoothly() {
        videoSize = PlayerState.VideoSize.UNKNOWN
        onPage { screen ->
            screen.settle()
            assertNear("还不知道时按横屏排", LANDSCAPE_HEIGHT, screen.playerHeight())
            videoSize = PORTRAIT
            val heights = buildList {
                repeat(60) {
                    screen.frames(1)
                    add(screen.playerHeight())
                }
            }
            val steps = heights.zipWithNext { a, b -> b - a }
            assertTrue("要变高", heights.last() > LANDSCAPE_HEIGHT + 100)
            assertTrue(
                "不能一步跳到位，最大一步 ${steps.max()}",
                steps.max() < (heights.last() - LANDSCAPE_HEIGHT) / 2,
            )
        }
    }

    @Test
    fun pushingUpShrinksThePlayerBeforeTheContentScrolls() = onPage { screen ->
        screen.settle()
        val tall = screen.playerHeight()
        val start = screen.top("简介 0")
        val finger = screen.press(400f, 1500f)
        finger.moveTo(400f, 1400f)
        finger.hold(200)
        val slop = ViewConfiguration.get(screen.activity).scaledTouchSlop
        val moved = start - screen.top("简介 0")
        assertNear("内容跟着手指走，只差触摸阈值", 100f - slop, moved)
        assertNear("内容没滚，是播放器让出来的", moved, tall - screen.playerHeight())

        finger.moveTo(400f, 400f, steps = 40)
        finger.hold(200)
        finger.lift()
        screen.settle()
        assertNear("收到 16:9 为止", LANDSCAPE_HEIGHT, screen.playerHeight())
        assertTrue("剩下的用来滚内容", page.intro.firstVisibleItemIndex > 0)

        // 往回拉：先滚回开头，再展开
        val back = screen.press(400f, 900f)
        back.moveTo(400f, 1000f)
        back.hold(200)
        assertNear("内容没回到开头时播放器不动", LANDSCAPE_HEIGHT, screen.playerHeight())
        back.moveTo(400f, 1700f, steps = 40)
        back.hold(200)
        back.lift()
        screen.settle()
        assertEquals(0, page.intro.firstVisibleItemIndex)
        assertTrue("回到开头后接着展开", screen.playerHeight() > LANDSCAPE_HEIGHT + 50)
    }

    @Test
    fun pullingDownExpandsThePlayerBeforeRefreshing() = onPage { screen ->
        screen.settle()
        val tall = screen.playerHeight()
        val range = tall - LANDSCAPE_HEIGHT
        screen.dragVertically(1500f, 1500f - range / 2)
        screen.settle()
        assertTrue("先收起一半", screen.playerHeight() < tall - 50)

        screen.dragVertically(1100f, 1100f + range / 2)
        screen.settle()
        assertEquals("展开播放器的这一下不能触发刷新", 0, refreshes)

        screen.dragVertically(1200f, 1700f)
        screen.settle()
        assertNear("展开到底", tall, screen.playerHeight())
        assertEquals("已经展开了，往下拉才是刷新", 1, refreshes)
    }

    @Test
    fun tabsShareHowFarThePlayerIsCollapsed() = onPage { screen ->
        screen.settle()
        val tall = screen.playerHeight()
        screen.dragVertically(1500f, 1380f)
        screen.settle()
        val half = screen.playerHeight()
        assertTrue(half < tall && half > LANDSCAPE_HEIGHT + 10)

        screen.selectTab("评论")
        assertNear("评论还在开头，播放器保持原样", half, screen.playerHeight())

        screen.dragVertically(1600f, 700f)
        screen.settle()
        val commentAt = page.comments.listFor(null).firstVisibleItemIndex
        assertTrue(commentAt > 0)

        screen.selectTab("简介")
        screen.dragVertically(900f, 1700f)
        screen.settle()
        assertTrue("在简介里又展开了", screen.playerHeight() > LANDSCAPE_HEIGHT + 50)

        screen.selectTab("评论")
        assertNear("评论已经往下滚过，切过去收到底", LANDSCAPE_HEIGHT, screen.playerHeight())
        assertEquals("评论的位置没丢", commentAt, page.comments.listFor(null).firstVisibleItemIndex)
    }

    /** 内容跟着手指一起移动时，手指相对内容没动，速度很容易被当成 0，一松手就停死 */
    @Test
    fun flickingKeepsGoingAfterTheFingerLifts() = onPage { screen ->
        screen.settle()
        val tall = screen.playerHeight()
        val up = screen.press(400f, 1500f)
        up.moveTo(400f, 1380f, steps = 4)
        up.liftAt(400f, 1350f)
        val lifted = screen.playerHeight()
        assertTrue("松手时还没收到底", lifted > LANDSCAPE_HEIGHT + 100)
        screen.settle()
        assertTrue("往上甩要接着收，松手时 $lifted，停在 ${screen.playerHeight()}", screen.playerHeight() < lifted - 100)

        val down = screen.press(400f, 1300f)
        down.moveTo(400f, 1420f, steps = 4)
        down.liftAt(400f, 1450f)
        val released = screen.playerHeight()
        screen.settle()
        assertTrue("往下甩要接着展开，松手时 $released，停在 ${screen.playerHeight()}", screen.playerHeight() > released + 100 || screen.playerHeight() == tall)
    }

    @Test
    fun aFlickThroughThePlayerCarriesOnIntoTheContent() = onPage { screen ->
        screen.settle()
        val finger = screen.press(400f, 1600f)
        finger.moveTo(400f, 1200f, steps = 4)
        finger.liftAt(400f, 1100f)
        screen.settle()
        assertNear("播放器收到底", LANDSCAPE_HEIGHT, screen.playerHeight())
        assertTrue("剩下的惯性接着滚内容", page.intro.firstVisibleItemIndex > 0)
    }

    @Test
    fun pressingStopsThePlayerFromCoasting() = onPage { screen ->
        screen.settle()
        val finger = screen.press(400f, 1500f)
        finger.moveTo(400f, 1380f, steps = 4)
        finger.liftAt(400f, 1350f)
        screen.frames(3)
        val coasting = screen.playerHeight()
        screen.frames(2)
        assertTrue("松手后还在收", screen.playerHeight() < coasting)

        val stop = screen.press(400f, 1500f)
        val stopped = screen.playerHeight()
        assertTrue("还没收到底", stopped > LANDSCAPE_HEIGHT + 10)
        stop.hold(200)
        assertNear("按住就停", stopped, screen.playerHeight())
        stop.lift()
    }

    /** 手机横过来时播放器没有可收起的余地，转回来要还是原来的样子 */
    @Test
    fun collapseSurvivesALayoutWithNothingToCollapse() {
        val state = VideoPlayerCollapseState()
        state.updateBounds(minHeightPx = 450, maxHeightPx = 850)
        state.drag(-100f)
        assertEquals(750, state.heightPx(grown = 1f, turn = 0f))
        state.updateBounds(minHeightPx = 700, maxHeightPx = 700)
        assertEquals(0f, state.drag(-100f))
        state.updateBounds(minHeightPx = 450, maxHeightPx = 850)
        assertEquals(750, state.heightPx(grown = 1f, turn = 0f))
    }

    private companion object {
        val PORTRAIT = PlayerState.VideoSize(1080, 1920)
        const val LANDSCAPE_HEIGHT = 450f
    }
}
