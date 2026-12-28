package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val LOADER_CONTAINER_SIZE = 48.dp
private val LOADER_INNER_SIZE = 38.dp
private val APPLE_SPINNER_SIZE = 24.dp

/**
 * 加载指示器。
 *
 * @param prominent 是否用于居中加载、下拉刷新等独立醒目场景（false 用于轻量局部场景）
 * @param progress 可选确定进度（0f..1f），如随下拉刷新手势驱动；为 null 时持续加载
 * @param color 画在视频画面上时传白色，不传就用当前风格的颜色；[prominent] 时不起作用
 */
@Composable
fun AwaraLoadingIndicator(
    modifier: Modifier = Modifier,
    prominent: Boolean = true,
    progress: (() -> Float)? = null,
    color: Color = Color.Unspecified,
) {
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialLoadingIndicator(modifier, prominent, progress, color)
        AwaraStyle.Apple -> AppleLoadingIndicator(modifier, prominent, progress, color)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MaterialLoadingIndicator(
    modifier: Modifier,
    prominent: Boolean,
    progress: (() -> Float)?,
    color: Color,
) {
    val colors = Awara.colors
    val reduced = Awara.motion.reduced

    if (progress != null) {
        // 减少动态效果时保持静态几何图形，不随手势进度变形或旋转（对齐 prototype/js/nav.js）
        val effectiveProgress: () -> Float =
            if (reduced) ({ 0f }) else ({ progress().coerceIn(0f, 1f) })
        if (prominent) {
            ContainedLoadingIndicator(
                progress = effectiveProgress,
                modifier = modifier.size(LOADER_CONTAINER_SIZE),
                containerColor = colors.accentContainer,
                indicatorColor = colors.onAccentContainer,
                containerShape = CircleShape,
            )
        } else {
            LoadingIndicator(
                progress = effectiveProgress,
                modifier = modifier.size(LOADER_CONTAINER_SIZE),
                color = color.takeOrElse { colors.accent },
            )
        }
        return
    }

    if (reduced) {
        val breatheAlpha = rememberBreathingAlphaState()
        if (prominent) {
            // 减少动态效果时仅内部图形柔和呼吸，外层圆形底板保持不透明稳定
            Box(
                modifier =
                    modifier
                        .size(LOADER_CONTAINER_SIZE)
                        .clip(CircleShape)
                        .background(colors.accentContainer),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator(
                    progress = { 0f },
                    modifier =
                        Modifier.size(LOADER_INNER_SIZE).graphicsLayer {
                            alpha = breatheAlpha.value
                        },
                    color = colors.onAccentContainer,
                )
            }
        } else {
            LoadingIndicator(
                progress = { 0f },
                modifier =
                    modifier.size(LOADER_CONTAINER_SIZE).graphicsLayer {
                        alpha = breatheAlpha.value
                    },
                color = color.takeOrElse { colors.accent },
            )
        }
        return
    }

    if (prominent) {
        ContainedLoadingIndicator(
            modifier = modifier.size(LOADER_CONTAINER_SIZE),
            containerColor = colors.accentContainer,
            indicatorColor = colors.onAccentContainer,
            containerShape = CircleShape,
        )
    } else {
        LoadingIndicator(
            modifier = modifier.size(LOADER_CONTAINER_SIZE),
            color = color.takeOrElse { colors.accent },
        )
    }
}

@Composable
private fun AppleLoadingIndicator(
    modifier: Modifier,
    prominent: Boolean,
    progress: (() -> Float)?,
    color: Color,
) {
    val colors = Awara.colors
    val reduced = Awara.motion.reduced
    val size = if (prominent) LOADER_CONTAINER_SIZE else APPLE_SPINNER_SIZE
    val angleState = if (progress == null && !reduced) rememberSpinnerAngleState() else null
    val breatheAlpha = if (reduced && progress == null) rememberBreathingAlphaState() else null

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(
            modifier =
                Modifier.size(APPLE_SPINNER_SIZE).graphicsLayer {
                    alpha = breatheAlpha?.value ?: 1f
                }
        ) {
            drawSpinnerRing(
                trackColor = colors.fillSecondary,
                arcColor = color.takeOrElse { colors.labelSecondary },
                strokeWidth = 2.5.dp,
                startAngle = angleState?.value ?: 0f,
                sweepAngle =
                    when {
                        progress == null -> 90f
                        reduced -> 270f
                        else -> progress().coerceIn(0f, 1f) * 300f
                    },
            )
        }
    }
}

/**
 * 画一圈底轨和从正上方起转过 [startAngle] 的一段弧。
 *
 * 描边整个收在画布以内：外面加了半透明时系统会按画布裁切，压着边画的描边会缺一截。
 */
internal fun DrawScope.drawSpinnerRing(
    trackColor: Color,
    arcColor: Color,
    strokeWidth: Dp,
    startAngle: Float,
    sweepAngle: Float,
) {
    val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
    inset(stroke.width / 2) {
        drawCircle(color = trackColor, style = stroke)
        rotate(degrees = startAngle - 90f) {
            drawArc(
                color = arcColor,
                startAngle = 0f,
                sweepAngle = sweepAngle,
                useCenter = false,
                style = stroke,
            )
        }
    }
}

@Composable
internal fun rememberSpinnerAngleState(): State<Float> {
    val transition = rememberInfiniteTransition(label = "apple_spinner")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing)
            ),
        label = "apple_spinner_angle",
    )
}
