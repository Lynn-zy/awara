package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

private val CHIP_TOUCH_MIN_SIZE = 48.dp
private val CHIP_VISUAL_HEIGHT = 32.dp
private val CHIP_BADGE_HEIGHT = 18.dp

/**
 * 筛选条目芯片（用于工具行排序/筛选、抽屉年份/月份/标签筛选等）。
 *
 * 视觉高度 32dp，外层触控命中区补足至不小于 48dp。
 *
 * @param label 文案
 * @param selected 是否选中
 * @param onClick 点击回调
 * @param leadingIcon 可选前置图标
 * @param trailingIcon 可选后置图标（如下拉箭头、删除叉）
 * @param count 可选已选数量徽标，大于 0 时显示
 * @param enabled 是否可点
 * @param role 无障碍语义角色：筛选切换项使用默认 [Role.Checkbox]，打开排序/筛选菜单或删除标签等动作项传入 [Role.Button]
 * @param contentDescription 可选自定义读屏名称；传入后由外层统一播报并隐藏内部拆分文案，避免重复朗读
 */
@Composable
fun AwaraFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    count: Int? = null,
    enabled: Boolean = true,
    role: Role = Role.Checkbox,
    contentDescription: String? = null,
) {
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialFilterChip(
                label,
                selected,
                onClick,
                modifier,
                leadingIcon,
                trailingIcon,
                count,
                enabled,
                role,
                contentDescription,
                fillWidth = false,
                horizontalPadding = 14.dp,
            )
        AwaraStyle.Apple ->
            AppleFilterChip(
                label,
                selected,
                onClick,
                modifier,
                leadingIcon,
                trailingIcon,
                count,
                enabled,
                role,
                contentDescription,
                fillWidth = false,
                horizontalPadding = 12.dp,
            )
    }
}

/**
 * 固定列宽网格专用的紧凑选择胶囊（如筛选抽屉 6 列月份网格）。
 *
 * 复用 [AwaraFilterChip] 的双风格圆角、字阶、按压反馈与 48dp 触控高度，内部文字单行居中且
 * 水平内边距收紧至 2dp；禁用态仅弱化文字颜色、保留胶囊底色，与两版设计原型一致。
 *
 * @param label 文案
 * @param selected 是否选中
 * @param onClick 点击回调
 * @param enabled 是否可点
 * @param modifier 外部布局修饰符（通常为 `Modifier.weight(1f)`）
 */
@Composable
fun AwaraCompactChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialFilterChip(
                label = label,
                selected = selected,
                onClick = onClick,
                modifier = modifier,
                leadingIcon = null,
                trailingIcon = null,
                count = null,
                enabled = enabled,
                role = Role.Checkbox,
                contentDescription = null,
                fillWidth = true,
                horizontalPadding = 2.dp,
            )
        AwaraStyle.Apple ->
            AppleFilterChip(
                label = label,
                selected = selected,
                onClick = onClick,
                modifier = modifier,
                leadingIcon = null,
                trailingIcon = null,
                count = null,
                enabled = enabled,
                role = Role.Checkbox,
                contentDescription = null,
                fillWidth = true,
                horizontalPadding = 2.dp,
            )
    }
}

@Composable
private fun MaterialFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
    count: Int?,
    enabled: Boolean,
    role: Role,
    contentDescription: String?,
    fillWidth: Boolean,
    horizontalPadding: Dp,
) {
    val colors = Awara.colors
    val dimWholeContainerWhenDisabled = !fillWidth
    val containerColor by
        animateColorAsState(
            targetValue = if (selected) colors.accentSoft else colors.fillSecondary,
            animationSpec = Awara.motion.fade.spec(),
            label = "material_chip_bg",
        )
    val contentColor by
        animateColorAsState(
            targetValue =
                when {
                    !enabled && !dimWholeContainerWhenDisabled ->
                        colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
                    selected -> colors.onAccentSoft
                    else -> colors.labelSecondary
                },
            animationSpec = Awara.motion.fade.spec(),
            label = "material_chip_fg",
        )
    FilterChipFrame(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        count = count,
        enabled = enabled,
        role = role,
        contentDescription = contentDescription,
        shape = CircleShape,
        containerColor = containerColor,
        contentColor = contentColor,
        textStyle =
            Awara.typography.subhead.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
        iconSize = 18.dp,
        horizontalPadding = horizontalPadding,
        fillWidth = fillWidth,
        dimWholeContainerWhenDisabled = dimWholeContainerWhenDisabled,
        useRipple = true,
        badgeUsesBrandFont = true,
    )
}

@Composable
private fun AppleFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
    count: Int?,
    enabled: Boolean,
    role: Role,
    contentDescription: String?,
    fillWidth: Boolean,
    horizontalPadding: Dp,
) {
    val colors = Awara.colors
    val dimWholeContainerWhenDisabled = !fillWidth
    FilterChipFrame(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        count = count,
        enabled = enabled,
        role = role,
        contentDescription = contentDescription,
        shape = RoundedCornerShape(Awara.shapes.small),
        containerColor = if (selected) colors.accentSoft else colors.fillTertiary,
        contentColor =
            when {
                !enabled && !dimWholeContainerWhenDisabled -> colors.labelTertiary
                selected -> colors.onAccentSoft
                else -> colors.label
            },
        textStyle =
            Awara.typography.footnote.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
        iconSize = 16.dp,
        horizontalPadding = horizontalPadding,
        fillWidth = fillWidth,
        dimWholeContainerWhenDisabled = dimWholeContainerWhenDisabled,
        useRipple = false,
        badgeUsesBrandFont = false,
    )
}

@Composable
private fun FilterChipFrame(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
    count: Int?,
    enabled: Boolean,
    role: Role,
    contentDescription: String?,
    shape: Shape,
    containerColor: Color,
    contentColor: Color,
    textStyle: TextStyle,
    iconSize: Dp,
    horizontalPadding: Dp,
    fillWidth: Boolean,
    dimWholeContainerWhenDisabled: Boolean,
    useRipple: Boolean,
    badgeUsesBrandFont: Boolean,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val actionModifier =
        if (role == Role.Checkbox) {
            Modifier.toggleable(
                value = selected,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { onClick() },
            )
        } else {
            Modifier.clickable(
                enabled = enabled,
                role = role,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
        }

    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = CHIP_TOUCH_MIN_SIZE, minHeight = CHIP_TOUCH_MIN_SIZE)
                .alpha(if (enabled || !dimWholeContainerWhenDisabled) 1f else DISABLED_CONTENT_ALPHA)
                .then(
                    if (contentDescription != null) {
                        Modifier.semantics(mergeDescendants = true) {
                            this.contentDescription = contentDescription
                        }
                    } else {
                        Modifier
                    }
                )
                .then(actionModifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                // 置于横向滚动容器（无界宽度）时给内层加固有宽度，避免带 weight 的文案被测成 0 宽
                (if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max))
                    .height(CHIP_VISUAL_HEIGHT)
                    .then(
                        if (contentDescription != null) {
                            Modifier.clearAndSetSemantics {}
                        } else {
                            Modifier
                        }
                    )
                    .awaraPressScale(pressed && enabled, Awara.press.controlScale)
                    .clip(shape)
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
                    )
                    .padding(horizontal = horizontalPadding),
            horizontalArrangement =
                if (fillWidth) Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                else Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize),
                        tint = contentColor,
                    )
                }
                AwaraText(
                    text = label,
                    modifier = Modifier.weight(1f, fill = false),
                    style = textStyle,
                    maxLines = 1,
                )
                if (count != null && count > 0) {
                    Box(
                        modifier =
                            Modifier.defaultMinSize(minWidth = CHIP_BADGE_HEIGHT)
                                .height(CHIP_BADGE_HEIGHT)
                                .clip(CircleShape)
                                .background(colors.accentFill)
                                .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AwaraText(
                            text = count.toString(),
                            style =
                                Awara.typography.caption2.copy(
                                    fontFamily =
                                        if (badgeUsesBrandFont) AwaraFonts.Brand
                                        else Awara.typography.caption2.fontFamily,
                                    fontWeight =
                                        if (badgeUsesBrandFont) FontWeight.Bold
                                        else FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                            color = colors.onAccent,
                            maxLines = 1,
                        )
                    }
                }
                if (trailingIcon != null) {
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize),
                        tint = contentColor,
                    )
                }
            }
        }
    }
}
