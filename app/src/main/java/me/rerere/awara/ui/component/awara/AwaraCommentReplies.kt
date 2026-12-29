package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

private val THREAD_LINE_BOTTOM_INSET = 18.dp
private val REPLIES_TAIL_TOP_SPACING = 6.dp

/**
 * 回复展开区：左侧绘制竖线连向上方一级评论，内部缩进展示回复列表与加载/失败/加载更多尾部状态。
 *
 * 高度由 [SmoothExpandableBox] 单源弹簧驱动，展开、收起、中途反向与内容增减均连续过渡，下方评论不跳动。
 *
 * @param expanded 当前是否展开
 * @param replies 已加载的回复列表
 * @param onLinkClick 点击回复正文中网址回调
 * @param tail 展开区末尾状态（无 / 加载中 / 加载失败重试 / 查看更多回复）
 * @param autoLoadImages 是否自动加载回复中的内嵌图片
 * @param onAuthorClick 点击某条回复的头像或昵称回调
 * @param onReplyClick 点击某条回复的「回复」回调
 * @param onMoreClick 点击某条回复的「更多」按钮回调
 * @param moreMenu 锚定在某条回复「更多」按钮上的下拉菜单插槽
 * @param itemModifier 挂在某一条回复外面，例如用来量它在屏幕上的位置
 * @param onItemClick 点某一条回复的文字和空白处
 * @param onUnfold 点开收成一行的某一条
 */
@Composable
fun AwaraCommentReplies(
    expanded: Boolean,
    replies: List<AwaraCommentItemData>,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    tail: AwaraCommentRepliesTail = AwaraCommentRepliesTail.None,
    autoLoadImages: Boolean = false,
    onAuthorClick: ((AwaraCommentItemData) -> Unit)? = null,
    onReplyClick: ((AwaraCommentItemData) -> Unit)? = null,
    onMoreClick: ((AwaraCommentItemData) -> Unit)? = null,
    moreMenu: (@Composable (AwaraCommentItemData) -> Unit)? = null,
    itemModifier: (AwaraCommentItemData) -> Modifier = { Modifier },
    onItemClick: ((AwaraCommentItemData) -> Unit)? = null,
    onUnfold: (AwaraCommentItemData) -> Unit = {},
) {
    val lineColor = Awara.colors.separator
    val hasContent = replies.isNotEmpty() || tail !is AwaraCommentRepliesTail.None
    val replyStateHolder = rememberSaveableStateHolder()

    SmoothExpandableBox(
        expanded = expanded && hasContent,
        modifier = modifier,
        containerModifier = {
            Modifier.drawBehind {
                if (size.height <= 2f) return@drawBehind
                val lineX = AwaraCommentDefaults.ThreadLineOffsetX.toPx()
                val bottomInset = THREAD_LINE_BOTTOM_INSET.toPx().coerceAtMost(size.height * 0.35f)
                val endY = (size.height - bottomInset).coerceAtLeast(0f)
                if (endY > 0f) {
                    drawLine(
                        color = lineColor,
                        start = Offset(lineX, 0f),
                        end = Offset(lineX, endY),
                        strokeWidth = AwaraCommentDefaults.ThreadLineWidth.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        },
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth().padding(start = AwaraCommentDefaults.ReplyIndent),
        ) {
            replies.forEach { reply ->
                key(reply.id) {
                    replyStateHolder.SaveableStateProvider(reply.id) {
                        Spacer(modifier = Modifier.height(AwaraCommentDefaults.ReplyTopSpacing))
                        AwaraCommentItem(
                            item = reply,
                            onLinkClick = onLinkClick,
                            modifier = itemModifier(reply),
                            isReply = true,
                            autoLoadImages = autoLoadImages,
                            onAuthorClick = onAuthorClick?.let { callback -> { callback(reply) } },
                            onReplyClick = onReplyClick?.let { callback -> { callback(reply) } },
                            onMoreClick = onMoreClick?.let { callback -> { callback(reply) } },
                            moreMenu = moreMenu?.let { slot -> { slot(reply) } },
                            onUnfold = { onUnfold(reply) },
                            onClick = onItemClick?.let { callback -> { callback(reply) } },
                        )
                    }
                }
            }

            CommentRepliesTailContent(tail = tail)
        }
    }
}

/**
 * 完整的一组评论线程：可选顶部分隔线 + 一级评论条目 + 缩进回复展开区。
 *
 * @param comment 一级评论数据
 * @param onLinkClick 点击任意正文中网址回调
 * @param replies 已加载的回复列表
 * @param replyCount 一级评论下回复总数（决定「展开 N 条回复」文案；为 0 时隐藏展开按钮）
 * @param repliesExpanded 回复区当前是否展开
 * @param repliesTail 回复展开区尾部状态
 * @param showTopDivider 是否在顶部绘制组间分隔线（列表中从第 2 组起传 `true`）
 * @param autoLoadImages 是否自动加载评论图片
 * @param onAuthorClick 点击任意评论（一级或回复）头像/昵称回调
 * @param onReplyClick 点击任意评论「回复」回调
 * @param onMoreClick 点击任意评论「更多」回调
 * @param moreMenu 锚定在任意评论「更多」按钮上的菜单插槽
 * @param onToggleReplies 点击「展开 N 条回复 / 收起回复」回调
 * @param itemModifier 挂在某一条评论（一级或回复）外面，例如用来量它在屏幕上的位置
 * @param onItemClick 点某一条评论（一级或回复）的文字和空白处
 * @param onUnfold 点开收成一行的某一条
 */
@Composable
fun AwaraCommentThread(
    comment: AwaraCommentItemData,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    replies: List<AwaraCommentItemData> = emptyList(),
    replyCount: Int = replies.size,
    repliesExpanded: Boolean = false,
    repliesTail: AwaraCommentRepliesTail = AwaraCommentRepliesTail.None,
    showTopDivider: Boolean = false,
    autoLoadImages: Boolean = false,
    onAuthorClick: ((AwaraCommentItemData) -> Unit)? = null,
    onReplyClick: ((AwaraCommentItemData) -> Unit)? = null,
    onMoreClick: ((AwaraCommentItemData) -> Unit)? = null,
    moreMenu: (@Composable (AwaraCommentItemData) -> Unit)? = null,
    onToggleReplies: (() -> Unit)? = null,
    itemModifier: (AwaraCommentItemData) -> Modifier = { Modifier },
    onItemClick: ((AwaraCommentItemData) -> Unit)? = null,
    onUnfold: (AwaraCommentItemData) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) {
            AwaraCommentDivider()
        }
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = AwaraCommentDefaults.ThreadHorizontalPadding,
                        end = AwaraCommentDefaults.ThreadHorizontalPadding,
                        top = AwaraCommentDefaults.ThreadTopPadding,
                        bottom = AwaraCommentDefaults.ThreadBottomPadding,
                    ),
        ) {
            AwaraCommentItem(
                item = comment,
                onLinkClick = onLinkClick,
                modifier = itemModifier(comment),
                isReply = false,
                autoLoadImages = autoLoadImages,
                onAuthorClick = onAuthorClick?.let { callback -> { callback(comment) } },
                onReplyClick = onReplyClick?.let { callback -> { callback(comment) } },
                onMoreClick = onMoreClick?.let { callback -> { callback(comment) } },
                moreMenu = moreMenu?.let { slot -> { slot(comment) } },
                replyCount = replyCount,
                repliesExpanded = repliesExpanded,
                onToggleReplies = onToggleReplies,
                onUnfold = { onUnfold(comment) },
                onClick = onItemClick?.let { callback -> { callback(comment) } },
            )

            AwaraCommentReplies(
                expanded = repliesExpanded,
                replies = replies,
                onLinkClick = onLinkClick,
                tail = repliesTail,
                autoLoadImages = autoLoadImages,
                onAuthorClick = onAuthorClick,
                onReplyClick = onReplyClick,
                onMoreClick = onMoreClick,
                moreMenu = moreMenu,
                itemModifier = itemModifier,
                onItemClick = onItemClick,
                onUnfold = onUnfold,
            )
        }
    }
}

@Composable
private fun CommentRepliesTailContent(tail: AwaraCommentRepliesTail) {
    val colors = Awara.colors
    when (tail) {
        AwaraCommentRepliesTail.None -> Unit
        AwaraCommentRepliesTail.Loading -> {
            Spacer(modifier = Modifier.height(REPLIES_TAIL_TOP_SPACING))
            Row(
                modifier =
                    Modifier.fillMaxWidth().height(AwaraCommentDefaults.ActionRowVisualHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AwaraLoadingIndicator(
                    prominent = false,
                    modifier = Modifier.size(18.dp),
                )
                AwaraText(
                    text = stringResource(R.string.comment_replies_loading),
                    style = AwaraCommentDefaults.MetaStyle,
                    color = colors.labelSecondary,
                    maxLines = 1,
                )
            }
        }
        is AwaraCommentRepliesTail.Error -> {
            Spacer(modifier = Modifier.height(REPLIES_TAIL_TOP_SPACING))
            val reason =
                tail.message.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.comment_replies_load_failed)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AwaraText(
                    text = reason,
                    style = AwaraCommentDefaults.MetaStyle,
                    color = colors.danger,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                AwaraButton(
                    text = stringResource(R.string.retry),
                    onClick = tail.onRetry,
                    variant = AwaraButtonVariant.Text,
                    size = AwaraButtonSize.Small,
                    icon = Awara.icons.refresh,
                )
            }
        }
        is AwaraCommentRepliesTail.HasMore -> {
            Spacer(modifier = Modifier.height(REPLIES_TAIL_TOP_SPACING))
            val remaining = tail.remainingCount
            val label =
                if (remaining != null && remaining > 0) {
                    stringResource(R.string.comment_load_more_replies_remaining, remaining)
                } else {
                    stringResource(R.string.comment_load_more_replies)
                }
            Box(
                modifier =
                    Modifier.fillMaxWidth().height(AwaraCommentDefaults.ActionRowVisualHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                CommentInlineActionButton(
                    label = label,
                    leadingIcon = null,
                    trailingIcon = Awara.icons.chevronDown,
                    contentColor = colors.accent,
                    alignVisualStartToEdge = true,
                    onClick = tail.onLoadMore,
                )
            }
        }
    }
}
