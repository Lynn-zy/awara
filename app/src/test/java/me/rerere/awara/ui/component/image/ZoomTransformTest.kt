package me.rerere.awara.ui.component.image

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 看图容器的规则。可视区 800 × 1600，图片 400 × 200，放进去是 800 × 400。 */
class ZoomTransformTest {
    private val viewport = Size(800f, 1600f)
    private val fitted = fittedSize(Size(400f, 200f), viewport)

    @Test
    fun anImageIsShownWholeAndAsLargeAsPossible() {
        assertEquals(Size(800f, 400f), fitted)
        assertEquals(Size(200f, 1600f), fittedSize(Size(100f, 800f), viewport))
        assertEquals("还不知道大小时按铺满算", viewport, fittedSize(Size.Zero, viewport))
    }

    /** 手指按着的那一点不动：放大前后，同一点图片都在手指下面 */
    @Test
    fun zoomingKeepsTheTouchedPointInPlace() {
        val focus = Offset(200f, -120f)
        val before = ZoomTransform(1.5f, Offset(40f, 10f))
        val after = before.scaledTo(3f, focus)
        val pointBefore = (focus - before.offset) / before.scale
        val pointAfter = (focus - after.offset) / after.scale
        assertEquals(pointBefore.x, pointAfter.x, 0.01f)
        assertEquals(pointBefore.y, pointAfter.y, 0.01f)
    }

    @Test
    fun aSettledImageNeverShowsBlankSpace() {
        val settled = ZoomTransform(3f, Offset(5000f, -5000f)).settled(Offset.Zero, fitted, viewport)
        // 放大 3 倍是 2400 × 1200：横着能挪 (2400 - 800) / 2，竖着比可视区矮，只能居中
        assertEquals(800f, settled.offset.x, 0f)
        assertEquals(0f, settled.offset.y, 0f)
    }

    @Test
    fun scaleSettlesBetweenOneAndFive() {
        fun settledScale(scale: Float) =
            ZoomTransform(scale, Offset.Zero).settled(Offset.Zero, fitted, viewport).scale
        assertEquals(1f, settledScale(0.6f))
        assertEquals(5f, settledScale(7f))
        assertEquals(2f, settledScale(2f))
        assertEquals("差一点点算没放大，不然翻不了页", 1f, settledScale(1.03f))
    }

    /** 出了范围还能动，但越来越费劲 */
    @Test
    fun pinchingPastTheLimitsResists() {
        assertEquals(3f, elasticScale(3f), 0.001f)
        assertTrue(elasticScale(0.5f) in 0.51f..0.99f)
        assertTrue(elasticScale(10f) in 5.01f..9.9f)
        assertTrue("越捏越小，不会反着走", elasticScale(0.3f) < elasticScale(0.5f))
    }

    @Test
    fun panningPastTheEdgeResists() {
        assertEquals(90f, elasticPan(90f, limit = 100f, span = 800f), 0.001f)
        assertTrue(elasticPan(300f, limit = 100f, span = 800f) in 101f..299f)
        assertTrue(elasticPan(-300f, limit = 100f, span = 800f) in -299f..-101f)
    }

    /** 回弹到一半又按住时，画面从当时的样子接着走，不能跳 */
    @Test
    fun grabbingDuringTheBounceContinuesFromTheSamePlace() {
        for (shown in listOf(0.7f, 1f, 3f, 5.6f)) {
            assertEquals(shown, elasticScale(fingerScale(shown)), 0.001f)
        }
        for (shown in listOf(-260f, -100f, 0f, 40f, 180f)) {
            val finger = fingerPan(shown, limit = 100f, span = 800f)
            assertEquals(shown, elasticPan(finger, limit = 100f, span = 800f), 0.01f)
        }
    }
}
