package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.util.formatCompactCount

private val BUTTON_HEIGHT = 48.dp
private val BUTTON_MIN_WIDTH = 88.dp
private val BUTTON_ELEVATION = 6.dp

/**
 * 悬浮的喜欢按钮，写着有多少人喜欢。压在图片和抽屉上面，所以底色不透明、带影子。
 *
 * @param liked 界面上是不是已经喜欢
 * @param count 喜欢的人数，按 [liked] 算好的
 */
@Composable
fun AwaraFloatingLikeButton(
    liked: Boolean,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val motion = Awara.motion
    val isMaterial = Awara.style == AwaraStyle.Material3
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by
        animateDpAsState(
            targetValue =
                when {
                    !isMaterial -> BUTTON_HEIGHT / 2
                    pressed && !motion.reduced -> Awara.shapes.small
                    else -> Awara.shapes.large
                },
            animationSpec = motion.control.spec(),
            label = "floating_like_corner",
        )
    val background by
        animateColorAsState(
            targetValue =
                if (liked) colors.likeSoft.compositeOver(colors.floating) else colors.floating,
            animationSpec = motion.fade.spec(),
            label = "floating_like_background",
        )
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    val pop = rememberLikePop(liked)
    Row(
        modifier =
            modifier
                .awaraPressScale(pressed, Awara.press.controlScale)
                .shadow(BUTTON_ELEVATION, shape, clip = false)
                .clip(shape)
                .background(background)
                .then(
                    if (isMaterial) Modifier
                    else Modifier.border(Awara.spacing.hairline, colors.separator, shape)
                )
                .then(if (liked) Modifier.semantics { selected = true } else Modifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = if (isMaterial) ripple(color = colors.like) else null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .height(BUTTON_HEIGHT)
                .widthIn(min = BUTTON_MIN_WIDTH)
                .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (liked) Awara.icons.likeFilled else Awara.icons.like,
            contentDescription = stringResource(R.string.like),
            modifier =
                Modifier.size(22.dp).graphicsLayer {
                    scaleX = pop()
                    scaleY = pop()
                },
            tint = if (liked) colors.onLikeSoft else colors.like,
        )
        AwaraText(
            text = formatCompactCount(count),
            style =
                Awara.typography.subhead.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                ),
            color = if (liked) colors.onLikeSoft else colors.label,
            maxLines = 1,
        )
    }
}
