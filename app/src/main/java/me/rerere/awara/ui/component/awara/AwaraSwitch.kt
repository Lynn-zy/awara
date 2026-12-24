package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val SWITCH_TOUCH_SIZE = 48.dp
private val MATERIAL_CHECK_ICON_SIZE = 16.dp
private val APPLE_SWITCH_WIDTH = 51.dp
private val APPLE_SWITCH_HEIGHT = 31.dp
private val APPLE_THUMB_SIZE = 27.dp

/**
 * 开关控件，触控区域不小于 48dp。
 *
 * @param checked 当前开关状态，由调用方持有
 * @param onCheckedChange 切换状态时调用
 * @param enabled 是否可操作
 */
@Composable
fun AwaraSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialSwitch(checked, onCheckedChange, modifier, enabled)
        AwaraStyle.Apple -> AppleSwitch(checked, onCheckedChange, modifier, enabled)
    }
}

@Composable
private fun MaterialSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = SWITCH_TOUCH_SIZE, minHeight = SWITCH_TOUCH_SIZE)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = null,
                    onValueChange = onCheckedChange,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            interactionSource = interactionSource,
            thumbContent =
                if (checked) {
                    {
                        Icon(
                            imageVector = Awara.icons.check,
                            contentDescription = null,
                            modifier = Modifier.size(MATERIAL_CHECK_ICON_SIZE),
                        )
                    }
                } else {
                    null
                },
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = colors.onAccent,
                    checkedTrackColor = colors.accentFill,
                    checkedBorderColor = Color.Transparent,
                    checkedIconColor = colors.onAccentContainer,
                    uncheckedThumbColor = colors.outline,
                    uncheckedTrackColor = colors.fill,
                    uncheckedBorderColor = colors.outline,
                    uncheckedIconColor = colors.fill,
                    disabledCheckedThumbColor = colors.card,
                    disabledCheckedTrackColor = colors.label.copy(alpha = DISABLED_CONTAINER_ALPHA),
                    disabledCheckedBorderColor = Color.Transparent,
                    disabledCheckedIconColor = colors.label.copy(alpha = DISABLED_CONTENT_ALPHA),
                    disabledUncheckedThumbColor = colors.label.copy(alpha = DISABLED_CONTENT_ALPHA),
                    disabledUncheckedTrackColor = colors.fill.copy(alpha = DISABLED_CONTAINER_ALPHA),
                    disabledUncheckedBorderColor = colors.label.copy(alpha = DISABLED_CONTAINER_ALPHA),
                    disabledUncheckedIconColor = colors.fill.copy(alpha = DISABLED_CONTENT_ALPHA),
                ),
        )
    }
}

@Composable
private fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val trackColor by
        animateColorAsState(
            targetValue = if (checked) colors.success else colors.fill,
            animationSpec = Awara.motion.fade.spec(),
            label = "apple_switch_track",
        )
    val thumbOffset by
        animateDpAsState(
            targetValue = if (checked) 20.dp else 0.dp,
            animationSpec = Awara.motion.control.spec(),
            label = "apple_switch_thumb",
        )

    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = SWITCH_TOUCH_SIZE, minHeight = SWITCH_TOUCH_SIZE)
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = interactionSource,
                    indication = null,
                    onValueChange = onCheckedChange,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.size(width = APPLE_SWITCH_WIDTH, height = APPLE_SWITCH_HEIGHT)
                    .clip(CircleShape)
                    .background(trackColor)
                    .padding(2.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier =
                    Modifier.offset(x = thumbOffset)
                        .size(APPLE_THUMB_SIZE)
                        .shadow(2.dp, CircleShape)
                        .background(colors.onAccent, CircleShape)
            )
        }
    }
}
