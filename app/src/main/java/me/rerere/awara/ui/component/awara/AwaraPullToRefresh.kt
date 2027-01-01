package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.ScrollableState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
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

/** 外层 [AwaraPullToRefresh] 正把内容往下带了多少像素，给要跟着变化的内容在绘制时读。 */
internal val LocalPullOffset = staticCompositionLocalOf<() -> Float> { { 0f } }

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

    val haptics = LocalHapticFeedback.current
    LaunchedEffect(pullState, haptics) {
        // 拉到松手就会刷新的位置时轻震一下，推回去再拉到又震一次
        snapshotFlow { !refreshing && pullState.distanceFraction > 1f }
            .collect { isArmed ->
                if (isArmed) {
                    haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
            }
    }
    val density = LocalDensity.current
    val pullOffset =
        remember(pullState, contentShift, density) {
            { with(density) { pullState.distanceFraction * PULL_THRESHOLD.toPx() * contentShift } }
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
        Box(Modifier.fillMaxWidth().dragsList(rememberOutsideDragState(listState))) { header() }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationY = pullOffset() }) {
                CompositionLocalProvider(LocalPullOffset provides pullOffset, content = content)
            }
            // 按 indicatorTop 裁切上方，使下拉起手阶段刷新指示从工具行下沿滑出，不压过透明工具行
            Box(Modifier.fillMaxSize().padding(top = indicatorTop).clipToBounds()) {
                AwaraPullRefreshIndicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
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
