package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Video
import me.rerere.awara.ui.component.awara.AwaraBrowseModeControl
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.FeedScroll
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.MasonryFeedScroll
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.ImageFeed
import me.rerere.awara.ui.component.iwara.VideoFeed
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBar
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBarDefaults
import me.rerere.awara.ui.page.index.IndexTabsState
import me.rerere.awara.ui.page.index.IndexVM
import me.rerere.awara.ui.page.index.IndexVM.SubscriptionType
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.Awara

/**
 * 订阅页。登录还没恢复时显示进度或重试，恢复后才有列表。
 *
 * @param index 当前账号能看到的内容
 * @param onReturnToTop 列表滚回顶部
 */
@Composable
internal fun IndexSubscriptionPage(
    vm: IndexVM,
    index: IndexVM.IndexState,
    tabs: IndexTabsState,
    onReturnToTop: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val userStore = LocalUserStore.current
    val userState = userStore.collectAsState()
    val hasUser = userState.user != null
    val scroll = tabs.subscription(index.subscriptionType)
    AwaraPage(
        topBar = {
            AwaraTopBar(stringResource(R.string.index_nav_subscription), actions = actions)
        },
        floatingBar = {
            if (hasUser) {
                WorkFeedFloatingBar(
                    feed = index.subscriptions,
                    scroll = scroll,
                    onPageChange = vm::jumpToSubscriptionPage,
                    onReturnToTop = onReturnToTop,
                )
            }
        },
    ) { innerPadding ->
        when {
            hasUser -> SubscriptionList(vm, index, scroll, innerPadding)
            else ->
                Box(
                    Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    if (userState.sessionStatus == UserSessionStatus.RecoveryFailed) {
                        AwaraErrorState(
                            reason = stringResource(R.string.user_session_recovery_failed),
                            onRetry = { userStore.requestRecovery() },
                        )
                    } else {
                        AwaraLoadingIndicator()
                    }
                }
        }
    }
}

@Composable
private fun SubscriptionList(
    vm: IndexVM,
    index: IndexVM.IndexState,
    scroll: FeedScroll,
    innerPadding: PaddingValues,
) {
    val feed = index.subscriptions
    val direction = LocalLayoutDirection.current
    val bottomPadding =
        innerPadding.calculateBottomPadding() + WorkFeedFloatingBarDefaults.clearance
    AwaraPullToRefresh(
        onRefresh = { vm.loadSubscriptions(refresh = true)?.await() ?: RefreshResult.Ignored },
        listState = scroll.list,
        modifier =
            Modifier.padding(
                start = innerPadding.calculateStartPadding(direction),
                top = innerPadding.calculateTopPadding(),
                end = innerPadding.calculateEndPadding(direction),
            ),
        enabled = !feed.waitsForFirstBatch,
        header = { SubscriptionToolRow(vm, index) },
    ) {
        when (scroll) {
            is GridFeedScroll ->
                VideoFeed(
                    feed = feed,
                    videoOf = { it as Video },
                    onRetry = { vm.loadSubscriptions(force = true) },
                    onLoadNext = { vm.loadNextSubscriptions() },
                    modifier = Modifier.fillMaxSize(),
                    gridState = scroll.grid,
                    bottomPadding = bottomPadding,
                )
            is MasonryFeedScroll ->
                ImageFeed(
                    feed = feed,
                    imageOf = { it as Image },
                    onRetry = { vm.loadSubscriptions(force = true) },
                    onLoadNext = { vm.loadNextSubscriptions() },
                    modifier = Modifier.fillMaxSize(),
                    gridState = scroll.grid,
                    bottomPadding = bottomPadding,
                )
        }
    }
}

/** 左边选看视频还是图片，右边是全站共用的「瀑布 | 分页」。 */
@Composable
private fun SubscriptionToolRow(vm: IndexVM, index: IndexVM.IndexState) {
    var showsTypes by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            AwaraFilterChip(
                label = stringResource(index.subscriptionType.id),
                selected = false,
                onClick = { showsTypes = true },
                role = Role.Button,
            )
            val types = SubscriptionType.entries.map { it to stringResource(it.id) }
            AwaraDropdownMenu(
                expanded = showsTypes,
                onDismissRequest = { showsTypes = false },
            ) {
                types.forEach { (type, label) ->
                    item(
                        label = label,
                        selected = type == index.subscriptionType,
                        onClick = { vm.changeSubscriptionType(type) },
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        AwaraBrowseModeControl(index.subscriptions.mode, vm::selectBrowseMode)
    }
}
