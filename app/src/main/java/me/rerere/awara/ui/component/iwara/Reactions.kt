package me.rerere.awara.ui.component.iwara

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

/**
 * 点「喜欢」「关注」时做的事，没有账号时去登录页。
 *
 * @param isOn 现在是不是已经喜欢、已经关注
 * @param flip 换成相反的样子
 */
@Composable
internal fun reactionClick(isOn: Boolean, flip: () -> Unit): () -> Unit {
    val account = currentAccountGate()
    val haptics = LocalHapticFeedback.current
    return {
        account.run {
            haptics.performToggle(!isOn)
            flip()
        }
    }
}
