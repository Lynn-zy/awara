package me.rerere.awara.ui.page.user

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Deferred
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.SearchType
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.rememberRowFeedScroll
import me.rerere.awara.ui.component.common.BetterTabBar
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.common.rememberPagerTabController
import me.rerere.awara.ui.component.ext.DynamicStaggeredGridCells
import me.rerere.awara.ui.component.iwara.DefaultWorkSortItems
import me.rerere.awara.ui.component.iwara.MediaCard
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedStaggeredGridPage
import me.rerere.awara.ui.component.iwara.PlaylistCard
import me.rerere.awara.ui.component.iwara.WorkSortAndFilterControls
import me.rerere.awara.ui.component.iwara.WorkSortItem
import me.rerere.awara.ui.component.iwara.comment.CommentAccess
import me.rerere.awara.ui.component.iwara.comment.CommentSection
import me.rerere.awara.ui.component.iwara.comment.CommentThreads
import me.rerere.awara.ui.component.iwara.comment.CommentWording
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.toWorkSortItem

private const val COMMENT_TAB = 3

/**
 * 作者主页视频或图片作品标签页的状态与交互回调绑定。
 *
 * @param T 媒体实体类型（[Video] 或 [Image]）
 * @property feed 当前分页列表状态
 * @property sort 当前生效的排序方式
 * @property filters 当前生效的标签与年月筛选列表
 * @property onPageChange 切换页码回调
 * @property onRetry 加载失败后的重试回调
 * @property onRefresh 下拉刷新挂起回调
 * @property onSortChange 切换排序方式回调
 * @property onFiltersApply 确认应用筛选条件回调
 */
internal data class AuthorMediaTabBinding<T : Media>(
    val feed: PagedFeedState<T>,
    val sort: SearchSort,
    val filters: List<FilterValue>,
    val onPageChange: (Int) -> Deferred<RefreshResult>?,
    val onRetry: () -> Unit,
    val onRefresh: suspend () -> RefreshResult,
    val onSortChange: (SearchSort) -> Unit,
    val onFiltersApply: (List<FilterValue>) -> Unit,
)

/**
 * 作者主页播单标签页的状态与交互回调绑定。
 *
 * @property feed 播单分页列表状态
 * @property onPageChange 切换播单页码回调
 * @property onRetry 加载失败后的重试回调
 * @property onRefresh 下拉刷新挂起回调
 */
internal data class AuthorPlaylistTabBinding(
    val feed: PagedFeedState<Playlist>,
    val onPageChange: (Int) -> Deferred<RefreshResult>?,
    val onRetry: () -> Unit,
    val onRefresh: suspend () -> RefreshResult,
)

/**
 * 用户主页视频、图片、播单与留言四标签分页容器。
 *
 * 保持黑名单豁免规则，完整展示作者本人的作品和他自己写的留言，别的黑名单里的人的留言照设置隐藏或收起；视频/图片标签支持多维排序、标签与日期筛选及作者内搜索。
 *
 * @param listModifier 挂在每个列表外面、下拉刷新里面
 * @param isSearchActive 当前是否处于作者内搜索态，决定视频/图片排序选项集合
 * @param videoTab 视频标签页状态与回调绑定
 * @param imageTab 图片标签页状态与回调绑定
 * @param playlistTab 播单标签页状态与回调绑定
 * @param comments 留言
 * @param authorId 主页是谁的
 * @param onStartTyping 开始写留言，这时要把头图和资料收起来
 */
@Composable
internal fun UserProfileTabsPager(
    listModifier: Modifier,
    isSearchActive: Boolean,
    videoTab: AuthorMediaTabBinding<Video>,
    imageTab: AuthorMediaTabBinding<Image>,
    playlistTab: AuthorPlaylistTabBinding,
    comments: CommentThreads,
    authorId: String?,
    onStartTyping: () -> Unit,
) {
    val router = LocalRouterProvider.current
    val mediaSortOptions: List<WorkSortItem> =
        remember(isSearchActive) {
            if (isSearchActive) {
                SearchType.VIDEO.availableSorts(isPureTagList = false).map {
                    it.toWorkSortItem(useSearchDateLabel = true)
                }
            } else {
                DefaultWorkSortItems
            }
        }

    Column(modifier = Modifier.fillMaxSize()) {
        val pagerState = rememberPagerState { 4 }
        val commentScroll = rememberRowFeedScroll()
        val tabController = rememberPagerTabController(pagerState)
        BetterTabBar(selectedTabIndex = tabController.selectedPage) {
            Tab(
                selected = tabController.selectedPage == 0,
                onClick = { tabController.selectPage(0) },
                text = { Text(stringResource(R.string.video)) },
            )
            Tab(
                selected = tabController.selectedPage == 1,
                onClick = { tabController.selectPage(1) },
                text = { Text(stringResource(R.string.image)) },
            )
            Tab(
                selected = tabController.selectedPage == 2,
                onClick = { tabController.selectPage(2) },
                text = { Text(stringResource(R.string.playlist)) },
            )
            Tab(
                selected = tabController.selectedPage == COMMENT_TAB,
                onClick = { tabController.selectPage(COMMENT_TAB) },
                text = { Text(stringResource(R.string.comments)) },
            )
        }

        Divider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { page ->
            when (page) {
                0 -> UserMediaTabPage(videoTab, mediaSortOptions, listModifier)

                1 -> UserMediaTabPage(imageTab, mediaSortOptions, listModifier)

                2 ->
                    PagedStaggeredGridPage(
                        feed = playlistTab.feed,
                        displayItems = playlistTab.feed.items,
                        displayUiState = playlistTab.feed.uiState,
                        itemKey = { it.id },
                        listModifier = listModifier,
                        onPageChange = playlistTab.onPageChange,
                        onErrorRetry = playlistTab.onRetry,
                        onRefresh = playlistTab.onRefresh,
                        columns = DynamicStaggeredGridCells(150.dp, 2, 4),
                        paginationPadding = WindowInsets.navigationBars.asPaddingValues(),
                    ) { playlist ->
                        PlaylistCard(playlist) { router.navigate("playlist/${playlist.id}") }
                    }

                COMMENT_TAB ->
                    CommentSection(
                        threads = comments,
                        scroll = commentScroll,
                        wording = CommentWording.Guestbook,
                        authorId = authorId,
                        access = CommentAccess.Open,
                        isActive = pagerState.targetPage == COMMENT_TAB,
                        listModifier = listModifier,
                        onStartTyping = onStartTyping,
                    )
            }
        }
    }
}

@Composable
private fun <T : Media> UserMediaTabPage(
    binding: AuthorMediaTabBinding<T>,
    sortOptions: List<WorkSortItem>,
    listModifier: Modifier,
) {
    PagedStaggeredGridPage(
        listModifier = listModifier,
        feed = binding.feed,
        displayItems = binding.feed.items,
        displayUiState = binding.feed.uiState,
        itemKey = { it.id },
        onPageChange = binding.onPageChange,
        onErrorRetry = binding.onRetry,
        onRefresh = binding.onRefresh,
        columns = DynamicStaggeredGridCells(150.dp, 2, 4),
        paginationPadding = WindowInsets.navigationBars.asPaddingValues(),
        paginationLeading = {
            WorkSortAndFilterControls(
                sort = binding.sort.apiValue,
                onSortChange = { rawSort ->
                    SearchSort.fromApiValue(rawSort)?.let(binding.onSortChange)
                },
                sortOptions = sortOptions,
                filterValues = binding.filters,
                onFiltersApply = binding.onFiltersApply,
                showRating = false,
            )
        },
    ) { media ->
        MediaCard(media = media)
    }
}
