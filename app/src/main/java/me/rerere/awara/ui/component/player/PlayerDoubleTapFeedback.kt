package me.rerere.awara.ui.component.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.takeOrElse
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara

/** 双击快进、快退的提示一共显示多久（毫秒），接着点同一侧会重新计时 */
internal const val DOUBLE_TAP_SEEK_HOLD_MS = 600L
private const val FADE_IN_MS = 90
private const val FADE_OUT_MS = 180

/** 一侧亮起的半个椭圆占画面多宽、比画面高多少 */
private const val ELLIPSE_WIDTH_RATIO = 0.30f
private const val ELLIPSE_HEIGHT_RATIO = 1.75f
private const val ELLIPSE_ALPHA = 0.10f

private const val GLOW_PEAK_ALPHA = 0.20f
private const val GLOW_SPREAD = 0.25f

/** 三个箭头轮流亮一遍的时间（毫秒） */
private const val CHEVRON_CYCLE_MS = 660

/**
 * 双击快进、快退的提示。
 *
 * @property anchorPositionMs 连着点的第一下时放到哪里
 * @property effectiveDeltaSeconds 一共跳了几秒，到头以后不再增加
 * @property targetPositionMs 跳到哪里
 * @property tapOffset 点在画面哪里，白光从这里漾开；没有落点时从椭圆中间
 * @property pulseVersion 每点一下加一
 */
internal data class DoubleTapSeekFeedback(
    val zone: PlayerDoubleTapZone,
    val anchorPositionMs: Long,
    val effectiveDeltaSeconds: Int,
    val targetPositionMs: Long,
    val tapOffset: Offset,
    val pulseVersion: Int,
)

/** 点的那一侧亮起半个淡白的椭圆，从点的地方漾开一圈光，写跳了几秒、跳到了哪里。 */
@Composable
internal fun PlayerDoubleTapSeekFeedback(
    feedback: DoubleTapSeekFeedback,
    modifier: Modifier = Modifier,
) {
    val isRewind = feedback.zone == PlayerDoubleTapZone.LEFT
    val reduced = Awara.motion.reduced
    val shownAlpha = remember { Animatable(0f) }
    val glowProgress = remember { Animatable(0f) }
    val contentScale = remember { Animatable(1f) }

    LaunchedEffect(feedback.pulseVersion) {
        // 接着连点时已经亮着，不从头淡入，免得闪
        if (shownAlpha.value < 0.99f) {
            shownAlpha.snapTo(0.45f)
            shownAlpha.animateTo(1f, tween(FADE_IN_MS))
        }
        delay(DOUBLE_TAP_SEEK_HOLD_MS - FADE_IN_MS - FADE_OUT_MS)
        shownAlpha.animateTo(0f, tween(FADE_OUT_MS))
    }
    LaunchedEffect(feedback.pulseVersion) {
        glowProgress.snapTo(0f)
        glowProgress.animateTo(1f, tween(TAP_GLOW_DURATION_MS, easing = LinearEasing))
    }
    LaunchedEffect(feedback.pulseVersion) {
        if (reduced) return@LaunchedEffect
        contentScale.snapTo(0.9f)
        contentScale.animateTo(1f, tween(durationMillis = 160))
    }

    // 椭圆比画面高，不裁掉会盖住半屏播放器下面的内容
    Box(modifier.fillMaxSize().clipToBounds().testTag("player_double_tap_seek_feedback")) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = shownAlpha.value }) {
            drawSideGlow(isRewind, feedback.tapOffset, glowProgress.value, isStill = reduced)
        }
        Box(
            modifier =
                Modifier.align(
                        if (isRewind) AbsoluteAlignment.CenterLeft
                        else AbsoluteAlignment.CenterRight
                    )
                    .fillMaxHeight()
                    // 椭圆靠里的一边越来越窄，字要往屏幕边上让一点才显得居中
                    .fillMaxWidth(ELLIPSE_WIDTH_RATIO * 0.92f),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier =
                    Modifier.graphicsLayer {
                        scaleX = contentScale.value
                        scaleY = contentScale.value
                        alpha = shownAlpha.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                SeekChevrons(isRewind)
                AwaraText(
                    text =
                        stringResource(
                            if (isRewind) R.string.player_double_tap_rewind
                            else R.string.player_double_tap_forward,
                            feedback.effectiveDeltaSeconds,
                        ),
                    style =
                        Awara.typography.headline.copy(
                            fontFeatureSettings = "tnum",
                            shadow = TextShadow,
                        ),
                    color = AwaraOnMediaDefaults.ContentColor,
                    maxLines = 1,
                )
                AwaraText(
                    text = formatTime(feedback.targetPositionMs),
                    modifier = Modifier.testTag("player_double_tap_seek_time"),
                    style =
                        Awara.typography.caption.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                            shadow = TextShadow,
                        ),
                    color = AwaraOnMediaDefaults.ContentColor.copy(alpha = 0.9f),
                    maxLines = 1,
                )
            }
        }
    }
}

private val TextShadow =
    Shadow(Color.Black.copy(alpha = 0.45f), offset = Offset(0f, 1.5f), blurRadius = 8f)

private fun DrawScope.drawSideGlow(
    isRewind: Boolean,
    tapOffset: Offset,
    glowProgress: Float,
    isStill: Boolean,
) {
    val radiusX = size.width * ELLIPSE_WIDTH_RATIO
    val radiusY = size.height / 2 * ELLIPSE_HEIGHT_RATIO
    if (radiusX <= 0f || radiusY <= 0f) return
    val edge = Offset(x = if (isRewind) 0f else size.width, y = center.y)
    val ellipse =
        Path().apply {
            addOval(
                Rect(
                    left = edge.x - radiusX,
                    top = edge.y - radiusY,
                    right = edge.x + radiusX,
                    bottom = edge.y + radiusY,
                )
            )
        }
    clipPath(ellipse) {
        withTransform({
            translate(edge.x, edge.y)
            scale(radiusX, radiusY, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush =
                    Brush.radialGradient(
                        0f to Color.White.copy(alpha = ELLIPSE_ALPHA * 1.05f),
                        0.55f to Color.White.copy(alpha = ELLIPSE_ALPHA * 0.88f),
                        1f to Color.Transparent,
                        center = Offset.Zero,
                        radius = 1f,
                    ),
                radius = 1f,
                center = Offset.Zero,
            )
        }
        drawTapGlow(
            progress = glowProgress,
            center =
                tapOffset.takeOrElse {
                    edge.copy(x = edge.x + radiusX * if (isRewind) 0.46f else -0.46f)
                },
            peakAlpha = GLOW_PEAK_ALPHA,
            spread = GLOW_SPREAD,
            isStill = isStill,
        )
    }
}

/** 朝跳转方向轮流亮起的三个箭头。减少动态效果时不闪。 */
@Composable
private fun SeekChevrons(isRewind: Boolean) {
    val reduced = Awara.motion.reduced
    val cycle by
        rememberInfiniteTransition(label = "seek_chevrons")
            .animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        tween(CHEVRON_CYCLE_MS, easing = LinearEasing),
                        RepeatMode.Restart,
                    ),
                label = "seek_chevron_cycle",
            )
    Canvas(Modifier.size(44.dp, 20.dp)) {
        val tip = 3.5.dp.toPx() * if (isRewind) -1f else 1f
        val halfHeight = 5.5.dp.toPx()
        repeat(3) { index ->
            val order = if (isRewind) 2 - index else index
            val phase = ((cycle - order * 0.18f) % 1f + 1f) % 1f
            val glow = if (phase < 0.45f) sin(phase / 0.45f * PI).toFloat() else 0f
            val alpha = if (reduced) 0.9f else 0.35f + 0.65f * glow
            val x = center.x + (index - 1) * 11.dp.toPx()
            val chevron =
                Path().apply {
                    moveTo(x - tip, center.y - halfHeight)
                    lineTo(x + tip, center.y)
                    lineTo(x - tip, center.y + halfHeight)
                }
            translate(top = 1.dp.toPx()) {
                drawPath(chevron, Color.Black, alpha = alpha * 0.3f, style = roundStroke(3.2.dp.toPx()))
            }
            drawPath(
                path = chevron,
                color = AwaraOnMediaDefaults.ContentColor,
                alpha = alpha,
                style = roundStroke(2.4.dp.toPx()),
            )
        }
    }
}

private fun roundStroke(width: Float) =
    Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
