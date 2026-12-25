package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import kotlinx.coroutines.Deferred
import me.rerere.awara.data.entity.Media
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.DefaultWorkSortItems
import me.rerere.awara.ui.component.iwara.OnlineMediaPagedGrid
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.WorkSortAndFilterControls
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.page.index.IndexVM

/** 首页媒体分页类型，区分视频流与图片流以复用同一网格页面实现。 */
enum class IndexMediaKind {
    VIDEO,
    IMAGE,
}

private data class IndexMediaBinding(
    val feed: PagedFeedState<Media>,
    val sort: String,
    val filters: List<FilterValue>,
    val onPageChange: (Int) -> Deferred<RefreshResult>?,
    val onReload: (Boolean) -> Deferred<RefreshResult>?,
    val onSortChange: (String) -> Unit,
    val onFiltersApply: (List<FilterValue>) -> Deferred<RefreshResult>?,
)

/** 首页视频与图片共享分页网格页面，统一接入本地黑名单过滤、排序筛选及下拉刷新。 */
@Composable
fun IndexMediaPage(vm: IndexVM, kind: IndexMediaKind, gridState: LazyStaggeredGridState) {
    val binding =
        when (kind) {
            IndexMediaKind.VIDEO ->
                IndexMediaBinding(
                    feed = vm.state.videos,
                    sort = vm.videoSort,
                    filters = vm.videoFilters,
                    onPageChange = vm::updateVideoPage,
                    onReload = { refresh ->
                        vm.loadVideoList(force = !refresh, refresh = refresh)
                    },
                    onSortChange = vm::updateVideoSort,
                    onFiltersApply = vm::applyVideoFilters,
                )

            IndexMediaKind.IMAGE ->
                IndexMediaBinding(
                    feed = vm.state.images,
                    sort = vm.imageSort,
                    filters = vm.imageFilters,
                    onPageChange = vm::updateImagePage,
                    onReload = { refresh ->
                        vm.loadImageList(force = !refresh, refresh = refresh)
                    },
                    onSortChange = vm::updateImageSort,
                    onFiltersApply = vm::applyImageFilters,
                )
        }

    OnlineMediaPagedGrid(
        feed = binding.feed,
        gridState = gridState,
        authorId = { it.user?.id },
        mediaOf = { it },
        itemKey = { it.id },
        onPageChange = binding.onPageChange,
        onErrorRetry = { binding.onReload(false) },
        onRefresh = { binding.onReload(true)?.await() ?: RefreshResult.Ignored },
        paginationLeading = {
            WorkSortAndFilterControls(
                sort = binding.sort,
                onSortChange = binding.onSortChange,
                sortOptions = DefaultWorkSortItems,
                filterValues = binding.filters,
                onFiltersApply = { nextFilters -> binding.onFiltersApply(nextFilters) },
                showRating = true,
            )
        },
    )
}
