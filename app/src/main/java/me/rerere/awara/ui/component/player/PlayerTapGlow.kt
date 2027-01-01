package me.rerere.awara.ui.component.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.takeOrElse
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import kotlin.math.hypot
import kotlin.math.pow
import me.rerere.awara.ui.style.Awara

/** 一圈白光从点下去到消失的时间（毫秒） */
internal const val TAP_GLOW_DURATION_MS = 300

private const val START_GLOW_PEAK_ALPHA = 0.05f
private const val START_GLOW_SPREAD = 0.30f

/** 到这个进度时最亮，之后慢慢暗下去 */
private const val GLOW_ATTACK = 0.05f

/**
 * 点画面开始播放时漾开的白光。每点一次是一个新的对象，光从头来过。
 *
 * @property center 从哪里漾开，没有落点时从画面正中
 */
internal class PlayerStartGlow(val center: Offset)

/** 点画面开始播放、重新播放时，从点的地方漾开一圈很淡的白光。 */
@Composable
internal fun PlayerStartGlowLayer(
    glow: PlayerStartGlow,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = remember(glow) { Animatable(0f) }
    val reduced = Awara.motion.reduced
    LaunchedEffect(glow) {
        progress.animateTo(1f, tween(TAP_GLOW_DURATION_MS, easing = LinearEasing))
        onFinished()
    }
    Canvas(modifier.fillMaxSize().testTag("player_initial_play_veil")) {
        drawTapGlow(
            progress = progress.value,
            center = glow.center.takeOrElse { center },
            peakAlpha = START_GLOW_PEAK_ALPHA,
            spread = START_GLOW_SPREAD,
            isStill = reduced,
        )
    }
}

/**
 * 画一圈从 [center] 漾开的白光。
 *
 * @param progress 0 是刚点下去，1 是完全消失
 * @param peakAlpha 最亮时的不透明度
 * @param spread 最后漾到多大，按画面对角线的比例
 * @param isStill 减少动态效果时不往外扩，只变亮再变暗
 */
internal fun DrawScope.drawTapGlow(
    progress: Float,
    center: Offset,
    peakAlpha: Float,
    spread: Float,
    isStill: Boolean,
) {
    val alpha = peakAlpha * glowBrightness(progress)
    if (alpha <= 0.0005f) return
    val expansion = if (isStill) 1f else 1f - (1f - progress).pow(3)
    val radius =
        (hypot(size.width, size.height) * (0.08f + spread * 0.72f * expansion)).coerceAtLeast(8f)
    drawRect(Color.White.copy(alpha = alpha * 0.25f))
    drawRect(
        Brush.radialGradient(
            0f to Color.White.copy(alpha = alpha * 0.28f),
            0.58f to Color.White.copy(alpha = alpha * 0.95f),
            1f to Color.Transparent,
            center = center,
            radius = radius,
        )
    )
}

/** 第一帧就有将近一半亮，手指点下去马上看得到。 */
private fun glowBrightness(progress: Float): Float =
    if (progress < GLOW_ATTACK) {
        val rise = progress / GLOW_ATTACK
        0.45f + 0.55f * rise * (2f - rise)
    } else {
        (1f - (progress - GLOW_ATTACK) / (1f - GLOW_ATTACK)).pow(3)
    }
