package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val MATERIAL_CHECKBOX_SIZE = 20.dp
private val MATERIAL_CHECKBOX_COMPACT_SIZE = 18.dp
private val MATERIAL_CHECKBOX_STROKE = 2.dp
private val APPLE_CHECKBOX_SIZE = 24.dp
private val APPLE_CHECKBOX_COMPACT_SIZE = 20.dp
private val APPLE_CHECKBOX_STROKE = 1.5.dp
private val CHECKBOX_ROW_MIN_HEIGHT = 48.dp
private const val CHECKBOX_BOUNCE_START_SCALE = 0.80f

/**
 * 复选框视觉指示器：Material 3 画成 4dp 圆角方框，Apple 画成圆形勾选圈。
 *
 * 状态切换时以 `control` 弹簧轻微弹回（减少动态效果时关闭缩放），颜色切换以 `fade` 过渡且永不过冲。
 * 点击事件与无障碍 `Role.Checkbox` 语义由外层整行承担，避免读屏拆成两个控件。
 *
 * @param checked 当前是否勾选
 * @param enabled 是否可交互
 * @param compact 紧凑尺寸（用于弹窗内联复选项）
 */
@Composable
fun AwaraCheckbox(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val motion = Awara.motion
    val isMaterial = Awara.style == AwaraStyle.Material3

    val size =
        when {
            isMaterial && compact -> MATERIAL_CHECKBOX_COMPACT_SIZE
            isMaterial -> MATERIAL_CHECKBOX_SIZE
            compact -> APPLE_CHECKBOX_COMPACT_SIZE
            else -> APPLE_CHECKBOX_SIZE
        }
    val iconSize = if (compact) 13.dp else 15.dp
    val strokeWidth = if (isMaterial) MATERIAL_CHECKBOX_STROKE else APPLE_CHECKBOX_STROKE
    val shape = if (isMaterial) RoundedCornerShape(shapes.extraSmall) else CircleShape

    val containerColor by
        animateColorAsState(
            targetValue = if (checked) colors.accentFill else colors.accentFill.faded(),
            animationSpec = motion.fade.spec(),
            label = "awara_checkbox_bg",
        )
    val uncheckedBorder = if (isMaterial) colors.labelSecondary else colors.outline
    val borderColor by
        animateColorAsState(
            targetValue = if (checked) uncheckedBorder.faded() else uncheckedBorder,
            animationSpec = motion.fade.spec(),
            label = "awara_checkbox_border",
        )
    val checkTint by
        animateColorAsState(
            targetValue = if (checked) colors.onAccent else colors.onAccent.faded(),
            animationSpec = motion.fade.spec(),
            label = "awara_checkbox_tint",
        )

    val scale = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    val controlSpec = motion.control.spec<Float>()
    LaunchedEffect(checked, motion.reduced) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (motion.reduced) {
            scale.snapTo(1f)
        } else {
            scale.snapTo(CHECKBOX_BOUNCE_START_SCALE)
            scale.animateTo(1f, animationSpec = controlSpec)
        }
    }

    Box(
        modifier =
            modifier
                .size(size)
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .clip(shape)
                .background(containerColor)
                .border(strokeWidth, borderColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Awara.icons.check,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = checkTint,
        )
    }
}

/**
 * 带文案的单行复选项（用于弹窗内的勾选项、协议确认等），整行可点且高度不小于 48dp。
 *
 * 切换时自动按震动规范触发开/关震动。
 *
 * @param checked 当前是否勾选
 * @param label 右侧说明文案
 * @param onCheckedChange 切换勾选状态回调
 * @param enabled 是否可交互
 */
@Composable
fun AwaraCheckboxRow(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = CHECKBOX_ROW_MIN_HEIGHT)
                .clip(RoundedCornerShape(Awara.shapes.small))
                .applePressOverlay(active = !isMaterial && enabled && pressed)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = if (isMaterial) ripple(bounded = true, color = colors.label) else null,
                    onValueChange = { next ->
                        haptics.performToggle(next)
                        onCheckedChange(next)
                    },
                )
                .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isMaterial) 10.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraCheckbox(checked = checked, enabled = enabled, compact = true)
        AwaraText(
            text = label,
            style = if (isMaterial) Awara.typography.subhead else Awara.typography.footnote,
            color = colors.label,
            modifier = Modifier.weight(1f).alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA),
        )
    }
}
