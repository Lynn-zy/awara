package me.rerere.awara.ui.page.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalHapticFeedback
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.component.awara.performToggle
import me.rerere.awara.ui.hooks.currentAccountGate
import me.rerere.awara.ui.hooks.rememberIsBlocked

/** 能不能改对 [author] 的关注：不能关注自己；拉黑以后还能取消关注，但不能重新关注。 */
@Composable
internal fun canChangeFollowing(author: User, isFollowing: Boolean): Boolean {
    val isBlocked = rememberIsBlocked(author.id)
    return author.id != currentAccountGate().userId && (isFollowing || !isBlocked)
}

/** 点「关注」时做的事，没有账号时去登录页。 */
@Composable
internal fun followClick(vm: VideoVM): () -> Unit {
    val account = currentAccountGate()
    val haptics = LocalHapticFeedback.current
    return {
        account.run {
            haptics.performToggle(!vm.state.isFollowing)
            vm.followOrUnfollow()
        }
    }
}
