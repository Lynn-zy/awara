package me.rerere.awara.ui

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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

    private fun DirectNavigationEventInput.dragTo(progress: Float, screen: ComposeTestScreen) {
        backStarted(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT))
        for (step in 1..10) {
            backProgressed(
                NavigationEvent(
                    swipeEdge = NavigationEvent.EDGE_LEFT,
                    progress = progress * step / 10,
                )
            )
        }
        screen.settle()
    }

    private fun ComposeTestScreen.colorAt(x: Int, y: Int) = renderToBitmap().getPixel(x, y)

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
    fun reducedMotionOnlyFades() = onSecondPage(reducedMotion = true) { screen, gesture ->
        gesture.dragTo(progress = 0.5f, screen)
        assertEquals("边缘和中间一样，说明没有缩放", screen.colorAt(400, 860), screen.colorAt(2, 860))
        val blended = Color(screen.colorAt(400, 860))
        assertEquals("只略微变淡，不和上一页叠成重影", 0.81f, blended.blue, 0.03f)
    }
}
