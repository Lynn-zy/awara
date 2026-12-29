package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val TOUCH_SIZE = 48.dp
private val CIRCLE_SIZE = 40.dp
private val ICON_SIZE = 22.dp

/**
 * 压在图片上的图标按钮，自带半透明的深色圆底，图片是亮是暗都看得清。可点区域 48dp。
 *
 * @param icon 从 [Awara.icons] 里取
 * @param contentDescription 读屏文字
 */
@Composable
fun AwaraMediaIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val circle =
        when (Awara.style) {
            AwaraStyle.Material3 -> MediaPillBackgroundMaterial
            AwaraStyle.Apple -> MediaPillBackgroundApple
        }
    Box(
        modifier =
            modifier
                .size(TOUCH_SIZE)
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.size(CIRCLE_SIZE)
                    .awaraPressScale(isPressed, Awara.press.iconScale)
                    .background(circle, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(ICON_SIZE),
                tint = Color.White,
            )
        }
    }
}
