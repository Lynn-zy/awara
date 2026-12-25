package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.lerp as lerpTextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

internal const val TITLE_TAB_INDICATOR_TEST_TAG = "awara_title_tab_indicator"
internal const val TOOL_ROW_CHIPS_SCROLLER_TEST_TAG = "awara_tool_row_chips_scroller"

private val MATERIAL_TITLE_ROW_HEIGHT = 50.dp
private val APPLE_TITLE_ROW_EXPANDED_HEIGHT = 52.dp
private val APPLE_TITLE_ROW_COMPACT_HEIGHT = 48.dp
private val TITLE_TAB_MIN_TOUCH_WIDTH = 48.dp
private val TITLE_TAB_GAP = 8.dp
private val TITLE_TAB_TEXT_HORIZONTAL_PADDING = 4.dp
private val TITLE_TAB_INDICATOR_HEIGHT = 3.dp
private val TITLE_TAB_INDICATOR_BOTTOM_MARGIN = 4.dp
private val TITLE_TAB_INDICATOR_MIN_WIDTH = 24.dp
private val TOOL_ROW_HEIGHT = 48.dp
private val TOOL_ROW_EDGE_FADE_WIDTH = 20.dp
private const val TOOL_ROW_FADE_ACCELERATION = 1.4f
private const val TOOL_ROW_INVISIBLE_ALPHA = 0.01f
private const val APPLE_INACTIVE_TAB_SCALE = 0.86f
private const val FULL_COLLAPSE_THRESHOLD = 0.999f

private val BrowseModeOptions = listOf(BrowseMode.Waterfall, BrowseMode.Paged)

/**
 * 发现页与订阅页顶栏的「视频 | 图片」标题标签（离散选中项版本）。
 *
 * 切换 [selectedIndex] 时指示条按页面弹簧平滑移动，减少动态效果时直接到位；
 * Apple 风格下字号与行高跟随外部传入的 [shrinkProgress] 从大收到小，Material 3 保持固定 20sp 与 50dp 行高。
 *
 * @param tabs 标签标题列表（如「视频」「图片」）
 * @param selectedIndex 当前选中项
 * @param onSelect 点击某项标签时调用
 * @param shrinkProgress 标题收小进度（0f 展开大标题，1f 紧凑标题），由外部滚动状态驱动
 * @param enabled 是否允许切换
 */
@Composable
fun AwaraTitleTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    shrinkProgress: () -> Float = { 0f },
    enabled: Boolean = true,
) {
    if (tabs.isEmpty()) return
    val clampedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)
    val animatedProgress by
        animateFloatAsState(
            targetValue = clampedIndex.toFloat(),
            animationSpec = Awara.motion.page.spec(0.001f),
            label = "title_tabs_progress",
        )
    AwaraTitleTabs(
        tabs = tabs,
        tabProgress = { animatedProgress },
        onSelect = onSelect,
        modifier = modifier,
        shrinkProgress = shrinkProgress,
        enabled = enabled,
    )
}

/**
 * 发现页与订阅页顶栏的「视频 | 图片」标题标签（连续进度驱动版本）。
 *
 * 指示条位置、宽度与标签着色跟随外部传入的 [tabProgress] 连续变化；Apple 风格下字号与行高跟随
 * [shrinkProgress] 在命名字阶之间从大收到小，Material 3 固定使用 `titleTab`（20sp）与 50dp 行高，
 * 触控区全程保持不小于 48dp 且相邻标签互不覆盖。
 *
 * @param tabs 标签标题列表（如「视频」「图片」）
 * @param tabProgress 左右滑动进度（浮点索引，0f..tabs.lastIndex），由外部分页器或交互状态驱动
 * @param onSelect 点击某项标签时调用
 * @param shrinkProgress 标题收小进度（0f 展开大标题，1f 紧凑标题），由外部滚动状态驱动
 * @param enabled 是否允许切换
 */
@Composable
fun AwaraTitleTabs(
    tabs: List<String>,
    tabProgress: () -> Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    shrinkProgress: () -> Float = { 0f },
    enabled: Boolean = true,
) {
    if (tabs.isEmpty()) return
    val style = Awara.style
    val colors = Awara.colors
    val typography = Awara.typography
    val reduced = Awara.motion.reduced
    val dimAlpha = Awara.press.dimAlpha
    val shrink = shrinkProgress().coerceIn(0f, 1f)
    val rowHeight =
        when (style) {
            AwaraStyle.Material3 -> MATERIAL_TITLE_ROW_HEIGHT
            AwaraStyle.Apple ->
                lerp(APPLE_TITLE_ROW_EXPANDED_HEIGHT, APPLE_TITLE_ROW_COMPACT_HEIGHT, shrink)
        }
    val progress = tabProgress().coerceIn(0f, tabs.lastIndex.toFloat())
    val activeIndex = progress.roundToInt().coerceIn(0, tabs.lastIndex)

    val textStyle =
        when (style) {
            AwaraStyle.Material3 -> typography.titleTab
            AwaraStyle.Apple ->
                lerpTextStyle(
                    typography.titleTab,
                    typography.headline.copy(fontWeight = FontWeight.Bold),
                    shrink,
                )
        }
    val activeTextColor =
        when (style) {
            AwaraStyle.Material3 -> colors.accent
            AwaraStyle.Apple -> colors.label
        }
    val showIndicator =
        when (style) {
            AwaraStyle.Material3 -> true
            AwaraStyle.Apple -> false
        }

    Layout(
        modifier =
            modifier
                .height(rowHeight)
                .clipToBounds()
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
                .selectableGroup(),
        content = {
            tabs.forEachIndexed { index, label ->
                val interactionSource = remember { MutableInteractionSource() }
                val pressed = interactionSource.collectIsPressedAsState().value
                val activeFraction = (1f - abs(progress - index)).coerceIn(0f, 1f)
                val textColor = lerpColor(colors.labelSecondary, activeTextColor, activeFraction)
                // Apple 风格展开态下未激活标签略小，收起或减少动态效果时保持同大小仅靠颜色区分
                val inactiveScale =
                    when (style) {
                        AwaraStyle.Material3 -> 1f
                        AwaraStyle.Apple ->
                            if (reduced) 1f
                            else
                                1f -
                                    (1f - activeFraction) *
                                        (1f - APPLE_INACTIVE_TAB_SCALE) *
                                        (1f - shrink)
                    }

                Box(
                    modifier =
                        Modifier.fillMaxHeight()
                            .selectable(
                                selected = index == activeIndex,
                                enabled = enabled,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            )
                            .padding(horizontal = TITLE_TAB_TEXT_HORIZONTAL_PADDING),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraText(
                        text = label,
                        modifier =
                            Modifier.graphicsLayer {
                                scaleX = inactiveScale
                                scaleY = inactiveScale
                                transformOrigin = TransformOrigin(0f, 0.8f)
                                alpha = if (pressed && enabled) dimAlpha else 1f
                            },
                        style = textStyle,
                        color = textColor,
                        maxLines = 1,
                    )
                }
            }
            if (showIndicator) {
                Box(
                    modifier =
                        Modifier.testTag(TITLE_TAB_INDICATOR_TEST_TAG)
                            .height(TITLE_TAB_INDICATOR_HEIGHT)
                            .clip(CircleShape)
                            .background(colors.accent)
                )
            }
        },
    ) { measurables, constraints ->
        val tabCount = tabs.size
        val gapPx = TITLE_TAB_GAP.roundToPx()
        val minTouchPx = TITLE_TAB_MIN_TOUCH_WIDTH.roundToPx()
        val horizontalPadPx = TITLE_TAB_TEXT_HORIZONTAL_PADDING.roundToPx()
        val minIndicatorWidthPx = TITLE_TAB_INDICATOR_MIN_WIDTH.roundToPx()
        val indicatorHeightPx = TITLE_TAB_INDICATOR_HEIGHT.roundToPx()
        val indicatorBottomPx = TITLE_TAB_INDICATOR_BOTTOM_MARGIN.roundToPx()
        val rowHeightPx = rowHeight.roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)

        // 单遍通过固有宽度拿到真实文字宽度并保证槽位 >= 48dp，避免首帧与缩放时的指示条滞后跳宽
        val tabMeasurables = measurables.take(tabCount)
        val naturalWidths = IntArray(tabCount) { i -> tabMeasurables[i].maxIntrinsicWidth(rowHeightPx) }
        val slotWidths = IntArray(tabCount) { i -> maxOf(naturalWidths[i], minTouchPx) }
        val tabPlaceables =
            tabMeasurables.mapIndexed { index, measurable ->
                val boundedWidth = slotWidths[index].coerceAtMost(constraints.maxWidth)
                measurable.measure(Constraints.fixed(width = boundedWidth, height = rowHeightPx))
            }

        val tabLefts = IntArray(tabCount)
        var cursorX = 0
        tabPlaceables.forEachIndexed { index, placeable ->
            tabLefts[index] = cursorX
            cursorX += placeable.width + if (index < tabCount - 1) gapPx else 0
        }

        val indicatorPlacement =
            if (showIndicator) {
                val fromIndex = floor(progress).toInt()
                val toIndex = ceil(progress).toInt()
                val fraction = progress - fromIndex

                fun indicatorBounds(index: Int): Pair<Float, Float> {
                    val slotWidth = tabPlaceables[index].width
                    val textWidth = (naturalWidths[index] - horizontalPadPx * 2).coerceAtLeast(minIndicatorWidthPx)
                    val width = textWidth.coerceAtMost(slotWidth).toFloat()
                    val left = tabLefts[index] + (slotWidth - width) / 2f
                    return left to width
                }

                val (fromLeft, fromWidth) = indicatorBounds(fromIndex)
                val (toLeft, toWidth) = indicatorBounds(toIndex)
                val indicatorLeft = fromLeft + (toLeft - fromLeft) * fraction
                val indicatorWidth =
                    (fromWidth + (toWidth - fromWidth) * fraction).roundToInt().coerceAtLeast(1)
                val placeable =
                    measurables[tabCount].measure(
                        Constraints.fixed(width = indicatorWidth, height = indicatorHeightPx)
                    )
                placeable to indicatorLeft.roundToInt()
            } else {
                null
            }

        val totalWidth = cursorX.coerceIn(constraints.minWidth, constraints.maxWidth)

        layout(totalWidth, rowHeightPx) {
            tabPlaceables.forEachIndexed { index, placeable ->
                placeable.placeRelative(tabLefts[index], 0)
            }
            if (indicatorPlacement != null) {
                val (indicatorPlaceable, indicatorLeft) = indicatorPlacement
                indicatorPlaceable.placeRelative(
                    x = indicatorLeft,
                    y = (rowHeightPx - indicatorHeightPx - indicatorBottomPx).coerceAtLeast(0),
                )
            }
        }
    }
}

/**
 * 接在 [PagerState] 上的标题标签重载：点击标签驱动分页器切换，左右滑动内容时指示条 1:1 跟手。
 *
 * @param tabs 标签标题列表，与分页器页数一一对应
 * @param pager 内容分页器
 * @param shrinkProgress 标题收小进度（0f 展开大标题，1f 紧凑标题）
 * @param enabled 是否允许切换
 */
@Composable
fun AwaraTitleTabs(
    tabs: List<String>,
    pager: PagerState,
    modifier: Modifier = Modifier,
    shrinkProgress: () -> Float = { 0f },
    enabled: Boolean = true,
) {
    if (tabs.isEmpty()) return
    val scope = rememberCoroutineScope()
    val reduced = Awara.motion.reduced
    val pageSpec = Awara.motion.page.spec<Float>()
    AwaraTitleTabs(
        tabs = tabs,
        tabProgress = { pager.currentPage + pager.currentPageOffsetFraction },
        onSelect = { index ->
            if (index == pager.currentPage && abs(pager.currentPageOffsetFraction) < 0.001f) {
                return@AwaraTitleTabs
            }
            scope.launch {
                if (reduced) {
                    pager.scrollToPage(index)
                } else {
                    pager.animateScrollToPage(index, animationSpec = pageSpec)
                }
            }
        },
        modifier = modifier,
        shrinkProgress = shrinkProgress,
        enabled = enabled,
    )
}

/**
 * 发现页与订阅页的工具行：左侧依次为排序、筛选（带数量），右侧为「瀑布 | 分页」紧凑分段按钮。
 *
 * 360dp 窄屏及英/日文等长文案下左侧可横向滚动并在溢出侧呈现 20dp 透明渐隐，右侧分段按钮始终完整显示。
 * 收起进度由 [collapseProgress] 传入：正常模式下向上滑入上方标签行下沿并裁切，绝不盖住标签；
 * 减少动态效果时保持完整高度仅做淡入淡出，完全收起后移除交互与占高。
 *
 * @param browseMode 当前浏览模式（瀑布或分页）
 * @param onBrowseModeChange 切换浏览模式时调用
 * @param sortLabel 当前排序文案；与 [onSortClick] 同传非空时显示排序按钮（订阅页不传）
 * @param sortSelected 当前排序是否为非默认高亮状态
 * @param onSortClick 点排序按钮回调
 * @param sortMenu 可选锚定于排序按钮的下拉菜单插槽（如 [AwaraDropdownMenu]）
 * @param filterCount 已生效筛选条件数，大于 0 时显示数量徽标与选中态
 * @param onFilterClick 点筛选按钮回调；传 null 时隐藏筛选按钮（订阅页不传）
 * @param collapseProgress 收起进度（0f 完整显示，1f 完全收起），由外部滚动状态驱动
 * @param enabled 是否允许交互
 */
@Composable
fun AwaraFeedToolRow(
    browseMode: BrowseMode,
    onBrowseModeChange: (BrowseMode) -> Unit,
    modifier: Modifier = Modifier,
    sortLabel: String? = null,
    sortSelected: Boolean = false,
    onSortClick: (() -> Unit)? = null,
    sortMenu: (@Composable () -> Unit)? = null,
    filterCount: Int = 0,
    onFilterClick: (() -> Unit)? = null,
    collapseProgress: () -> Float = { 0f },
    enabled: Boolean = true,
) {
    val reduced = Awara.motion.reduced
    val icons = Awara.icons
    val scrollState = rememberScrollState()
    val currentCollapseProgress by rememberUpdatedState(collapseProgress)
    val currentReduced by rememberUpdatedState(reduced)
    val fullyCollapsed by
        remember {
            derivedStateOf {
                currentCollapseProgress().coerceIn(0f, 1f) >= FULL_COLLAPSE_THRESHOLD
            }
        }
    val visuallyHidden by
        remember {
            derivedStateOf {
                val progress = currentCollapseProgress().coerceIn(0f, 1f)
                val alpha =
                    if (currentReduced) 1f - progress
                    else 1f - progress * TOOL_ROW_FADE_ACCELERATION
                alpha <= TOOL_ROW_INVISIBLE_ALPHA
            }
        }
    if (fullyCollapsed) {
        Spacer(modifier = modifier.fillMaxWidth().height(0.dp))
        return
    }

    val interactive = enabled && !visuallyHidden
    val hasLeftControls = (sortLabel != null && onSortClick != null) || onFilterClick != null
    val waterfallLabel = stringResource(R.string.feed_browse_mode_waterfall)
    val pagedLabel = stringResource(R.string.feed_browse_mode_paged)
    val filterLabel = stringResource(R.string.filter_sheet_title)
    val sortA11y = sortLabel?.let { stringResource(R.string.feed_sort_accessibility, it) }
    val filterA11y =
        if (filterCount > 0) stringResource(R.string.feed_filter_count_accessibility, filterCount)
        else filterLabel

    Layout(
        modifier =
            modifier
                .fillMaxWidth()
                .clipToBounds()
                .then(if (visuallyHidden) Modifier.clearAndSetSemantics {} else Modifier),
        content = {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(TOOL_ROW_HEIGHT)
                        .padding(horizontal = Awara.spacing.pageEdge),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasLeftControls) {
                    Row(
                        modifier =
                            Modifier.weight(1f)
                                .fillMaxHeight()
                                .testTag(TOOL_ROW_CHIPS_SCROLLER_TEST_TAG)
                                .horizontalEdgeFade(scrollState, TOOL_ROW_EDGE_FADE_WIDTH)
                                .horizontalScroll(scrollState, enabled = interactive),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (sortLabel != null && onSortClick != null) {
                            Box(contentAlignment = Alignment.CenterStart) {
                                AwaraFilterChip(
                                    label = sortLabel,
                                    selected = sortSelected,
                                    onClick = onSortClick,
                                    leadingIcon = icons.sort,
                                    enabled = interactive,
                                    role = Role.Button,
                                    contentDescription = sortA11y,
                                )
                                sortMenu?.invoke()
                            }
                        }
                        if (onFilterClick != null) {
                            AwaraFilterChip(
                                label = filterLabel,
                                selected = filterCount > 0,
                                onClick = onFilterClick,
                                leadingIcon = icons.filter,
                                count = filterCount.takeIf { it > 0 },
                                enabled = interactive,
                                role = Role.Button,
                                contentDescription = filterA11y,
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                AwaraSegmentedControl(
                    options = listOf(waterfallLabel, pagedLabel),
                    selectedIndex = BrowseModeOptions.indexOf(browseMode).coerceAtLeast(0),
                    onSelect = { index -> onBrowseModeChange(BrowseModeOptions[index]) },
                    compact = true,
                    enabled = interactive,
                )
            }
        },
    ) { measurables, constraints ->
        val progress = currentCollapseProgress().coerceIn(0f, 1f)
        val placeable = measurables.single().measure(constraints.copy(minHeight = 0))
        // 减少动态效果时在过渡中保持完整高度仅淡出，不裁切按钮下半截；正常模式随收起高度上滑入标签下沿
        val visibleHeight =
            if (reduced) placeable.height
            else (placeable.height * (1f - progress)).roundToInt().coerceAtLeast(0)
        val contentAlpha =
            if (reduced) (1f - progress).coerceIn(0f, 1f)
            else (1f - progress * TOOL_ROW_FADE_ACCELERATION).coerceIn(0f, 1f)
        val translationY = if (reduced) 0 else -(placeable.height - visibleHeight)

        layout(placeable.width, visibleHeight) {
            if (visibleHeight > 0) {
                placeable.placeRelativeWithLayer(0, translationY) {
                    alpha = contentAlpha
                }
            }
        }
    }
}

/**
 * 发现页与订阅页共用的两段收起顶栏骨架：上方为状态栏留白、标题标签与右侧操作按钮，下方为可选工具行。
 *
 * 底色随 [shrinkProgress] 从页面背景过渡到容器色；标题行层级始终高于工具行，确保工具行收起时从标签下方滑入。
 *
 * @param tabs 标题标签文案列表
 * @param tabProgress 左右滑动进度（浮点索引，0f..tabs.lastIndex）
 * @param onSelectTab 点击标签回调
 * @param shrinkProgress 标题收小与顶栏底色抬升进度（0f..1f）
 * @param windowInsets 顶部系统栏内边距，默认适配状态栏；卡片内预览可传 `WindowInsets(0)`
 * @param actions 右侧操作图标（如搜索、私信、通知）
 * @param toolRow 下方工具行（通常为 [AwaraFeedToolRow]）
 */
@Composable
fun AwaraFeedTopBar(
    tabs: List<String>,
    tabProgress: () -> Float,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    shrinkProgress: () -> Float = { 0f },
    windowInsets: WindowInsets = WindowInsets.statusBars,
    actions: @Composable RowScope.() -> Unit = {},
    toolRow: (@Composable () -> Unit)? = null,
) {
    FeedTopBarFrame(
        modifier = modifier,
        shrinkProgress = shrinkProgress,
        windowInsets = windowInsets,
        titleTabs = {
            AwaraTitleTabs(
                tabs = tabs,
                tabProgress = tabProgress,
                onSelect = onSelectTab,
                shrinkProgress = shrinkProgress,
            )
        },
        actions = actions,
        toolRow = toolRow,
    )
}

/**
 * 接在 [PagerState] 上的发现/订阅页两段收起顶栏重载。
 *
 * @param tabs 标题标签文案列表，与分页器页数一一对应
 * @param pager 内容分页器
 * @param shrinkProgress 标题收小与顶栏底色抬升进度（0f..1f）
 * @param windowInsets 顶部系统栏内边距，默认适配状态栏
 * @param actions 右侧操作图标（如搜索、私信、通知）
 * @param toolRow 下方工具行（通常为 [AwaraFeedToolRow]）
 */
@Composable
fun AwaraFeedTopBar(
    tabs: List<String>,
    pager: PagerState,
    modifier: Modifier = Modifier,
    shrinkProgress: () -> Float = { 0f },
    windowInsets: WindowInsets = WindowInsets.statusBars,
    actions: @Composable RowScope.() -> Unit = {},
    toolRow: (@Composable () -> Unit)? = null,
) {
    FeedTopBarFrame(
        modifier = modifier,
        shrinkProgress = shrinkProgress,
        windowInsets = windowInsets,
        titleTabs = {
            AwaraTitleTabs(
                tabs = tabs,
                pager = pager,
                shrinkProgress = shrinkProgress,
            )
        },
        actions = actions,
        toolRow = toolRow,
    )
}

@Composable
private fun FeedTopBarFrame(
    modifier: Modifier,
    shrinkProgress: () -> Float,
    windowInsets: WindowInsets,
    titleTabs: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    toolRow: (@Composable () -> Unit)?,
) {
    val colors = Awara.colors
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .drawBehind {
                    val shrink = shrinkProgress().coerceIn(0f, 1f)
                    drawRect(lerpColor(colors.background, colors.bar, shrink))
                }
                .windowInsetsPadding(windowInsets)
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .zIndex(1f)
                    .padding(
                        start = Awara.spacing.pageEdge - TITLE_TAB_TEXT_HORIZONTAL_PADDING,
                        end = 4.dp,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                titleTabs()
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        if (toolRow != null) {
            Box(modifier = Modifier.fillMaxWidth().zIndex(0f)) { toolRow() }
        }
    }
}

/** 横向滚动容器的起止边缘透明渐隐，适配任意底色与 RTL 布局方向，随可滚余量平滑出现或消失。 */
private fun Modifier.horizontalEdgeFade(scrollState: ScrollState, fadeWidth: Dp): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        val maxFadePx = fadeWidth.toPx()
        if (maxFadePx <= 0f || size.width <= 0f) return@drawWithContent
        val startFadePx = min(maxFadePx, scrollState.value.toFloat())
        val endFadePx =
            min(maxFadePx, (scrollState.maxValue - scrollState.value).coerceAtLeast(0).toFloat())
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val leftFadePx = if (isRtl) endFadePx else startFadePx
        val rightFadePx = if (isRtl) startFadePx else endFadePx

        if (leftFadePx > 0.5f) {
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.Black),
                        startX = 0f,
                        endX = leftFadePx,
                    ),
                topLeft = Offset.Zero,
                size = Size(leftFadePx, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
        if (rightFadePx > 0.5f) {
            val startX = (size.width - rightFadePx).coerceAtLeast(0f)
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startX = startX,
                        endX = size.width,
                    ),
                topLeft = Offset(startX, 0f),
                size = Size(rightFadePx, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }
