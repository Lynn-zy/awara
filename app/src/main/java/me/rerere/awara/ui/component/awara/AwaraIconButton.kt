package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val ICON_BUTTON_TOUCH_SIZE = 48.dp
private val MATERIAL_ICON_BUTTON_VISUAL_SIZE = 40.dp
private val MATERIAL_ICON_SIZE = 24.dp

/**
 * 图标按钮，可点区域固定 48dp。
 *
 * @param icon 从 [Awara.icons] 里取
 * @param contentDescription 读屏文字
 * @param enabled 是否可点
 * @param selected 是否处于选中状态
 * @param tint 指定图标颜色；不传时按当前风格与选中态自动决定
 */
@Composable
fun AwaraIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    tint: Color = Color.Unspecified,
) {
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialIconButton(icon, contentDescription, onClick, modifier, enabled, selected, tint)
        AwaraStyle.Apple ->
            AppleIconButton(icon, contentDescription, onClick, modifier, enabled, selected, tint)
    }
}

@Composable
private fun MaterialIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    selected: Boolean,
    tint: Color,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val containerColor by
        animateColorAsState(
            targetValue = if (selected) colors.accentSoft else colors.accentSoft.faded(),
            animationSpec = Awara.motion.fade.spec(),
            label = "material_icon_button_bg",
        )
    val contentColor by
        animateColorAsState(
            targetValue =
                tint.takeOrElse { if (selected) colors.onAccentSoft else colors.label },
            animationSpec = Awara.motion.fade.spec(),
            label = "material_icon_button_tint",
        )

    Box(
        modifier =
            modifier
                .size(ICON_BUTTON_TOUCH_SIZE)
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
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
        Box(
            modifier =
                Modifier.size(MATERIAL_ICON_BUTTON_VISUAL_SIZE)
                    .awaraPressScale(pressed && enabled, Awara.press.iconScale)
                    .clip(CircleShape)
                    .background(containerColor)
                    .indication(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = contentColor),
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(MATERIAL_ICON_SIZE),
                tint = contentColor,
            )
        }
    }
}

@Composable
private fun AppleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    selected: Boolean,
    tint: Color,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val resolvedTint =
        tint.takeOrElse { if (selected) colors.onAccentSoft else colors.accent }
    Box(
        modifier =
            modifier
                .size(ICON_BUTTON_TOUCH_SIZE)
                .alpha(
                    when {
                        !enabled -> DISABLED_CONTENT_ALPHA
                        pressed -> Awara.press.dimAlpha
                        else -> 1f
                    }
                )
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
        Box(
            modifier =
                Modifier.size(36.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.accentSoft else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp),
                colorFilter = ColorFilter.tint(resolvedTint),
            )
        }
    }
}
