package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE_WIDTH_DP = 411f

/** 左右滑动松手后落在哪一页，对照原型量出来的结果。屏幕 800 × 1720 px（400 × 860 dp）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class PagerFlingTest {
    /** 拖过几分之几屏、松手时每秒多少 dp。这几种在原型里都会翻到下一页 */
    private val turns =
        listOf(0.35f to 250, 0.35f to 350, 0.20f to 300, 0.30f to 200, 0.45f to 60, 0.10f to 500)

    private fun landing(position: Float, dpPerSecond: Int, startPage: Int = 0, lastPage: Int = 1) =
        pagerLandingPage(startPage, position, dpPerSecond / PHONE_WIDTH_DP, lastPage)

    @Test
    fun aMovingFingerTurnsThePageBeforeHalfway() {
        for ((dragged, speed) in turns) {
            assertEquals("拖 $dragged 屏，$speed dp/s", 1, landing(dragged, speed))
            assertEquals("反着拖回来", 0, landing(1 - dragged, -speed, startPage = 1))
        }
    }

    @Test
    fun changingOnesMindStaysOnThePage() {
        assertEquals("拖过半屏后往回甩", 0, landing(0.6f, -400))
        assertEquals("只拖一点就慢慢松手", 0, landing(0.1f, 20))
        assertEquals("停住再松手，没过半屏", 0, landing(0.45f, 0))
        assertEquals("停住再松手，过了半屏", 1, landing(0.55f, 0))
    }

    @Test
    fun oneSwipeNeverTurnsMoreThanOnePage() {
        assertEquals(3, landing(2.4f, 9000, startPage = 2, lastPage = 5))
        assertEquals(1, landing(1.6f, -9000, startPage = 2, lastPage = 5))
        assertEquals("最后一页再往后甩", 5, landing(5f, 9000, startPage = 5, lastPage = 5))
        assertEquals("第一页再往前甩", 0, landing(0f, -9000, startPage = 0, lastPage = 5))
    }

    private lateinit var pager: PagerState
    private lateinit var jump: (Int) -> Unit

    /** 手指走多远才开始跟手：测试环境写死成 16dp，手机和原型都是 8dp */
    private class PhoneViewConfiguration(platform: ViewConfiguration) :
        ViewConfiguration by platform {
        override val touchSlop = 8 * 2f
    }

    @Composable
    private fun Pager() {
        MaterialTheme {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                pager = rememberPagerState { 5 }
                val scope = rememberCoroutineScope()
                jump = { page -> scope.launch { pager.animateScrollToPage(page) } }
                val platform = LocalViewConfiguration.current
                val phone = remember { PhoneViewConfiguration(platform) }
                CompositionLocalProvider(LocalViewConfiguration provides phone) {
                    AwaraPager(
                        state = pager,
                        isListMoving = { false },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        AwaraText("第 $it 页")
                    }
                }
            }
        }
    }

    /** 从中间那一页匀速拖 [dragged] 屏后松手，往左拖为正 */
    private fun ComposeTestScreen.swipe(dragged: Float, dpPerSecond: Int) {
        val distance = dragged * 800
        val steps = (abs(distance) / (dpPerSecond * density() * 0.016f)).roundToInt()
        val step = distance / steps
        val end = 400f - distance / 2
        val finger = press(400f + distance / 2, 900f)
        finger.moveTo(end + step, 900f, steps - 1)
        finger.liftAt(end, 900f)
        settle()
    }

    @Test
    fun realSwipesLandLikeThePrototype() = runCompose({ Pager() }) { screen ->
        for ((dragged, speed) in turns) {
            for (side in listOf(1, -1)) {
                pager.requestScrollToPage(1)
                screen.settle()
                screen.swipe(dragged * side, speed)
                assertEquals("拖 ${dragged * side} 屏，$speed dp/s", 1 + side, pager.currentPage)
                assertEquals("停稳后对齐", 0f, pager.currentPageOffsetFraction, 0f)
            }
        }
    }

    @Test
    fun realSwipesThatTurnBackStay() = runCompose({ Pager() }) { screen ->
        val finger = screen.press(700f, 900f)
        finger.moveTo(180f, 900f, steps = 12)
        finger.moveTo(260f, 900f, steps = 4)
        finger.liftAt(280f, 900f)
        screen.settle()
        assertEquals("拖过半屏后往回甩", 0, pager.currentPage)
        screen.swipe(0.1f, 60)
        assertEquals("只拖一点就慢慢松手", 0, pager.currentPage)
    }

    /** 从屏幕边缘侧滑返回时，系统会半路把手势收走，这不是松手，不能顺着速度翻过去。 */
    @Test
    fun aSwipeTakenOverByTheSystemStays() = runCompose({ Pager() }) { screen ->
        val finger = screen.press(700f, 900f)
        finger.moveTo(500f, 900f, steps = 4)
        finger.cancel()
        screen.settle()
        assertEquals(0, pager.currentPage)
        assertEquals(0f, pager.currentPageOffsetFraction, 0f)
    }

    /** 在第一页还往前甩：没有地方可去，马上放手，拉伸才能立刻弹回来。 */
    @Test
    fun flingingPastTheEndLetsGoAtOnce() = runCompose({ Pager() }) { screen ->
        val finger = screen.press(200f, 900f)
        finger.moveTo(500f, 900f, steps = 4)
        finger.lift()
        screen.frames(3)
        assertFalse("还占着手势", pager.isScrollInProgress)
    }

    /** 还没停稳就再拖，从手指按住的那一页往后最多一页 */
    @Test
    fun grabbingAMovingPagerCountsFromWhereItWasCaught() = runCompose({ Pager() }) { screen ->
        screen.swipeUnsettled()
        assertTrue("第一下还没停稳", pager.currentPageOffsetFraction != 0f)
        assertEquals("已经过了一半", 1, pager.currentPage)
        screen.swipeUnsettled()
        screen.settle()
        assertEquals(2, pager.currentPage)
    }

    /** 点标签跨好几页时半路按住，也从按住的那一页算，不能一下退回出发的那一页 */
    @Test
    fun grabbingALongJumpCountsFromWhereItWasCaught() = runCompose({ Pager() }) { screen ->
        jump(3)
        var frames = 0
        while (pager.currentPage < 2 && frames++ < 30) screen.frames(1)
        assertTrue("还在半路", pager.currentPage == 2 && pager.isScrollInProgress)
        val finger = screen.press(400f, 900f)
        finger.hold(100)
        val held = pager.currentPage
        finger.moveTo(480f, 900f, steps = 4)
        finger.liftAt(500f, 900f)
        screen.settle()
        assertEquals("在第 $held 页按住后往回甩", held - 1, pager.currentPage)
    }

    private fun ComposeTestScreen.swipeUnsettled() {
        val finger = press(700f, 900f)
        finger.moveTo(400f, 900f, steps = 4)
        finger.liftAt(325f, 900f)
        frames(5)
    }
}
