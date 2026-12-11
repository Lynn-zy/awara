package me.rerere.awara.ui.page.playlist

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import me.rerere.awara.R
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.common.BackButton
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.ext.excludeBottom
import me.rerere.awara.ui.component.ext.onlyBottom
import me.rerere.awara.ui.component.iwara.PagedStaggeredGridPage
import me.rerere.awara.ui.component.iwara.PlaylistCard
import org.koin.androidx.compose.koinViewModel

/** 播单列表页：统一改用标准 `UiState` 与 `PagedStaggeredGridPage` 托管加载、错误重试与分页。 */
@Composable
fun PlaylistsPage(vm: PlaylistsVM = koinViewModel()) {
    val router = LocalRouterProvider.current
    // 采用 pinned 行为保持单行顶栏固定，避免二级页内容区高度跳变
    val appbarBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.playlist),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { BackButton() },
                scrollBehavior = appbarBehavior,
            )
        }
    ) { innerPadding ->
        PagedStaggeredGridPage(
            feed = vm.state.feed,
            displayItems = vm.state.feed.items,
            displayUiState = vm.state.feed.uiState,
            itemKey = { it.id },
            onPageChange = { vm.jumpToPage(it) },
            onErrorRetry = { vm.loadPlaylist(force = true) },
            onRefresh = { vm.loadPlaylist(refresh = true)?.await() ?: RefreshResult.Ignored },
            modifier = Modifier.padding(innerPadding.excludeBottom()),
            gridModifier = Modifier.nestedScroll(appbarBehavior.nestedScrollConnection),
            paginationPadding = innerPadding.onlyBottom(),
        ) { playlist ->
            PlaylistCard(playlist) { router.navigate("playlist/${playlist.id}") }
        }
    }
}
