package me.rerere.awara.ui.component.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraOnMediaIcon
import me.rerere.awara.ui.component.awara.AwaraOnMediaPill
import me.rerere.awara.ui.component.awara.AwaraOnMediaText
import me.rerere.awara.ui.style.Awara

/** 双击快进、快退的提示一共显示多久（毫秒），接着点同一侧会重新计时 */
internal const val DOUBLE_TAP_SEEK_HOLD_MS = 600L

/** 一侧亮起的半个椭圆占画面多宽 */
private const val GLOW_WIDTH_RATIO = 0.42f

/** 提示在这个进度时完全显示出来，接着连点时从这里重新开始，不会闪一下 */
private const val FULLY_SHOWN = 0.15f

/** 提示从这个进度开始淡出 */
private const val STARTS_FADING = 0.7f

/**
 * 双击快进、快退的提示。
 *
 * @property anchorPositionMs 连着点的第一下时放到哪里
 * @property effectiveDeltaSeconds 一共跳了几秒，到头以后不再增加
 * @property targetPositionMs 跳到哪里
 * @property pulseVersion 每点一下加一
 */
internal data class DoubleTapSeekFeedback(
    val zone: PlayerDoubleTapZone,
    val anchorPositionMs: Long,
    val effectiveDeltaSeconds: Int,
    val targetPositionMs: Long,
    val pulseVersion: Int,
)

/** 点的那一侧亮一下，写跳了几秒、跳到了哪里。 */
@Composable
internal fun PlayerDoubleTapSeekFeedback(
    feedback: DoubleTapSeekFeedback,
    modifier: Modifier = Modifier,
) {
    val isRewind = feedback.zone == PlayerDoubleTapZone.LEFT
    val progress = remember(isRewind) { Animatable(0f) }
    LaunchedEffect(feedback.pulseVersion, isRewind) {
        progress.snapTo(progress.value.coerceAtMost(FULLY_SHOWN))
        progress.animateTo(1f, tween(DOUBLE_TAP_SEEK_HOLD_MS.toInt(), easing = LinearEasing))
    }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer { alpha = shownAlpha(progress.value) }
                .drawBehind {
                    val radiusX = size.width * GLOW_WIDTH_RATIO
                    val radiusY = size.height * 0.75f
                    drawOval(
                        color = Color.White,
                        topLeft =
                            Offset(
                                x = (if (isRewind) 0f else size.width) - radiusX,
                                y = center.y - radiusY,
                            ),
                        size = Size(radiusX * 2, radiusY * 2),
                        alpha = lerp(0.14f, 0.08f, progress.value),
                    )
                }
                .testTag("player_double_tap_seek_feedback")
    ) {
        Box(
            modifier =
                Modifier.align(
                        if (isRewind) AbsoluteAlignment.CenterLeft
                        else AbsoluteAlignment.CenterRight
                    )
                    .fillMaxHeight()
                    .fillMaxWidth(GLOW_WIDTH_RATIO),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                AwaraOnMediaPill {
                    if (isRewind) AwaraOnMediaIcon(Awara.icons.rewindFilled)
                    AwaraOnMediaText(
                        stringResource(R.string.player_seconds, feedback.effectiveDeltaSeconds)
                    )
                    if (!isRewind) AwaraOnMediaIcon(Awara.icons.fastForwardFilled)
                }
                AwaraOnMediaText(
                    text = formatTime(feedback.targetPositionMs),
                    modifier = Modifier.testTag("player_double_tap_seek_time"),
                    hasShadow = true,
                )
            }
        }
    }
}

private fun shownAlpha(progress: Float): Float =
    when {
        progress < FULLY_SHOWN -> progress / FULLY_SHOWN
        progress > STARTS_FADING -> (1f - progress) / (1f - STARTS_FADING)
        else -> 1f
    }
