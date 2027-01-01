package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.component.awara.AwaraBrowseModeControl
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.FeedScroll
import me.rerere.awara.ui.component.awara.LocalPullOffset
import me.rerere.awara.ui.component.awara.TABULAR_NUMS_FEATURE
import me.rerere.awara.ui.component.awara.dragsList
import me.rerere.awara.ui.component.awara.rememberOutsideDragState
import me.rerere.awara.ui.style.Awara

/** 带作品总数与「瀑布 | 分页」开关的列表工具行高度。 */
internal val WORK_COUNT_TOOL_ROW_HEIGHT = 48.dp

/**
 * 作品列表上方的计数与浏览方式工具行：左边写作品总数，右边是全站共用的「瀑布 | 分页」。
 *
 * 放在 [me.rerere.awara.ui.component.awara.AwaraPullToRefresh] 内部、叠在列表顶部：
 * 向上滚动列表时 1:1 随列表一起滚走；下拉刷新时抵消下拉位移保持原地不动，只有列表往下走，
 * 且从工具行起手往下拉同样能带动列表触发下拉刷新。
 *
 * @param countText 左侧总数文案，数据未返回时传空串
 * @param browseMode 当前浏览模式
 * @param onBrowseModeChange 切换浏览模式回调
 * @param scroll 下方列表滚动状态，用于跟手滚走与外部拖动联动
 * @param scrollsAway 列表是否处于可滚动的内容态；骨架、空态和失败态时工具行保持在顶部不动
 */
@Composable
internal fun WorkCountToolRow(
    countText: String,
    browseMode: BrowseMode,
    onBrowseModeChange: (BrowseMode) -> Unit,
    scroll: FeedScroll,
    scrollsAway: Boolean,
    modifier: Modifier = Modifier,
) {
    val pullOffset = LocalPullOffset.current
    val heightPx = with(LocalDensity.current) { WORK_COUNT_TOOL_ROW_HEIGHT.toPx() }
    val hidden by
        remember(scroll, scrollsAway, heightPx) {
            derivedStateOf { scrollsAway && (scroll.distanceFromStart ?: 0f) >= heightPx }
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(WORK_COUNT_TOOL_ROW_HEIGHT)
                .graphicsLayer {
                    val scrolled =
                        if (scrollsAway) (scroll.distanceFromStart ?: 0f).coerceIn(0f, size.height)
                        else 0f
                    translationY = -pullOffset() - scrolled
                }
                .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
                .dragsList(rememberOutsideDragState(scroll.list))
                .padding(horizontal = Awara.spacing.pageEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = countText,
            style = Awara.typography.footnote.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
            color = Awara.colors.labelSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        AwaraBrowseModeControl(
            mode = browseMode,
            onChange = onBrowseModeChange,
            enabled = !hidden,
        )
    }
}
