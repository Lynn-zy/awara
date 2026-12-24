package me.rerere.awara.ui

import androidx.activity.ComponentDialog
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

private val FirstPageColor = Color(0xFFFF0000)
private val SecondPageColor = Color(0xFF0000FF)

/** 返回手势经过页面容器时的画面和结果。屏幕 800 × 1720 px，第一页全红，第二页全蓝。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class PageNavHostTest {
    private lateinit var navController: NavHostController
    private var interceptsBack by mutableStateOf(false)
    private var intercepted = 0
    private var followsBack by mutableStateOf(false)
    private var followedProgress = 0f
    private var showsDialog by mutableStateOf(false)
    private var interceptedByDialog = 0

    @Composable
    private fun TwoPages(reducedMotion: Boolean) {
        MaterialTheme {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion) {
                navController = rememberNavController()
                PageNavHost(navController, startRoute = "first", Modifier.fillMaxSize()) {
                    page("first") { Box(Modifier.fillMaxSize().background(FirstPageColor)) }
                    page("second") {
                        rememberPageBack(
                            leave = navController::popBackStack,
                            exitSelection = if (interceptsBack) ({ intercepted++ }) else null,
                        )
                        PredictiveBackHandler(followsBack) { gesture ->
                            gesture.collect { followedProgress = it.progress }
                        }
                        if (showsDialog) {
                            Dialog(onDismissRequest = { showsDialog = false }) {
                                BackHandler { interceptedByDialog++ }
                            }
                        }
                        Box(Modifier.fillMaxSize().background(SecondPageColor))
                    }
                }
            }
        }
    }

    private fun onSecondPage(
        reducedMotion: Boolean = false,
        block: (ComposeTestScreen, DirectNavigationEventInput) -> Unit,
    ) =
        runCompose(content = { TwoPages(reducedMotion) }) { screen ->
            val gesture = DirectNavigationEventInput()
            screen.activity.navigationEventDispatcher.addInput(gesture)
            navController.navigate("second")
            screen.settle()
            block(screen, gesture)
        }

    private fun DirectNavigationEventInput.dragTo(
        progress: Float,
        screen: ComposeTestScreen,
        edge: Int = NavigationEvent.EDGE_LEFT,
    ) {
        backStarted(NavigationEvent(swipeEdge = edge))
        for (step in 1..10) {
            backProgressed(NavigationEvent(swipeEdge = edge, progress = progress * step / 10))
        }
        screen.settle()
    }

    private fun ComposeTestScreen.colorAt(x: Int, y: Int) = renderToBitmap().getPixel(x, y)

    /** 屏幕中线上第一个看得出第二页的位置 */
    private fun ComposeTestScreen.secondPageLeft(): Int {
        val bitmap = renderToBitmap()
        return (0 until bitmap.width).first { Color(bitmap.getPixel(it, 860)).blue > 0.1f }
    }

    private val currentRoute
        get() = navController.currentDestination?.route

    @Test
    fun draggingBackShrinksThePageAndShowsThePreviousOne() = onSecondPage { screen, gesture ->
        assertEquals(SecondPageColor.toArgb(), screen.colorAt(2, 860))

        gesture.dragTo(progress = 0.5f, screen)
        assertEquals("拖动时还没有离开", "second", currentRoute)
        assertEquals("当前页留在中间", SecondPageColor.toArgb(), screen.colorAt(400, 860))
        val edge = Color(screen.colorAt(2, 860))
        assertEquals("左边露出上一页", 0f, edge.blue, 0.01f)
        assertNotEquals("上一页要看得见", 0f, edge.red, 0.3f)
    }

    @Test
    fun thePageShiftsTowardsTheDragDirection() = onSecondPage { screen, gesture ->
        gesture.dragTo(progress = 0.5f, screen, NavigationEvent.EDGE_LEFT)
        val fromLeft = screen.secondPageLeft()
        gesture.backCancelled()
        screen.settle()
        gesture.dragTo(progress = 0.5f, screen, NavigationEvent.EDGE_RIGHT)
        assertEquals("两侧各偏 9dp，方向相反", 36, fromLeft - screen.secondPageLeft())
    }

    @Test
    fun draggingFarKeepsThePageOpaque() = onSecondPage { screen, gesture ->
        gesture.dragTo(progress = 0.95f, screen)
        assertEquals("没松手就不变淡", SecondPageColor.toArgb(), screen.colorAt(400, 860))
    }

    @Test
    fun releasingMovesThePageFurtherOut() = onSecondPage { screen, gesture ->
        gesture.dragTo(progress = 0.5f, screen)
        val previewLeft = screen.secondPageLeft()
        gesture.backCompleted()
        screen.frames(6)
        val leaving = Color(screen.colorAt(400, 860)).blue
        assertTrue("边移边淡出，现在是 $leaving", leaving in 0.2f..0.8f)
        assertTrue("继续往手指的方向移", screen.secondPageLeft() > previewLeft + 40)
    }

    @Test
    fun leavingTakesAsLongHoweverFarThePageWasDragged() {
        fun fadingFrames(progress: Float): Int {
            var frames = 0
            onSecondPage { screen, gesture ->
                gesture.dragTo(progress, screen)
                gesture.backCompleted()
                repeat(40) {
                    screen.frames(1)
                    if (Color(screen.colorAt(400, 860)).blue in 0.02f..0.98f) frames++
                }
                assertEquals("first", currentRoute)
            }
            return frames
        }
        for (progress in listOf(0.2f, 0.6f, 0.95f, 1f)) {
            val frames = fadingFrames(progress)
            assertTrue("拖到 $progress 松手，淡出只有 $frames 帧", frames in 12..20)
        }
    }

    @Test
    fun aDialogInsideThePageHandlesItsOwnBack() = onSecondPage { screen, _ ->
        showsDialog = true
        screen.settle()
        (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        screen.settle()
        assertEquals("弹窗里的返回先由弹窗处理", 1, interceptedByDialog)
        assertEquals("second", currentRoute)
    }

    /** 有的手机只报告手势的开始和结束，拖动时进度一直是 0 */
    @Test
    fun gestureWithoutProgressLooksLikePressingBack() {
        fun leavingFrames(reducedMotion: Boolean, startGesture: Boolean): List<List<Int>> {
            val frames = mutableListOf<List<Int>>()
            onSecondPage(reducedMotion) { screen, gesture ->
                if (startGesture) {
                    gesture.backStarted(NavigationEvent(swipeEdge = NavigationEvent.EDGE_RIGHT))
                    screen.frames(20)
                    assertEquals("四角不变", SecondPageColor.toArgb(), screen.colorAt(1, 1))
                }
                gesture.backCompleted()
                repeat(24) {
                    screen.frames(1)
                    val bitmap = screen.renderToBitmap()
                    frames +=
                        listOf(2 to 2, 400 to 300, 400 to 860, 798 to 1700).map { (x, y) ->
                            bitmap.getPixel(x, y)
                        }
                }
                assertEquals("first", currentRoute)
            }
            return frames
        }
        for (reducedMotion in listOf(false, true)) {
            val pressed = leavingFrames(reducedMotion, startGesture = false)
            assertTrue("返回按钮的转场要看得出变化", pressed.distinct().size > 5)
            assertEquals(pressed, leavingFrames(reducedMotion, startGesture = true))
        }
    }

    @Test
    fun releasingLeavesAndDraggingBackCancels() = onSecondPage { screen, gesture ->
        gesture.dragTo(progress = 0.5f, screen)
        gesture.backCancelled()
        screen.settle()
        assertEquals("second", currentRoute)
        assertEquals("取消后铺满屏幕", SecondPageColor.toArgb(), screen.colorAt(2, 860))

        gesture.dragTo(progress = 0.5f, screen)
        gesture.backCompleted()
        screen.settle()
        assertEquals("first", currentRoute)
        assertEquals("离开后上一页没有遮罩", FirstPageColor.toArgb(), screen.colorAt(400, 860))
    }

    @Test
    fun interceptedBackDoesNotMoveThePage() = onSecondPage { screen, gesture ->
        interceptsBack = true
        screen.settle()
        gesture.dragTo(progress = 0.5f, screen)
        assertEquals("页面自己处理返回时不缩小", SecondPageColor.toArgb(), screen.colorAt(2, 860))
        gesture.backCompleted()
        screen.settle()
        assertEquals(1, intercepted)
        assertEquals("second", currentRoute)

        interceptsBack = false
        screen.settle()
        gesture.dragTo(progress = 0.5f, screen)
        assertNotEquals("下一步就是离开时恢复预览", SecondPageColor.toArgb(), screen.colorAt(2, 860))
    }

    @Test
    fun controlsInsideThePageGetTheRealProgress() = onSecondPage { screen, gesture ->
        followsBack = true
        screen.settle()
        gesture.dragTo(progress = 0.5f, screen)
        assertEquals("例如侧边抽屉要跟着手指走", 0.5f, followedProgress, 0.001f)
    }

    @Test
    fun interceptedBackDoesNotHideAPageThatIsStillOpening() = onSecondPage { screen, gesture ->
        navController.popBackStack()
        screen.settle()
        interceptsBack = true
        navController.navigate("second")
        screen.frames(10)
        // 底色近白、第二页全蓝，红色越少说明第二页越清楚
        val before = Color(screen.colorAt(400, 1700)).red
        assertTrue("还在进入，已经看得见，现在是 $before", before in 0.02f..0.7f)
        gesture.backStarted(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT))
        repeat(4) {
            screen.frames(1)
            assertTrue("照常进入，不能消失", Color(screen.colorAt(400, 1700)).red <= before)
        }
        gesture.backCompleted()
        screen.settle()
        assertEquals("second", currentRoute)
    }

    @Test
    fun reducedMotionOnlyFades() = onSecondPage(reducedMotion = true) { screen, gesture ->
        gesture.dragTo(progress = 0.5f, screen)
        val center = screen.colorAt(400, 860)
        assertEquals("边缘和中间一样，说明没有缩放", center, screen.colorAt(2, 860))
        assertEquals("四角和中间一样，说明没有裁成圆角", center, screen.colorAt(1, 1))
        assertEquals("只略微变淡，不和上一页叠成重影", 0.875f, Color(center).blue, 0.02f)
    }

    @Test
    fun reducedMotionNeverFadesBelowThreeQuarters() =
        onSecondPage(reducedMotion = true) { screen, gesture ->
            gesture.dragTo(progress = 1f, screen)
            assertEquals(0.75f, Color(screen.colorAt(400, 860)).blue, 0.02f)
        }
}
