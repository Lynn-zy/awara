package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/**
 * 夹在一行小字里能点的几个字，例如「942 人喜欢」。Material 3 加粗，Apple 风格右边带小箭头。
 *
 * 只有一行字高，点按范围靠平台自动扩到 48dp，点在旁边别的可点的东西上时归它们。
 *
 * @param style 和同一行别的字一样的样式
 * @param clickLabel 点了会怎样，给读屏用
 */
@Composable
fun AwaraInlineLink(
    text: String,
    style: TextStyle,
    clickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    Row(
        modifier =
            modifier
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    onClickLabel = clickLabel,
                    role = Role.Button,
                    onClick = onClick,
                )
                .alpha(if (isPressed) Awara.press.dimAlpha else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = text,
            style =
                style.copy(fontWeight = if (isMaterial) FontWeight.Bold else FontWeight.Medium),
            color = Awara.colors.accent,
        )
        if (!isMaterial) {
            Image(
                imageVector = Awara.icons.chevronRight,
                contentDescription = null,
                colorFilter = ColorFilter.tint(Awara.colors.accent),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}
