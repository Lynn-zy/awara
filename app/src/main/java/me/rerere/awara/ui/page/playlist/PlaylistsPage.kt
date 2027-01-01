package me.rerere.awara.ui.page.playlist

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.coverUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraFeedTail
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPlaylistListSkeleton
import me.rerere.awara.ui.component.awara.AwaraPlaylistRow
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.LoadNextPageEffect
import me.rerere.awara.ui.component.awara.isNearEnd
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.FeedDisplay
import me.rerere.awara.ui.component.iwara.FeedFloatingBar
import me.rerere.awara.ui.component.iwara.FeedFrame
import me.rerere.awara.ui.component.iwara.ReturnToStartEffect
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBarDefaults
import me.rerere.awara.ui.component.iwara.display
import me.rerere.awara.ui.component.iwara.rowColumns
import me.rerere.awara.ui.style.Awara
import org.koin.androidx.compose.koinViewModel

private const val TAIL_KEY = "playlists_tail"

/**
 * 播单列表页：每行展示封面、播单名称与视频数，点击进入播单详情；
 * 支持下拉刷新、骨架屏、空态与错误重试，超出一页时复用共享页码条或瀑布续加载。
 *
 * @param vm 播单列表 ViewModel
 * @param coverOf 播单封面解析器，默认取 [Playlist.coverUrl]，供实验室与测试注入本地图
 */
@Composable
fun PlaylistsPage(
    vm: PlaylistsVM = koinViewModel(),
    coverOf: (Playlist) -> Any? = Playlist::coverUrl,
) {
    val router = LocalRouterProvider.current
    val scope = rememberCoroutineScope()
    val feed = vm.state.feed
    val gridState = rememberLazyGridState()
    val overscroll = rememberOverscrollEffect()
    val scroll = remember(gridState, overscroll) { GridFeedScroll(gridState, overscroll) }
    val showsList = feed.display(hasVisibleItems = feed.items.isNotEmpty()) == FeedDisplay.Items
    val elevated by
        remember(scroll, showsList) {
            derivedStateOf { showsList && (scroll.distanceFromStart ?: 0f) > 0f }
        }
    val onBack = rememberPageBack(leave = { router.popBackStack() })
    val pageSpring = Awara.motion.page

    ReturnToStartEffect(feed.batch) { gridState.requestScrollToItem(0) }
    LoadNextPageEffect(feed, isNearEnd = gridState::isNearEnd) { vm.loadNext() }

    AwaraPage(
        topBar = {
            AwaraTopBar(
                title = stringResource(R.string.playlist),
                onBack = onBack,
                elevated = elevated,
            )
        },
        floatingBar = {
            FeedFloatingBar(
                feed = feed,
                scroll = scroll,
                showsList = showsList,
                onPageChange = vm::jumpToPage,
                onReturnToTop = { scope.launch { scroll.returnToStart(pageSpring) } },
                modifier =
                    Modifier.padding(end = Awara.spacing.pageEdge, bottom = Awara.spacing.content),
            )
        },
    ) { innerPadding ->
        val direction = LocalLayoutDirection.current
        val bottomClearance =
            innerPadding.calculateBottomPadding() + WorkFeedFloatingBarDefaults.clearance
        AwaraPullToRefresh(
            onRefresh = { vm.loadPlaylist(refresh = true)?.await() ?: RefreshResult.Ignored },
            listState = scroll.list,
            enabled = !feed.waitsForFirstBatch,
            modifier =
                Modifier.fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        start = innerPadding.calculateStartPadding(direction),
                        end = innerPadding.calculateEndPadding(direction),
                    ),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val columns = rowColumns(maxWidth)
                FeedFrame(
                    feed = feed,
                    hasVisibleItems = feed.items.isNotEmpty(),
                    emptyIcon = Awara.icons.playlist,
                    emptyText = stringResource(R.string.playlists_empty),
                    topPadding = 0.dp,
                    bottomPadding = bottomClearance,
                    onRetry = { vm.loadPlaylist(force = true) },
                    skeleton = { AwaraPlaylistListSkeleton(columns = columns) },
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        state = gridState,
                        overscrollEffect = overscroll,
                        contentPadding = PaddingValues(bottom = bottomClearance),
                    ) {
                        items(feed.items, key = { it.id }) { playlist ->
                            AwaraPlaylistRow(
                                title = playlist.title,
                                coverModel = coverOf(playlist),
                                videoCount = playlist.numVideos,
                                subtitle =
                                    stringResource(R.string.playlist_num_videos, playlist.numVideos),
                                onClick = { router.navigate("playlist/${playlist.id}") },
                            )
                        }
                        if (feed.mode == BrowseMode.Waterfall) {
                            item(key = TAIL_KEY, span = { GridItemSpan(maxLineSpan) }) {
                                AwaraFeedTail(feed.tail, onLoadNext = { vm.loadNext() })
                            }
                        }
                    }
                }
            }
        }
    }
}
