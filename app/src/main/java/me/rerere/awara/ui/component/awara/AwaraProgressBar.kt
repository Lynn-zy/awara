package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val PROGRESS_STROKE_WIDTH = 4.dp
private val PROGRESS_WAVE_LENGTH = 40.dp
private val PROGRESS_GAP_SIZE = 4.dp
private val PROGRESS_STOP_SIZE = 4.dp
private val WAVY_CONTAINER_HEIGHT = 10.dp

/**
 * 确定进度条。
 *
 * @param progress 当前进度（0f..1f）
 * @param prominent 是否用于下载总进度等需要突出活跃状态的场景：Material 3 在活跃且未开减少动态效果时画成波浪，
 *   暂停或开启减少动态效果时展平为直线；Apple 画成直线
 * @param paused 是否暂停（暂停态切换为弱化前景色并展平波浪）
 */
@Composable
fun AwaraProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    paused: Boolean = false,
) {
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialProgressBar(progress, modifier, prominent, paused)
        AwaraStyle.Apple -> AppleProgressBar(progress, modifier, paused)
    }
}

/**
 * 不确定进度条。开启「减少动态效果」时改为柔和呼吸轨道，不再往复滑动。
 *
 * @param prominent 是否为突出活跃态
 */
@Composable
fun AwaraIndeterminateProgressBar(
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
) {
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialIndeterminateProgressBar(modifier, prominent)
        AwaraStyle.Apple -> AppleIndeterminateProgressBar(modifier)
    }
}

@Composable
private fun MaterialProgressBar(
    progress: () -> Float,
    modifier: Modifier,
    prominent: Boolean,
    paused: Boolean,
) {
    val colors = Awara.colors
    val reduced = Awara.motion.reduced
    val activeColor by
        animateColorAsState(
            targetValue = if (paused) colors.labelSecondary else colors.accent,
            animationSpec = Awara.motion.fade.spec(),
            label = "material_progress_active",
        )
    val clampedProgress = { progress().coerceIn(0f, 1f) }

    if (prominent) {
        val strokePx = with(LocalDensity.current) { PROGRESS_STROKE_WIDTH.toPx() }
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
        val flatten = paused || reduced
        LinearWavyProgressIndicator(
            progress = clampedProgress,
            modifier = modifier.fillMaxWidth().height(WAVY_CONTAINER_HEIGHT),
            color = activeColor,
            trackColor = colors.accentSoft,
            stroke = stroke,
            trackStroke = stroke,
            gapSize = PROGRESS_GAP_SIZE,
            stopSize = PROGRESS_STOP_SIZE,
            amplitude = { value ->
                if (flatten) 0f else WavyProgressIndicatorDefaults.indicatorAmplitude(value)
            },
            wavelength = PROGRESS_WAVE_LENGTH,
            waveSpeed = if (flatten) 0.dp else PROGRESS_WAVE_LENGTH,
        )
    } else {
        FlatLinearProgress(
            progress = clampedProgress,
            activeColor = activeColor,
            trackColor = colors.fill,
            modifier = modifier,
        )
    }
}

@Composable
private fun MaterialIndeterminateProgressBar(modifier: Modifier, prominent: Boolean) {
    val colors = Awara.colors
    val reduced = Awara.motion.reduced
    if (reduced) {
        ReducedMotionIndeterminateBar(
            activeColor = colors.accent,
            trackColor = if (prominent) colors.accentSoft else colors.fill,
            modifier = modifier,
        )
        return
    }
    if (prominent) {
        val strokePx = with(LocalDensity.current) { PROGRESS_STROKE_WIDTH.toPx() }
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
        LinearWavyProgressIndicator(
            modifier = modifier.fillMaxWidth().height(WAVY_CONTAINER_HEIGHT),
            color = colors.accent,
            trackColor = colors.accentSoft,
            stroke = stroke,
            trackStroke = stroke,
            gapSize = PROGRESS_GAP_SIZE,
            wavelength = PROGRESS_WAVE_LENGTH,
            waveSpeed = PROGRESS_WAVE_LENGTH,
        )
    } else {
        LinearProgressIndicator(
            modifier = modifier.fillMaxWidth().height(PROGRESS_STROKE_WIDTH),
            color = colors.accent,
            trackColor = colors.fill,
            strokeCap = StrokeCap.Round,
            gapSize = PROGRESS_GAP_SIZE,
        )
    }
}

@Composable
private fun AppleProgressBar(
    progress: () -> Float,
    modifier: Modifier,
    paused: Boolean,
) {
    val colors = Awara.colors
    val activeColor by
        animateColorAsState(
            targetValue = if (paused) colors.labelSecondary else colors.accent,
            animationSpec = Awara.motion.fade.spec(),
            label = "apple_progress_active",
        )
    FlatLinearProgress(
        progress = { progress().coerceIn(0f, 1f) },
        activeColor = activeColor,
        trackColor = colors.fillTertiary,
        modifier = modifier,
    )
}

@Composable
private fun AppleIndeterminateProgressBar(modifier: Modifier) {
    val colors = Awara.colors
    ReducedMotionIndeterminateBar(
        activeColor = colors.accent,
        trackColor = colors.fillTertiary,
        modifier = modifier,
    )
}

@Composable
private fun FlatLinearProgress(
    progress: () -> Float,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier,
) {
    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(PROGRESS_STROKE_WIDTH)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(progress().coerceIn(0f, 1f), 0f..1f)
                }
    ) {
        val radius = CornerRadius(size.height / 2f)
        drawRoundRect(color = trackColor, size = size, cornerRadius = radius)
        val fillWidth = size.width * progress().coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset.Zero,
                size = Size(fillWidth, size.height),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
private fun ReducedMotionIndeterminateBar(
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier,
) {
    val barAlpha = rememberBreathingAlphaState()
    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(PROGRESS_STROKE_WIDTH)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
                .graphicsLayer { alpha = barAlpha.value }
    ) {
        val radius = CornerRadius(size.height / 2f)
        drawRoundRect(color = trackColor, size = size, cornerRadius = radius)
        drawRoundRect(
            color = activeColor.copy(alpha = 0.65f),
            size = size,
            cornerRadius = radius,
        )
    }
}
