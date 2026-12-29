package me.rerere.awara.ui.component.iwara.comment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateSet
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.SettingKeys
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraCommentAuthorRole
import me.rerere.awara.ui.component.awara.AwaraCommentItemData
import me.rerere.awara.ui.component.awara.AwaraCommentRepliesTail
import me.rerere.awara.ui.component.awara.AwaraCommentThread
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.iwara.rememberUserRoleLabelBadges
import me.rerere.awara.ui.hooks.BlockedDisplay
import me.rerere.awara.ui.hooks.rememberIsBlocked
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatPublishedAgo
import me.rerere.awara.util.openUrl
import me.rerere.compose_setting.preference.rememberBooleanPreference

/**
 * 每条评论上能做的事。
 *
 * @property onReply 回复 `target`，它挂在 `root` 下面，两个可能是同一条。现在不能写时为空，不显示「回复」
 * @property onTap 点了 `target` 的文字或空白处。没登录、不能写时为空，那时随手一点不该跳去登录
 * @property onEdit 编辑自己的评论。现在不能写时为空
 * @property onDelete 删除自己的评论。现在不能写时为空
 * @property onBlock 拉黑写这条评论的人，已经拉黑的是解除。只在本机，没登录也能用
 */
internal class CommentActions(
    val onReply: ((root: Comment, target: Comment) -> Unit)?,
    val onTap: ((root: Comment, target: Comment) -> Unit)?,
    val onCopy: (Comment) -> Unit,
    val onEdit: ((Comment) -> Unit)?,
    val onDelete: ((Comment) -> Unit)?,
    val onBlock: (User, unblocks: Boolean) -> Unit,
)

/**
 * 一组评论：一级评论和它下面的回复。
 *
 * @param replies 还没展开过时为空
 * @param authorId 视频或主页的作者，他的评论标上「作者」
 * @param myId 自己的 id，没登录时为空
 * @param displayOf 按写评论的人的 id 查该照常显示、收成一行还是不显示
 * @param foldedText 黑名单里的人的评论收成一行时显示的话
 * @param unfolded 点开过的，按评论的 id 记
 * @param itemModifier 挂在某一条外面，参数是它的 id
 */
@Composable
internal fun CommentThreadRow(
    root: Comment,
    replies: CommentReplies?,
    authorId: String?,
    myId: String?,
    actions: CommentActions,
    isFirst: Boolean,
    displayOf: (userId: String?) -> BlockedDisplay,
    foldedText: String,
    unfolded: SnapshotStateSet<String>,
    onToggleReplies: () -> Unit,
    onLoadReplies: () -> Unit,
    modifier: Modifier = Modifier,
    itemModifier: (id: String) -> Modifier = { Modifier },
) {
    val context = LocalContext.current
    val router = LocalRouterProvider.current
    val autoLoadImages by
        rememberBooleanPreference(key = SettingKeys.COMMENT_IMAGE_AUTO_LOAD, default = false)
    var menuFor by remember { mutableStateOf<String?>(null) }
    val loadedReplies = replies?.items.orEmpty()
    val shownReplies = loadedReplies.filter { displayOf(it.user?.id) != BlockedDisplay.Hidden }
    val find = { id: String -> if (id == root.id) root else shownReplies.first { it.id == id } }
    val foldedTextOf = { comment: Comment ->
        foldedText.takeIf {
            displayOf(comment.user?.id) == BlockedDisplay.Folded && comment.id !in unfolded
        }
    }

    AwaraCommentThread(
        comment = root.toItem(authorId, myId, foldedTextOf(root)),
        onLinkClick = context::openUrl,
        modifier = modifier,
        replies =
            shownReplies.map { reply ->
                key(reply.id) { reply.toItem(authorId, myId, foldedTextOf(reply)) }
            },
        // 拿到以后才知道有几条是黑名单里的人写的，不然点「展开」会什么都没有
        replyCount = root.numReplies - (loadedReplies.size - shownReplies.size),
        repliesExpanded = replies?.isExpanded == true,
        repliesTail = replies.tail(onLoadReplies),
        showTopDivider = !isFirst,
        autoLoadImages = autoLoadImages,
        onAuthorClick = { item ->
            find(item.id).user?.profileIdentifier?.let { router.navigate("user/$it") }
        },
        onReplyClick = actions.onReply?.let { reply -> { item -> reply(root, find(item.id)) } },
        onMoreClick = { menuFor = it.id },
        moreMenu = { item ->
            val comment = find(item.id)
            CommentMenu(
                comment = comment,
                isMine = myId != null && comment.user?.id == myId,
                actions = actions,
                isOpen = menuFor == item.id,
                onDismiss = { menuFor = null },
            )
        },
        onToggleReplies = onToggleReplies,
        itemModifier = { itemModifier(it.id) },
        onUnfold = { unfolded += it.id },
        onItemClick = actions.onTap?.let { tap -> { item -> tap(root, find(item.id)) } },
    )
}

@Composable
private fun CommentMenu(
    comment: Comment,
    isMine: Boolean,
    actions: CommentActions,
    isOpen: Boolean,
    onDismiss: () -> Unit,
) {
    val icons = Awara.icons
    val editLabel = stringResource(R.string.comment_action_edit)
    val copyLabel = stringResource(R.string.copy)
    val deleteLabel = stringResource(R.string.comment_action_delete)
    val isBlocked = rememberIsBlocked(comment.user?.id)
    val blockLabel = stringResource(if (isBlocked) R.string.user_unblock else R.string.user_block)
    val blockable = comment.user?.takeIf { !isMine && it.deletedAt == null }
    AwaraDropdownMenu(expanded = isOpen, onDismissRequest = onDismiss) {
        val onEdit = actions.onEdit.takeIf { isMine }
        val onDelete = actions.onDelete.takeIf { isMine }
        if (onEdit != null) item(editLabel, onClick = { onEdit(comment) }, icon = icons.edit)
        item(copyLabel, onClick = { actions.onCopy(comment) }, icon = icons.copy)
        if (onDelete != null) {
            divider()
            item(
                deleteLabel,
                onClick = { onDelete(comment) },
                icon = icons.delete,
                destructive = true,
            )
        }
        if (blockable != null) {
            divider()
            item(
                blockLabel,
                onClick = { actions.onBlock(blockable, isBlocked) },
                icon = icons.block,
                destructive = !isBlocked,
            )
        }
    }
}

@Composable
private fun CommentReplies?.tail(onLoad: () -> Unit): AwaraCommentRepliesTail =
    when (val load = this?.load) {
        null -> AwaraCommentRepliesTail.None
        ReplyLoad.Loading -> AwaraCommentRepliesTail.Loading
        is ReplyLoad.Failed -> AwaraCommentRepliesTail.Error(load.reason.asString(), onLoad)
        ReplyLoad.Idle ->
            if (hasMore && pages > 0) AwaraCommentRepliesTail.HasMore(remaining, onLoad)
            else AwaraCommentRepliesTail.None
    }

@Composable
private fun Comment.toItem(
    authorId: String?,
    myId: String?,
    foldedText: String?,
): AwaraCommentItemData {
    val account = user
    val isDeleted = account == null || account.deletedAt != null
    return AwaraCommentItemData(
        id = id,
        authorName = resolveUserDisplayName(account),
        authorDeleted = isDeleted,
        avatarModel = account?.avatar?.toAvatarUrl(),
        roleBadges =
            account?.takeUnless { isDeleted }?.let { rememberUserRoleLabelBadges(it) }.orEmpty(),
        authorRole =
            when (account?.id) {
                null -> AwaraCommentAuthorRole.None
                // 作者看自己的视频时标「作者」，和别人看到的一样
                authorId -> AwaraCommentAuthorRole.Author
                myId -> AwaraCommentAuthorRole.Self
                else -> AwaraCommentAuthorRole.None
            },
        relativeTimeText = formatPublishedAgo(createdAt),
        body = body,
        canOpenAuthorProfile = account?.profileIdentifier != null,
        foldedText = foldedText,
    )
}
