package me.rerere.awara.ui.style

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 弹簧参数换算，以及减少动态效果时哪些动画还保留。 */
class AwaraMotionTest {
    @Test
    fun springConvertsResponseToStiffness() {
        // 原型说明里给的对照：response 0.322 秒对应 Compose 的 stiffness 380
        val spec = AwaraSpring(response = 0.3223f, damping = 0.8f).spec<Float>() as SpringSpec<Float>

        assertEquals(380f, spec.stiffness, 1f)
        assertEquals(0.8f, spec.dampingRatio, 0f)
    }

    @Test
    fun reducedMotionKeepsOnlyFades() {
        for (tokens in listOf(material3Tokens(false), appleTokens(false))) {
            val motion = tokens.motion
            assertFalse(motion.reduced)
            assertTrue(motion.page.spec<Float>() is SpringSpec)

            val reduced = motion.reduce()
            assertTrue(reduced.reduced)
            assertTrue(reduced.fade.spec<Float>() is SpringSpec)
            val movements =
                with(reduced) {
                    listOf(page, sheet, popup, popupOut, control, layout, lift, pop, shake)
                }
            assertTrue(movements.all { it.spec<Float>() is SnapSpec })
        }
    }
}
