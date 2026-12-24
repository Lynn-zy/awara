package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/**
 * 顶栏里的图标按钮，可点区域 48dp。
 *
 * @param icon 从 [Awara.icons] 里取
 * @param contentDescription 读屏文字
 */
@Composable
fun AwaraIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (Awara.style) {
        AwaraStyle.Material3 ->
            IconButton(
                onClick = onClick,
                modifier = modifier,
                colors = IconButtonDefaults.iconButtonColors(contentColor = Awara.colors.label),
            ) {
                Icon(icon, contentDescription)
            }
        AwaraStyle.Apple -> {
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            Box(
                modifier =
                    modifier
                        .size(48.dp)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                        )
                        .alpha(if (pressed) Awara.press.dimAlpha else 1f),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(Awara.colors.accent),
                )
            }
        }
    }
}
