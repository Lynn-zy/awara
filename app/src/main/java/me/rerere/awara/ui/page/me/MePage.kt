package me.rerere.awara.ui.page.me

import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.page.follow.FollowTab
import me.rerere.awara.ui.page.index.IndexVM
import me.rerere.awara.ui.page.setting.VersionInfoFlow
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.Awara

/** 「我的」：账号、社交、黑名单和设置的入口。和账号有关的登录后才显示。 */
@Composable
internal fun MePage(index: IndexVM.IndexState, scroll: ScrollState) {
    val userStore = LocalUserStore.current
    val userState = userStore.collectAsState()
    val router = LocalRouterProvider.current
    val message = LocalMessageProvider.current
    val icons = Awara.icons
    val userId = userState.user?.id
    var showsVersion by rememberSaveable { mutableStateOf(false) }
    VersionInfoFlow(visible = showsVersion, onDismiss = { showsVersion = false })

    AwaraPage(topBar = { AwaraTopBar(stringResource(R.string.index_nav_me)) }) { innerPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(innerPadding)
                    .padding(horizontal = Awara.spacing.pageEdge, vertical = Awara.spacing.content),
            verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
        ) {
            val account = accountRow(userState)
            val openAccount: (() -> Unit)? =
                when (val action = account.action) {
                    is AccountAction.OpenProfile -> {
                        { router.navigate("user/${Uri.encode(action.profileId)}") }
                    }
                    AccountAction.Retry -> {
                        { userStore.requestRecovery() }
                    }
                    AccountAction.Login -> {
                        { router.navigate("login") }
                    }
                    null -> null
                }
            AwaraListGroup {
                item(
                    account.title,
                    subtitle = account.subtitle,
                    leadingIcon = icons.user,
                    trailing =
                        if (account.isBusy) {
                            { AwaraLoadingIndicator(Modifier.size(24.dp), prominent = false) }
                        } else {
                            null
                        },
                    onClick = openAccount,
                )
            }

            if (userId != null) {
                val following = stringResource(R.string.following)
                val followers = stringResource(R.string.follower)
                val friends = stringResource(R.string.friends)
                AwaraListGroup {
                    item(following, trailingText = index.followingCount?.toString()) {
                        router.navigate(FollowTab.FOLLOWING.route(userId))
                    }
                    item(followers, trailingText = index.followerCount?.toString()) {
                        router.navigate(FollowTab.FOLLOWER.route(userId))
                    }
                    item(friends, trailingText = index.friendsCount?.toString()) {
                        router.navigate("friends/$userId?self=true")
                    }
                }

                val messages = stringResource(R.string.me_messages)
                val notifications = stringResource(R.string.notifications)
                val unread = index.notificationCounts
                AwaraListGroup {
                    item(
                        messages,
                        leadingIcon = icons.message,
                        trailingText = unread.messages.takeIf { it > 0 }?.toString(),
                    ) {
                        router.navigate("conversations/$userId")
                    }
                    item(
                        notifications,
                        leadingIcon = icons.notifications,
                        leadingTone = AwaraItemTone.Highlight,
                        trailingText = unread.notifications.takeIf { it > 0 }?.toString(),
                    ) {
                        router.navigate("notifications/$userId")
                    }
                }
            }

            val blocklist = stringResource(R.string.user_blocklist)
            val settings = stringResource(R.string.me_settings)
            val about = stringResource(R.string.me_about)
            AwaraListGroup {
                item(blocklist, leadingIcon = icons.block, leadingTone = AwaraItemTone.Neutral) {
                    router.navigate("user_blocklist")
                }
                item(settings, leadingIcon = icons.settings, leadingTone = AwaraItemTone.Neutral) {
                    router.navigate("setting")
                }
                item(about, leadingIcon = icons.info) { showsVersion = true }
            }

            if (userId != null) {
                val logout = stringResource(R.string.logout)
                AwaraListGroup {
                    item(logout, destructive = true) {
                        userStore.logout()
                        message.info { AwaraText(stringResource(R.string.user_logged_out)) }
                    }
                }
            }
        }
    }
}

private sealed interface AccountAction {
    data class OpenProfile(val profileId: String) : AccountAction

    data object Retry : AccountAction

    data object Login : AccountAction
}

/** @property action 点这一行做什么，为空时不可点 */
private data class AccountRow(
    val title: String,
    val subtitle: String?,
    val action: AccountAction?,
    val isBusy: Boolean = false,
)

@Composable
private fun accountRow(state: UserStoreState): AccountRow {
    val user = state.user
    if (user != null) {
        return AccountRow(
            title =
                user.name?.takeIf { it.isNotBlank() }
                    ?: user.username?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.user_unknown),
            subtitle =
                user.username
                    ?.takeIf { it.isNotBlank() }
                    ?.let { stringResource(R.string.me_view_profile, it) },
            action = user.profileIdentifier?.let(AccountAction::OpenProfile),
        )
    }
    return when (state.sessionStatus) {
        UserSessionStatus.Recovering ->
            AccountRow(
                title = stringResource(R.string.user_session_recovering),
                subtitle = null,
                action = null,
                isBusy = true,
            )
        UserSessionStatus.RecoveryFailed ->
            AccountRow(
                title = stringResource(R.string.user_session_recovery_failed),
                subtitle = stringResource(R.string.user_session_tap_to_retry),
                action = AccountAction.Retry,
            )
        UserSessionStatus.SessionExpired ->
            AccountRow(
                title = stringResource(R.string.user_session_expired),
                subtitle = stringResource(R.string.user_session_relogin_hint),
                action = AccountAction.Login,
            )
        UserSessionStatus.LoggedOut,
        UserSessionStatus.Authenticated ->
            AccountRow(
                title = stringResource(R.string.user_not_logged_in),
                subtitle = stringResource(R.string.me_tap_to_login),
                action = AccountAction.Login,
            )
    }
}
