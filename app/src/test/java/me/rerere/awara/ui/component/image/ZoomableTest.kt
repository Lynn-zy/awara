package me.rerere.awara.ui.component.image

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.rerere.awara.ui.component.awara.AwaraPager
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

/** 和大图预览一样，松手后的样子由 [ZoomableState] 说了算 */
@Composable
private fun rememberZoomableState(size: Size): ZoomableState {
    val scope = rememberCoroutineScope()
    return remember { ZoomableState(scope) }.also { it.KeepUp(size) }
}

@Composable
private fun Modifier.zoomable(state: ZoomableState, onTap: (() -> Unit)? = null) =
    zoomGestures(state, onTap).clipToBounds().graphicsLayer {
        scaleX = state.transform.scale
        scaleY = state.transform.scale
        translationX = state.transform.offset.x
        translationY = state.transform.offset.y
    }

/** 用真实的触摸操作看图的手势。屏幕 800 × 1720 px，图片是正方形，放进去是 800 × 800。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class ZoomableTest {
    private lateinit var zoom: ZoomableState
    private lateinit var pager: PagerState
    private val pages = mutableMapOf<Int, ZoomableState>()
    private var taps = 0

    @Composable
    private fun Styled(content: @Composable () -> Unit) = MaterialTheme {
        AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false, content = content)
    }

    private fun onImage(block: (ComposeTestScreen) -> Unit) =
        runCompose(
            content = {
                Styled {
                    zoom = rememberZoomableState(Size(100f, 100f))
                    Box(Modifier.fillMaxSize().zoomable(zoom, onTap = { taps++ }))
                }
            },
            block = block,
        )

    /** 三张图放在左右翻页里 */
    private fun onPager(block: (ComposeTestScreen) -> Unit) =
        runCompose(
            content = {
                Styled {
                    pager = rememberPagerState { 3 }
                    AwaraPager(pager, isListMoving = { false }, Modifier.fillMaxSize()) { page ->
                        val state = rememberZoomableState(Size(100f, 100f))
                        pages[page] = state
                        Box(Modifier.fillMaxSize().background(Color.Gray).zoomable(state))
                    }
                }
            },
            block = block,
        )

    private val center = Offset(400f, 860f)

    /** 图片上的哪一点现在画在屏幕的 [at] 处 */
    private fun ZoomableState.pointUnder(at: Offset): Offset =
        (at - center - transform.offset) / transform.scale

    private fun ComposeTestScreen.doubleTap(at: Offset) {
        press(at.x, at.y).lift()
        waitFor(80)
        press(at.x, at.y).lift()
    }

    /** 从 [from] 往左右分开，直到放大到两倍 */
    private fun ComposeTestScreen.pinchToDouble(at: Offset = center): ComposeTestScreen.TwoFingers {
        val fingers = TwoFingers(at - Offset(100f, 0f), at + Offset(100f, 0f))
        fingers.moveTo(at - Offset(200f, 0f), at + Offset(200f, 0f))
        return fingers
    }

    private fun assertRests(state: ZoomableState = zoom) {
        assertEquals(1f, state.transform.scale, 0.002f)
        assertEquals(0f, state.transform.offset.x, 1f)
        assertEquals(0f, state.transform.offset.y, 1f)
        assertFalse(state.isZoomed)
    }

    @Test
    fun pinchingZoomsAroundTheMiddleOfTheFingersAndPansWithThem() = onImage { screen ->
        val at = center + Offset(150f, 100f)
        val held = zoom.pointUnder(at)
        val fingers = screen.TwoFingers(at - Offset(80f, 0f), at + Offset(80f, 0f))
        // 一边分开到三倍，一边整体往左挪
        val to = at - Offset(120f, 0f)
        fingers.moveTo(to - Offset(240f, 0f), to + Offset(240f, 0f))
        assertEquals(3f, zoom.transform.scale, 0.05f)
        assertEquals("两指中点按着的还是同一点", held.x, zoom.pointUnder(to).x, 4f)
        assertEquals(held.y, zoom.pointUnder(to).y, 4f)
        fingers.lift()
    }

    @Test
    fun anImagePinchedSmallerSpringsBack() = onImage { screen ->
        val fingers = screen.TwoFingers(center - Offset(300f, 0f), center + Offset(300f, 0f))
        fingers.moveTo(center - Offset(150f, 0f), center + Offset(150f, 0f))
        assertTrue("捏着的时候确实变小了", zoom.transform.scale < 0.9f)
        fingers.lift()
        screen.settle()
        assertRests()
    }

    @Test
    fun anImageNeverStaysLargerThanFiveTimes() = onImage { screen ->
        val fingers = screen.TwoFingers(center - Offset(40f, 0f), center + Offset(40f, 0f))
        fingers.moveTo(center - Offset(390f, 0f), center + Offset(390f, 0f))
        fingers.lift()
        screen.settle()
        assertEquals(5f, zoom.transform.scale, 0.01f)
    }

    /** 抬起一根手指，中点一下子到了剩下那根的位置，图片不能跟着跳 */
    @Test
    fun liftingOneFingerDoesNotMakeTheImageJump() = onImage { screen ->
        val fingers = screen.pinchToDouble()
        var previous = zoom.transform
        fun assertSmooth() {
            val moved = (zoom.transform.offset - previous.offset).getDistance()
            assertTrue("一帧跳了 $moved px", moved < 15f)
            assertEquals(previous.scale, zoom.transform.scale, 0.05f)
            previous = zoom.transform
        }
        fingers.liftSecond()
        assertSmooth()
        // 剩下的手指接着拖，图片跟着走
        val before = zoom.transform.offset.x
        fingers.moveFirstTo(Offset(260f, 860f)) { assertSmooth() }
        assertEquals(60f, zoom.transform.offset.x - before, 8f)
        fingers.liftFirst()
    }

    @Test
    fun doubleTapZoomsInWhereItWasTappedAndBackOut() = onImage { screen ->
        val at = center + Offset(200f, -150f)
        val held = zoom.pointUnder(at)
        screen.doubleTap(at)
        screen.settle()
        assertEquals(2.5f, zoom.transform.scale, 0.01f)
        assertEquals(held.x, zoom.pointUnder(at).x, 2f)
        screen.doubleTap(at)
        screen.waitFor(400)
        screen.settle()
        assertRests()
        assertEquals("双击不能算成点一下", 0, taps)
    }

    /** 放大到一半又双击，从当时的大小往回走 */
    @Test
    fun aDoubleTapHalfwayTurnsAround() = onImage { screen ->
        screen.doubleTap(center)
        screen.frames(3)
        val halfway = zoom.transform.scale
        assertTrue("确实停在半路 $halfway", halfway in 1.1f..2.4f)
        screen.doubleTap(center)
        screen.settle()
        assertRests()
    }

    @Test
    fun aSingleTapIsReportedOnce() = onImage { screen ->
        screen.press(400f, 860f).lift()
        screen.waitFor(400)
        assertEquals(1, taps)
        // 拖动和按住不放都不算点
        screen.press(400f, 860f).apply { moveTo(400f, 700f) }.lift()
        screen.waitFor(400)
        screen.press(400f, 860f).apply { hold(800) }.lift()
        screen.waitFor(400)
        assertEquals(1, taps)
    }

    /** 放大两倍时横着最多能挪 400 px：拖过头有阻力，松手弹回边上 */
    @Test
    fun panningPastTheEdgeResistsAndComesBack() = onImage { screen ->
        screen.pinchToDouble().lift()
        screen.settle()
        val finger = screen.press(100f, 860f)
        finger.moveTo(780f, 860f)
        val pulled = zoom.transform.offset.x
        assertTrue("拖过了边，但没有全跟着手指：$pulled", pulled in 401f..640f)
        finger.hold(160)
        finger.lift()
        screen.settle()
        assertEquals(400f, zoom.transform.offset.x, 1f)
    }

    @Test
    fun aFlickKeepsGoingAndStopsAtTheEdge() = onImage { screen ->
        screen.pinchToDouble().lift()
        screen.settle()
        val start = zoom.transform.offset.x
        val finger = screen.press(400f, 860f)
        finger.moveTo(330f, 860f, steps = 4)
        finger.liftAt(312f, 860f)
        val released = zoom.transform.offset.x
        screen.settle()
        val stopped = zoom.transform.offset.x
        assertTrue("松手以后还往前滑：$released → $stopped", stopped < released - 30f)
        assertTrue("滑到边就停：$stopped", stopped >= -400f && stopped < start)
    }

    /** 图片还在滑时点一下，只是让它停住，不能当成点图片（大图预览会因此关掉） */
    @Test
    fun tappingAGlidingImageOnlyStopsIt() = onImage { screen ->
        screen.pinchToDouble().lift()
        screen.settle()
        val finger = screen.press(400f, 860f)
        finger.moveTo(330f, 860f, steps = 4)
        finger.liftAt(312f, 860f)
        screen.frames(2)
        screen.press(400f, 860f).lift()
        val stopped = zoom.transform.offset.x
        screen.waitFor(400)
        assertEquals("停在按住的地方", stopped, zoom.transform.offset.x, 0.5f)
        assertEquals(0, taps)
        screen.press(400f, 860f).lift()
        screen.waitFor(400)
        assertEquals("停住以后再点才算", 1, taps)
    }

    /** 从边上往里甩也要滑起来 */
    @Test
    fun aFlickAwayFromTheEdgeWorks() = onImage { screen ->
        screen.pinchToDouble().lift()
        screen.settle()
        screen.press(100f, 860f).apply { moveTo(780f, 860f); hold(160) }.lift()
        screen.settle()
        val finger = screen.press(600f, 860f)
        finger.moveTo(530f, 860f, steps = 4)
        finger.liftAt(512f, 860f)
        val released = zoom.transform.offset.x
        screen.settle()
        assertTrue(zoom.transform.offset.x < released - 30f)
    }

    /** 双击后按住上下拖，一只手也能缩放 */
    @Test
    fun holdingTheSecondTapZoomsWithOneFinger() = onImage { screen ->
        screen.press(400f, 860f).lift()
        screen.waitFor(80)
        val finger = screen.press(400f, 860f)
        finger.moveTo(400f, 1160f)
        val zoomed = zoom.transform.scale
        assertTrue("往下拖放大：$zoomed", zoomed > 1.8f)
        finger.lift()
        screen.settle()
        assertEquals("松手停在这个大小，不再变成双击", zoomed, zoom.transform.scale, 0.01f)
    }

    @Test
    fun anImageThatIsNotZoomedLetsThePagerTurn() = onPager { screen ->
        val finger = screen.press(700f, 860f)
        finger.moveTo(200f, 860f)
        finger.lift()
        screen.settle()
        assertEquals(1, pager.currentPage)
        assertRests(pages.getValue(0))
    }

    /** 放大后先平移，拖到边以后再拖才翻页；翻回来时上一张已经是原样 */
    @Test
    fun aZoomedImagePansFirstAndTurnsThePageFromItsEdge() = onPager { screen ->
        screen.pinchToDouble().lift()
        screen.settle()
        val image = pages.getValue(0)
        assertEquals(2f, image.transform.scale, 0.05f)

        fun swipeLeft() {
            screen.press(700f, 860f).apply { moveTo(100f, 860f); hold(160) }.lift()
            screen.settle()
        }
        swipeLeft()
        assertEquals("这一下用来平移", 0, pager.currentPage)
        assertEquals(-400f, image.transform.offset.x, 6f)
        swipeLeft()
        assertEquals("到边了再拖才翻页", 1, pager.currentPage)

        screen.press(100f, 860f).apply { moveTo(700f, 860f); hold(160) }.lift()
        screen.settle()
        assertEquals(0, pager.currentPage)
        assertRests(pages.getValue(0))
    }

    /** 点一下马上横着拖，放大着的图片照样先平移，不能直接翻页 */
    @Test
    fun aDragRightAfterATapStillPansTheZoomedImage() = onPager { screen ->
        screen.pinchToDouble().lift()
        screen.settle()
        screen.press(400f, 860f).lift()
        screen.waitFor(80)
        screen.press(500f, 860f).apply { moveTo(300f, 860f); hold(160) }.lift()
        screen.settle()
        assertEquals(0, pager.currentPage)
        val image = pages.getValue(0)
        assertEquals(2f, image.transform.scale, 0.05f)
        assertTrue("图片跟着手指挪了", image.transform.offset.x < -120f)
    }

    /** 捏合时手指往旁边挪，页面不能跟着翻 */
    /** 放大后的图片只能待在自己的区域里，不能盖住上面的顶栏 */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aZoomedImageStaysInsideItsOwnArea() =
        runCompose({
            Styled {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().height(100.dp).background(Color.Red))
                    AwaraPager(rememberPagerState { 1 }, { false }, Modifier.weight(1f)) {
                        zoom = rememberZoomableState(Size(100f, 100f))
                        Box(Modifier.fillMaxSize().zoomable(zoom).background(Color.Blue))
                    }
                }
            }
        }) { screen ->
            screen.doubleTap(center)
            screen.settle()
            assertTrue(zoom.isZoomed)
            val picture = screen.renderToBitmap()
            assertEquals("顶栏的下沿", Color.Red, Color(picture.getPixel(400, 195)))
            assertEquals("顶栏下面就是图片", Color.Blue, Color(picture.getPixel(400, 205)))
        }

    @Test
    fun pinchingNeverTurnsThePage() = onPager { screen ->
        val fingers = screen.TwoFingers(center - Offset(50f, 0f), center + Offset(50f, 0f))
        fingers.moveTo(Offset(60f, 860f), Offset(460f, 860f)) {
            assertTrue(abs(pager.currentPageOffsetFraction) < 0.001f)
        }
        fingers.lift()
        screen.settle()
        assertEquals(0, pager.currentPage)
    }
}
