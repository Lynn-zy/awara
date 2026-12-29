package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Deferred
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.ui.component.awara.AwaraFeedHeaderState
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.MasonryFeedScroll
import me.rerere.awara.ui.component.awara.WorkFeedScroll
import me.rerere.awara.ui.component.awara.takesOverDrags
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.FeedInsertion
import me.rerere.awara.ui.component.iwara.ImageFeed
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.VideoFeed
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.toParams
import me.rerere.awara.ui.component.iwara.rememberLastSeenInsertion
import me.rerere.awara.ui.page.index.IndexTabsState
import me.rerere.awara.ui.page.index.IndexVM

/** 工具行和第一排作品之间，除了列表自己的边距还要再空出这么多。 */
private val LIST_GAP_BELOW_HEADER = 9.dp

/** 发现页的两个列表，按标签的顺序。 */
enum class IndexMediaKind {
    VIDEO,
    IMAGE,
}

/**
 * 发现页的一个列表：内容、条件、滚到了哪里，以及能对它做的操作。
 *
 * @property lastSeenList 「上次看到这里」记在哪个列表名下，现在的条件不显示它时为空
 */
internal class DiscoverFeed(
    val feed: PagedFeedState<out Media>,
    val sort: String,
    val filters: List<FilterValue>,
    val scroll: WorkFeedScroll,
    val lastSeenList: LastSeenList?,
    val onPageChange: (Int) -> Deferred<RefreshResult>?,
    val onRefresh: () -> Deferred<RefreshResult>?,
    val onRetry: () -> Unit,
    val onLoadNext: () -> Unit,
    val onSortChange: (String) -> Unit,
    val onFiltersApply: (List<FilterValue>) -> Unit,
)

internal fun IndexVM.discoverFeed(kind: IndexMediaKind, tabs: IndexTabsState): DiscoverFeed =
    when (kind) {
        IndexMediaKind.VIDEO ->
            DiscoverFeed(
                feed = state.videos,
                sort = videoSort,
                filters = videoFilters,
                scroll = tabs.videos,
                lastSeenList =
                    LastSeenList.DiscoverVideos.takeIf { showsLastSeen(videoSort, videoFilters) },
                onPageChange = ::updateVideoPage,
                onRefresh = { loadVideoList(refresh = true) },
                onRetry = { loadVideoList(force = true) },
                onLoadNext = { loadNextVideos() },
                onSortChange = ::updateVideoSort,
                onFiltersApply = { applyVideoFilters(it) },
            )
        IndexMediaKind.IMAGE ->
            DiscoverFeed(
                feed = state.images,
                sort = imageSort,
                filters = imageFilters,
                scroll = tabs.images,
                lastSeenList =
                    LastSeenList.DiscoverImages.takeIf { showsLastSeen(imageSort, imageFilters) },
                onPageChange = ::updateImagePage,
                onRefresh = { loadImageList(refresh = true) },
                onRetry = { loadImageList(force = true) },
                onLoadNext = { loadNextImages() },
                onSortChange = ::updateImageSort,
                onFiltersApply = { applyImageFilters(it) },
            )
    }

/** 从新到旧排、又没有限定年份，才分得出哪些是上次浏览之后发布的。 */
private fun showsLastSeen(sort: String, filters: List<FilterValue>): Boolean =
    sort == SearchSort.DATE.apiValue && filters.none { it.key == FilterKeys.DATE }

/**
 * 发现页的一个列表和它的下拉刷新。
 *
 * @param isShown 现在显示的是不是这个列表
 * @param header 盖在列表上面的顶栏，跟着这个列表的滚动收起
 * @param drags 从顶栏上起手的拖动从这里交过来
 * @param contentPadding 列表四周要避开的顶栏、悬浮控件和系统栏
 */
@Composable
internal fun IndexMediaPage(
    page: DiscoverFeed,
    isShown: () -> Boolean,
    header: AwaraFeedHeaderState,
    drags: NestedScrollDispatcher,
    contentPadding: PaddingValues,
) {
    val direction = LocalLayoutDirection.current
    val topPadding = contentPadding.calculateTopPadding()
    val bottomPadding = contentPadding.calculateBottomPadding()
    val currentIsShown by rememberUpdatedState(isShown)
    val collapsesHeader =
        remember(header, page.scroll) {
            header.nestedScrollConnection(
                isShown = { currentIsShown() },
                distanceFromStart = { page.scroll.distanceFromStart },
            )
        }
    val insertion =
        rememberLastSeenInsertion(
            list = page.lastSeenList,
            feed = page.feed,
            scroll = page.scroll,
            conditions = page.filters.toParams(),
            isShown = isShown,
        )
    val listModifier =
        Modifier.fillMaxSize()
            .padding(
                start = contentPadding.calculateStartPadding(direction),
                end = contentPadding.calculateEndPadding(direction),
            )
    AwaraPullToRefresh(
        onRefresh = { page.onRefresh()?.await() ?: RefreshResult.Ignored },
        listState = page.scroll.list,
        enabled = !page.feed.waitsForFirstBatch,
        indicatorTop = topPadding,
    ) {
        Box(Modifier.fillMaxSize().nestedScroll(collapsesHeader).takesOverDrags(drags)) {
            IndexMediaList(
                feed = page.feed,
                scroll = page.scroll,
                onRetry = page.onRetry,
                onLoadNext = page.onLoadNext,
                modifier = listModifier,
                insertion = insertion,
                topPadding = topPadding + LIST_GAP_BELOW_HEADER,
                bottomPadding = bottomPadding,
            )
        }
    }
}

/** 首页里的作品列表：[scroll] 是网格就排视频，是瀑布流就排图片。 */
@Composable
internal fun IndexMediaList(
    feed: PagedFeedState<out Media>,
    scroll: WorkFeedScroll,
    onRetry: () -> Unit,
    onLoadNext: () -> Unit,
    modifier: Modifier,
    bottomPadding: Dp,
    topPadding: Dp = 0.dp,
    insertion: FeedInsertion? = null,
) {
    when (scroll) {
        is GridFeedScroll ->
            VideoFeed(
                feed = feed,
                videoOf = { it as Video },
                onRetry = onRetry,
                onLoadNext = onLoadNext,
                modifier = modifier,
                gridState = scroll.grid,
                overscrollEffect = scroll.overscroll,
                topPadding = topPadding,
                bottomPadding = bottomPadding,
                insertion = insertion,
            )
        is MasonryFeedScroll ->
            ImageFeed(
                feed = feed,
                imageOf = { it as Image },
                onRetry = onRetry,
                onLoadNext = onLoadNext,
                modifier = modifier,
                gridState = scroll.grid,
                overscrollEffect = scroll.overscroll,
                topPadding = topPadding,
                bottomPadding = bottomPadding,
                insertion = insertion,
            )
    }
}
