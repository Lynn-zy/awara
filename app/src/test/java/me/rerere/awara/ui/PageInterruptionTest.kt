package me.rerere.awara.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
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

/** 红色那页没有错开时，标记的左边缘，单位是像素 */
private const val MARK_AT_REST = 300

/** 转场走到一半又开始下一个操作。三页分别是全红、全绿、全蓝，屏幕 800 × 1720 px。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class PageInterruptionTest {
    private lateinit var navController: NavHostController
    private lateinit var gesture: DirectNavigationEventInput
    private var redTaps = 0
    private var greenTaps = 0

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
                        ) {
                            // 白色标记，用来量这一页挪到了哪里。不碰屏幕中线
                            Box(
                                Modifier.offset(150.dp, 40.dp).size(20.dp).background(Color.White)
                            )
                        }
                    }
                    page("green") {
                        Box(
                            Modifier.fillMaxSize().background(Color.Green).clickable(
                                interactionSource = null,
                                indication = null,
                            ) {
                                greenTaps++
                            }
                        )
                    }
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

    private fun ComposeTestScreen.dragBack(
        progress: Float,
        steps: Int = 4,
        edge: Int = NavigationEvent.EDGE_RIGHT,
    ) {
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

    /** 屏幕中线上有多宽没有页面，露出了容器的底色。三页里只有蓝色那页和底色带蓝 */
    private fun ComposeTestScreen.gap(): Int = scanline().count { it.blue > 0.02f } * 20

    /** 红色那页的标记现在在哪，被盖住时为空。没有错开时是 [MARK_AT_REST] */
    private fun ComposeTestScreen.mark(): Int? {
        val bitmap = renderToBitmap()
        return (0 until 560).firstOrNull { x ->
            val color = Color(bitmap.getPixel(x, 100))
            minOf(color.red, color.green, color.blue) > 0.3f
        }
    }

    private val currentRoute
        get() = navController.currentDestination?.route

    /** 快速一甩时手指只拖出一点点，下面那一页也要从头到尾摆正 */
    @Test
    fun aQuickFlickNeverShiftsThePageBelow() {
        for (edge in listOf(NavigationEvent.EDGE_LEFT, NavigationEvent.EDGE_RIGHT)) {
            for (progress in listOf(0.002f, 0.01f, 0.03f, 0.1f)) {
                onPages("green") { screen ->
                    screen.dragBack(progress, steps = 2, edge)
                    gesture.backCompleted()
                    repeat(16) { frame ->
                        screen.frames(3)
                        assertEquals("拖到 $progress 就甩，第 $frame 次看，露出空白", 0, screen.gap())
                    }
                    assertEquals("red", currentRoute)
                }
            }
        }
    }

    @Test
    fun aQuickFlickRightAfterOpeningNeverShiftsThePageBelow() {
        for (opened in listOf(12, 18, 28)) {
            onPages { screen ->
                navController.navigate("green")
                screen.frames(opened)
                screen.dragBack(progress = 0.02f, steps = 2)
                gesture.backCompleted()
                repeat(16) { frame ->
                    screen.frames(3)
                    assertEquals("打开 $opened 帧后甩，第 $frame 次看，露出空白", 0, screen.gap())
                }
            }
        }
    }

    /** 返回的页面已经看不见、还没收走时，点开新的一页 */
    @Test
    fun openingAPageRightAfterGoingBackPushesTheOneBelowSmoothly() {
        for (byGesture in listOf(true, false)) {
            for (waited in listOf(12, 15, 20, 24, 28, 34)) {
                onPages("green") { screen ->
                    if (byGesture) {
                        screen.dragBack(progress = 0.3f)
                        gesture.backCompleted()
                    } else {
                        navController.popBackStack()
                    }
                    screen.frames(waited)
                    navController.navigate("blue")
                    val marks = mutableListOf(screen.mark()!!)
                    val lights = mutableListOf(screen.scanline().first().red)
                    repeat(12) {
                        screen.frames(1)
                        screen.mark()?.let(marks::add)
                        screen.scanline().first().takeIf { it.blue < 0.01f }?.let { lights += it.red }
                    }
                    val case = "手势 $byGesture，隔 $waited 帧：$marks $lights"
                    marks.zipWithNext { before, after ->
                        assertTrue("位置一帧跳了 ${after - before}，$case", abs(after - before) <= 30)
                    }
                    lights.zipWithNext { before, after ->
                        assertTrue("明暗一帧跳了 ${after - before}，$case", abs(after - before) <= 0.07f)
                    }
                    assertTrue("要跟着新页面错开，$case", marks.last() < MARK_AT_REST - 60)
                    assertTrue("要跟着新页面变暗，$case", lights.last() < 0.9f)
                    screen.settle()
                    assertEquals(setOf(Color.Blue), screen.scanline().toSet())
                }
            }
        }
    }

    /** 按返回按钮后马上快甩下一页，这时上面有两页都在离开 */
    @Test
    fun flickingRightAfterPressingBackNeverShiftsThePageBelow() {
        for (gap in listOf(1, 4, 8, 14, 24)) {
            onPages("green", "blue") { screen ->
                navController.popBackStack()
                screen.frames(gap)
                screen.dragBack(progress = 0.03f, steps = 2)
                gesture.backCompleted()
                val marks = List(50) {
                    screen.frames(1)
                    screen.mark()
                }
                assertEquals("隔 $gap 帧：$marks", setOf(MARK_AT_REST), marks.filterNotNull().toSet())
                assertEquals("red", currentRoute)
            }
        }
    }

    /** 页面推进来一半时，下面那一页本来就是错开的，要平稳地回到原位 */
    @Test
    fun goingBackWhileOpeningBringsThePageBelowBackSmoothly() {
        for (progress in listOf(0.02f, 0.3f)) {
            onPages { screen ->
                navController.navigate("green")
                screen.frames(8)
                screen.dragBack(progress, steps = 2)
                gesture.backCompleted()
                val gaps = List(40) {
                    screen.frames(1)
                    screen.gap()
                }
                val shown = gaps.dropWhile { it == 0 }
                shown.zipWithNext { before, after ->
                    assertTrue("拖到 $progress，空白要一点点收掉：$gaps", after - before in -40..0)
                }
                assertEquals(0, gaps.last())
            }
        }
    }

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
        val marks = mutableListOf<Int>()
        repeat(30) {
            screen.frames(1)
            screen.mark()?.let(marks::add)
            val greenish = screen.scanline().filter { it.green > it.red + 0.05f && it.green > it.blue + 0.05f }
            assertEquals("中间那一页不能露出来", emptyList<Color>(), greenish)
        }
        assertTrue("露出来的那一页从错开的位置回来：$marks", marks.first() < MARK_AT_REST - 40)
        assertEquals(MARK_AT_REST, marks.last())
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

    /** 登录成功就是这样：打开新首页，同时关掉登录页 */
    @Test
    fun aReplacedPageStaysPutUntilItIsCovered() = onPages("green") { screen ->
        navController.navigate("blue") { popUpTo("green") { inclusive = true } }
        repeat(30) {
            screen.frames(1)
            val bare = screen.scanline().filter { it.red > 0.3f && it.green < 0.1f }
            assertEquals("第 $it 帧露出了最下面一页", emptyList<Color>(), bare)
        }
        screen.settle()
        assertEquals(setOf(Color.Blue), screen.scanline().toSet())
        navController.popBackStack()
        screen.settle()
        assertEquals(setOf(Color.Red), screen.scanline().toSet())
    }

    @Test
    fun goingBackWhileReplacingLeavesNothingBehind() = onPages("green") { screen ->
        navController.navigate("blue") { popUpTo("green") { inclusive = true } }
        screen.frames(5)
        navController.popBackStack()
        screen.settle()
        assertEquals("red", currentRoute)
        assertEquals(setOf(Color.Red), screen.scanline().toSet())
    }

    /** 不然它的菜单会弹在露出来的页面上，或者又打开别的页面 */
    @Test
    fun aLeavingPageIgnoresTaps() {
        for (byGesture in listOf(true, false)) {
            onPages("green") { screen ->
                screen.tap(700f, 860f)
                assertEquals("平时点得到", 1, greenTaps)
                if (byGesture) {
                    screen.dragBack(progress = 0.3f)
                    gesture.backCompleted()
                } else {
                    navController.popBackStack()
                }
                screen.frames(3)
                assertTrue("还看得见", screen.scanline()[34].green > 0.5f)
                screen.tap(700f, 860f)
                assertEquals("手势 $byGesture", 1, greenTaps)
                greenTaps = 0
            }
        }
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
