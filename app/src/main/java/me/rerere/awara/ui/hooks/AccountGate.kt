package me.rerere.awara.ui.hooks

import androidx.compose.runtime.Composable
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.stores.hasAccount

/**
 * 喜欢、关注、评论这些要有账号才能做的事。
 *
 * @property hasAccount 有没有账号，正在恢复登录也算有
 * @property userId 自己的 id，没登录或还在恢复时为空
 * @property openLogin 去登录页，登录完会回到这里
 */
internal class AccountGate(
    val hasAccount: Boolean,
    val userId: String?,
    val openLogin: () -> Unit,
) {
    /** 有账号就做 [action]，没有就去登录页。 */
    fun run(action: () -> Unit) = if (hasAccount) action() else openLogin()
}

/** 现在的登录情况，登录或退出后跟着变。 */
@Composable
internal fun currentAccountGate(): AccountGate {
    val account = LocalUserStore.current.collectAsState()
    val router = LocalRouterProvider.current
    return AccountGate(account.hasAccount, account.user?.id) { router.navigate("login") }
}
