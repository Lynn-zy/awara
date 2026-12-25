package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val PULL_REFRESH_MATERIAL_SIZE = 48.dp
private val PULL_REFRESH_MATERIAL_INNER_SIZE = 38.dp
private val PULL_REFRESH_MATERIAL_ELEVATION = 3.dp
private val PULL_REFRESH_APPLE_ELEVATION = 2.dp

/**
 * 可以下拉刷新的列表区域。
 *
 * [header] 固定在上面不动，从它上面起手往下拖和从列表上拖效果一样。
 * 刷新失败时弹出原因，请求被新的操作取代时安静收起。
 *
 * @param onRefresh 执行刷新并返回结果，返回前一直显示刷新指示
 * @param listState [content] 里列表的滚动状态
 * @param enabled 第一批内容还没到时传 `false`
 * @param header 列表上方固定的标签栏、工具行
 * @param content 可以滚动的内容；空状态和加载失败也要能滚动，否则拖不动
 */
@Composable
fun AwaraPullToRefresh(
    onRefresh: suspend () -> RefreshResult,
    listState: ScrollableState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    header: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val message = LocalMessageProvider.current
    val pullState = rememberPullToRefreshState()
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
            onRefresh = { scope.launch { refresh() } },
        )
    ) {
        Box(Modifier.fillMaxWidth().dragsList(listState)) { header() }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            content()
            AwaraPullRefreshIndicator(
                state = pullState,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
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
                )
            } else {
                // 减少动态效果时外层 IndicatorBox 承载 48dp 底板；仅下拉或刷新时渲染内部图形，避免静止态泄露进度语义
                PullToRefreshDefaults.IndicatorBox(
                    state = state,
                    isRefreshing = isRefreshing,
                    modifier = modifier.size(PULL_REFRESH_MATERIAL_SIZE),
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
            PullToRefreshDefaults.IndicatorBox(
                state = state,
                isRefreshing = isRefreshing,
                modifier = modifier,
                containerColor = colors.elevated,
                elevation = PULL_REFRESH_APPLE_ELEVATION,
            ) {
                if (visible) {
                    AwaraLoadingIndicator(
                        prominent = false,
                        progress = if (isRefreshing) null else ({ state.distanceFraction }),
                    )
                }
            }
        }
    }
}

/**
 * 在列表外面的区域上下拖动时带动列表，列表到头后剩下的位移交给外层，下拉刷新因此也能触发。
 *
 * @param listState 要带动的列表
 */
@Composable
fun Modifier.dragsList(listState: ScrollableState): Modifier =
    scrollable(
        // 不直接用 listState：第一次加载就失败时列表从没显示过，它会一直等到列表出现
        state = rememberScrollableState { delta -> listState.dispatchRawDelta(delta) },
        orientation = Orientation.Vertical,
        reverseDirection =
            ScrollableDefaults.reverseDirection(
                layoutDirection = LocalLayoutDirection.current,
                orientation = Orientation.Vertical,
                reverseScrolling = false,
            ),
    )
