package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

/**
 * 收成一行的评论，整行都能点开。
 *
 * @param text 说明为什么收起来，例如「已拉黑用户的评论」
 * @param actions 放在下面的「展开 N 条回复」，别人的回复还能看
 */
@Composable
internal fun FoldedComment(
    text: String,
    avatarSize: Dp,
    onUnfold: () -> Unit,
    modifier: Modifier,
    actions: @Composable () -> Unit,
) {
    val colors = Awara.colors
    Column(modifier.fillMaxWidth()) {
        CommentPressArea(
            onClick = onUnfold,
            modifier = Modifier.fillMaxWidth(),
            onClickLabel = stringResource(R.string.blocked_show),
        ) { pressModifier ->
            Row(
                modifier = pressModifier.fillMaxWidth().heightIn(min = avatarSize),
                horizontalArrangement = Arrangement.spacedBy(AwaraCommentDefaults.AvatarToBodyGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(avatarSize).background(colors.fillSecondary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Awara.icons.block,
                        contentDescription = null,
                        tint = colors.labelTertiary,
                        modifier = Modifier.size(avatarSize / 2),
                    )
                }
                AwaraText(
                    text = text,
                    style = Awara.typography.subhead,
                    color = colors.labelSecondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                AwaraText(
                    text = stringResource(R.string.blocked_show),
                    style = AwaraCommentDefaults.ActionStyle,
                    color = colors.accent,
                    maxLines = 1,
                )
            }
        }
        Box(Modifier.padding(start = avatarSize + AwaraCommentDefaults.AvatarToBodyGap)) {
            actions()
        }
    }
}
