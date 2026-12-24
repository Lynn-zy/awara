package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabIndicatorScope
import androidx.compose.material3.TabRowDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val TAB_MIN_HEIGHT = 48.dp
private val TAB_INDICATOR_HEIGHT = 3.dp

/**
 * 内容分类标签栏，用于在同页切换不同内容分区（如简介与评论、视频与图片）。
 *
 * 切换显示方式或选项请使用 [AwaraSegmentedControl]。
 *
 * @param tabs 标签标题列表
 * @param selectedIndex 当前选中项，由页面持有
 * @param onSelect 点击某项标签时调用
 * @param scrollable 标签数量较多时设为 true 允许横向滚动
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
    val safeIndex = selectedIndex.coerceIn(0, tabs.lastIndex)
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialTabRow(tabs, safeIndex, onSelect, modifier, scrollable, enabled)
        AwaraStyle.Apple ->
            AwaraSegmentedControl(
                options = tabs,
                selectedIndex = safeIndex,
                onSelect = onSelect,
                modifier =
                    if (scrollable) modifier.horizontalScroll(rememberScrollState())
                    else modifier.fillMaxWidth(),
                enabled = enabled,
            )
    }
}

@Composable
private fun MaterialTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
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
            val selected = index == selectedIndex
            val labelColor by
                animateColorAsState(
                    targetValue = if (selected) colors.accent else colors.labelSecondary,
                    animationSpec = Awara.motion.fade.spec(),
                    label = "material_tab_label_color",
                )
            Tab(
                selected = selected,
                onClick = { onSelect(index) },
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
                Modifier.tabIndicatorOffset(selectedTabIndex = selectedIndex, matchContentSize = true),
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
            selectedTabIndex = selectedIndex,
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
            selectedTabIndex = selectedIndex,
            modifier = rowModifier,
            containerColor = colors.background,
            contentColor = colors.accent,
            indicator = indicator,
            divider = divider,
            tabs = tabContent,
        )
    }
}
