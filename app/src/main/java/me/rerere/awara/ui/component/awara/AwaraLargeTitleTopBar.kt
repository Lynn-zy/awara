package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

internal const val LARGE_TITLE_HEADER_TEST_TAG = "awara_large_title_header"
internal const val LARGE_TITLE_COLLAPSED_TEST_TAG = "awara_large_title_collapsed"
internal const val LARGE_TITLE_MEASURE_CONTAINER_TEST_TAG = "awara_large_title_measure_container"

private val MATERIAL_LARGE_TITLE_BAR_HEIGHT = 50.dp
private val APPLE_LARGE_TITLE_BAR_HEIGHT = 48.dp
private val APPLE_CENTERED_TITLE_HORIZONTAL_PADDING = 96.dp
private val DEFAULT_LARGE_TITLE_HEIGHT_FALLBACK = 58.dp
private val LARGE_TITLE_HORIZONTAL_PADDING = 20.dp
// 与原型 .pad-root（状态栏下 8dp 留白）和 .large-title（上 8dp、下 14dp）分开测量，保证收拢比例分母与原型一致
private val LARGE_TITLE_ROOT_TOP_GAP = 8.dp
private val LARGE_TITLE_TOP_PADDING = 8.dp
private val LARGE_TITLE_BOTTOM_PADDING = 14.dp
// 小标题从下方跟着大标题往上走，交接时两个标题的笔画才不会叠在一起
private val COLLAPSED_TITLE_RISE = 12.dp
private const val COLLAPSED_TITLE_START_RATIO = 0.44f
private const val COLLAPSED_TITLE_END_RATIO = 0.54f
private const val BAR_SURFACE_END_RATIO = 0.58f

/** 大小标题各半、读屏换到小标题的位置。底色从这里开始出现，早了会挡住还在朗读的大标题。 */
internal const val LARGE_TITLE_HANDOVER_RATIO =
    (COLLAPSED_TITLE_START_RATIO + COLLAPSED_TITLE_END_RATIO) / 2
private const val COLLAPSED_SEMANTICS_THRESHOLD = 0.5f

/**
 * 大标题与收拢顶栏共享的实测高度状态；切回已滚动页面时在首次测量前以估算高度兜底，避免首帧闪动。
 *
 * @property fallbackHeightPx 尚未量到真实高度前的估算高度（像素）
 */
@Stable
class AwaraLargeTitleState internal constructor(
    private val fallbackHeightPx: Int,
    initialMeasuredHeightPx: Int = 0,
) {
    /** 由 [AwaraLargeTitle] 测量回写的实际像素高度，未测量时为 0。 */
    var measuredHeightPx by mutableIntStateOf(initialMeasuredHeightPx)
        internal set

    /** 供收拢进度计算使用的有效像素高度。 */
    val effectiveHeightPx: Float
        get() = (if (measuredHeightPx > 0) measuredHeightPx else fallbackHeightPx).toFloat()
}

/** 创建并记忆可跨配置变更保留实测高度的 [AwaraLargeTitleState]。 */
@Composable
fun rememberAwaraLargeTitleState(): AwaraLargeTitleState {
    val density = LocalDensity.current
    val fallbackHeightPx = with(density) { DEFAULT_LARGE_TITLE_HEIGHT_FALLBACK.roundToPx() }
    val saver =
        remember(fallbackHeightPx) {
            Saver<AwaraLargeTitleState, Int>(
                save = { it.measuredHeightPx },
                restore = { AwaraLargeTitleState(fallbackHeightPx, initialMeasuredHeightPx = it) },
            )
        }
    return rememberSaveable(fallbackHeightPx, saver = saver) {
        AwaraLargeTitleState(fallbackHeightPx)
    }
}

/**
 * 大标题随滚动收拢到顶栏小标题的实时不透明度快照。
 *
 * 大标题的不透明度是 `1 - collapsedTitleAlpha`，同时还会被顶栏底色盖住。
 *
 * @property barAlpha 顶栏底色（及 Apple 底部分隔线）显现进度，范围 `0f..1f`
 * @property collapsedTitleAlpha 顶栏小标题显现进度，范围 `0f..1f`
 */
@Immutable
data class AwaraLargeTitleProgress(
    val barAlpha: Float,
    val collapsedTitleAlpha: Float,
)

/**
 * 按当前纵向滚动位移与大标题实测高度计算 1:1 跟手收拢进度。
 *
 * 内容高度决定页面能滚多远，滚到底时可能停在任何位置，所以区间按常见手机的滚底位置定：
 * - `44%` 之前只有大标题，360×800dp 滚到底（约 `33%`）时它保持完整；
 * - `44%..54%` 小标题淡入、大标题淡出，任何位置都有一个标题不低于 `0.5`；
 * - `49%..58%` 底色升到不透明，360×780dp 滚到底（约 `63%`）时已经完全收拢。
 *
 * @param scrollOffsetPx 内容当前纵向滚动像素，小于 0 时按 0 处理
 * @param largeTitleHeightPx 大标题区块（不含外层 8dp 顶距）的实测像素高度，非正数时保持展开态
 * @return 顶栏底色与收拢小标题的不透明度
 */
fun computeLargeTitleProgress(
    scrollOffsetPx: Float,
    largeTitleHeightPx: Float,
): AwaraLargeTitleProgress {
    if (largeTitleHeightPx <= 0f) {
        return AwaraLargeTitleProgress(
            barAlpha = 0f,
            collapsedTitleAlpha = 0f,
        )
    }
    val ratio = scrollOffsetPx.coerceAtLeast(0f) / largeTitleHeightPx
    val barAlpha =
        ((ratio - LARGE_TITLE_HANDOVER_RATIO) / (BAR_SURFACE_END_RATIO - LARGE_TITLE_HANDOVER_RATIO))
            .coerceIn(0f, 1f)
    val collapsedTitleAlpha =
        ((ratio - COLLAPSED_TITLE_START_RATIO) / (COLLAPSED_TITLE_END_RATIO - COLLAPSED_TITLE_START_RATIO))
            .coerceIn(0f, 1f)

    return AwaraLargeTitleProgress(
        barAlpha = barAlpha,
        collapsedTitleAlpha = collapsedTitleAlpha,
    )
}

/**
 * 带大标题滚动收拢顶栏的页面骨架，供「库」「我的」等一级页共用。
 *
 * 统一处理状态栏与横屏水平系统栏避让，让顶栏背景通栏铺满而标题/内容左右对齐；
 * 展开态顶栏完全透明并穿透手势，收拢态自动拦截点击防止误触背后隐藏条目，同时保留从顶栏向下拖动回滚。
 * 若滚动容器使用 `LazyListState`，调用方在 `firstVisibleItemIndex > 0` 时应返回不小于 `state.effectiveHeightPx` 的收拢值。
 *
 * @param title 页面标题
 * @param scroll 承载内容的滚动状态，用于收拢态拖动联动
 * @param scrollOffsetPx 当前纵向滚动像素
 * @param actions 可选顶栏右侧操作按钮
 * @param content 页面主体，接收底部安全区边距与需置于滚动内容最顶部的 `largeTitle` 槽位
 */
@Composable
fun AwaraLargeTitlePage(
    title: String,
    scroll: ScrollableState,
    scrollOffsetPx: () -> Float,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (bottomInset: Dp, largeTitle: @Composable () -> Unit) -> Unit,
) {
    val titleState = rememberAwaraLargeTitleState()
    AwaraPage(modifier = modifier) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val topInset = innerPadding.calculateTopPadding()
        val bottomInset = innerPadding.calculateBottomPadding()
        val startInset = innerPadding.calculateStartPadding(layoutDirection)
        val endInset = innerPadding.calculateEndPadding(layoutDirection)

        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(top = topInset, start = startInset, end = endInset),
            ) {
                content(bottomInset) {
                    AwaraLargeTitle(
                        title = title,
                        scrollOffsetPx = scrollOffsetPx,
                        state = titleState,
                    )
                }
            }

            AwaraLargeTitleTopBar(
                title = title,
                scrollOffsetPx = scrollOffsetPx,
                state = titleState,
                scrollState = scroll,
                modifier = Modifier.align(Alignment.TopCenter),
                actions = actions,
            )
        }
    }
}

/**
 * 一级页大标题滚动收拢顶栏，需与放在滚动内容顶部的 [AwaraLargeTitle] 共用 [state]。
 *
 * 状态栏底色随滚动由页面背景平滑过渡为顶栏容器色，防止上卷内容穿过系统状态栏；
 * 下方顶栏行在展开区（`barAlpha == 0`）没有底色，也不拦截手势与无障碍焦点，
 * 进入底色显现（与读屏切到小标题同步）或顶栏拖动进行中时拦截点击避免误触背后隐藏条目，
 * 若提供 [scrollState] 则全程承接纵向拖动（拉回 0 后手指不松继续上推不断手势）。
 * 顶栏背景通栏绘制，内部标题与操作区自动避让 [windowInsets] 的水平安全区。
 *
 * @param title 页面标题
 * @param scrollOffsetPx 外部滚动容器当前的纵向滚动像素；使用 `LazyListState` 且 `firstVisibleItemIndex > 0` 时应返回不小于 [AwaraLargeTitleState.effectiveHeightPx] 的值
 * @param state 与 [AwaraLargeTitle] 共享的测量高度状态
 * @param scrollState 可选滚动容器状态，传入后收拢态顶栏仍可纵向拖动带动列表
 * @param windowInsets 顶栏避让的系统栏与刘海边距，默认与 [AwaraPage] 共用 `ScaffoldDefaults.contentWindowInsets` 的顶部与水平安全区；内联预览可传 `WindowInsets(0)`
 * @param actions 可选右侧操作按钮
 */
@Composable
fun AwaraLargeTitleTopBar(
    title: String,
    scrollOffsetPx: () -> Float,
    state: AwaraLargeTitleState,
    modifier: Modifier = Modifier,
    scrollState: ScrollableState? = null,
    windowInsets: WindowInsets =
        ScaffoldDefaults.contentWindowInsets.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
    actions: @Composable RowScope.() -> Unit = {},
) {
    val progressProvider = rememberLargeTitleProgressProvider(scrollOffsetPx, state)
    val collapsed by
        remember(progressProvider) {
            derivedStateOf {
                progressProvider().collapsedTitleAlpha >= COLLAPSED_SEMANTICS_THRESHOLD
            }
        }
    val barDragState = rememberScrollableState { delta -> scrollState?.dispatchRawDelta(delta) ?: 0f }
    val blocksBackgroundTaps by
        remember(progressProvider) {
            // 仅在底色显现（与读屏换到小标题的位置一致）或顶栏拖动尚未松手时拦截，避免透明态提前遮挡大标题无障碍与点击
            derivedStateOf { progressProvider().barAlpha > 0f || barDragState.isScrollInProgress }
        }
    val layoutDirection = LocalLayoutDirection.current
    val touchShieldModifier =
        if (blocksBackgroundTaps) {
            Modifier.then(
                    if (scrollState != null) {
                        Modifier.scrollable(
                            state = barDragState,
                            orientation = Orientation.Vertical,
                            reverseDirection =
                                ScrollableDefaults.reverseDirection(
                                    layoutDirection = layoutDirection,
                                    orientation = Orientation.Vertical,
                                    reverseScrolling = false,
                                ),
                        )
                    } else {
                        Modifier
                    }
                )
                .blockBackgroundTap()
        } else {
            Modifier
        }
    val topInsets = windowInsets.only(WindowInsetsSides.Top)
    val horizontalInsets = windowInsets.only(WindowInsetsSides.Horizontal)

    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialLargeTitleTopBar(
                title = title,
                progressProvider = progressProvider,
                collapsed = collapsed,
                modifier = modifier.then(touchShieldModifier),
                topInsets = topInsets,
                horizontalInsets = horizontalInsets,
                actions = actions,
            )
        AwaraStyle.Apple ->
            AppleLargeTitleTopBar(
                title = title,
                progressProvider = progressProvider,
                collapsed = collapsed,
                modifier = modifier.then(touchShieldModifier),
                topInsets = topInsets,
                horizontalInsets = horizontalInsets,
                actions = actions,
            )
    }
}

/**
 * 置于滚动内容最顶部的大标题区块，与 [AwaraLargeTitleTopBar] 共用 [state] 完成滚动收拢过渡。
 *
 * 仅在未收拢过半时暴露读屏标题语义，收拢后交由顶栏小标题承担，避免读屏重复朗读同一标题。
 *
 * @param title 页面大标题
 * @param scrollOffsetPx 外部滚动容器当前的纵向滚动像素
 * @param state 与 [AwaraLargeTitleTopBar] 共享的测量高度状态
 */
@Composable
fun AwaraLargeTitle(
    title: String,
    scrollOffsetPx: () -> Float,
    state: AwaraLargeTitleState,
    modifier: Modifier = Modifier,
) {
    val progressProvider = rememberLargeTitleProgressProvider(scrollOffsetPx, state)
    val collapsed by
        remember(progressProvider) {
            derivedStateOf {
                progressProvider().collapsedTitleAlpha >= COLLAPSED_SEMANTICS_THRESHOLD
            }
        }

    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(LARGE_TITLE_ROOT_TOP_GAP))
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .testTag(LARGE_TITLE_MEASURE_CONTAINER_TEST_TAG)
                    .onSizeChanged { state.measuredHeightPx = it.height }
                    .padding(
                        start = LARGE_TITLE_HORIZONTAL_PADDING,
                        top = LARGE_TITLE_TOP_PADDING,
                        end = LARGE_TITLE_HORIZONTAL_PADDING,
                        bottom = LARGE_TITLE_BOTTOM_PADDING,
                    )
        ) {
            AwaraText(
                text = title,
                style = Awara.typography.largeTitle,
                color = Awara.colors.label,
                maxLines = 2,
                modifier =
                    Modifier.testTag(LARGE_TITLE_HEADER_TEST_TAG)
                        .graphicsLayer { alpha = 1f - progressProvider().collapsedTitleAlpha }
                        .then(
                            if (collapsed) Modifier.clearAndSetSemantics {}
                            else Modifier.semantics { heading() }
                        ),
            )
        }
    }
}

@Composable
private fun rememberLargeTitleProgressProvider(
    scrollOffsetPx: () -> Float,
    state: AwaraLargeTitleState,
): () -> AwaraLargeTitleProgress {
    val currentScroll by rememberUpdatedState(scrollOffsetPx)
    return remember(state) {
        {
            computeLargeTitleProgress(
                scrollOffsetPx = currentScroll(),
                largeTitleHeightPx = state.effectiveHeightPx,
            )
        }
    }
}

@Composable
private fun StatusBarBackdrop(
    topInsets: WindowInsets,
    progressProvider: () -> AwaraLargeTitleProgress,
) {
    val colors = Awara.colors
    // 状态栏区域始终用不透明底色盖住上卷内容，避免列表文字与系统图标重叠
    Spacer(
        modifier =
            Modifier.fillMaxWidth()
                .drawBehind {
                    drawRect(lerpColor(colors.background, colors.bar, progressProvider().barAlpha))
                }
                .windowInsetsPadding(topInsets)
    )
}

private fun Modifier.collapsedTitleAppearance(
    progressProvider: () -> AwaraLargeTitleProgress,
    collapsed: Boolean,
): Modifier =
    graphicsLayer {
            alpha = progressProvider().collapsedTitleAlpha
            translationY = (1f - alpha) * COLLAPSED_TITLE_RISE.toPx()
        }
        .testTag(LARGE_TITLE_COLLAPSED_TEST_TAG)
        .then(
            if (collapsed) Modifier.semantics { heading() }
            else Modifier.clearAndSetSemantics {}
        )

@Composable
private fun MaterialLargeTitleTopBar(
    title: String,
    progressProvider: () -> AwaraLargeTitleProgress,
    collapsed: Boolean,
    modifier: Modifier,
    topInsets: WindowInsets,
    horizontalInsets: WindowInsets,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = Awara.colors

    Column(modifier = modifier.fillMaxWidth()) {
        StatusBarBackdrop(topInsets = topInsets, progressProvider = progressProvider)
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .drawBehind {
                        val barAlpha = progressProvider().barAlpha
                        if (barAlpha > 0f) drawRect(colors.bar.copy(alpha = barAlpha))
                    }
                    .windowInsetsPadding(horizontalInsets)
                    .height(MATERIAL_LARGE_TITLE_BAR_HEIGHT)
                    .padding(start = Awara.spacing.pageEdge, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AwaraText(
                text = title,
                style = Awara.typography.title2,
                color = colors.label,
                maxLines = 1,
                modifier =
                    Modifier.weight(1f).collapsedTitleAppearance(progressProvider, collapsed),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
private fun AppleLargeTitleTopBar(
    title: String,
    progressProvider: () -> AwaraLargeTitleProgress,
    collapsed: Boolean,
    modifier: Modifier,
    topInsets: WindowInsets,
    horizontalInsets: WindowInsets,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = Awara.colors
    val hairline = Awara.spacing.hairline

    Column(modifier = modifier.fillMaxWidth()) {
        StatusBarBackdrop(topInsets = topInsets, progressProvider = progressProvider)
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .drawBehind {
                        val barAlpha = progressProvider().barAlpha
                        if (barAlpha > 0f) {
                            drawRect(colors.bar.copy(alpha = barAlpha))
                            val stroke = hairline.toPx()
                            val y = size.height - stroke / 2f
                            drawLine(
                                color = colors.separator.copy(alpha = colors.separator.alpha * barAlpha),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = stroke,
                            )
                        }
                    }
                    .windowInsetsPadding(horizontalInsets)
                    .height(APPLE_LARGE_TITLE_BAR_HEIGHT)
        ) {
            AwaraText(
                text = title,
                style = Awara.typography.headline.copy(textAlign = TextAlign.Center),
                color = colors.label,
                maxLines = 1,
                modifier =
                    Modifier.fillMaxWidth()
                        .align(Alignment.Center)
                        .padding(horizontal = APPLE_CENTERED_TITLE_HORIZONTAL_PADDING)
                        .collapsedTitleAppearance(progressProvider, collapsed),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}
