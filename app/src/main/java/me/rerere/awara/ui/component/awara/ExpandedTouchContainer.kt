package me.rerere.awara.ui.component.awara

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified

/**
 * 计算外扩触控容器相对视觉内容顶边应向上伸出的距离：默认上下居中，指定 [maxTopOverhang] 时封顶。
 *
 * 调用方需同时将该值用作视觉内容在触控容器内的顶部内边距，确保视觉位置不随触控区下移而偏移。
 */
internal fun computeTouchTopOverhang(
    visualHeight: Dp,
    minTouchHeight: Dp = AwaraCommentDefaults.MinTouchTarget,
    maxTopOverhang: Dp = Dp.Unspecified,
): Dp {
    val centered = ((minTouchHeight - visualHeight) / 2).coerceAtLeast(0.dp)
    return if (maxTopOverhang.isSpecified) minOf(centered, maxTopOverhang) else centered
}

/** 像素版本的向上外扩距离计算，供已知实测像素高度的自定义布局（如作者名按钮）共用。 */
internal fun computeTouchTopOverhangPx(
    visualHeightPx: Int,
    touchHeightPx: Int,
    maxTopOverhangPx: Int? = null,
): Int {
    val centered = ((touchHeightPx - visualHeightPx) / 2).coerceAtLeast(0)
    return if (maxTopOverhangPx != null) minOf(centered, maxTopOverhangPx) else centered
}

/**
 * 对外保持视觉占位尺寸，内部放置至少 48×48dp 的实际可点容器。
 *
 * 当指定 [maxTopOverhang] 限制向上外扩时，会通过 [content] 回调传入实际向上伸出量 `visualTopPadding`，
 * 由调用方对内部视觉子项施加等量顶部偏移以保持视觉位置不变。
 *
 * @param visualHeight 对外上报的视觉高度
 * @param visualWidth 对外上报的视觉宽度；未指定时沿用内部子项实测宽度
 * @param minTouchHeight 内部触控容器最小高度，默认 48dp
 * @param maxTopOverhang 允许向上伸出视觉顶边的最大距离；未指定时垂直居中外扩
 * @param content 内部可点容器，参数 `visualTopPadding` 为内部视觉子项应距触控顶边的偏移量
 */
@Composable
internal fun ExpandedTouchContainer(
    visualHeight: Dp,
    modifier: Modifier = Modifier,
    visualWidth: Dp = Dp.Unspecified,
    minTouchHeight: Dp = AwaraCommentDefaults.MinTouchTarget,
    maxTopOverhang: Dp = Dp.Unspecified,
    content: @Composable (visualTopPadding: Dp) -> Unit,
) {
    val topOverhang =
        computeTouchTopOverhang(
            visualHeight = visualHeight,
            minTouchHeight = minTouchHeight,
            maxTopOverhang = maxTopOverhang,
        )
    Layout(
        modifier = modifier,
        content = { content(topOverhang) },
    ) { measurables, constraints ->
        // 放开高度（及指定视觉宽时的宽度）上限，避免父级紧约束把内部 48dp 触控热区压扁
        val childConstraints =
            if (visualWidth.isSpecified) Constraints()
            else constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val placeable = measurables.first().measure(childConstraints)
        val width =
            if (visualWidth.isSpecified) {
                visualWidth.roundToPx().coerceIn(constraints.minWidth, constraints.maxWidth)
            } else {
                placeable.width
            }
        val height = visualHeight.roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
        val placedX = if (visualWidth.isSpecified) (width - placeable.width) / 2 else 0
        val placedY =
            if (maxTopOverhang.isSpecified) {
                -topOverhang.roundToPx()
            } else {
                (height - placeable.height) / 2
            }
        layout(width, height) {
            placeable.placeRelative(x = placedX, y = placedY)
        }
    }
}
