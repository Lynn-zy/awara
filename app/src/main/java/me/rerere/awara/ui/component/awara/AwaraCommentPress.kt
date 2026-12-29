package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/** 按下时的底色比评论本身往外大一圈，字不贴着边 */
private val PRESS_OUTSET_HORIZONTAL = 8.dp
private val PRESS_OUTSET_VERTICAL = 4.dp

/** 整条评论可以点，按下时垫一块圆角底色。[onClick] 为空时不可点，[onClickLabel] 是读屏念的动作。 */
@Composable
internal fun CommentPressArea(
    onClick: (() -> Unit)?,
    modifier: Modifier,
    onClickLabel: String = stringResource(R.string.comment_reply),
    content: @Composable (pressModifier: Modifier) -> Unit,
) {
    if (onClick == null) {
        Box(modifier) { content(Modifier) }
        return
    }
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier) {
        PressBackdrop(interactionSource)
        content(
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = onClickLabel,
                onClick = onClick,
            )
        )
    }
}

@Composable
private fun BoxScope.PressBackdrop(interactionSource: InteractionSource) {
    val pressed by interactionSource.collectIsPressedAsState()
    val isMaterial = Awara.style == AwaraStyle.Material3
    Box(
        Modifier.matchParentSize()
            .layout { measurable, constraints ->
                val outsetX = PRESS_OUTSET_HORIZONTAL.roundToPx()
                val outsetY = PRESS_OUTSET_VERTICAL.roundToPx()
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val placeable =
                    measurable.measure(Constraints.fixed(width + outsetX * 2, height + outsetY * 2))
                layout(width, height) { placeable.place(-outsetX, -outsetY) }
            }
            .clip(RoundedCornerShape(Awara.shapes.medium))
            .indication(
                interactionSource,
                if (isMaterial) ripple(color = Awara.colors.label) else null,
            )
            .applePressOverlay(active = !isMaterial && pressed)
    )
}
