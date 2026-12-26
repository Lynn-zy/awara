package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val PULL_REFRESH_MATERIAL_SIZE = 48.dp
private val PULL_REFRESH_MATERIAL_INNER_SIZE = 38.dp
private val PULL_REFRESH_MATERIAL_ELEVATION = 3.dp

/** 圆盘的下沿走多远。中心因此落在原型的位置：露出距离的 0.68 倍 */
private val MATERIAL_INDICATOR_DISTANCE = 67.dp

/** Apple 的圈在露出这一段里淡入 */
private val APPLE_INDICATOR_FADE_START = 8.dp
private val APPLE_INDICATOR_FADE_DISTANCE = 30.dp

/** 露出这么多时松手就刷新，取自原型 `nav.js` 的 `PULL_THRESHOLD`。 */
private val PULL_THRESHOLD = 64.dp

/** 刷新时停在哪，取自原型的 `PULL_HOLD`。 */
private val MATERIAL_PULL_HOLD = 62.dp
private val APPLE_PULL_HOLD = 52.dp

/** Material 3 的圆盘浮在列表上，列表只跟着走一小段；Apple 的列表完整让出位置。 */
private const val MATERIAL_CONTENT_SHIFT = 0.32f
private const val APPLE_CONTENT_SHIFT = 1f

private const val PULL_FRACTION_THRESHOLD = 0.002f

/**
 * 可以下拉刷新的列表区域。拖动和刷新时只有 [content] 往下走，[header] 不动。
 *
 * 从 [header] 上起手往下拖和从列表上拖效果一样。
 * 刷新失败时弹出原因，请求被新的操作取代时安静收起。
 *
 * @param onRefresh 执行刷新并返回结果，返回前一直显示刷新指示
 * @param listState [content] 里列表的滚动状态
 * @param enabled 第一批内容还没到时传 `false`
 * @param indicatorTop 刷新指示从多低的地方出来；有顶栏盖在 [content] 上面时传它的高度
 * @param header 列表上方固定的标签栏、工具行
 * @param content 可以滚动的内容；空状态和加载失败也要能滚动，否则拖不动
 */
@Composable
fun AwaraPullToRefresh(
    onRefresh: suspend () -> RefreshResult,
    listState: ScrollableState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indicatorTop: Dp = 0.dp,
    header: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val message = LocalMessageProvider.current
    val isMaterial = Awara.style == AwaraStyle.Material3
    val pullState = rememberSpringPullState(if (isMaterial) MATERIAL_PULL_HOLD else APPLE_PULL_HOLD)
    val contentShift = if (isMaterial) MATERIAL_CONTENT_SHIFT else APPLE_CONTENT_SHIFT
    var refreshing by remember { mutableStateOf(false) }

    // 请求被新的操作取代时 onRefresh 抛出取消异常，只收起指示
    suspend fun refresh() {
        refreshing = true
        try {
            val result = onRefresh()
            if (result is RefreshResult.Failure) message.error(content = result.message)
        } finally {
            refreshing = false
        }
    }

    Column(
        modifier.pullToRefresh(
            isRefreshing = refreshing,
            state = pullState,
            enabled = enabled,
            threshold = PULL_THRESHOLD,
            onRefresh = { scope.launch { refresh() } },
        )
    ) {
        Box(Modifier.fillMaxWidth().dragsList(listState)) { header() }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    translationY =
                        pullState.distanceFraction * PULL_THRESHOLD.toPx() * contentShift
                }
            ) {
                content()
            }
            AwaraPullRefreshIndicator(
                state = pullState,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = indicatorTop),
            )
        }
    }
}

@Composable
private fun rememberSpringPullState(hold: Dp): PullToRefreshState {
    val spec = Awara.motion.page.spec(PULL_FRACTION_THRESHOLD)
    val state = remember { SpringPullState() }
    SideEffect {
        state.spec = spec
        state.holdFraction = hold / PULL_THRESHOLD
    }
    return state
}

/** 平台的下拉状态不能换弹簧和停留位置，这里按原型的来。 */
@Stable
private class SpringPullState : PullToRefreshState {
    private val fraction = Animatable(0f, PULL_FRACTION_THRESHOLD)
    var holdFraction = 1f
    lateinit var spec: AnimationSpec<Float>

    override val distanceFraction: Float
        get() = fraction.value

    override val isAnimating: Boolean
        get() = fraction.isRunning

    override suspend fun animateToThreshold() {
        fraction.animateTo(holdFraction, spec)
    }

    override suspend fun animateToHidden() {
        fraction.animateTo(0f, spec)
    }

    override suspend fun snapTo(targetValue: Float) {
        fraction.snapTo(targetValue)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AwaraPullRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val reduced = Awara.motion.reduced
    val visible = isRefreshing || state.distanceFraction > 0f
    when (Awara.style) {
        AwaraStyle.Material3 -> {
            if (!reduced) {
                PullToRefreshDefaults.LoadingIndicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    modifier = modifier,
                    containerColor = colors.accentContainer,
                    color = colors.onAccentContainer,
                    elevation = PULL_REFRESH_MATERIAL_ELEVATION,
                    maxDistance = MATERIAL_INDICATOR_DISTANCE,
                )
            } else {
                // 减少动态效果时外层 IndicatorBox 承载 48dp 底板；仅下拉或刷新时渲染内部图形，避免静止态泄露进度语义
                PullToRefreshDefaults.IndicatorBox(
                    state = state,
                    isRefreshing = isRefreshing,
                    modifier = modifier.size(PULL_REFRESH_MATERIAL_SIZE),
                    maxDistance = MATERIAL_INDICATOR_DISTANCE,
                    containerColor = colors.accentContainer,
                    elevation = PULL_REFRESH_MATERIAL_ELEVATION,
                ) {
                    if (visible) {
                        val breatheAlpha = if (isRefreshing) rememberBreathingAlphaState() else null
                        LoadingIndicator(
                            progress = { 0f },
                            modifier =
                                Modifier.size(PULL_REFRESH_MATERIAL_INNER_SIZE).graphicsLayer {
                                    alpha = breatheAlpha?.value ?: 1f
                                },
                            color = colors.onAccentContainer,
                        )
                    }
                }
            }
        }
        AwaraStyle.Apple -> {
            if (visible) {
                // 待在列表让出来的空白正中
                AwaraLoadingIndicator(
                    prominent = false,
                    progress = if (isRefreshing) null else ({ state.distanceFraction }),
                    modifier =
                        modifier.graphicsLayer {
                            val gap = state.distanceFraction * PULL_THRESHOLD.toPx()
                            translationY = (gap - size.height) / 2
                            alpha =
                                if (isRefreshing) 1f
                                else
                                    ((gap - APPLE_INDICATOR_FADE_START.toPx()) /
                                            APPLE_INDICATOR_FADE_DISTANCE.toPx())
                                        .coerceIn(0f, 1f)
                        },
                )
            }
        }
    }
}

/**
 * 在列表外面的区域上下拖动时带动列表，列表到头后剩下的位移交给外层，下拉刷新因此也能触发。
 *
 * 手指按在这里也会停住列表的惯性和回顶，但不吃掉点按，上面的标签和按钮一点就响应。
 *
 * @param listState 要带动的列表
 * @param handOverTo 这块区域不在列表的下拉刷新里面时传入，并用 [takesOverDrags] 挂在列表外面一层，
 *   剩下的位移从那里往外交，和直接拖列表一样
 */
@Composable
fun Modifier.dragsList(
    listState: ScrollableState,
    handOverTo: NestedScrollDispatcher? = null,
): Modifier {
    val currentList by rememberUpdatedState(listState)
    val dispatcher by rememberUpdatedState(handOverTo)
    val handOver = remember { HandOverConnection { dispatcher } }
    val dragState = remember { OutsideDragState { currentList } }
    val scope = rememberCoroutineScope()
    return nestedScroll(handOver)
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                // 另一根手指正拖着列表时停不掉它，优先级比拖动低
                if (currentList.isScrollInProgress) scope.launch { currentList.stopScroll() }
            }
        }
        .scrollable(
            state = dragState,
            orientation = Orientation.Vertical,
            reverseDirection =
                ScrollableDefaults.reverseDirection(
                    layoutDirection = LocalLayoutDirection.current,
                    orientation = Orientation.Vertical,
                    reverseScrolling = false,
                ),
        )
}

/**
 * 从列表外面滚动列表。和列表共用同一把锁，所以从这里甩出去的惯性，按住列表也能停。
 */
private class OutsideDragState(private val list: () -> ScrollableState) : ScrollableState {
    private val nothingToScroll = ScrollableState { 0f }

    /** 第一次加载就失败时列表从没显示过，直接用它会一直等到它出现。 */
    private val target: ScrollableState
        get() = list().takeIf { it.canScrollForward || it.canScrollBackward } ?: nothingToScroll

    /** 不报告正在滚动，否则惯性没停时点标签或按钮，第一下会被当成按住列表。 */
    override val isScrollInProgress: Boolean
        get() = false

    override suspend fun scroll(
        scrollPriority: MutatePriority,
        block: suspend ScrollScope.() -> Unit,
    ) = target.scroll(scrollPriority, block)

    override fun dispatchRawDelta(delta: Float): Float = target.dispatchRawDelta(delta)
}

/** 接手 [dragsList] 从列表外面交过来的拖动，放在列表外面、下拉刷新里面。 */
fun Modifier.takesOverDrags(from: NestedScrollDispatcher): Modifier =
    nestedScroll(PassThroughConnection, from)

private object PassThroughConnection : NestedScrollConnection

/** 把收到的滚动原样转给另一处的外层。 */
private class HandOverConnection(private val target: () -> NestedScrollDispatcher?) :
    NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        target()?.dispatchPreScroll(available, source) ?: Offset.Zero

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = target()?.dispatchPostScroll(consumed, available, source) ?: Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity =
        target()?.dispatchPreFling(available) ?: Velocity.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        target()?.dispatchPostFling(consumed, available) ?: Velocity.Zero
}
