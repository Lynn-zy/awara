package me.rerere.awara.ui.component.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.component.awara.AwaraOnMediaIcon
import me.rerere.awara.ui.component.awara.AwaraOnMediaPill
import me.rerere.awara.ui.component.awara.AwaraOnMediaText
import me.rerere.awara.ui.style.Awara

/** 长按倍速的提示离顶边多远。这时顶栏收起来了，贴着顶边少挡画面 */
internal val PLAYER_SPEED_FEEDBACK_TOP_PADDING_HALF = 12.dp
internal val PLAYER_SPEED_FEEDBACK_TOP_PADDING_FULLSCREEN = 18.dp

/** 全屏时亮度、音量竖条离左右边至少多远 */
private val LEVEL_BAR_EDGE_PADDING = 32.dp

/** 竖条最长多少，画面矮的时候跟着缩短 */
private val LEVEL_BAR_MAX_LENGTH = 112.dp

/** 三个箭头轮流亮一遍的时间（毫秒） */
private const val CHEVRON_CYCLE_MS = 900

/**
 * 手指正在调的东西现在是多少：亮度、音量，或者长按的临时倍速。
 *
 * 全屏时亮度、音量是竖条，放在手指对面那一侧，免得被手挡住；半屏是居中的横条。
 */
@Composable
internal fun PlayerGestureFeedback(
    feedback: PlayerControlFeedback,
    fullscreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val value = feedback.value?.takeIf { it.isFinite() }
    val unavailable = stringResource(R.string.player_gesture_unavailable)
    val tag = Modifier.testTag("player_control_feedback")
    BoxWithConstraints(modifier.fillMaxSize().testTag("player_control_feedback_area")) {
        val levelBarLength = (maxHeight - 72.dp).coerceIn(0.dp, LEVEL_BAR_MAX_LENGTH)
        when {
            feedback.kind == PlayerControlKind.Speed ->
                AwaraOnMediaPill(
                    Modifier.align(Alignment.TopCenter)
                        .padding(
                            top =
                                if (fullscreen) PLAYER_SPEED_FEEDBACK_TOP_PADDING_FULLSCREEN
                                else PLAYER_SPEED_FEEDBACK_TOP_PADDING_HALF
                        )
                        .then(tag)
                ) {
                    if (value != null) SpeedChevrons()
                    AwaraOnMediaText(
                        value?.let { stringResource(R.string.player_gesture_speed, it) } ?: unavailable
                    )
                }
            value == null ->
                AwaraOnMediaPill(Modifier.align(Alignment.Center).then(tag)) {
                    LevelIcon(feedback.kind)
                    AwaraOnMediaText(unavailable)
                }
            fullscreen -> {
                val isBrightness = feedback.kind == PlayerControlKind.Brightness
                Column(
                    modifier =
                        Modifier.align(
                                if (isBrightness) AbsoluteAlignment.CenterRight
                                else AbsoluteAlignment.CenterLeft
                            )
                            .padding(horizontal = levelBarEdgePadding())
                            .then(tag)
                            .background(AwaraOnMediaDefaults.PillColor, CircleShape)
                            .width(44.dp)
                            .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LevelIcon(feedback.kind)
                    LevelBar(
                        value,
                        label = levelLabel(feedback.kind, value),
                        size = DpSize(4.dp, levelBarLength),
                    )
                }
            }
            else -> {
                val label = levelLabel(feedback.kind, value)
                AwaraOnMediaPill(Modifier.align(Alignment.Center).then(tag)) {
                    LevelIcon(feedback.kind)
                    LevelBar(value, label, size = DpSize(64.dp, 4.dp))
                    AwaraOnMediaText(label)
                }
            }
        }
    }
}

/** 横屏时侧面有挖孔就再往里让。两边让得一样多，左右还是对称的。 */
@Composable
private fun levelBarEdgePadding(): Dp {
    val cutout = WindowInsets.displayCutout
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val widest = maxOf(cutout.getLeft(density, direction), cutout.getRight(density, direction))
    return maxOf(LEVEL_BAR_EDGE_PADDING, with(density) { widest.toDp() } + 4.dp)
}

@Composable
private fun levelLabel(kind: PlayerControlKind, value: Float): String =
    stringResource(
        if (kind == PlayerControlKind.Brightness) R.string.player_gesture_brightness
        else R.string.player_gesture_volume,
        (value * 100).roundToInt(),
    )

@Composable
private fun LevelIcon(kind: PlayerControlKind) {
    AwaraOnMediaIcon(
        if (kind == PlayerControlKind.Brightness) Awara.icons.brightnessFilled
        else Awara.icons.volumeFilled
    )
}

/** 亮度、音量条，竖着从下往上涨，横着从左往右涨。 */
@Composable
private fun LevelBar(value: Float, label: String, size: DpSize) {
    val level = value.coerceIn(0f, 1f)
    val isVertical = size.height > size.width
    Box(
        modifier =
            Modifier.size(size)
                .clip(CircleShape)
                .background(AwaraOnMediaDefaults.TrackColor)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
                }
                .testTag("player_control_level")
    ) {
        Box(
            modifier =
                Modifier.align(
                        if (isVertical) Alignment.BottomCenter else AbsoluteAlignment.CenterLeft
                    )
                    .then(
                        if (isVertical) Modifier.fillMaxWidth().fillMaxHeight(level)
                        else Modifier.fillMaxHeight().fillMaxWidth(level)
                    )
                    .background(AwaraOnMediaDefaults.ContentColor)
        )
    }
}

/** 倍速提示前面轮流亮起的三个箭头。减少动态效果时不闪。 */
@Composable
private fun SpeedChevrons() {
    val reduced = Awara.motion.reduced
    val cycle by
        rememberInfiniteTransition(label = "speed_chevrons")
            .animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        tween(CHEVRON_CYCLE_MS, easing = LinearEasing),
                        RepeatMode.Restart,
                    ),
                label = "speed_chevron_cycle",
            )
    Canvas(Modifier.size(22.dp, 10.dp).testTag("player_speed_animated_chevrons")) {
        val arrowWidth = 6.dp.toPx()
        val step = (size.width - arrowWidth) / 2
        repeat(3) { index ->
            val left = step * index
            val phase = ((cycle - index / 6f) % 1f + 1f) % 1f
            val glow = if (phase < 0.8f) sin(phase / 0.8f * PI).toFloat() else 0f
            drawPath(
                path =
                    Path().apply {
                        moveTo(left, 0f)
                        lineTo(left + arrowWidth, center.y)
                        lineTo(left, size.height)
                        close()
                    },
                color = AwaraOnMediaDefaults.ContentColor,
                alpha = if (reduced) 0.9f else 0.3f + 0.7f * glow,
            )
        }
    }
}
