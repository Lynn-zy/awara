package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 「库」「我的」大标题页从顶栏上拖动和甩动。屏幕 800 × 1720 px，顶栏高约 100 px。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraLargeTitleDragTest {
    private lateinit var scroll: ScrollState
    private var refreshes = 0
    private var actionClicks = 0

    @Composable
    private fun Page(style: AwaraStyle) = MaterialTheme {
        CompositionLocalProvider(LocalMessageProvider provides MessageHolder()) {
            AwaraStyleProvider(style, darkTheme = false, reducedMotion = false) {
                scroll = rememberScrollState()
                AwaraLargeTitlePage(
                    title = "我的",
                    scroll = scroll,
                    scrollOffsetPx = { scroll.value.toFloat() },
                    actions = {
                        AwaraIconButton(Awara.icons.search, "搜索", onClick = { actionClicks++ })
                    },
                ) { _, largeTitle ->
                    AwaraPullToRefresh(
                        onRefresh = {
                            refreshes++
                            RefreshResult.Success
                        },
                        listState = scroll,
                    ) {
                        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                            largeTitle()
                            repeat(80) { AwaraText("第 $it 行", Modifier.height(100.dp)) }
                        }
                    }
                }
            }
        }
    }

    private fun inBothStyles(block: (AwaraStyle, ComposeTestScreen) -> Unit) {
        for (style in AwaraStyle.entries) {
            refreshes = 0
            actionClicks = 0
            runCompose({ Page(style) }, Dispatchers.Main) { screen -> block(style, screen) }
        }
    }

    /** 不走滚动锁：惯性没停时等锁会占住主线程，两边互相等 */
    private fun ComposeTestScreen.scrollTo(offset: Int) {
        scroll.dispatchRawDelta((offset - scroll.value).toFloat())
        settle()
    }

    /** 从 [fromY] 甩 [distance]，惯性还没停 */
    private fun ComposeTestScreen.fling(fromY: Float, distance: Float) {
        val finger = press(300f, fromY)
        finger.moveTo(300f, fromY + distance * 4 / 5, steps = 4)
        finger.liftAt(300f, fromY + distance)
        frames(2)
    }

    /** 按住 [y] 处不动，内容要立刻停住 */
    private fun ComposeTestScreen.assertStopsWhenHeld(message: String, y: Float) {
        val before = scroll.value
        frames(1)
        assertTrue("$message：按之前还在走", abs(scroll.value - before) > 5)
        val finger = press(300f, y)
        finger.hold(32)
        val caught = scroll.value
        finger.hold(160)
        assertEquals(message, caught, scroll.value)
        finger.lift()
        settle()
    }

    @Test
    fun aFlingFromTheBarStopsWhenTheContentIsHeld() = inBothStyles { style, screen ->
        screen.scrollTo(6000)
        screen.fling(fromY = 50f, distance = 400f)
        screen.assertStopsWhenHeld("$style 从顶栏甩，按住内容", y = 900f)
    }

    @Test
    fun aFlingOfTheContentStopsWhenTheBarIsHeld() = inBothStyles { style, screen ->
        screen.scrollTo(6000)
        screen.fling(fromY = 1400f, distance = -600f)
        screen.assertStopsWhenHeld("$style 甩内容，按住顶栏", y = 50f)
    }

    /** 惯性不管从哪边来，右侧按钮都是一点就响应 */
    @Test
    fun barButtonsRespondToTheFirstTapDuringAFling() = inBothStyles { style, screen ->
        for ((from, distance) in listOf(1400f to -600f, 50f to 400f)) {
            screen.scrollTo(6000)
            actionClicks = 0
            screen.fling(from, distance)
            val button = screen.findContentDescription("搜索")!!.boundsInRoot.center
            screen.press(button.x, button.y).lift()
            screen.settle()
            assertEquals("$style 从 $from 甩出去", 1, actionClicks)
        }
    }

    /** 往回甩到顶栏变透明以后，惯性照样走完，不会停在半路；停下以后顶栏才放手 */
    @Test
    fun aFlingFromTheBarCarriesOnAfterTheBarTurnsClear() = inBothStyles { style, screen ->
        screen.scrollTo(700)
        screen.fling(fromY = 50f, distance = 400f)
        screen.settle()
        assertEquals("$style", 0, scroll.value)
        screen.dragVertically(fromY = 50f, toY = 800f)
        assertEquals("$style 惯性停下以后，透明的顶栏不再拦着手势", 1, refreshes)
    }

    /** 从顶栏甩出去，快到顶、顶栏已经透明时再按住顶栏往上推，手势不能断 */
    @Test
    fun catchingTheBarNearTheTopKeepsDragging() = inBothStyles { style, screen ->
        screen.scrollTo(900)
        screen.fling(fromY = 50f, distance = 300f)
        var frames = 0
        while (scroll.value > 40 && frames++ < 60) screen.frames(1)
        val finger = screen.press(300f, 90f)
        finger.hold(48)
        val caught = scroll.value
        finger.moveTo(300f, -210f, steps = 10)
        assertTrue("$style 从 $caught 往上推，实际 ${scroll.value}", scroll.value > caught + 200)
        finger.lift()
    }

    /** Apple 原型里内容往下拉出 x，标题放大到 1 + x / 700，x 最多算到 120；Material 3 原型不放大 */
    @Test
    fun largeTitleGrowsWithThePullInAppleStyleOnly() = inBothStyles { style, screen ->
        fun title() = screen.findTestTag(LARGE_TITLE_HEADER_TEST_TAG)!!.boundsInRoot
        fun contentTop() = screen.findUnmergedText("第 0 行")!!.boundsInRoot.top

        val restingTitle = title()
        val restingTop = contentTop()
        val finger = screen.press(300f, 600f)
        for (y in listOf(760f, 1000f, 1600f)) {
            finger.moveTo(300f, y)
            val pulledDp = (contentTop() - restingTop) / screen.density()
            assertTrue("$style 内容应跟着手指往下走", pulledDp > 4f)
            val expected = if (style == AwaraStyle.Apple) 1f + minOf(pulledDp, 120f) / 700f else 1f
            assertEquals(
                "$style 拉出 $pulledDp dp 时标题的放大倍数",
                expected,
                title().width / restingTitle.width,
                0.005f,
            )
        }
        finger.lift()
        screen.settle()
        screen.settle()
        assertEquals("$style 松手刷新完标题恢复原样", restingTitle, title())
    }

    @Test
    fun pullingFromTheClearBarStillRefreshes() = inBothStyles { style, screen ->
        screen.dragVertically(fromY = 50f, toY = 800f)
        assertEquals("$style", 1, refreshes)
    }
}
