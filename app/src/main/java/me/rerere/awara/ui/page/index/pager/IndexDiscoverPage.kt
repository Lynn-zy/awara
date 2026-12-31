package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.ui.component.awara.AwaraFeedToolRow
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.DefaultWorkSortItems
import me.rerere.awara.ui.component.iwara.WorkFilterSheet
import me.rerere.awara.ui.component.iwara.WorkSortMenu
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.toParams
import me.rerere.awara.ui.component.iwara.param.workFilterCount
import me.rerere.awara.ui.component.iwara.resolveWorkSortItem
import me.rerere.awara.ui.page.index.IndexFeedsState
import me.rerere.awara.ui.page.index.IndexVM

/**
 * 发现页：全站的视频和图片，两个列表各记各的排序和筛选。骨架见 [IndexFeedPage]。
 *
 * @param onReturnToTop 当前列表滚回顶部
 */
@Composable
internal fun IndexDiscoverPage(
    vm: IndexVM,
    state: IndexFeedsState,
    onReturnToTop: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val lists = IndexMediaKind.entries.map { vm.discoverList(it, state) }
    val shown = lists[state.pager.currentPage]
    var showsFilters by remember { mutableStateOf(false) }

    IndexFeedPage(
        feeds = lists.map { it.feed },
        state = state,
        emptyText = stringResource(R.string.feed_empty),
        onReturnToTop = onReturnToTop,
        actions = actions,
    ) {
        DiscoverToolRow(
            shown = shown,
            onBrowseModeChange = vm::selectBrowseMode,
            onFilterClick = { showsFilters = true },
            collapseProgress = { state.header.toolRowCollapse },
        )
    }

    WorkFilterSheet(
        visible = showsFilters,
        initialFilters = shown.filters,
        target = state.pager.currentPage,
        showRating = true,
        onApply = { shown.onFiltersApply(it) },
        onDismissRequest = { showsFilters = false },
    )
}

/** 发现页的一个列表，和它现在按什么排、筛了什么。 */
private class DiscoverList(
    val feed: IndexFeed,
    val sort: String,
    val filters: List<FilterValue>,
    val onSortChange: (String) -> Unit,
    val onFiltersApply: (List<FilterValue>) -> Unit,
)

private fun IndexVM.discoverList(kind: IndexMediaKind, feeds: IndexFeedsState): DiscoverList =
    when (kind) {
        IndexMediaKind.VIDEO ->
            DiscoverList(
                feed =
                    IndexFeed(
                        works = state.videos,
                        scroll = feeds.videos,
                        loader = videoLoader,
                        lastSeenList =
                            LastSeenList.DiscoverVideos.takeIf {
                                showsLastSeen(videoSort, videoFilters)
                            },
                        conditions = videoFilters.toParams(),
                    ),
                sort = videoSort,
                filters = videoFilters,
                onSortChange = ::updateVideoSort,
                onFiltersApply = { applyVideoFilters(it) },
            )
        IndexMediaKind.IMAGE ->
            DiscoverList(
                feed =
                    IndexFeed(
                        works = state.images,
                        scroll = feeds.images,
                        loader = imageLoader,
                        lastSeenList =
                            LastSeenList.DiscoverImages.takeIf {
                                showsLastSeen(imageSort, imageFilters)
                            },
                        conditions = imageFilters.toParams(),
                    ),
                sort = imageSort,
                filters = imageFilters,
                onSortChange = ::updateImageSort,
                onFiltersApply = { applyImageFilters(it) },
            )
    }

/** 从新到旧排、又没有限定年份，才分得出哪些是上次浏览之后发布的。 */
private fun showsLastSeen(sort: String, filters: List<FilterValue>): Boolean =
    sort == SearchSort.DATE.apiValue && filters.none { it.key == FilterKeys.DATE }

@Composable
private fun DiscoverToolRow(
    shown: DiscoverList,
    onBrowseModeChange: (BrowseMode) -> Unit,
    onFilterClick: () -> Unit,
    collapseProgress: () -> Float,
) {
    var showsSortMenu by remember { mutableStateOf(false) }
    val sort = resolveWorkSortItem(shown.sort)
    AwaraFeedToolRow(
        browseMode = shown.feed.works.mode,
        onBrowseModeChange = onBrowseModeChange,
        sortLabel = stringResource(sort.labelRes),
        sortSelected = sort != DefaultWorkSortItems.first(),
        onSortClick = { showsSortMenu = true },
        sortMenu = {
            WorkSortMenu(
                expanded = showsSortMenu,
                currentSort = shown.sort,
                onSelectSort = shown.onSortChange,
                onDismissRequest = { showsSortMenu = false },
            )
        },
        filterCount = workFilterCount(shown.filters, showRating = true),
        onFilterClick = onFilterClick,
        collapseProgress = collapseProgress,
    )
}
