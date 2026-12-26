package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.Deferred
import me.rerere.awara.ui.component.awara.AwaraFeedHeaderState
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.FeedScroll
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.MasonryFeedScroll
import me.rerere.awara.ui.component.awara.takesOverDrags
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.ImageFeed
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.VideoFeed
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.showsList
import me.rerere.awara.ui.page.index.IndexTabsState
import me.rerere.awara.ui.page.index.IndexVM

/** 发现页的两个列表，按标签的顺序。 */
enum class IndexMediaKind {
    VIDEO,
    IMAGE,
}

/** 发现页的一个列表：内容、条件、滚到了哪里，以及能对它做的操作。 */
internal class DiscoverFeed(
    val feed: PagedFeedState<*>,
    val sort: String,
    val filters: List<FilterValue>,
    val scroll: FeedScroll,
    val onPageChange: (Int) -> Deferred<RefreshResult>?,
    val onRefresh: () -> Deferred<RefreshResult>?,
    val onSortChange: (String) -> Unit,
    val onFiltersApply: (List<FilterValue>) -> Unit,
) {
    /** 离开头多少像素。骨架、空状态和加载失败没有可滚的内容，算在开头；列表还没排出来时为空。 */
    val distanceFromStart: Float?
        get() = if (feed.showsList) scroll.distanceFromStart else 0f
}

internal fun IndexVM.discoverFeed(kind: IndexMediaKind, tabs: IndexTabsState): DiscoverFeed =
    when (kind) {
        IndexMediaKind.VIDEO ->
            DiscoverFeed(
                feed = state.videos,
                sort = videoSort,
                filters = videoFilters,
                scroll = tabs.videos,
                onPageChange = ::updateVideoPage,
                onRefresh = { loadVideoList(refresh = true) },
                onSortChange = ::updateVideoSort,
                onFiltersApply = { applyVideoFilters(it) },
            )
        IndexMediaKind.IMAGE ->
            DiscoverFeed(
                feed = state.images,
                sort = imageSort,
                filters = imageFilters,
                scroll = tabs.images,
                onPageChange = ::updateImagePage,
                onRefresh = { loadImageList(refresh = true) },
                onSortChange = ::updateImageSort,
                onFiltersApply = { applyImageFilters(it) },
            )
    }

/**
 * 发现页的一个列表和它的下拉刷新。
 *
 * @param header 盖在列表上面的顶栏，跟着这个列表的滚动收起
 * @param drags 从顶栏上起手的拖动从这里交过来
 * @param contentPadding 列表四周要避开的顶栏、悬浮控件和系统栏
 */
@Composable
internal fun IndexMediaPage(
    vm: IndexVM,
    page: DiscoverFeed,
    header: AwaraFeedHeaderState,
    drags: NestedScrollDispatcher,
    contentPadding: PaddingValues,
) {
    val direction = LocalLayoutDirection.current
    val topPadding = contentPadding.calculateTopPadding()
    val bottomPadding = contentPadding.calculateBottomPadding()
    val collapsesHeader =
        remember(header, page.scroll) {
            header.nestedScrollConnection { page.scroll.distanceFromStart }
        }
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
            when (val scroll = page.scroll) {
                is GridFeedScroll ->
                    VideoFeed(
                        feed = vm.state.videos,
                        videoOf = { it },
                        onRetry = { vm.loadVideoList(force = true) },
                        onLoadNext = { vm.loadNextVideos() },
                        modifier = listModifier,
                        gridState = scroll.grid,
                        topPadding = topPadding,
                        bottomPadding = bottomPadding,
                    )
                is MasonryFeedScroll ->
                    ImageFeed(
                        feed = vm.state.images,
                        imageOf = { it },
                        onRetry = { vm.loadImageList(force = true) },
                        onLoadNext = { vm.loadNextImages() },
                        modifier = listModifier,
                        gridState = scroll.grid,
                        topPadding = topPadding,
                        bottomPadding = bottomPadding,
                    )
            }
        }
    }
}
