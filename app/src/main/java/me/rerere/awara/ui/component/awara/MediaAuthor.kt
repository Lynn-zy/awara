package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

internal val CARD_AUTHOR_AVATAR_SIZE = 30.dp
internal val CARD_AUTHOR_GAP = 8.dp
internal val ROW_AUTHOR_AVATAR_SIZE = 18.dp
internal val ROW_AUTHOR_GAP = 6.dp

/** 作品上的作者。 */
internal data class MediaAuthor(
    val name: String?,
    val avatarModel: Any?,
    /** 打开主页。账号注销、不知道是谁时为空，点了和点作品一样 */
    val onClick: (() -> Unit)?,
)

/** 双列卡片底下的作者：头像在左，名字和发布时间叠成两行，整块点了进主页。 */
@Composable
internal fun MediaCardAuthor(author: MediaAuthor, relativeTime: String) {
    val name = author.displayName()
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .opensProfile(name, author.onClick)
                .padding(currentMediaCardStyle().gridAuthorPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CARD_AUTHOR_GAP),
    ) {
        AwaraAvatar(model = author.avatarModel, size = CARD_AUTHOR_AVATAR_SIZE)
        Column(Modifier.weight(1f)) {
            AwaraText(
                text = name,
                style = AwaraMediaCardDefaults.GridAuthorStyle,
                color = Awara.colors.labelSecondary,
                maxLines = 1,
            )
            AwaraText(
                text = relativeTime,
                style = AwaraMediaCardDefaults.GridTimeStyle,
                color = Awara.colors.labelSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * 单列作品行里独占一行的作者，点了进主页。
 *
 * @param contentPadding 和上下两行文字的间距，也算在点按范围里
 */
@Composable
internal fun MediaRowAuthor(author: MediaAuthor, contentPadding: PaddingValues) {
    val name = author.displayName()
    val platform = LocalViewConfiguration.current
    // 这一行不到 48dp 高，系统会把点按范围往外补到 48dp，盖住标题的下沿
    val exactTouch =
        remember(platform) {
            object : ViewConfiguration by platform {
                override val minimumTouchTargetSize = DpSize.Zero
            }
        }
    CompositionLocalProvider(LocalViewConfiguration provides exactTouch) {
        Row(
            modifier =
                Modifier.fillMaxWidth().opensProfile(name, author.onClick).padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ROW_AUTHOR_GAP),
        ) {
            AwaraAvatar(model = author.avatarModel, size = ROW_AUTHOR_AVATAR_SIZE)
            AwaraText(
                text = name,
                style = AwaraMediaCardDefaults.RowAuthorStyle,
                color = Awara.colors.labelSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MediaAuthor.displayName(): String =
    name?.trim()?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.download_unknown_author)

@Composable
private fun Modifier.opensProfile(name: String, onClick: (() -> Unit)?): Modifier {
    if (onClick == null) return this
    val useRipple = currentMediaCardStyle().useRipple
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    return clip(RoundedCornerShape(Awara.shapes.small))
        .clickable(
            interactionSource = interactions,
            indication = if (useRipple) ripple() else null,
            onClickLabel = stringResource(R.string.open_author_profile_a11y, name),
            role = Role.Button,
            onClick = onClick,
        )
        .alpha(if (isPressed && !useRipple) Awara.press.dimAlpha else 1f)
}
