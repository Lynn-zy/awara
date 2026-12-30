package me.rerere.awara.ui.page.image

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image as ImageWork
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAvatar
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSkeleton
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraSkeletonTextLines
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.rememberAwaraRichTextTheme
import me.rerere.awara.ui.component.iwara.RichText
import me.rerere.awara.ui.component.iwara.WorkTags
import me.rerere.awara.ui.component.iwara.canChangeFollowing
import me.rerere.awara.ui.component.iwara.reactionClick
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatCompactCount
import me.rerere.awara.util.formatPublishedAgo
import me.rerere.awara.util.openUrl

private val SIDE_PADDING = 20.dp
private val TITLE_TO_FACTS = 6.dp
private val FACTS_TO_ACTIONS = 8.dp
private val ACTION_GAP = 10.dp
private val AUTHOR_AVATAR_SIZE = 20.dp

/** 收起时也看得见的部分：标题、作者、发布时间、点赞与浏览数，以及喜欢和关注。 */
@Composable
internal fun ImageInfoHead(vm: ImageVM, image: ImageWork, titleLines: Int) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SIDE_PADDING)) {
        AwaraText(
            text = image.title.trim(),
            style = Awara.typography.headline,
            maxLines = titleLines,
        )
        Facts(image, Modifier.padding(top = TITLE_TO_FACTS))
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = FACTS_TO_ACTIONS),
            horizontalArrangement = Arrangement.spacedBy(ACTION_GAP),
        ) {
            val author = image.user
            LikeButton(image.liked, vm::likeOrUnlike, Modifier.weight(1f))
            if (author.deletedAt == null && canChangeFollowing(author, author.following)) {
                FollowButton(author.following, vm::followOrUnfollow, Modifier.weight(1f))
            }
        }
    }
}

/** 往上拉才看得见的部分：完整的简介和标签。 */
@Composable
internal fun ImageInfoBody(image: ImageWork, bottomInset: Dp) {
    val context = LocalContext.current
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = SIDE_PADDING)
                .padding(top = 12.dp, bottom = bottomInset + 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val description = image.body.orEmpty().trim()
        if (description.isEmpty()) {
            AwaraText(
                text = stringResource(R.string.image_no_description),
                style = Awara.typography.subhead,
                color = Awara.colors.labelSecondary,
            )
        } else {
            SelectionContainer {
                RichText(
                    text = description,
                    onLinkClick = context::openUrl,
                    style = Awara.typography.subhead.copy(color = Awara.colors.label),
                    richTextTheme = rememberAwaraRichTextTheme(),
                    fallbackLinkIcon = Awara.icons.link,
                )
            }
        }
        if (image.tags.isNotEmpty()) WorkTags(image.tags)
    }
}

/** 图片信息还没到时占着 [ImageInfoHead] 的位置，和一行标题时一样高，内容到了抽屉不跳。 */
@Composable
internal fun ImageInfoHeadSkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = SIDE_PADDING)) {
        AwaraSkeletonTextLines(listOf(0.78f), Awara.typography.headline)
        AwaraSkeletonTextLines(
            listOf(0.56f),
            Awara.typography.footnote,
            Modifier.padding(top = TITLE_TO_FACTS).heightIn(min = AUTHOR_AVATAR_SIZE),
        )
        Row(
            modifier = Modifier.padding(top = FACTS_TO_ACTIONS),
            horizontalArrangement = Arrangement.spacedBy(ACTION_GAP),
        ) {
            repeat(2) { AwaraButtonSkeleton(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Facts(image: ImageWork, modifier: Modifier = Modifier) {
    val style = Awara.typography.footnote
    val muted = Awara.colors.labelSecondary
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        AuthorLink(image.user)
        AwaraText("· ${formatPublishedAgo(image.createdAt)} ·", style = style, color = muted)
        // 放在一起，折行时爱心和数字不会分到两行
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                imageVector = Awara.icons.likeFilled,
                contentDescription = stringResource(R.string.like),
                modifier = Modifier.size(14.dp),
                colorFilter = ColorFilter.tint(Awara.colors.like),
            )
            AwaraText(formatCompactCount(image.numLikes), style = style, color = muted)
        }
        val views = stringResource(R.string.image_views, formatCompactCount(image.numViews))
        AwaraText("· $views", style = style, color = muted)
    }
}

/** 只有一行字高，点按范围靠平台自动扩大。账号注销了的点不了。 */
@Composable
private fun AuthorLink(author: User) {
    val router = LocalRouterProvider.current
    val profile = author.profileIdentifier?.takeIf { author.deletedAt == null }
    Row(
        modifier =
            Modifier.clickable(enabled = profile != null, role = Role.Button) {
                router.navigate("user/$profile")
            },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraAvatar(author.avatar?.toAvatarUrl(), AUTHOR_AVATAR_SIZE)
        AwaraText(
            text =
                resolveUserDisplayName(author) ?: stringResource(R.string.download_unknown_author),
            style = Awara.typography.footnote.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}

@Composable
private fun LikeButton(isLiked: Boolean, flip: () -> Unit, modifier: Modifier) =
    AwaraButton(
        text = stringResource(R.string.like),
        onClick = reactionClick(isLiked, flip),
        modifier = modifier,
        variant = AwaraButtonVariant.Like,
        icon = if (isLiked) Awara.icons.likeFilled else Awara.icons.like,
        selected = isLiked,
    )

@Composable
private fun FollowButton(isFollowing: Boolean, flip: () -> Unit, modifier: Modifier) =
    AwaraButton(
        text =
            stringResource(
                if (isFollowing) R.string.follow_state_following else R.string.image_follow_author
            ),
        onClick = reactionClick(isFollowing, flip),
        modifier = modifier,
        variant = AwaraButtonVariant.Subtle,
    )
