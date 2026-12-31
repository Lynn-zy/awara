package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.ui.component.awara.AwaraFeedHeaderState
import me.rerere.awara.ui.component.awara.AwaraFeedTopBar
import me.rerere.awara.ui.component.awara.AwaraFeedTopBarDefaults
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.MasonryFeedScroll
import me.rerere.awara.ui.component.awara.WorkFeedScroll
import me.rerere.awara.ui.component.awara.dragsList
import me.rerere.awara.ui.component.awara.rememberOutsideDragState
import me.rerere.awara.ui.component.awara.takesOverDrags
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.ImageFeed
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader
import me.rerere.awara.ui.component.iwara.VideoFeed
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBar
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBarDefaults
import me.rerere.awara.ui.component.iwara.rememberLastSeenInsertion
import me.rerere.awara.ui.component.iwara.showsWorkList
import me.rerere.awara.ui.page.index.IndexFeedsState

/** 工具行和第一排作品之间，除了列表自己的边距还要再空出这么多。 */
private val LIST_GAP_BELOW_HEADER = 9.dp

/** 发现页、订阅页的两个列表，按标签的顺序。 */
enum class IndexMediaKind {
    VIDEO,
    IMAGE,
}

/**
 * 发现页、订阅页的一个列表：内容、滚到了哪里，以及能对它做的操作。
 *
 * @property lastSeenList 「上次看到这里」记在哪个列表名下，现在的条件不显示它时为空
 * @property conditions 现在的筛选条件，变了以后页码对应的内容也变了
 */
internal class IndexFeed(
    val works: PagedFeedState<out Media>,
    val scroll: WorkFeedScroll,
    val onPageChange: (Int) -> Deferred<RefreshResult>?,
    val onRefresh: () -> Deferred<RefreshResult>?,
    val onRetry: () -> Unit,
    val onLoadNext: () -> Unit,
    val lastSeenList: LastSeenList? = null,
    val conditions: Any = Unit,
) {
    /** 从 [loader] 加载的列表。 */
    constructor(
        works: PagedFeedState<out Media>,
        scroll: WorkFeedScroll,
        loader: PagedListLoader<*>,
        lastSeenList: LastSeenList?,
        conditions: Any = Unit,
    ) : this(
        works = works,
        scroll = scroll,
        onPageChange = loader::jumpPage,
        onRefresh = { loader.load(refresh = true) },
        onRetry = { loader.load(force = true) },
        onLoadNext = { loader.loadNext() },
        lastSeenList = lastSeenList,
        conditions = conditions,
    )
}

/**
 * 发现页和订阅页共用的骨架：「视频 | 图片」两个列表，点标签或左右滑动切换，各记各的位置和页码。
 *
 * 顶栏盖在列表上面，两个列表共用，往下滚时跟着收起。
 *
 * @param feeds 两个列表，按 [IndexMediaKind] 的顺序
 * @param emptyText 一部作品都没有时说什么
 * @param onReturnToTop 当前列表滚回顶部
 * @param toolRow 标签下面的工具行，正在看的是哪个列表从参数里拿
 */
@Composable
internal fun IndexFeedPage(
    feeds: List<IndexFeed>,
    state: IndexFeedsState,
    emptyText: String,
    onReturnToTop: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    toolRow: @Composable (shown: IndexFeed) -> Unit,
) {
    val pager = state.pager
    val header = state.header
    val shown = feeds[pager.currentPage]
    val drags = remember { IndexMediaKind.entries.map { NestedScrollDispatcher() } }
    KeepHeaderInReach(header, pager, shown)

    AwaraPage(
        floatingBar = {
            WorkFeedFloatingBar(shown.works, shown.scroll, shown.onPageChange, onReturnToTop)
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
            AwaraPager(
                state = pager,
                isListMoving = { shown.scroll.isMoving },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                RefreshableFeed(
                    page = feeds[page],
                    // 点标签后目标页马上变，当前页要滑过一半才变，两个都是它才算
                    isShown = { pager.currentPage == page && pager.targetPage == page },
                    emptyText = emptyText,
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
                toolRow = { toolRow(shown) },
            )
        }
    }
}

/** 切换列表时，以及列表不是被手指滚回开头时（翻页、刷新、加载失败、拉黑作者），把顶栏放出来。 */
@Composable
private fun KeepHeaderInReach(header: AwaraFeedHeaderState, pager: PagerState, shown: IndexFeed) {
    // 骨架、空状态和加载失败没有可滚的内容，算在开头
    val hasList by rememberUpdatedState(showsWorkList(shown.works))
    val current by rememberUpdatedState(shown)
    LaunchedEffect(header, pager) {
        launch { snapshotFlow { pager.currentPage }.drop(1).collect { header.show() } }
        launch {
            snapshotFlow { if (hasList) current.scroll.distanceFromStart else 0f }
                .collect { distance -> if (distance != null) header.keepWithin(distance) }
        }
    }
}

/**
 * 一个列表和它的下拉刷新。
 *
 * @param isShown 现在显示的是不是这个列表
 * @param header 盖在列表上面的顶栏，跟着这个列表的滚动收起
 * @param drags 从顶栏上起手的拖动从这里交过来
 * @param contentPadding 列表四周要避开的顶栏、悬浮控件和系统栏
 */
@Composable
private fun RefreshableFeed(
    page: IndexFeed,
    isShown: () -> Boolean,
    emptyText: String,
    header: AwaraFeedHeaderState,
    drags: NestedScrollDispatcher,
    contentPadding: PaddingValues,
) {
    val currentIsShown by rememberUpdatedState(isShown)
    val collapsesHeader =
        remember(header, page.scroll) {
            header.nestedScrollConnection(
                isShown = { currentIsShown() },
                distanceFromStart = { page.scroll.distanceFromStart },
            )
        }
    AwaraPullToRefresh(
        onRefresh = { page.onRefresh()?.await() ?: RefreshResult.Ignored },
        listState = page.scroll.list,
        enabled = !page.works.waitsForFirstBatch,
        indicatorTop = contentPadding.calculateTopPadding(),
    ) {
        Box(Modifier.fillMaxSize().nestedScroll(collapsesHeader).takesOverDrags(drags)) {
            WorkList(page, isShown, emptyText, contentPadding)
        }
    }
}

/** 位置是网格就排视频，是瀑布流就排图片。 */
@Composable
private fun WorkList(
    page: IndexFeed,
    isShown: () -> Boolean,
    emptyText: String,
    contentPadding: PaddingValues,
) {
    val insertion =
        rememberLastSeenInsertion(
            list = page.lastSeenList,
            feed = page.works,
            scroll = page.scroll,
            conditions = page.conditions,
            isShown = isShown,
        )
    val direction = LocalLayoutDirection.current
    val topPadding = contentPadding.calculateTopPadding() + LIST_GAP_BELOW_HEADER
    val bottomPadding = contentPadding.calculateBottomPadding()
    val modifier =
        Modifier.fillMaxSize()
            .padding(
                start = contentPadding.calculateStartPadding(direction),
                end = contentPadding.calculateEndPadding(direction),
            )
    when (val scroll = page.scroll) {
        is GridFeedScroll ->
            VideoFeed(
                feed = page.works,
                videoOf = { it as Video },
                onRetry = page.onRetry,
                onLoadNext = page.onLoadNext,
                modifier = modifier,
                gridState = scroll.grid,
                overscrollEffect = scroll.overscroll,
                topPadding = topPadding,
                bottomPadding = bottomPadding,
                insertion = insertion,
                emptyText = emptyText,
            )
        is MasonryFeedScroll ->
            ImageFeed(
                feed = page.works,
                imageOf = { it as Image },
                onRetry = page.onRetry,
                onLoadNext = page.onLoadNext,
                modifier = modifier,
                gridState = scroll.grid,
                overscrollEffect = scroll.overscroll,
                topPadding = topPadding,
                bottomPadding = bottomPadding,
                insertion = insertion,
                emptyText = emptyText,
            )
    }
}
