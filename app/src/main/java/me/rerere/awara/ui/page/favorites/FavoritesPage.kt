package me.rerere.awara.ui.page.favorites

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Video
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.MasonryFeedScroll
import me.rerere.awara.ui.component.awara.WorkFeedScroll
import me.rerere.awara.ui.component.awara.dragsList
import me.rerere.awara.ui.component.awara.rememberOutsideDragState
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.component.awara.takesOverDrags
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.ImageFeed
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.VideoFeed
import me.rerere.awara.ui.component.iwara.WORK_COUNT_TOOL_ROW_HEIGHT
import me.rerere.awara.ui.component.iwara.WorkCountToolRow
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBar
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBarDefaults
import me.rerere.awara.ui.component.iwara.listCover
import me.rerere.awara.ui.component.iwara.showsWorkList
import me.rerere.awara.ui.style.Awara
import org.koin.androidx.compose.koinViewModel

/**
 * 最爱页：顶栏下方是「视频 | 图片」标签栏，支持点按或左右滑动切换；
 * 两份列表各自记住页码与滚动位置，下拉刷新时标签栏和工具行保持不动，仅列表往下走。
 *
 * @param vm 最爱页 ViewModel
 * @param videoCoverOf 视频封面解析器，默认取 [Video.listCover]，供实验室与测试注入本地图
 * @param imageCoverOf 图片封面解析器，默认取 [Image.listCover]，供实验室与测试注入本地图
 */
@Composable
fun FavoritesPage(
    vm: FavoritesVM = koinViewModel(),
    videoCoverOf: (Video) -> Any? = Video::listCover,
    imageCoverOf: (Image) -> Any? = Image::listCover,
) {
    val router = LocalRouterProvider.current
    val scope = rememberCoroutineScope()
    val state = vm.state
    val pager = rememberPagerState { 2 }
    val videoGrid = rememberLazyGridState()
    val videoOverscroll = rememberOverscrollEffect()
    val videoScroll = remember(videoGrid, videoOverscroll) { GridFeedScroll(videoGrid, videoOverscroll) }
    val imageGrid = rememberLazyStaggeredGridState()
    val imageOverscroll = rememberOverscrollEffect()
    val imageScroll =
        remember(imageGrid, imageOverscroll) { MasonryFeedScroll(imageGrid, imageOverscroll) }
    val drags = remember { listOf(NestedScrollDispatcher(), NestedScrollDispatcher()) }
    val isVideos = pager.currentPage == 0
    val currentScroll = if (isVideos) videoScroll else imageScroll
    val onBack = rememberPageBack(leave = { router.popBackStack() })
    val pageSpring = Awara.motion.page

    AwaraPage(
        topBar = {
            AwaraTopBar(
                title = stringResource(R.string.favorites),
                onBack = onBack,
            )
        },
        floatingBar = {
            WorkFeedFloatingBar(
                feed = if (isVideos) state.videos else state.images,
                scroll = currentScroll,
                onPageChange = if (isVideos) vm::jumpToVideoPage else vm::jumpToImagePage,
                onReturnToTop = { scope.launch { currentScroll.returnToStart(pageSpring) } },
            )
        },
    ) { innerPadding ->
        val direction = LocalLayoutDirection.current
        val bottomClearance =
            innerPadding.calculateBottomPadding() + WorkFeedFloatingBarDefaults.clearance

        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        start = innerPadding.calculateStartPadding(direction),
                        end = innerPadding.calculateEndPadding(direction),
                    )
        ) {
            AwaraTabRow(
                tabs =
                    listOf(
                        stringResource(R.string.index_nav_video),
                        stringResource(R.string.index_nav_image),
                    ),
                pager = pager,
                modifier =
                    Modifier.fillMaxWidth()
                        .dragsList(
                            rememberOutsideDragState(currentScroll.list),
                            handOverTo = drags[pager.currentPage],
                        ),
            )

            AwaraPager(
                state = pager,
                isListMoving = { currentScroll.isMoving },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                if (page == 0) {
                    val feed = state.videos
                    FavoritesTabContainer(
                        feed = feed,
                        scroll = videoScroll,
                        drags = drags[0],
                        countPluralsRes = R.plurals.library_video_count,
                        onRefresh = {
                            vm.loadVideo(refresh = true)?.await() ?: RefreshResult.Ignored
                        },
                        onBrowseModeChange = vm::selectBrowseMode,
                    ) {
                        VideoFeed(
                            feed = feed,
                            videoOf = { it },
                            onRetry = { vm.loadVideo(force = true) },
                            onLoadNext = { vm.loadNextVideos() },
                            modifier = Modifier.fillMaxSize(),
                            gridState = videoScroll.grid,
                            overscrollEffect = videoScroll.overscroll,
                            topPadding = WORK_COUNT_TOOL_ROW_HEIGHT,
                            bottomPadding = bottomClearance,
                            emptyText = stringResource(R.string.favorites_videos_empty),
                            coverOf = videoCoverOf,
                        )
                    }
                } else {
                    val feed = state.images
                    FavoritesTabContainer(
                        feed = feed,
                        scroll = imageScroll,
                        drags = drags[1],
                        countPluralsRes = R.plurals.library_image_count,
                        onRefresh = {
                            vm.loadImages(refresh = true)?.await() ?: RefreshResult.Ignored
                        },
                        onBrowseModeChange = vm::selectBrowseMode,
                    ) {
                        ImageFeed(
                            feed = feed,
                            imageOf = { it },
                            onRetry = { vm.loadImages(force = true) },
                            onLoadNext = { vm.loadNextImages() },
                            modifier = Modifier.fillMaxSize(),
                            gridState = imageScroll.grid,
                            overscrollEffect = imageScroll.overscroll,
                            topPadding = WORK_COUNT_TOOL_ROW_HEIGHT,
                            bottomPadding = bottomClearance,
                            emptyText = stringResource(R.string.favorites_images_empty),
                            coverOf = imageCoverOf,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesTabContainer(
    feed: PagedFeedState<out Media>,
    scroll: WorkFeedScroll,
    drags: NestedScrollDispatcher,
    @PluralsRes countPluralsRes: Int,
    onRefresh: suspend () -> RefreshResult,
    onBrowseModeChange: (BrowseMode) -> Unit,
    list: @Composable () -> Unit,
) {
    val countText =
        if (feed.loadedPage != null) pluralStringResource(countPluralsRes, feed.total, feed.total)
        else ""
    AwaraPullToRefresh(
        onRefresh = onRefresh,
        listState = scroll.list,
        enabled = !feed.waitsForFirstBatch,
        indicatorTop = WORK_COUNT_TOOL_ROW_HEIGHT,
        modifier = Modifier.fillMaxSize().clipToBounds(),
    ) {
        Box(Modifier.fillMaxSize().takesOverDrags(drags)) {
            list()
            WorkCountToolRow(
                countText = countText,
                browseMode = feed.mode,
                onBrowseModeChange = onBrowseModeChange,
                scroll = scroll,
                scrollsAway = showsWorkList(feed),
            )
        }
    }
}
