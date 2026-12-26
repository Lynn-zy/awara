package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraFeedHeaderState
import me.rerere.awara.ui.component.awara.AwaraFeedToolRow
import me.rerere.awara.ui.component.awara.AwaraFeedTopBar
import me.rerere.awara.ui.component.awara.AwaraFeedTopBarDefaults
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.dragsList
import me.rerere.awara.ui.component.awara.rememberAwaraPagerFling
import me.rerere.awara.ui.component.awara.rememberOutsideDragState
import me.rerere.awara.ui.component.awara.turnsPagesOverMovingList
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.DefaultWorkSortItems
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBar
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBarDefaults
import me.rerere.awara.ui.component.iwara.WorkFilterSheet
import me.rerere.awara.ui.component.iwara.WorkSortMenu
import me.rerere.awara.ui.component.iwara.param.workFilterCount
import me.rerere.awara.ui.component.iwara.resolveWorkSortItem
import me.rerere.awara.ui.component.iwara.showsWorkList
import me.rerere.awara.ui.page.index.IndexTabsState
import me.rerere.awara.ui.page.index.IndexVM

/**
 * 发现页：视频和图片两个列表，点标签或左右滑动切换，各记各的位置、页码、排序和筛选。
 *
 * 顶栏盖在列表上面，两个列表共用，往下滚时跟着收起。
 *
 * @param onReturnToTop 当前列表滚回顶部
 */
@Composable
internal fun IndexDiscoverPage(
    vm: IndexVM,
    tabs: IndexTabsState,
    onReturnToTop: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val pager = tabs.mediaPager
    val header = tabs.discoverHeader
    val feeds = IndexMediaKind.entries.map { vm.discoverFeed(it, tabs) }
    val shown = feeds[pager.currentPage]
    val drags = remember { IndexMediaKind.entries.map { NestedScrollDispatcher() } }
    var showsFilters by remember { mutableStateOf(false) }
    KeepHeaderInReach(header, pager, shown)

    AwaraPage(
        floatingBar = {
            WorkFeedFloatingBar(shown.feed, shown.scroll, shown.onPageChange, onReturnToTop)
        }
    ) { innerPadding ->
        val direction = LocalLayoutDirection.current
        val contentPadding =
            PaddingValues(
                start = innerPadding.calculateStartPadding(direction),
                top = innerPadding.calculateTopPadding() + AwaraFeedTopBarDefaults.expandedHeight,
                end = innerPadding.calculateEndPadding(direction),
                bottom =
                    innerPadding.calculateBottomPadding() + WorkFeedFloatingBarDefaults.clearance,
            )
        Box(Modifier.fillMaxSize()) {
            val fling = rememberAwaraPagerFling(pager)
            HorizontalPager(
                state = pager,
                modifier =
                    Modifier.fillMaxSize().turnsPagesOverMovingList(pager, fling) {
                        shown.scroll.list.isScrollInProgress
                    },
                flingBehavior = fling,
            ) { page ->
                IndexMediaPage(
                    page = feeds[page],
                    // 点标签后目标页马上变，当前页要滑过一半才变，两个都是它才算
                    isShown = { pager.currentPage == page && pager.targetPage == page },
                    header = header,
                    drags = drags[page],
                    contentPadding = contentPadding,
                )
            }
            AwaraFeedTopBar(
                tabs =
                    listOf(
                        stringResource(R.string.index_nav_video),
                        stringResource(R.string.index_nav_image),
                    ),
                pager = pager,
                // 画在列表上面，读屏仍然先读它
                modifier =
                    Modifier.semantics {
                            isTraversalGroup = true
                            traversalIndex = -1f
                        }
                        .dragsList(
                            rememberOutsideDragState(shown.scroll.list),
                            handOverTo = drags[pager.currentPage],
                        ),
                onSelectTab = { header.show() },
                shrinkProgress = { header.titleShrink },
                actions = actions,
                toolRow = {
                    DiscoverToolRow(
                        shown = shown,
                        collapseProgress = { header.toolRowCollapse },
                        onBrowseModeChange = vm::selectBrowseMode,
                        onFilterClick = { showsFilters = true },
                    )
                },
            )
        }
    }

    WorkFilterSheet(
        visible = showsFilters,
        initialFilters = shown.filters,
        target = pager.currentPage,
        showRating = true,
        onApply = { shown.onFiltersApply(it) },
        onDismissRequest = { showsFilters = false },
    )
}

@Composable
private fun DiscoverToolRow(
    shown: DiscoverFeed,
    collapseProgress: () -> Float,
    onBrowseModeChange: (BrowseMode) -> Unit,
    onFilterClick: () -> Unit,
) {
    var showsSortMenu by remember { mutableStateOf(false) }
    val sort = resolveWorkSortItem(shown.sort)
    AwaraFeedToolRow(
        browseMode = shown.feed.mode,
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

/** 切换列表时，以及列表不是被手指滚回开头时（翻页、刷新、加载失败、拉黑作者），把顶栏放出来。 */
@Composable
private fun KeepHeaderInReach(
    header: AwaraFeedHeaderState,
    pager: PagerState,
    shown: DiscoverFeed,
) {
    // 骨架、空状态和加载失败没有可滚的内容，算在开头
    val hasList by rememberUpdatedState(showsWorkList(shown.feed))
    val current by rememberUpdatedState(shown)
    LaunchedEffect(header, pager) {
        launch { snapshotFlow { pager.currentPage }.drop(1).collect { header.show() } }
        launch {
            snapshotFlow { if (hasList) current.scroll.distanceFromStart else 0f }
                .collect { distance -> if (distance != null) header.keepWithin(distance) }
        }
    }
}
