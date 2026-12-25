package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.OnlineMediaPagedGrid
import me.rerere.awara.ui.page.index.IndexVM
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.collectAsState

/** 订阅页。登录还没恢复时显示进度或重试，恢复后才有列表。 */
@Composable
internal fun IndexSubscriptionPage(
    vm: IndexVM,
    index: IndexVM.IndexState,
    gridState: LazyStaggeredGridState,
    actions: @Composable RowScope.() -> Unit,
) {
    val userStore = LocalUserStore.current
    val userState = userStore.collectAsState()
    AwaraPage(
        topBar = {
            AwaraTopBar(stringResource(R.string.index_nav_subscription), actions = actions)
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            when {
                userState.user != null -> SubscriptionGrid(vm, index, gridState)
                userState.sessionStatus == UserSessionStatus.RecoveryFailed ->
                    AwaraErrorState(
                        reason = stringResource(R.string.user_session_recovery_failed),
                        onRetry = { userStore.requestRecovery() },
                    )
                else -> AwaraLoadingIndicator()
            }
        }
    }
}

/** 订阅作品网格，附带视频/图片类型切换入口。 */
@Composable
private fun SubscriptionGrid(
    vm: IndexVM,
    index: IndexVM.IndexState,
    gridState: LazyStaggeredGridState,
) {
    OnlineMediaPagedGrid(
        gridState = gridState,
        feed = index.subscriptions,
        authorId = { it.user?.id },
        mediaOf = { it },
        itemKey = { it.id },
        onPageChange = vm::jumpToSubscriptionPage,
        onErrorRetry = { vm.loadSubscriptions(force = true) },
        onRefresh = { vm.loadSubscriptions(refresh = true)?.await() ?: RefreshResult.Ignored },
        paginationLeading = {
            var showDropdown by remember { mutableStateOf(false) }
            // 使用 Box 隔离下拉菜单并稳固锚点，避免菜单展开时向 Row 泄漏子节点触发间距右移
            Box {
                FilledTonalButton(onClick = { showDropdown = true }) {
                    Text(stringResource(index.subscriptionType.id))
                }
                DropdownMenu(
                    expanded = showDropdown,
                    onDismissRequest = { showDropdown = false },
                ) {
                    IndexVM.SubscriptionType.values().forEach { type ->
                        DropdownMenuItem(
                            text = { Text(stringResource(type.id)) },
                            onClick = {
                                vm.changeSubscriptionType(type)
                                showDropdown = false
                            },
                        )
                    }
                }
            }
        },
    )
}
