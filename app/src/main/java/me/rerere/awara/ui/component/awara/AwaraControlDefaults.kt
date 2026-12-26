package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import me.rerere.awara.ui.style.Awara

/** 禁用态通用透明度（Material 3 标准 38%）。 */
internal const val DISABLED_CONTENT_ALPHA = 0.38f

/** 禁用态柔和容器透明度（Material 3 标准 12%）。 */
internal const val DISABLED_CONTAINER_ALPHA = 0.12f

/**
 * 控件按下时的缩放反馈；开启「减少动态效果」时保持原尺寸不形变。
 *
 * 仅在图形层读取动画状态，避免按下过程中触发重新测量与布局。
 */
@Composable
internal fun Modifier.awaraPressScale(pressed: Boolean, targetScale: Float): Modifier {
    val reduced = Awara.motion.reduced
    val scale =
        animateFloatAsState(
            targetValue = if (pressed && !reduced) targetScale else 1f,
            animationSpec = Awara.motion.control.spec(0.001f),
            label = "awara_press_scale",
        )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** 底色褪到看不见时用它，不用 `Color.Transparent`：那是透明的黑，褪到一半会比背景还暗。 */
internal fun Color.faded(): Color = copy(alpha = 0f)

/**
 * Apple 风格整行/统计块按下时的高亮底色反馈：按下瞬间叠上按压底色，松手时柔和褪去。
 *
 * 仅在绘制阶段读取动画颜色，避免触发额外重组与重测。
 */
@Composable
internal fun Modifier.applePressOverlay(active: Boolean): Modifier {
    val pressed = Awara.colors.pressed
    val overlayColor by
        animateColorAsState(
            targetValue = if (active) pressed else pressed.faded(),
            animationSpec = if (active) snap() else Awara.motion.fade.spec(),
            label = "apple_press_overlay",
        )
    return drawBehind {
        if (overlayColor.alpha > 0f) drawRect(overlayColor)
    }
}

/** 开关拨动、标签勾选时轻震一下，[on] 是切换后的状态。 */
internal fun HapticFeedback.performToggle(on: Boolean) =
    performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

/**
 * 减少动态效果时加载指示与不确定进度条共用的柔和呼吸透明度状态。
 *
 * 返回 [State] 而非裸值，调用方仅在 `graphicsLayer` 或 `Canvas` 绘制阶段读取，不触发每帧重组。
 */
@Composable
internal fun rememberBreathingAlphaState(): State<Float> {
    val transition = rememberInfiniteTransition(label = "reduced_motion_breathe")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.55f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 1100),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "reduced_motion_breathe_alpha",
    )
}
