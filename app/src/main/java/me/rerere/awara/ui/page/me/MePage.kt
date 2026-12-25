package me.rerere.awara.ui.page.me

import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraCountBadge
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraLargeTitlePage
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraProfileRow
import me.rerere.awara.ui.component.awara.AwaraProfileSubtitleTone
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraStatTileItem
import me.rerere.awara.ui.component.awara.AwaraStatTiles
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.page.follow.FollowTab
import me.rerere.awara.ui.page.index.IndexVM
import me.rerere.awara.ui.page.setting.VersionInfoFlow
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.Awara

/**
 * 「我的」：资料行、社交数字块、私信与通知、黑名单与设置及关于、退出登录。
 *
 * 登录后支持下拉刷新原位更新数字与未读数；未登录时仅显示资料行与黑名单、设置、关于。
 *
 * @param index 首页计数状态
 * @param scroll 页面外层持有的滚动状态，切换标签或界面风格时不丢位置
 * @param onRefresh 登录后下拉刷新数字与未读计数的挂起回调
 */
@Composable
internal fun MePage(
    index: IndexVM.IndexState,
    scroll: ScrollState,
    onRefresh: suspend () -> RefreshResult = { RefreshResult.Ignored },
) {
    val userStore = LocalUserStore.current
    val userState = userStore.collectAsState()
    val router = LocalRouterProvider.current
    val message = LocalMessageProvider.current
    val icons = Awara.icons
    val userId = userState.user?.id
    val title = stringResource(R.string.index_nav_me)
    val loggedOutText = stringResource(R.string.user_logged_out)
    var showsVersion by rememberSaveable { mutableStateOf(false) }
    var showsLogoutConfirm by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(userId) {
        if (userId == null) showsLogoutConfirm = false
    }
    VersionInfoFlow(visible = showsVersion, onDismiss = { showsVersion = false })

    AwaraAlertDialog(
        visible = showsLogoutConfirm,
        onDismissRequest = { showsLogoutConfirm = false },
        title = stringResource(R.string.me_logout_confirm_title),
        message = stringResource(R.string.me_logout_confirm_message),
        actions =
            listOf(
                AwaraDialogAction(
                    label = stringResource(R.string.cancel),
                    role = AwaraDialogActionRole.Cancel,
                    preferred = true,
                    onClick = { showsLogoutConfirm = false },
                ),
                AwaraDialogAction(
                    label = stringResource(R.string.logout),
                    role = AwaraDialogActionRole.Destructive,
                    onClick = {
                        showsLogoutConfirm = false
                        userStore.logout()
                        message.info { AwaraText(loggedOutText) }
                    },
                ),
            ),
    )

    AwaraLargeTitlePage(
        title = title,
        scroll = scroll,
        scrollOffsetPx = { scroll.value.toFloat() },
    ) { bottomInset, largeTitle ->
        AwaraPullToRefresh(
            onRefresh = onRefresh,
            listState = scroll,
            enabled = userId != null,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(bottom = bottomInset + Awara.spacing.group),
            ) {
                largeTitle()

                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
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
                    AwaraProfileRow(
                        title = account.title,
                        avatarModel = account.avatarModel,
                        avatarDisplayName = account.avatarDisplayName,
                        subtitle = account.subtitle,
                        subtitleTone = account.subtitleTone,
                        loading = account.isBusy,
                        onClick = openAccount,
                    )

                    if (userId != null) {
                        val unread = index.notificationCounts
                        val pendingRequests = unread.friendRequests
                        AwaraStatTiles(
                            items =
                                listOf(
                                    AwaraStatTileItem(
                                        label = stringResource(R.string.following),
                                        count = index.followingCount,
                                        onClick = {
                                            router.navigate(FollowTab.FOLLOWING.route(userId))
                                        },
                                    ),
                                    AwaraStatTileItem(
                                        label = stringResource(R.string.follower),
                                        count = index.followerCount,
                                        onClick = {
                                            router.navigate(FollowTab.FOLLOWER.route(userId))
                                        },
                                    ),
                                    AwaraStatTileItem(
                                        label = stringResource(R.string.friends),
                                        count = index.friendsCount,
                                        badgeCount = pendingRequests,
                                        badgeAccessibilityLabel =
                                            pendingRequests
                                                .takeIf { it > 0 }
                                                ?.let {
                                                    stringResource(
                                                        R.string.me_pending_friend_requests_a11y,
                                                        it,
                                                    )
                                                },
                                        onClick = {
                                            router.navigate("friends/$userId?self=true")
                                        },
                                    ),
                                )
                        )

                        val messages = stringResource(R.string.me_messages)
                        val notifications = stringResource(R.string.notifications)
                        val messagesBadge = unreadTrailingBadge(unread.messages)
                        val notificationsBadge = unreadTrailingBadge(unread.notifications)
                        AwaraListGroup {
                            item(
                                messages,
                                leadingIcon = icons.message,
                                leadingTone = AwaraItemTone.Accent,
                                trailing = messagesBadge,
                            ) {
                                router.navigate("conversations/$userId")
                            }
                            item(
                                notifications,
                                leadingIcon = icons.notifications,
                                leadingTone = AwaraItemTone.Highlight,
                                trailing = notificationsBadge,
                            ) {
                                router.navigate("notifications/$userId")
                            }
                        }
                    }

                    val blocklist = stringResource(R.string.user_blocklist)
                    val settings = stringResource(R.string.me_settings)
                    val about = stringResource(R.string.me_about)
                    AwaraListGroup {
                        item(
                            blocklist,
                            leadingIcon = icons.block,
                            leadingTone = AwaraItemTone.Neutral,
                        ) {
                            router.navigate("user_blocklist")
                        }
                        item(
                            settings,
                            leadingIcon = icons.settings,
                            leadingTone = AwaraItemTone.Neutral,
                        ) {
                            router.navigate("setting")
                        }
                        item(
                            about,
                            leadingIcon = icons.info,
                            leadingTone = AwaraItemTone.Accent,
                        ) {
                            showsVersion = true
                        }
                    }

                    if (userId != null) {
                        val logout = stringResource(R.string.logout)
                        val logoutSubtitle = stringResource(R.string.me_logout_subtitle)
                        AwaraListGroup {
                            item(
                                title = logout,
                                subtitle = logoutSubtitle,
                                destructive = true,
                            ) {
                                showsLogoutConfirm = true
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun unreadTrailingBadge(count: Int): (@Composable () -> Unit)? {
    if (count <= 0) return null
    val description = stringResource(R.string.me_unread_count_a11y, count)
    return { AwaraCountBadge(count = count, accessibilityLabel = description) }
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
    val subtitleTone: AwaraProfileSubtitleTone = AwaraProfileSubtitleTone.Secondary,
    val avatarModel: Any? = null,
    val avatarDisplayName: String? = null,
    val action: AccountAction?,
    val isBusy: Boolean = false,
)

@Composable
private fun accountRow(state: UserStoreState): AccountRow {
    val user = state.user
    if (user != null) {
        val displayName = resolveUserDisplayName(user)
        return AccountRow(
            title = displayName ?: stringResource(R.string.user_unknown),
            subtitle =
                user.username
                    ?.takeIf { it.isNotBlank() }
                    ?.let { stringResource(R.string.me_view_profile, it) },
            avatarModel = user.avatar?.toAvatarUrl(),
            avatarDisplayName = displayName,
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
                subtitleTone = AwaraProfileSubtitleTone.Warning,
                action = AccountAction.Retry,
            )
        UserSessionStatus.SessionExpired ->
            AccountRow(
                title = stringResource(R.string.user_session_expired),
                subtitle = stringResource(R.string.user_session_relogin_hint),
                subtitleTone = AwaraProfileSubtitleTone.Danger,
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
