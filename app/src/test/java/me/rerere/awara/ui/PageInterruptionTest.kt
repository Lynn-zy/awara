package me.rerere.awara.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import kotlin.math.abs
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

/** 转场走到一半又开始下一个操作。三页分别是全红、全绿、全蓝，屏幕 800 × 1720 px。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class PageInterruptionTest {
    private lateinit var navController: NavHostController
    private lateinit var gesture: DirectNavigationEventInput
    private var redTaps = 0

    @Composable
    private fun ThreePages(reducedMotion: Boolean) {
        MaterialTheme {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion) {
                navController = rememberNavController()
                PageNavHost(navController, startRoute = "red", Modifier.fillMaxSize()) {
                    page("red") {
                        Box(
                            Modifier.fillMaxSize().background(Color.Red).clickable(
                                interactionSource = null,
                                indication = null,
                            ) {
                                redTaps++
                            }
                        )
                    }
                    page("green") { Box(Modifier.fillMaxSize().background(Color.Green)) }
                    page("blue") { Box(Modifier.fillMaxSize().background(Color.Blue)) }
                }
            }
        }
    }

    private fun onPages(
        vararg routes: String,
        reducedMotion: Boolean = false,
        block: (ComposeTestScreen) -> Unit,
    ) =
        runCompose(content = { ThreePages(reducedMotion) }) { screen ->
            gesture = DirectNavigationEventInput()
            screen.activity.navigationEventDispatcher.addInput(gesture)
            for (route in routes) {
                navController.navigate(route)
                screen.settle()
            }
            block(screen)
        }

    private fun ComposeTestScreen.dragBack(progress: Float, steps: Int = 4) {
        val edge = NavigationEvent.EDGE_RIGHT
        gesture.backStarted(NavigationEvent(swipeEdge = edge))
        for (step in 1..steps) {
            gesture.backProgressed(
                NavigationEvent(swipeEdge = edge, progress = progress * step / steps)
            )
            frames(1)
        }
    }

    /** 屏幕中线上每隔 20 px 取一个颜色 */
    private fun ComposeTestScreen.scanline(): List<Color> {
        val bitmap = renderToBitmap()
        return (10 until 800 step 20).map { Color(bitmap.getPixel(it, 860)) }
    }

    private val currentRoute
        get() = navController.currentDestination?.route

    @Test
    fun goingBackTwiceInARowNeverBringsAPageBack() {
        for (gap in listOf(2, 5, 9, 14, 20)) {
            onPages("green", "blue") { screen ->
                screen.dragBack(progress = 0.3f)
                gesture.backCompleted()
                var blue = 1f
                fun assertBlueOnlyFades() {
                    val now = screen.scanline().maxOf { it.blue }
                    assertTrue("隔 $gap 帧再返回，走掉的页面又冒出来：$blue → $now", now <= blue + 0.02f)
                    blue = now
                }
                repeat(gap) {
                    screen.frames(1)
                    assertBlueOnlyFades()
                }
                gesture.backStarted(NavigationEvent(swipeEdge = NavigationEvent.EDGE_RIGHT))
                for (step in 1..6) {
                    gesture.backProgressed(
                        NavigationEvent(
                            swipeEdge = NavigationEvent.EDGE_RIGHT,
                            progress = 0.05f * step,
                        )
                    )
                    screen.frames(1)
                    assertBlueOnlyFades()
                }
                assertTrue("第二次拖动露出最下面一页", screen.scanline().last().red > 0.3f)
                gesture.backCompleted()
                val fading = mutableListOf<Float>()
                repeat(30) {
                    screen.frames(1)
                    assertBlueOnlyFades()
                    fading += screen.scanline()[20].green
                }
                assertTrue("第二次返回也要有过渡", fading.count { it in 0.05f..0.95f } >= 5)
                assertEquals("red", currentRoute)
                screen.settle()
                assertEquals(setOf(Color.Red), screen.scanline().toSet())
            }
        }
    }

    @Test
    fun goingBackWhileThePageIsStillOpeningLeavesNothingBehind() {
        for (opened in listOf(4, 8, 14, 20)) {
            onPages { screen ->
                navController.navigate("green")
                screen.frames(opened)
                screen.dragBack(progress = 0.3f)
                gesture.backCompleted()
                repeat(40) { frame ->
                    screen.frames(1)
                    val bare = screen.scanline().filter { it.green < 0.01f }.map { it.red }
                    if (bare.isNotEmpty()) {
                        val bands = bare.max() - bare.min()
                        assertTrue("打开 $opened 帧后返回，第 $frame 帧有明暗分界 $bands", bands < 0.02f)
                    }
                }
                assertEquals("red", currentRoute)
                assertEquals("遮罩要退干净", setOf(Color.Red), screen.scanline().toSet())
            }
        }
    }

    @Test
    fun pressingBackWhileOpeningTurnsAroundFromWhereItIs() = onPages { screen ->
        fun left() = screen.scanline().indexOfFirst { it.green > 0.02f }.let { if (it < 0) 40 else it }
        navController.navigate("green")
        screen.frames(9)
        val turningPoint = left()
        assertTrue("已经推进来一部分：$turningPoint", turningPoint in 4..32)
        navController.popBackStack()
        var last = turningPoint
        repeat(30) {
            screen.frames(1)
            val now = left()
            assertTrue("不能跳到别处再往回走：$last → $now", abs(now - last) <= 6)
            last = now
        }
        assertEquals("推出屏幕", 40, left())
        assertEquals("red", currentRoute)
    }

    @Test
    fun draggingRightAfterPressingBackDragsTheNextPage() = onPages("green", "blue") { screen ->
        navController.popBackStack()
        screen.dragBack(progress = 0.4f, steps = 2)
        screen.frames(30)
        assertTrue("拖的是绿色那一页，露出红色", screen.scanline().last().red > 0.3f)
        gesture.backCancelled()
        screen.settle()
        assertEquals("green", currentRoute)
        assertEquals(setOf(Color.Green), screen.scanline().toSet())
    }

    @Test
    fun goingBackSeveralPagesAtOnceOnlyMovesTheTopOne() = onPages("green", "blue") { screen ->
        navController.popBackStack("red", inclusive = false)
        repeat(30) {
            screen.frames(1)
            val greenish = screen.scanline().filter { it.green > it.red + 0.05f && it.green > it.blue + 0.05f }
            assertEquals("中间那一页不能露出来", emptyList<Color>(), greenish)
        }
        assertEquals(setOf(Color.Red), screen.scanline().toSet())
    }

    @Test
    fun pressingBackTwiceAtOnceStopsAtTheFirstPage() = onPages("green") { screen ->
        gesture.backCompleted()
        gesture.backCompleted()
        screen.settle()
        assertEquals("首页不能也被关掉", "red", currentRoute)
        assertEquals(setOf(Color.Red), screen.scanline().toSet())
    }

    @Test
    fun aPageOpenedWhileDraggingLeavesTheOldOneIntact() = onPages("green") { screen ->
        screen.dragBack(progress = 0.4f)
        navController.navigate("blue")
        screen.settle()
        gesture.backCancelled()
        screen.settle()
        navController.popBackStack()
        screen.settle()
        assertEquals("回来时不能还是缩小的", setOf(Color.Green), screen.scanline().toSet())
    }

    @Test
    fun theRevealedPageCanBeTappedRightAway() = onPages("green") { screen ->
        screen.dragBack(progress = 0.3f)
        gesture.backCompleted()
        screen.frames(11)
        screen.press(400f, 860f).lift()
        screen.settle()
        assertEquals("淡掉的页面不能挡住点按", 1, redTaps)
    }

    @Test
    fun replacingAPageKeepsTheOrder() = onPages("green") { screen ->
        navController.navigate("blue") { popUpTo("green") { inclusive = true } }
        screen.settle()
        assertEquals(setOf(Color.Blue), screen.scanline().toSet())
        screen.dragBack(progress = 0.4f)
        screen.settle()
        assertTrue("下面露出的是红色那一页", screen.scanline().last().red > 0.3f)
        gesture.backCompleted()
        screen.settle()
        assertEquals("red", currentRoute)
        assertEquals(Color.Red.toArgb(), screen.scanline()[20].toArgb())
    }

    @Test
    fun reducedMotionCanBeInterruptedToo() = onPages("green", "blue", reducedMotion = true) { screen ->
        repeat(2) {
            screen.dragBack(progress = 0.3f, steps = 2)
            gesture.backCompleted()
            screen.frames(3)
        }
        screen.settle()
        assertEquals("red", currentRoute)
        assertEquals(setOf(Color.Red), screen.scanline().toSet())
    }
}
