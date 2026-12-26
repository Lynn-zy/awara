package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/** 至少要放得下一条带副标题的候选，放不下就让标题和已选标签滚出顶部。 */
private val MIN_CANDIDATES_HEIGHT = 60.dp
private val BOTTOM_PADDING = 12.dp
private val COMPACT_BOTTOM_PADDING = 4.dp

/** 可视区能不能同时放下标题、已选标签、搜索框（合起来高 [headerHeight]）和一条候选。 */
internal fun fitsWholeHeader(viewportHeight: Dp, headerHeight: Dp): Boolean =
    viewportHeight - headerHeight - BOTTOM_PADDING >= MIN_CANDIDATES_HEIGHT

/**
 * 筛选抽屉标签区的排法，从上到下是标题和已选标签、搜索框、候选。
 *
 * 键盘收起时各按自己的高度。键盘弹出后候选正好占满可视区里剩下的地方，候选多少、已选标签几行都只影响候选区自己多高，
 * 搜索框不会跟着打字上下跳。高度在一次测量里分完，已选标签换行时不会先按旧的高度画一帧。
 *
 * @param viewportHeight 抽屉内容的可视高度
 * @param keyboardProgress 键盘弹出了多少，`0f` 是收起，`1f` 是完全弹出。弹到一半时候选区的高度也走到一半
 * @param heading 标题和已选标签
 * @param searchBox 只能放一个元素
 * @param candidates 只能放一个元素。高度由这里定，放不下时要自己滚动
 */
@Composable
internal fun TagSectionStack(
    viewportHeight: Dp,
    keyboardProgress: Float,
    heading: @Composable ColumnScope.() -> Unit,
    searchBox: @Composable () -> Unit,
    candidates: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf({ Column(content = heading) }, searchBox, candidates),
        modifier = modifier,
    ) { (headings, searchBoxes, lists), constraints ->
        val width = constraints.maxWidth
        val natural = Constraints(minWidth = width, maxWidth = width)
        val top = headings.single().measure(natural)
        val search = searchBoxes.single().measure(natural)
        val list = lists.single()
        val fits =
            fitsWholeHeader(viewportHeight, headerHeight = (top.height + search.height).toDp())
        val bottomPadding =
            (if (fits || keyboardProgress == 0f) BOTTOM_PADDING else COMPACT_BOTTOM_PADDING)
                .roundToPx()
        val listPlaceable =
            if (keyboardProgress == 0f) list.measure(natural)
            else {
                val above = if (fits) top.height + search.height else search.height
                val room = (viewportHeight.roundToPx() - above - bottomPadding).coerceAtLeast(0)
                val height =
                    if (keyboardProgress == 1f) room
                    else lerp(list.maxIntrinsicHeight(width), room, keyboardProgress)
                list.measure(Constraints.fixed(width, height))
            }
        layout(width, top.height + search.height + listPlaceable.height + bottomPadding) {
            top.placeRelative(0, 0)
            search.placeRelative(0, top.height)
            listPlaceable.placeRelative(0, top.height + search.height)
        }
    }
}
