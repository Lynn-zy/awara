package me.rerere.awara.ui.page.playlist

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.coverUrl
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPlaylistHeader
import me.rerere.awara.ui.component.awara.AwaraPlaylistHeaderSkeleton
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.CollapsibleTop
import me.rerere.awara.ui.component.awara.FingerSpeed
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.REST_PX
import me.rerere.awara.ui.component.awara.collapses
import me.rerere.awara.ui.component.awara.dragsList
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.awara.measures
import me.rerere.awara.ui.component.awara.rememberOutsideDragState
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.component.awara.takesOverDrags
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.VideoFeed
import me.rerere.awara.ui.component.iwara.WORK_COUNT_TOOL_ROW_HEIGHT
import me.rerere.awara.ui.component.iwara.WorkCountToolRow
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBar
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBarDefaults
import me.rerere.awara.ui.component.iwara.listCover
import me.rerere.awara.ui.component.iwara.showsWorkList
import me.rerere.awara.ui.hooks.BlockedDisplay
import me.rerere.awara.ui.hooks.rememberBlockedDisplay
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraSpring
import org.koin.androidx.compose.koinViewModel

private val TOP_BAR_ELEVATE_THRESHOLD = 10.dp
private val TITLE_FADE_SPAN = 40.dp

/**
 * 播单详情页头部折叠状态：控制顶部封面拼图与标题区 1:1 跟手收起与展开，
 * 并在配置变更或系统回收后恢复折叠位置。
 */
@Stable
private class PlaylistHeaderCollapseState(
    initialOffset: Float = 0f,
    initialFullyCollapsed: Boolean = false,
) : CollapsibleTop {
    var height by mutableFloatStateOf(0f)
        private set

    var titleTop by mutableFloatStateOf(0f)

    private var rawOffset by mutableFloatStateOf(initialOffset)
    private var fullyCollapsed by mutableStateOf(initialFullyCollapsed)
    private var expandJob: Job? = null

    /** 当前头部纵向位移，范围 `[-height, 0f]`。 */
    val offset: Float
        get() =
            when {
                height <= 0f -> 0f
                fullyCollapsed -> -height
                else -> rawOffset.coerceIn(-height, 0f)
            }

    /** 头部是否已完全滚出顶栏上方。 */
    val isFullyCollapsed: Boolean
        get() = height > 0f && (fullyCollapsed || offset <= -height + REST_PX)

    fun updateHeight(measuredHeight: Float) {
        height = measuredHeight.coerceAtLeast(0f)
        if (fullyCollapsed && height > 0f) {
            rawOffset = -height
        } else {
            rawOffset = rawOffset.coerceIn(-height, 0f)
        }
    }

    /** 立即中断正在进行的展开动画，让手指按住或反向拖动直接接管。 */
    fun cancelExpand() {
        expandJob?.cancel()
        expandJob = null
    }

    override fun drag(deltaY: Float): Float {
        cancelExpand()
        if (height <= 0f) return 0f
        val current = offset
        val next = (current + deltaY).coerceIn(-height, 0f)
        rawOffset = next
        fullyCollapsed = height > 0f && next <= -height + REST_PX
        return next - current
    }

    override fun canMove(directionY: Float): Boolean =
        if (directionY < 0f) height + offset > REST_PX else -offset > REST_PX

    /** 平滑展开头部回到最顶部；新触发或手指接触时会打断未完成的动画。 */
    fun startExpand(scope: CoroutineScope, spring: AwaraSpring) {
        cancelExpand()
        val start = offset
        fullyCollapsed = false
        if (start >= 0f || spring.instant) {
            rawOffset = 0f
            return
        }
        expandJob =
            scope.launch {
                AnimationState(initialValue = start).animateTo(0f, spring.spec(REST_PX)) {
                    rawOffset = value.coerceIn(-height, 0f)
                }
            }
    }

    companion object {
        val Saver =
            listSaver<PlaylistHeaderCollapseState, Any>(
                save = { listOf(it.rawOffset, it.fullyCollapsed) },
                restore = { saved ->
                    PlaylistHeaderCollapseState(
                        initialOffset = saved[0] as Float,
                        initialFullyCollapsed = saved[1] as Boolean,
                    )
                },
            )
    }
}

/**
 * 播单详情页：顶部展示居中封面拼图、播单名称与「作者　共 N 个视频」，头部滑走后顶栏显示播单名称；
 * 下方工具行显示总数与全站共用的「瀑布 | 分页」，列表使用 [VideoFeed] 承载布局、黑名单、翻页与瀑布加载。
 * 翻页后回到列表开头并保持头部留在上面，点回顶时展开头部回到最顶部。
 *
 * @param vm 播单详情 ViewModel
 * @param coverOf 视频封面解析器，默认取 [Video.listCover]，供实验室与测试注入本地图
 */
@Composable
fun PlaylistDetailPage(
    vm: PlaylistDetailVM = koinViewModel(),
    coverOf: (Video) -> Any? = Video::listCover,
) {
    val router = LocalRouterProvider.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val state = vm.state
    val feed = state.feed
    val gridState = rememberLazyGridState()
    val overscroll = rememberOverscrollEffect()
    val scroll = remember(gridState, overscroll) { GridFeedScroll(gridState, overscroll) }
    val headerState =
        rememberSaveable(saver = PlaylistHeaderCollapseState.Saver) {
            PlaylistHeaderCollapseState()
        }
    val finger = remember { FingerSpeed() }
    val headerDrags = remember { NestedScrollDispatcher() }
    val headerOutsideDrag = rememberOutsideDragState(scroll.list)
    val blockedDisplay = rememberBlockedDisplay()
    val showsList = showsWorkList(feed)
    val hasHeader = state.playlist != null || feed.waitsForFirstBatch
    val elevateThresholdPx = with(density) { TOP_BAR_ELEVATE_THRESHOLD.toPx() }
    val titleFadeSpanPx = with(density) { TITLE_FADE_SPAN.toPx() }
    val topBarElevated by
        remember(headerState, scroll, showsList, elevateThresholdPx) {
            derivedStateOf {
                -headerState.offset > elevateThresholdPx ||
                    (showsList && (scroll.distanceFromStart ?: 0f) > elevateThresholdPx)
            }
        }
    val topBarTitle = state.playlist?.title?.trim() ?: stringResource(R.string.playlist)
    val topBarTitleAlpha: () -> Float =
        remember(state.playlist, feed.waitsForFirstBatch, headerState, titleFadeSpanPx) {
            {
                when {
                    state.playlist == null && !feed.waitsForFirstBatch -> 1f
                    state.playlist == null -> 0f
                    headerState.height <= 0f -> 0f
                    else -> {
                        val scrolled = -headerState.offset
                        val end =
                            (if (headerState.titleTop > 0f) headerState.titleTop
                                else headerState.height * 0.75f)
                                .coerceAtMost(headerState.height)
                        val start = (end - titleFadeSpanPx).coerceAtLeast(0f)
                        if (end <= start) {
                            if (scrolled >= end) 1f else 0f
                        } else {
                            ((scrolled - start) / (end - start)).coerceIn(0f, 1f)
                        }
                    }
                }
            }
        }
    val onBack = rememberPageBack(leave = { router.popBackStack() })
    val pageSpring = Awara.motion.page
    val onReturnToTop: () -> Unit = {
        scope.launch { scroll.returnToStart(pageSpring) }
        headerState.startExpand(scope, pageSpring)
    }

    // 拼图封面跳过本地黑名单作者的作品，防止隐藏或折叠作者的封面在头部露出
    val coverModels =
        remember(state.headVideos, state.playlist, blockedDisplay, coverOf) {
            val visible =
                state.headVideos
                    .filter { blockedDisplay(it.user?.id) == BlockedDisplay.Shown }
                    .mapNotNull(coverOf)
                    .take(4)
            when {
                visible.isNotEmpty() -> visible
                state.headVideos.isEmpty() -> listOfNotNull(state.playlist?.coverUrl())
                else -> emptyList()
            }
        }
    val totalCount =
        if (feed.loadedPage != null) feed.total else (state.playlist?.numVideos ?: feed.total)
    val countText =
        if (feed.loadedPage != null) {
            pluralStringResource(R.plurals.library_video_count, totalCount, totalCount)
        } else {
            ""
        }

    AwaraPage(
        topBar = {
            AwaraTopBar(
                title = topBarTitle,
                onBack = onBack,
                elevated = topBarElevated,
                titleAlpha = topBarTitleAlpha,
            )
        },
        floatingBar = {
            WorkFeedFloatingBar(
                feed = feed,
                scroll = scroll,
                onPageChange = vm::jumpToPage,
                onReturnToTop = onReturnToTop,
            )
        },
    ) { innerPadding ->
        val direction = LocalLayoutDirection.current
        val startInset = innerPadding.calculateStartPadding(direction)
        val endInset = innerPadding.calculateEndPadding(direction)
        val topInset = innerPadding.calculateTopPadding()
        val bottomClearance =
            innerPadding.calculateBottomPadding() + WorkFeedFloatingBarDefaults.clearance

        if (!hasHeader) {
            AwaraPullToRefresh(
                onRefresh = {
                    vm.loadPlaylistDetail(refresh = true)?.await() ?: RefreshResult.Ignored
                },
                listState = scroll.list,
                enabled = !feed.waitsForFirstBatch,
                modifier =
                    Modifier.fillMaxSize()
                        .padding(top = topInset, start = startInset, end = endInset),
            ) {
                VideoFeed(
                    feed = feed,
                    videoOf = { it },
                    onRetry = { vm.loadPlaylistDetail(force = true) },
                    onLoadNext = { vm.loadNext() },
                    modifier = Modifier.fillMaxSize(),
                    gridState = scroll.grid,
                    overscrollEffect = scroll.overscroll,
                    bottomPadding = bottomClearance,
                    emptyText = stringResource(R.string.playlist_detail_empty),
                    coverOf = coverOf,
                )
            }
            return@AwaraPage
        }

        BoxWithConstraints(
            modifier =
                Modifier.fillMaxSize()
                    .padding(top = topInset, start = startInset, end = endInset)
                    .clipToBounds()
                    .pointerInput(headerState, headerOutsideDrag) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            headerState.cancelExpand()
                            scope.launch { headerOutsideDrag.stopList() }
                        }
                    }
                    .measures(finger)
        ) {
            val totalHeightPx = constraints.maxHeight.toFloat()
            val visibleHeaderPx =
                (headerState.height + headerState.offset).coerceIn(0f, headerState.height)
            val listAreaHeightDp =
                with(density) { (totalHeightPx - visibleHeaderPx).coerceAtLeast(0f).toDp() }

            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .wrapContentHeight(align = Alignment.Top, unbounded = true)
                        .onSizeChanged { headerState.updateHeight(it.height.toFloat()) }
                        .offset { IntOffset(0, headerState.offset.roundToInt()) }
                        .then(
                            if (headerState.isFullyCollapsed) Modifier.clearAndSetSemantics {}
                            else Modifier
                        )
                        .dragsList(
                            headerOutsideDrag,
                            handOverTo = headerDrags,
                        )
            ) {
                val playlist = state.playlist
                if (playlist != null) {
                    AwaraPlaylistHeader(
                        title = playlist.title,
                        subtitle =
                            joinFacts(
                                playlist.user?.let(::resolveUserDisplayName),
                                stringResource(R.string.playlist_num_videos, totalCount),
                            ),
                        coverModels = coverModels,
                        onTitleTopMeasured = { headerState.titleTop = it },
                        titleAlpha = { 1f - topBarTitleAlpha() },
                    )
                } else {
                    AwaraPlaylistHeaderSkeleton()
                }
            }

            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(listAreaHeightDp)
                        .offset { IntOffset(0, visibleHeaderPx.roundToInt()) }
                        .clipToBounds()
            ) {
                AwaraPullToRefresh(
                    onRefresh = {
                        vm.loadPlaylistDetail(refresh = true)?.await() ?: RefreshResult.Ignored
                    },
                    listState = scroll.list,
                    enabled = !feed.waitsForFirstBatch,
                    indicatorTop = WORK_COUNT_TOOL_ROW_HEIGHT,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier =
                            Modifier.fillMaxSize()
                                .collapses(headerState)
                                .takesOverDrags(headerDrags)
                    ) {
                        VideoFeed(
                            feed = feed,
                            videoOf = { it },
                            onRetry = { vm.loadPlaylistDetail(force = true) },
                            onLoadNext = { vm.loadNext() },
                            modifier = Modifier.fillMaxSize(),
                            gridState = scroll.grid,
                            overscrollEffect = scroll.overscroll,
                            topPadding = WORK_COUNT_TOOL_ROW_HEIGHT,
                            bottomPadding = bottomClearance,
                            emptyText = stringResource(R.string.playlist_detail_empty),
                            coverOf = coverOf,
                        )
                        WorkCountToolRow(
                            countText = countText,
                            browseMode = feed.mode,
                            onBrowseModeChange = vm::selectBrowseMode,
                            scroll = scroll,
                            scrollsAway = showsList,
                        )
                    }
                }
            }
        }
    }
}
