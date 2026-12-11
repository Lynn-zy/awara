package me.rerere.awara.ui.page.index

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExitToApp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FeaturedPlayList
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.iwara.Avatar
import me.rerere.awara.ui.component.iwara.RequireLoginVisible
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.stores.collectAsState

@Composable
fun ColumnScope.IndexDrawer(vm: IndexVM) {
    val userStore = LocalUserStore.current
    val userState = userStore.collectAsState()
    val router = LocalRouterProvider.current
    val message = LocalMessageProvider.current

    LaunchedEffect(userState.user?.id) {
        userState.user?.id?.let { userId -> vm.loadCounts(userId) }
    }

    val header = resolveDrawerHeaderModel(userState = userState)
    val onHeaderClick: () -> Unit = {
        when (val action = header.action) {
            is DrawerHeaderAction.OpenProfile -> router.navigate("user/${Uri.encode(action.profileId)}")
            DrawerHeaderAction.RetryRecovery -> userStore.requestRecovery()
            DrawerHeaderAction.OpenLogin -> router.navigate("login")
            DrawerHeaderAction.None -> Unit
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(16.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Avatar(
            modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            user = userState.user,
            onClick = onHeaderClick,
            showOnlineStatus = false,
        )
        Column(
            modifier =
                Modifier.weight(1f)
                    .clickable(
                        enabled = header.action != DrawerHeaderAction.None,
                        onClick = onHeaderClick,
                    )
        ) {
            Text(
                text = header.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )

            if (header.subtitle != null) {
                Text(
                    text = header.subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
            }
        }
        if (header.showRecoveringIndicator) {
            CircularProgressIndicator(
                modifier = Modifier.padding(horizontal = 8.dp).size(18.dp),
                strokeWidth = 2.dp,
            )
        }
        IconButton(
            onClick = {
                userStore.logout()
                message.info { Text(stringResource(R.string.user_logged_out)) }
            }
        ) {
            Icon(Icons.Outlined.ExitToApp, stringResource(R.string.logout))
        }
    }

    RequireLoginVisible {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        ) {
            Card(
                modifier = Modifier.weight(1f),
                onClick = { router.navigate("user/${userState.user?.id}/follow") },
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        text = vm.state.followingCount.toString(),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.following),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Card(
                modifier = Modifier.weight(1f),
                onClick = { router.navigate("user/${userState.user?.id}/follow") },
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        text = vm.state.followerCount.toString(),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.follower),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Card(
                modifier = Modifier.weight(1f),
                onClick = { router.navigate("friends/${userState.user?.id}?self=true") },
            ) {
                Box {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            text = vm.state.friendsCount.toString(),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(R.string.friends),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    if (vm.state.notificationCounts.friendRequests > 0) {
                        Badge(modifier = Modifier.padding(8.dp).align(Alignment.TopEnd)) {
                            Text(vm.state.notificationCounts.friendRequests.toString())
                        }
                    }
                }
            }
        }
    }

    RequireLoginVisible {
        DrawerItem(
            icon = { Icon(Icons.Outlined.FavoriteBorder, "Favorite") },
            label = { Text(stringResource(R.string.drawer_favorite)) },
            onClick = { router.navigate("favorites") },
        )
    }

    RequireLoginVisible {
        DrawerItem(
            icon = { Icon(Icons.Outlined.FeaturedPlayList, "PlayList") },
            label = { Text(stringResource(R.string.drawer_playlists)) },
            onClick = { userState.user?.id?.let { userId -> router.navigate("playlists/$userId") } },
        )
    }

    DrawerItem(
        icon = { Icon(Icons.Outlined.Download, "Downloads") },
        label = { Text(stringResource(R.string.drawer_downloads)) },
        onClick = { router.navigate("download") },
    )

    DrawerItem(
        icon = { Icon(Icons.Outlined.History, "History") },
        label = { Text(stringResource(R.string.drawer_history)) },
        onClick = { router.navigate("history") },
    )

    // 本地名单不依赖登录，和设置保持同级入口。
    DrawerItem(
        icon = { Icon(Icons.Outlined.Block, null) },
        label = { Text(stringResource(R.string.user_blocklist)) },
        onClick = { router.navigate("user_blocklist") },
    )

    DrawerItem(
        icon = { Icon(Icons.Outlined.Settings, "Settings") },
        label = { Text(stringResource(R.string.drawer_setting)) },
        onClick = { router.navigate("setting") },
    )
}

private sealed interface DrawerHeaderAction {
    data class OpenProfile(val profileId: String) : DrawerHeaderAction

    data object RetryRecovery : DrawerHeaderAction

    data object OpenLogin : DrawerHeaderAction

    data object None : DrawerHeaderAction
}

private data class DrawerHeaderModel(
    val title: String,
    val subtitle: String?,
    val showRecoveringIndicator: Boolean,
    val action: DrawerHeaderAction,
)

@Composable
private fun resolveDrawerHeaderModel(userState: UserStoreState): DrawerHeaderModel {
    val user = userState.user
    if (user != null) {
        val title =
            user.name?.takeIf { it.isNotBlank() }
                ?: user.username?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.user_unknown)
        val subtitle = user.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
        val action =
            user.profileIdentifier?.let(DrawerHeaderAction::OpenProfile) ?: DrawerHeaderAction.None
        return DrawerHeaderModel(
            title = title,
            subtitle = subtitle,
            showRecoveringIndicator = false,
            action = action,
        )
    }
    return when (userState.sessionStatus) {
        UserSessionStatus.Recovering ->
            DrawerHeaderModel(
                title = stringResource(R.string.user_session_recovering),
                subtitle = null,
                showRecoveringIndicator = true,
                action = DrawerHeaderAction.None,
            )

        UserSessionStatus.RecoveryFailed ->
            DrawerHeaderModel(
                title = stringResource(R.string.user_session_recovery_failed),
                subtitle = stringResource(R.string.user_session_tap_to_retry),
                showRecoveringIndicator = false,
                action = DrawerHeaderAction.RetryRecovery,
            )

        UserSessionStatus.SessionExpired ->
            DrawerHeaderModel(
                title = stringResource(R.string.user_session_expired),
                subtitle = stringResource(R.string.user_session_relogin_hint),
                showRecoveringIndicator = false,
                action = DrawerHeaderAction.OpenLogin,
            )

        UserSessionStatus.LoggedOut,
        UserSessionStatus.Authenticated ->
            DrawerHeaderModel(
                title = stringResource(R.string.user_not_logged_in),
                subtitle = null,
                showRecoveringIndicator = false,
                action = DrawerHeaderAction.OpenLogin,
            )
    }
}

@Composable
private fun DrawerItem(
    icon: @Composable () -> Unit,
    label: @Composable () -> Unit,
    tail: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    ProvideTextStyle(MaterialTheme.typography.titleMedium) {
        Surface(
            // tonalElevation = 4.dp,
            // shadowElevation = 4.dp,
            shape = RoundedCornerShape(50),
            onClick = { onClick() },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
            ) {
                icon()
                label()
                Spacer(modifier = Modifier.weight(1f))
                tail()
            }
        }
    }
}
