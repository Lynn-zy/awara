package me.rerere.awara.ui.page.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalHapticFeedback
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.performToggle
import me.rerere.awara.ui.hooks.rememberIsBlocked
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.stores.hasAccount

/**
 * 喜欢、关注、播单这些要有账号才能做的事。
 *
 * @property hasAccount 有没有账号，正在恢复登录也算有
 * @property userId 自己的 id，没登录或还在恢复时为空
 */
internal class AccountGate(
    val hasAccount: Boolean,
    val userId: String?,
    private val openLogin: () -> Unit,
) {
    /** 有账号就做 [action]，没有就去登录页，登录完会回到这里。 */
    fun run(action: () -> Unit) = if (hasAccount) action() else openLogin()
}

@Composable
internal fun currentAccountGate(): AccountGate {
    val account = LocalUserStore.current.collectAsState()
    val router = LocalRouterProvider.current
    return AccountGate(account.hasAccount, account.user?.id) { router.navigate("login") }
}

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
