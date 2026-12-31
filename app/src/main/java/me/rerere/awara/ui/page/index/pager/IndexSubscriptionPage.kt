package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.ui.component.awara.AwaraFeedToolRow
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.page.index.IndexFeedsState
import me.rerere.awara.ui.page.index.IndexVM
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.collectAsState

/**
 * 订阅页：关注的人发布的视频和图片，标出上次看到哪里。骨架见 [IndexFeedPage]。
 *
 * 登录还没恢复时列表显示加载中，恢复失败显示原因和重试。
 *
 * @param index 当前账号能看到的内容
 * @param onReturnToTop 当前列表滚回顶部
 */
@Composable
internal fun IndexSubscriptionPage(
    vm: IndexVM,
    index: IndexVM.IndexState,
    state: IndexFeedsState,
    onReturnToTop: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val userStore = LocalUserStore.current
    val session = userStore.collectAsState().sessionStatus
    val feeds =
        IndexMediaKind.entries.map { kind ->
            val feed = vm.subscriptionFeed(kind, index, state)
            if (index.accountId == null && session == UserSessionStatus.RecoveryFailed) {
                feed.waitingForLogin(onRetry = { userStore.requestRecovery() })
            } else {
                feed
            }
        }
    val emptyText =
        if (index.followingCount == 0) R.string.subscription_empty_no_following
        else R.string.feed_empty
    IndexFeedPage(
        feeds = feeds,
        state = state,
        emptyText = stringResource(emptyText),
        onReturnToTop = onReturnToTop,
        actions = actions,
    ) { shown ->
        AwaraFeedToolRow(
            browseMode = shown.works.mode,
            onBrowseModeChange = vm::selectBrowseMode,
            collapseProgress = { state.header.toolRowCollapse },
        )
    }
}

private fun IndexVM.subscriptionFeed(
    kind: IndexMediaKind,
    index: IndexVM.IndexState,
    feeds: IndexFeedsState,
): IndexFeed =
    when (kind) {
        IndexMediaKind.VIDEO ->
            IndexFeed(
                works = index.subscriptionVideos,
                scroll = feeds.videos,
                loader = subscriptionVideoLoader,
                lastSeenList = index.accountId?.let(LastSeenList::subscribedVideos),
            )
        IndexMediaKind.IMAGE ->
            IndexFeed(
                works = index.subscriptionImages,
                scroll = feeds.images,
                loader = subscriptionImageLoader,
                lastSeenList = index.accountId?.let(LastSeenList::subscribedImages),
            )
    }

/** 登录没恢复时拿不到订阅，重试和下拉都是再恢复一次登录。 */
private fun IndexFeed.waitingForLogin(onRetry: () -> Unit): IndexFeed {
    val reason = UiText.Resource(R.string.user_session_recovery_failed)
    return IndexFeed(
        works = works.copy(uiState = UiState.Error(reason = reason)),
        scroll = scroll,
        onPageChange = { null },
        onRefresh = {
            onRetry()
            null
        },
        onRetry = onRetry,
        onLoadNext = {},
    )
}
