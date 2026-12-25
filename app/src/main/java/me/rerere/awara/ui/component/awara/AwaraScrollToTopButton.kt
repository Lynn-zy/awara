package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

internal const val SCROLL_TO_TOP_VISUAL_TEST_TAG = "awara_scroll_to_top_visual"

private val TOP_FAB_TOUCH_SIZE = 48.dp
private val MATERIAL_TOP_FAB_SIZE = 44.dp
private val APPLE_TOP_FAB_SIZE = 46.dp
private val TOP_FAB_ICON_SIZE = 22.dp
private const val SCROLL_TO_TOP_ENTER_SCALE_START = 0.90f
private const val FLOAT_PROGRESS_THRESHOLD = 0.004f

/**
 * 列表右下角回顶悬浮按钮（瀑布模式或单页分页列表使用）。
 *
 * 使用单个持久弹簧驱动出现与消失过渡，连续触发显隐时从当前位置与速度平滑掉头；
 * 减少动态效果时仅做淡入淡出、不做缩放。退场开始后立即不再拦截点击，完全隐藏后不占尺寸。
 *
 * @param visible 是否显示按钮，由外部根据滚动位置决定
 * @param onClick 点击回到顶部回调
 */
@Composable
fun AwaraScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val floatingClearance = LocalAwaraFloatingBarClearance.current
    DisposableEffect(floatingClearance) {
        floatingClearance?.enterTransient()
        onDispose { floatingClearance?.exitTransient() }
    }

    var isRendered by remember { mutableStateOf(visible) }
    if (visible) isRendered = true

    val progress = remember { Animatable(if (visible) 1f else 0f, FLOAT_PROGRESS_THRESHOLD) }
    val motion = Awara.motion
    val reduced = motion.reduced
    val enterSpec =
        remember(motion.popup, motion.fade, reduced) {
            if (reduced) motion.fade.spec(FLOAT_PROGRESS_THRESHOLD)
            else motion.popup.spec(FLOAT_PROGRESS_THRESHOLD)
        }
    val exitSpec =
        remember(motion.popupOut, motion.fade, reduced) {
            if (reduced) motion.fade.spec(FLOAT_PROGRESS_THRESHOLD)
            else motion.popupOut.spec(FLOAT_PROGRESS_THRESHOLD)
        }

    LaunchedEffect(visible, enterSpec, exitSpec) {
        progress.animateTo(
            targetValue = if (visible) 1f else 0f,
            animationSpec = if (visible) enterSpec else exitSpec,
        )
        if (!visible) isRendered = false
    }

    if (!isRendered) return

    val colors = Awara.colors
    val shapes = Awara.shapes
    val style = Awara.style
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val description = stringResource(R.string.feed_scroll_to_top)

    val visualSize =
        when (style) {
            AwaraStyle.Material3 -> MATERIAL_TOP_FAB_SIZE
            AwaraStyle.Apple -> APPLE_TOP_FAB_SIZE
        }
    val targetCorner =
        when (style) {
            AwaraStyle.Material3 ->
                if (pressed && visible && !reduced) shapes.small else shapes.large
            AwaraStyle.Apple -> APPLE_TOP_FAB_SIZE / 2
        }
    val cornerRadius by
        animateDpAsState(
            targetValue = targetCorner,
            animationSpec = Awara.motion.control.spec(),
            label = "scroll_to_top_corner",
        )
    val shape =
        when (style) {
            AwaraStyle.Material3 -> RoundedCornerShape(cornerRadius)
            AwaraStyle.Apple -> CircleShape
        }
    val containerColor =
        when (style) {
            AwaraStyle.Material3 -> colors.accentContainer
            AwaraStyle.Apple -> colors.elevated
        }
    val contentColor =
        when (style) {
            AwaraStyle.Material3 -> colors.onAccentContainer
            AwaraStyle.Apple -> colors.label
        }
    val useRipple =
        when (style) {
            AwaraStyle.Material3 -> true
            AwaraStyle.Apple -> false
        }

    Box(
        modifier =
            modifier
                .size(TOP_FAB_TOUCH_SIZE)
                .then(
                    if (visible) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    }
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.size(visualSize)
                    .awaraPressScale(pressed && visible, Awara.press.iconScale)
                    .overlayCard(
                        shape = shape,
                        elevation = 6.dp,
                        opacity = { progress.value.coerceIn(0f, 1f) },
                    ) {
                        val transitionScale =
                            if (reduced) 1f
                            else
                                SCROLL_TO_TOP_ENTER_SCALE_START +
                                    (1f - SCROLL_TO_TOP_ENTER_SCALE_START) * progress.value
                        scaleX = transitionScale
                        scaleY = transitionScale
                    }
                    .testTag(SCROLL_TO_TOP_VISUAL_TEST_TAG)
                    .background(containerColor)
                    .then(
                        if (useRipple) {
                            Modifier.indication(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true, color = contentColor),
                            )
                        } else {
                            Modifier
                        }
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Awara.icons.scrollToTop,
                contentDescription = if (visible) description else null,
                modifier = Modifier.size(TOP_FAB_ICON_SIZE),
                tint = contentColor,
            )
        }
    }
}
