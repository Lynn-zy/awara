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

    @Test
    fun motionSchemeUsesCalibratedAwaraSpringsAndHonorsReducedMotion() {
        val m3Motion = material3Tokens(false).motion
        val m3Scheme = m3Motion.toMotionScheme()
        val m3Default = m3Scheme.defaultSpatialSpec<Float>() as SpringSpec<Float>
        val m3Fast = m3Scheme.fastSpatialSpec<Float>() as SpringSpec<Float>
        val m3Slow = m3Scheme.slowSpatialSpec<Float>() as SpringSpec<Float>
        val m3Effects = m3Scheme.defaultEffectsSpec<Float>() as SpringSpec<Float>

        // 对齐原型调收敛后的阻尼（页面 0.88、小控件 0.70、效果 1.0），不直接用官方 Expressive 0.8/0.6
        assertEquals(0.88f, m3Default.dampingRatio, 0f)
        assertEquals(0.70f, m3Fast.dampingRatio, 0f)
        assertEquals(0.88f, m3Slow.dampingRatio, 0f)
        assertEquals(1f, m3Effects.dampingRatio, 0f)

        val appleScheme = appleTokens(false).motion.toMotionScheme()
        assertEquals(1f, (appleScheme.defaultSpatialSpec<Float>() as SpringSpec<Float>).dampingRatio, 0f)
        assertEquals(1f, (appleScheme.fastSpatialSpec<Float>() as SpringSpec<Float>).dampingRatio, 0f)

        for (tokens in listOf(material3Tokens(false), appleTokens(false))) {
            val reducedScheme = tokens.motion.reduce().toMotionScheme()
            assertTrue(reducedScheme.defaultSpatialSpec<Float>() is SnapSpec)
            assertTrue(reducedScheme.fastSpatialSpec<Float>() is SnapSpec)
            assertTrue(reducedScheme.slowSpatialSpec<Float>() is SnapSpec)
            assertTrue(reducedScheme.defaultEffectsSpec<Float>() is SpringSpec)
            assertTrue(reducedScheme.fastEffectsSpec<Float>() is SpringSpec)
            assertTrue(reducedScheme.slowEffectsSpec<Float>() is SpringSpec)
        }
    }
}
