package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraColors
import me.rerere.awara.ui.style.AwaraStyle

private val BUTTON_MIN_TOUCH_SIZE = 48.dp
private val MATERIAL_MEDIUM_HEIGHT = 36.dp
private val APPLE_MEDIUM_HEIGHT = 38.dp
private val BUTTON_ICON_SIZE = 18.dp

/** 按钮语义变体。 */
enum class AwaraButtonVariant {
    /** 主要操作（实心强调底）。 */
    Primary,

    /** 次要操作（柔和强调底）。 */
    Secondary,

    /** 中性辅助操作（中性浅灰底）。 */
    Subtle,

    /** 喜欢按钮：没喜欢时和 [Subtle] 一样，选中是浅粉底。 */
    Like,

    /** 轻量文字操作（透明底）。 */
    Text,

    /** 危险确认操作（透明底 + 红色文字）。 */
    Destructive,
}

/** 按钮尺寸档位。 */
enum class AwaraButtonSize {
    Small,
    Medium,
    Large,
}

/**
 * 通用按钮，支持默认、按下、选中、禁用状态；所有尺寸档位的触控命中区均不小于 48dp。
 *
 * @param text 按钮文案
 * @param onClick 点击回调
 * @param variant 按钮语义变体
 * @param size 视觉尺寸档位
 * @param icon 可选前置图标，从 [Awara.icons] 取
 * @param enabled 是否可点
 * @param selected 是否处于选中态（用于收藏、关注、播单等可切换按钮）
 */
@Composable
fun AwaraButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: AwaraButtonVariant = AwaraButtonVariant.Primary,
    size: AwaraButtonSize = AwaraButtonSize.Medium,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialButton(text, onClick, modifier, variant, size, icon, enabled, selected)
        AwaraStyle.Apple ->
            AppleButton(text, onClick, modifier, variant, size, icon, enabled, selected)
    }
}

/** 默认尺寸的 [AwaraButton] 还没到时的占位，大小和圆角都一样。 */
@Composable
internal fun AwaraButtonSkeleton(modifier: Modifier = Modifier) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    Box(modifier.height(BUTTON_MIN_TOUCH_SIZE), contentAlignment = Alignment.Center) {
        AwaraSkeleton(
            modifier =
                Modifier.fillMaxWidth()
                    .height(if (isMaterial) MATERIAL_MEDIUM_HEIGHT else APPLE_MEDIUM_HEIGHT),
            shape = if (isMaterial) CircleShape else RoundedCornerShape(Awara.shapes.medium),
        )
    }
}

@Composable
private fun MaterialButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    variant: AwaraButtonVariant,
    size: AwaraButtonSize,
    icon: ImageVector?,
    enabled: Boolean,
    selected: Boolean,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val reduced = Awara.motion.reduced
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val visualHeight: Dp
    val horizontalPadding: Dp
    val pressedCorner: Dp
    val textStyle =
        when (size) {
            AwaraButtonSize.Small -> {
                visualHeight = 32.dp
                horizontalPadding = 14.dp
                pressedCorner = shapes.small
                Awara.typography.caption
            }
            AwaraButtonSize.Medium -> {
                visualHeight = MATERIAL_MEDIUM_HEIGHT
                horizontalPadding =
                    if (variant == AwaraButtonVariant.Text || variant == AwaraButtonVariant.Destructive)
                        12.dp
                    else 16.dp
                pressedCorner = shapes.small
                Awara.typography.subhead
            }
            AwaraButtonSize.Large -> {
                visualHeight = 48.dp
                horizontalPadding = 24.dp
                pressedCorner = shapes.medium
                Awara.typography.subhead
            }
        }

    // 胶囊圆角取视觉高度的一半而非 50%，避免按压压方时弹簧回弹把圆角拉平为直角
    val restingCorner = visualHeight / 2
    val cornerRadius by
        animateDpAsState(
            targetValue = if (pressed && enabled && !reduced) pressedCorner else restingCorner,
            animationSpec = Awara.motion.control.spec(),
            label = "material_button_corner",
        )
    val (targetBg, targetFg) = resolveButtonColors(colors, variant, selected, enabled)
    val backgroundColor by
        animateColorAsState(
            targetValue = targetBg,
            animationSpec = Awara.motion.fade.spec(),
            label = "material_button_bg",
        )
    val contentColor by
        animateColorAsState(
            targetValue = targetFg,
            animationSpec = Awara.motion.fade.spec(),
            label = "material_button_fg",
        )
    val shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp))

    Box(
        modifier =
            modifier
                .width(IntrinsicSize.Max)
                .defaultMinSize(minWidth = BUTTON_MIN_TOUCH_SIZE, minHeight = BUTTON_MIN_TOUCH_SIZE)
                .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(visualHeight)
                    .awaraPressScale(pressed && enabled, Awara.press.controlScale)
                    .clip(shape)
                    .background(backgroundColor)
                    .indication(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = contentColor),
                    )
                    .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(BUTTON_ICON_SIZE),
                        tint = contentColor,
                    )
                }
                AwaraText(
                    text = text,
                    style = textStyle.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AppleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    variant: AwaraButtonVariant,
    size: AwaraButtonSize,
    icon: ImageVector?,
    enabled: Boolean,
    selected: Boolean,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val visualHeight =
        when (size) {
            AwaraButtonSize.Small -> 32.dp
            AwaraButtonSize.Medium -> APPLE_MEDIUM_HEIGHT
            AwaraButtonSize.Large -> 48.dp
        }
    val (bg, fg) = resolveButtonColors(colors, variant, selected, enabled)
    val isTextOnly =
        variant == AwaraButtonVariant.Text || variant == AwaraButtonVariant.Destructive
    val shape = RoundedCornerShape(if (size == AwaraButtonSize.Large) shapes.extraLarge else shapes.medium)

    Box(
        modifier =
            modifier
                .width(IntrinsicSize.Max)
                .defaultMinSize(minWidth = BUTTON_MIN_TOUCH_SIZE, minHeight = BUTTON_MIN_TOUCH_SIZE)
                .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(visualHeight)
                    .then(
                        if (isTextOnly) {
                            Modifier.alpha(if (pressed && enabled) Awara.press.dimAlpha else 1f)
                        } else {
                            Modifier.awaraPressScale(pressed && enabled, Awara.press.controlScale)
                        }
                    )
                    .clip(shape)
                    .background(bg)
                    .padding(horizontal = if (size == AwaraButtonSize.Large) 20.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(BUTTON_ICON_SIZE),
                        tint = fg,
                    )
                }
                AwaraText(
                    text = text,
                    style =
                        (if (size == AwaraButtonSize.Small) Awara.typography.caption
                            else Awara.typography.subhead)
                            .copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun resolveButtonColors(
    colors: AwaraColors,
    variant: AwaraButtonVariant,
    selected: Boolean,
    enabled: Boolean,
): Pair<Color, Color> {
    if (!enabled) {
        val disabledBg =
            when (variant) {
                AwaraButtonVariant.Text,
                AwaraButtonVariant.Destructive -> Color.Transparent
                else -> colors.label.copy(alpha = DISABLED_CONTAINER_ALPHA)
            }
        return disabledBg to colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
    }
    if (selected && variant != AwaraButtonVariant.Destructive) {
        return when (variant) {
            AwaraButtonVariant.Secondary -> colors.accentFill to colors.onAccent
            AwaraButtonVariant.Like -> colors.likeSoft to colors.onLikeSoft
            else -> colors.accentSoft to colors.onAccentSoft
        }
    }
    return when (variant) {
        AwaraButtonVariant.Primary -> colors.accentFill to colors.onAccent
        AwaraButtonVariant.Secondary -> colors.accentSoft to colors.onAccentSoft
        AwaraButtonVariant.Subtle,
        AwaraButtonVariant.Like -> colors.fillSecondary to colors.label
        AwaraButtonVariant.Text -> Color.Transparent to colors.accent
        AwaraButtonVariant.Destructive -> Color.Transparent to colors.danger
    }
}
