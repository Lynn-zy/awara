package me.rerere.awara.ui.page.image

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image as ImageWork
import me.rerere.awara.ui.component.awara.AwaraAuthorCardSkeleton
import me.rerere.awara.ui.component.awara.AwaraSkeletonTextLine
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.awara.rememberAwaraRichTextTheme
import me.rerere.awara.ui.component.awara.rememberSkeletonPulseAlphaState
import me.rerere.awara.ui.component.iwara.RichText
import me.rerere.awara.ui.component.iwara.WorkAuthorCard
import me.rerere.awara.ui.component.iwara.WorkFacts
import me.rerere.awara.ui.component.iwara.WorkTags
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatCompactCount
import me.rerere.awara.util.formatPublishedAgo
import me.rerere.awara.util.openUrl

/** 标题离拖动条多远。右上角嵌着喜欢按钮的下半截，标题要在它下面 */
private val TITLE_TOP = 8.dp
private val TITLE_TO_FACTS = 4.dp
private val FACTS_TO_AUTHOR = 12.dp

/**
 * 收起时也看得见的部分：标题、发布时间、浏览数和喜欢数，以及作者。
 *
 * @param onLikesClick 点喜欢数时打开喜欢名单
 */
@Composable
internal fun ImageInfoHead(
    vm: ImageVM,
    image: ImageWork,
    titleLines: Int,
    onLikesClick: () -> Unit,
) {
    val state = vm.state
    Column(Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge)) {
        AwaraText(
            text = image.title.trim(),
            modifier = Modifier.padding(top = TITLE_TOP),
            style = Awara.typography.headline,
            maxLines = titleLines,
        )
        WorkFacts(
            facts =
                joinFacts(
                    formatPublishedAgo(image.createdAt),
                    stringResource(R.string.image_views, formatCompactCount(image.numViews)),
                ),
            likes = stringResource(R.string.image_likes, formatCompactCount(image.numLikes)),
            likersLabel = stringResource(R.string.image_liked_users_title),
            onLikesClick = onLikesClick,
            modifier = Modifier.padding(top = TITLE_TO_FACTS),
        )
        WorkAuthorCard(
            author = image.user,
            isFollowing = image.user.following,
            followers = state.shownFollowers,
            works = state.authorStats?.images,
            isStatsLoading = state.authorStats == null,
            onFollowClick = vm::followOrUnfollow,
            modifier = Modifier.padding(top = FACTS_TO_AUTHOR),
            isOnSheet = true,
        )
    }
}

/** 往上拉才看得见的部分：完整的简介和标签。 */
@Composable
internal fun ImageInfoBody(image: ImageWork, bottomInset: Dp) {
    val context = LocalContext.current
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = Awara.spacing.pageEdge)
                .padding(top = 16.dp, bottom = bottomInset + Awara.spacing.group),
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
    val pulse = rememberSkeletonPulseAlphaState()
    Column(Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge)) {
        AwaraSkeletonTextLine(
            widthFraction = 0.78f,
            style = Awara.typography.headline,
            modifier = Modifier.padding(top = TITLE_TOP),
            pulseAlpha = pulse,
        )
        AwaraSkeletonTextLine(
            widthFraction = 0.6f,
            style = Awara.typography.footnote,
            modifier = Modifier.padding(top = TITLE_TO_FACTS),
            pulseAlpha = pulse,
        )
        AwaraAuthorCardSkeleton(
            modifier = Modifier.padding(top = FACTS_TO_AUTHOR),
            isOnSheet = true,
            pulseAlpha = pulse,
        )
    }
}
