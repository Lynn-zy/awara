package me.rerere.awara.ui.component.iwara.comment

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.component.awara.AwaraCommentComposer
import me.rerere.awara.ui.component.awara.AwaraComposerAvatar
import me.rerere.awara.ui.hooks.currentAccountGate
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState

/** 输入栏、页码条和回顶按钮离屏幕两侧多远 */
internal val COMPOSER_SIDE_GAP = 12.dp

/** 键盘弹出时，输入栏离它多远 */
internal val COMPOSER_KEYBOARD_GAP = 8.dp

/** 现在能不能发表、回复、编辑和删除。 */
sealed interface CommentAccess {
    data object Open : CommentAccess

    /** 还不知道能不能写 */
    data object Pending : CommentAccess

    /** 不能写，[reason] 显示在输入框里 */
    data class Closed(val reason: String) : CommentAccess
}

/** 输入栏下面让出多少：平时是系统导航条，键盘弹出时是键盘再加一点空隙。 */
@Composable
internal fun composerInsets(): WindowInsets =
    WindowInsets.navigationBars.union(
        WindowInsets.ime.add(WindowInsets(bottom = COMPOSER_KEYBOARD_GAP))
    )

/**
 * 底部输入栏，贴着系统导航条，键盘弹出时贴着键盘。
 *
 * @param onHeightChange 输入栏自己有多高，像素，不含导航条和键盘
 */
@Composable
internal fun CommentInput(
    threads: CommentThreads,
    typing: CommentTyping,
    wording: CommentWording,
    access: CommentAccess,
    onHeightChange: (Int) -> Unit,
    modifier: Modifier,
) {
    val account = currentAccountGate()
    val me = LocalUserStore.current.collectAsState().user
    val draft = threads.draft
    val closed = access as? CommentAccess.Closed
    Box(
        modifier
            .windowInsetsPadding(composerInsets().only(WindowInsetsSides.Bottom))
            .padding(horizontal = COMPOSER_SIDE_GAP)
            .onSizeChanged { onHeightChange(it.height) }
            .onGloballyPositioned { typing.composer = it }
            .onFocusChanged { typing.isTyping = it.hasFocus }
    ) {
        AwaraCommentComposer(
            value = draft.text,
            onValueChange = { threads.draft = threads.draft.copy(text = it) },
            onSend = { threads.send(me) },
            // 登录了也不能写时直接说明原因，不请他去登录
            loggedIn = account.hasAccount || closed != null,
            onLoginClick = account.openLogin,
            loginPromptText = stringResource(wording.login),
            placeholder = closed?.reason ?: stringResource(wording.placeholder),
            avatar =
                me?.let { AwaraComposerAvatar(it.avatar?.toAvatarUrl(), resolveUserDisplayName(it)) },
            replyTargetName = draft.replyTo?.name,
            onCancelReply = { threads.draft = threads.draft.replyingTo(null) },
            hasContent = draft.hasContent,
            sending = threads.isSending,
            enabled = access == CommentAccess.Open,
            focusRequester = typing.focus,
        )
    }
}
