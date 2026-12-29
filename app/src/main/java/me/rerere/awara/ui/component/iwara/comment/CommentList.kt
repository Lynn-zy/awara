package me.rerere.awara.ui.component.iwara.comment

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.ui.component.awara.AwaraCommentListSkeleton
import me.rerere.awara.ui.component.awara.AwaraFeedTail
import me.rerere.awara.ui.component.awara.LoadNextPageEffect
import me.rerere.awara.ui.component.awara.RowFeedScroll
import me.rerere.awara.ui.component.awara.isNearEnd
import me.rerere.awara.ui.component.iwara.BlockRequest
import me.rerere.awara.ui.component.iwara.BlockUserDialog
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.FeedFrame
import me.rerere.awara.ui.component.iwara.ReturnToStartEffect
import me.rerere.awara.ui.hooks.BlockedDisplay
import me.rerere.awara.ui.hooks.currentAccountGate
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.writeToClipboard

private const val CHANGE_THRESHOLD = 0.004f

/**
 * 评论列表，连同没有列表可显示时的样子、编辑和删除的弹窗。
 *
 * @param roots 要显示的一级评论，已经去掉完全隐藏的
 * @param topPadding 开头给固定在上面的那一行留多高
 * @param bottomPadding 末尾给输入栏和页码条留多高，不含导航条和键盘
 * @param onNotice 复制、删除之后的提示
 */
@Composable
internal fun CommentList(
    threads: CommentThreads,
    roots: List<Comment>,
    displayOf: (userId: String?) -> BlockedDisplay,
    scroll: RowFeedScroll,
    typing: CommentTyping,
    wording: CommentWording,
    authorId: String?,
    canWrite: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
    onNotice: (String) -> Unit,
) {
    val feed = threads.feed
    val list = scroll.rows
    val myId = currentAccountGate().userId
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var blocking by remember { mutableStateOf<BlockRequest?>(null) }
    val unfolded = remember { mutableStateSetOf<String>() }
    val actions =
        rememberCommentActions(
            threads = threads,
            typing = typing,
            canWrite = canWrite,
            onNotice = onNotice,
            onEdit = { threads.editing = CommentEdit(it.id, it.body) },
            onDelete = { deleting = it.id },
            onBlock = { user, unblocks -> blocking = BlockRequest(user, unblocks) },
        )
    val replyTo = threads.draft.replyTo
    val revealedId = typing.postedReply ?: replyTo?.commentId?.takeIf { typing.isTyping }
    val revealedRootId = replyTo?.rootId ?: revealedId?.let(threads::rootOf)
    RevealEffect(
        typing = typing,
        id = revealedId,
        list = list,
        rootIndex = { roots.indexOfFirst { it.id == revealedRootId }.takeIf { it >= 0 } },
        isLoadingReplies = { threads.replies[revealedRootId]?.load == ReplyLoad.Loading },
    )
    ReturnToStartEffect(feed.batch) { scroll.requestStart() }
    LoadNextPageEffect(feed, isNearEnd = list::isNearEnd, onLoadNext = threads::loadNext)

    val insets = composerInsets().asPaddingValues()
    val padding =
        remember(insets, topPadding, bottomPadding) { ListPadding(topPadding, insets, bottomPadding) }
    val isRearranging = rememberIsRearranging(threads.changes to displayOf)
    val moving = Awara.motion.layout
    val fading = Awara.motion.fade
    FeedFrame(
        feed = feed,
        hasVisibleItems = roots.isNotEmpty(),
        emptyIcon = Awara.icons.comment,
        topPadding = topPadding,
        bottomPadding = bottomPadding,
        onRetry = threads::load,
        skeleton = { AwaraCommentListSkeleton() },
        emptyText = stringResource(wording.empty),
        allHiddenText = stringResource(wording.allHidden),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = list,
            contentPadding = padding,
            overscrollEffect = scroll.overscroll,
        ) {
            itemsIndexed(roots, key = { _, root -> root.id }) { index, root ->
                CommentThreadRow(
                    root = root,
                    replies = threads.replies[root.id],
                    authorId = authorId,
                    myId = myId,
                    actions = actions,
                    isFirst = index == 0,
                    displayOf = displayOf,
                    foldedText = stringResource(wording.folded),
                    unfolded = unfolded,
                    onToggleReplies = { threads.toggleReplies(root) },
                    onLoadReplies = { threads.loadReplies(root.id) },
                    // 平时不能开：上面那一组展开时，下面的会慢半拍才跟上
                    modifier =
                        Modifier.animateItem(
                                fadeInSpec = if (isRearranging) fading.spec() else null,
                                placementSpec = if (isRearranging) moving.spec() else null,
                                // 三个都为空时列表不记位置，下次增删会当成从屏幕外进来的
                                fadeOutSpec = if (isRearranging) fading.spec() else snap(),
                            )
                            .then(
                                if (root.id != revealedRootId) Modifier
                                else with(typing) { Modifier.holdsRevealed() }
                            ),
                    itemModifier = { id ->
                        if (id == revealedId) with(typing) { Modifier.reveals() } else Modifier
                    },
                )
            }
            if (feed.mode == BrowseMode.Waterfall) {
                item(key = "tail") { AwaraFeedTail(feed.tail, onLoadNext = threads::loadNext) }
            }
        }
    }

    CommentEditDialog(
        edit = threads.editing,
        onChange = { threads.editing = it },
        onDismiss = { threads.editing = null },
        onSave = { threads.edit(it.id, it.text) },
    )
    BlockUserDialog(
        request = blocking,
        onDismiss = { blocking = null },
        onConfirm = { request ->
            if (!request.unblocks) {
                val theirs = threads.idsBy(request.user.id)
                // 点开过的重新收起来；正在回复他时改成发一级评论，写的字留着
                unfolded -= theirs
                val target = threads.draft.replyTo
                if (target != null && (target.commentId in theirs || target.rootId in theirs)) {
                    threads.draft = threads.draft.replyingTo(null)
                }
            }
        },
        onNotice = onNotice,
    )
    val deletedNotice = stringResource(R.string.comment_deleted)
    CommentDeleteDialog(
        id = deleting,
        onDismiss = { deleting = null },
        onDelete = { id -> threads.delete(id).also { if (it == null) onNotice(deletedNotice) } },
    )
}

/** 刚多出或删掉一条，或者拉黑、解除了一个人，其余的正在滑着让开或补位。 */
@Composable
private fun rememberIsRearranging(changes: Any): Boolean {
    val seen = remember { mutableStateOf(changes) }
    val spec = Awara.motion.layout.spec<Float>(CHANGE_THRESHOLD)
    LaunchedEffect(changes) {
        Animatable(0f).animateTo(1f, spec)
        seen.value = changes
    }
    val isMoving by remember(changes) { derivedStateOf { seen.value != changes } }
    return isMoving
}

/** 键盘弹起时每一帧都在变，只在排版时读，不让整个评论区跟着重组。 */
private class ListPadding(
    private val top: Dp,
    private val insets: PaddingValues,
    private val bottom: Dp,
) : PaddingValues {
    override fun calculateTopPadding(): Dp = top

    override fun calculateBottomPadding(): Dp = insets.calculateBottomPadding() + bottom

    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 0.dp

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 0.dp
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun rememberCommentActions(
    threads: CommentThreads,
    typing: CommentTyping,
    canWrite: Boolean,
    onNotice: (String) -> Unit,
    onEdit: (Comment) -> Unit,
    onDelete: (Comment) -> Unit,
    onBlock: (User, unblocks: Boolean) -> Unit,
): CommentActions {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val account = currentAccountGate()
    val unknownName = stringResource(R.string.user_unknown)
    val copyLabel = stringResource(R.string.video_tab_comments)
    val copied = stringResource(R.string.comment_copied)
    val focus = LocalFocusManager.current
    val isKeyboardOpen by rememberUpdatedState(WindowInsets.isImeVisible)
    val reply = { root: Comment, target: Comment ->
        account.run {
            val name = resolveUserDisplayName(target.user) ?: unknownName
            val mention = if (target.id == root.id) "" else "@$name "
            typing.postedReply = null
            threads.draft =
                threads.draft.replyingTo(ReplyTarget(target.id, root.id, name, mention))
            typing.focus.requestFocus()
            // 刚用返回键收起键盘时光标还在，再要一次焦点不会弹出来
            keyboard?.show()
        }
    }
    return CommentActions(
        onReply = reply.takeIf { canWrite },
        onTap =
            { root: Comment, target: Comment ->
                    // 键盘开着、选着字的时候，点列表是想收起它们，和点空白处一样
                    if (isKeyboardOpen || typing.isSelectingText) focus.clearFocus()
                    else reply(root, target)
                }
                .takeIf { canWrite && account.hasAccount },
        onCopy = {
            context.writeToClipboard(copyLabel, it.body)
            onNotice(copied)
        },
        onEdit = onEdit.takeIf { canWrite },
        onDelete = onDelete.takeIf { canWrite },
        onBlock = onBlock,
    )
}
