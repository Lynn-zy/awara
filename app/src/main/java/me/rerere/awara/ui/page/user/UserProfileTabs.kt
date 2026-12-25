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
import me.rerere.awara.data.dto.CommentCreationDto
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.SearchType
import me.rerere.awara.ui.LocalRouterProvider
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
import me.rerere.awara.ui.component.iwara.comment.CommentList
import me.rerere.awara.ui.component.iwara.comment.CommentState
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.toWorkSortItem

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
 * 作者主页留言标签页的状态与交互回调绑定。
 *
 * @property state 留言分页与回复栈状态
 * @property onPageChange 切换留言页码回调
 * @property onBack 返回上一级评论层级回调
 * @property onPush 进入二级回复层级回调
 * @property onPost 发表留言或回复挂起回调
 * @property onEdit 编辑留言挂起回调
 * @property onDelete 删除留言挂起回调
 */
internal data class AuthorCommentTabBinding(
    val state: CommentState,
    val onPageChange: (Int) -> Unit,
    val onBack: () -> Unit,
    val onPush: (String) -> Unit,
    val onPost: suspend (CommentCreationDto) -> Boolean,
    val onEdit: suspend (String, String) -> Boolean,
    val onDelete: suspend (String) -> Boolean,
)

/**
 * 用户主页视频、图片、播单与留言四标签分页容器。
 *
 * 保持黑名单豁免规则，完整展示作者本人作品与留言，视频/图片标签支持多维排序、标签与日期筛选及作者内搜索。
 *
 * @param isSearchActive 当前是否处于作者内搜索态，决定视频/图片排序选项集合
 * @param videoTab 视频标签页状态与回调绑定
 * @param imageTab 图片标签页状态与回调绑定
 * @param playlistTab 播单标签页状态与回调绑定
 * @param commentTab 留言标签页状态与回调绑定
 */
@Composable
internal fun UserProfileTabsPager(
    isSearchActive: Boolean,
    videoTab: AuthorMediaTabBinding<Video>,
    imageTab: AuthorMediaTabBinding<Image>,
    playlistTab: AuthorPlaylistTabBinding,
    commentTab: AuthorCommentTabBinding,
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
                selected = tabController.selectedPage == 3,
                onClick = { tabController.selectPage(3) },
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
                0 -> UserMediaTabPage(binding = videoTab, sortOptions = mediaSortOptions)

                1 -> UserMediaTabPage(binding = imageTab, sortOptions = mediaSortOptions)

                2 ->
                    PagedStaggeredGridPage(
                        feed = playlistTab.feed,
                        displayItems = playlistTab.feed.items,
                        displayUiState = playlistTab.feed.uiState,
                        itemKey = { it.id },
                        onPageChange = playlistTab.onPageChange,
                        onErrorRetry = playlistTab.onRetry,
                        onRefresh = playlistTab.onRefresh,
                        columns = DynamicStaggeredGridCells(150.dp, 2, 4),
                        paginationPadding = WindowInsets.navigationBars.asPaddingValues(),
                    ) { playlist ->
                        PlaylistCard(playlist) { router.navigate("playlist/${playlist.id}") }
                    }

                3 ->
                    CommentList(
                        modifier = Modifier.fillMaxSize(),
                        state = commentTab.state,
                        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
                        onPageChange = commentTab.onPageChange,
                        onBack = commentTab.onBack,
                        onPush = commentTab.onPush,
                        onPostReply = commentTab.onPost,
                        onEditComment = commentTab.onEdit,
                        onDeleteComment = commentTab.onDelete,
                        canPostReply = true,
                        isLocalFallback = false,
                    )
            }
        }
    }
}

@Composable
private fun <T : Media> UserMediaTabPage(
    binding: AuthorMediaTabBinding<T>,
    sortOptions: List<WorkSortItem>,
) {
    PagedStaggeredGridPage(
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
