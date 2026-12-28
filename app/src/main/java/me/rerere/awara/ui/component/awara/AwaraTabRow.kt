package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabIndicatorScope
import androidx.compose.material3.TabPosition
import androidx.compose.material3.TabRowDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.ceil
import kotlin.math.floor
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val TAB_MIN_HEIGHT = 48.dp
private val TAB_INDICATOR_HEIGHT = 3.dp

/**
 * 内容分类标签栏，用于在同页切换不同内容分区（如简介与评论、视频与图片）。
 *
 * 占满页面的宽度放，两种风格需要的左右边距都自带。
 *
 * 内容放在分页器里时用接 [PagerState] 的重载。切换显示方式或选项请使用 [AwaraSegmentedControl]。
 *
 * @param tabs 标签标题列表
 * @param selectedIndex 当前选中项，由页面持有
 * @param onSelect 点击某项标签，或者拖动松手后换了一项时调用
 * @param scrollable 标签数量较多时设为 true 允许横向滚动；这时横着拖是滚动，不能拖动选中项
 * @param enabled 是否可点
 */
@Composable
fun AwaraTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    enabled: Boolean = true,
) {
    if (tabs.isEmpty()) return
    val slider = rememberThumbSlider(selectedIndex.coerceIn(0, tabs.lastIndex), tabs.size, onSelect)
    TabRow(tabs, slider, modifier, scrollable, enabled)
}

/**
 * 接在分页器上的标签栏：左右滑动内容、点标签、按住选中的标签拖动是同一件事，指示条一直跟着页面走。
 *
 * @param tabs 标签标题列表，和分页器的页一一对应
 * @param pager 内容分页器
 * @param scrollable 标签数量较多时设为 true 允许横向滚动；这时横着拖是滚动，不能拖动选中项
 * @param enabled 是否可点
 */
@Composable
fun AwaraTabRow(
    tabs: List<String>,
    pager: PagerState,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    enabled: Boolean = true,
) {
    if (tabs.isEmpty()) return
    TabRow(tabs, rememberPagerSlider(pager), modifier, scrollable, enabled)
}

@Composable
private fun TabRow(
    tabs: List<String>,
    slider: SelectionSlider,
    modifier: Modifier,
    scrollable: Boolean,
    enabled: Boolean,
) {
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialTabRow(tabs, slider, modifier, scrollable, enabled)
        AwaraStyle.Apple -> {
            val edge = Awara.spacing.pageEdge
            SegmentedControl(
                options = tabs,
                slider = slider,
                modifier =
                    if (scrollable)
                        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = edge)
                    else modifier.padding(horizontal = edge).fillMaxWidth(),
                compact = false,
                enabled = enabled,
                draggable = enabled && !scrollable,
            )
        }
    }
}

@Composable
private fun MaterialTabRow(
    tabs: List<String>,
    slider: SelectionSlider,
    modifier: Modifier,
    scrollable: Boolean,
    enabled: Boolean,
) {
    val colors = Awara.colors
    val hairline = Awara.spacing.hairline
    val indicatorShape =
        RoundedCornerShape(topStart = TAB_INDICATOR_HEIGHT, topEnd = TAB_INDICATOR_HEIGHT)
    val tabContent: @Composable () -> Unit = {
        tabs.forEachIndexed { index, title ->
            val selected = index == slider.shownIndex
            val labelColor by
                animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.labelSecondary,
                    animationSpec = Awara.motion.fade.spec(),
                    label = "material_tab_label_color",
                )
            Tab(
                selected = selected,
                onClick = { slider.tap(index) },
                enabled = enabled,
                modifier = Modifier.heightIn(min = TAB_MIN_HEIGHT),
                selectedContentColor = colors.accent,
                unselectedContentColor = colors.labelSecondary,
                text = {
                    AwaraText(
                        text = title,
                        style =
                            Awara.typography.subhead.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                        color = labelColor,
                        maxLines = 1,
                    )
                },
            )
        }
    }

    val indicator: @Composable TabIndicatorScope.() -> Unit = {
        TabRowDefaults.PrimaryIndicator(
            modifier =
                Modifier.tabIndicatorLayout { indicator, constraints, tabPositions ->
                    // 可以滚动的标签栏已经把指示条挪到选中那一格的中间，要先减掉
                    val offset =
                        if (scrollable) {
                            val slot = tabPositions[slider.shownIndex].width.roundToPx()
                            ((slot - constraints.maxWidth) / 2).coerceAtLeast(0)
                        } else 0
                    placeIndicator(indicator, constraints, tabPositions, slider.position, offset)
                },
            width = Dp.Unspecified,
            height = TAB_INDICATOR_HEIGHT,
            color = colors.accent,
            shape = indicatorShape,
        )
    }
    val divider: @Composable () -> Unit = {
        HorizontalDivider(thickness = hairline, color = colors.separator)
    }
    val rowModifier = modifier.alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)

    if (scrollable) {
        PrimaryScrollableTabRow(
            selectedTabIndex = slider.shownIndex,
            modifier = rowModifier,
            containerColor = colors.background,
            contentColor = colors.accent,
            edgePadding = Awara.spacing.pageEdge,
            indicator = indicator,
            divider = divider,
            tabs = tabContent,
        )
    } else {
        PrimaryTabRow(
            selectedTabIndex = slider.shownIndex,
            modifier =
                if (enabled) rowModifier.dragsSelection(slider, tabs.size) else rowModifier,
            containerColor = colors.background,
            contentColor = colors.accent,
            indicator = indicator,
            divider = divider,
            tabs = tabContent,
        )
    }
}

/**
 * 指示条和标签文字同宽，在两个标签之间时按 [position] 取中间的位置和宽度。
 *
 * @param offset 标签栏自己已经把指示条往右挪了多少像素
 */
private fun MeasureScope.placeIndicator(
    indicator: Measurable,
    constraints: Constraints,
    tabPositions: List<TabPosition>,
    position: Float,
    offset: Int,
): MeasureResult {
    val shown = position.coerceIn(0f, tabPositions.lastIndex.toFloat())
    val from = tabPositions[floor(shown).toInt()]
    val to = tabPositions[ceil(shown).toInt()]
    val fraction = shown - floor(shown)
    val width = lerp(from.contentWidth, to.contentWidth, fraction).roundToPx()
    val left = lerp(from.contentLeft, to.contentLeft, fraction).roundToPx()
    val placeable =
        indicator.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = 0))
    // 占满允许的宽度：比最小宽度窄时会被自动居中，位置就偏了
    return layout(constraints.maxWidth, placeable.height) { placeable.place(left - offset, 0) }
}

private val TabPosition.contentLeft: Dp
    get() = left + (width - contentWidth) / 2
