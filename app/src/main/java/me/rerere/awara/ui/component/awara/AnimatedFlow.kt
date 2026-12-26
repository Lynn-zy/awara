package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import me.rerere.awara.ui.style.Awara

private const val FLOW_THRESHOLD = 0.004f

/** 某一刻各条目画在哪、多不透明，以及整块多高。每次摆放时更新，下一次变化从这里接着走。 */
private class FlowSnapshot<T> {
    var offsets: Map<T, IntOffset> = emptyMap()
    var alphas: Map<T, Float> = emptyMap()
    var height: Int? = null
}

/**
 * 条目变了一次。
 *
 * @property from 变化开始时的样子
 */
private class FlowChange<T>(
    val from: FlowSnapshot<T>,
    leaving: List<T>,
    val progress: Animatable<Float, AnimationVector1D>,
) {
    /** 去掉了还没淡完的条目，原地淡出，不占位置 */
    var leaving by mutableStateOf(leaving)
}

/**
 * 从左往右排、放不下就换行的一组条目，增减时有过渡。
 *
 * 新加的原地淡入，去掉的原地淡出，其余的滑过去补位，整块的高度跟着一起变。没走完又变了，就从当时的位置接着走。
 * 第一次出现时直接显示。减少动态效果时一步到位。
 *
 * @param items 不能有重复
 * @param bottomSpacing 有条目时下面留的空，全部去掉后也收掉
 */
@Composable
internal fun <T : Any> AnimatedFlow(
    items: List<T>,
    horizontalSpacing: Dp,
    verticalSpacing: Dp,
    bottomSpacing: Dp,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T) -> Unit,
) {
    val drawn = remember { FlowSnapshot<T>() }
    // 条目变的那一帧就要从旧位置画起，所以在组合时换，不能等到副作用里
    val change =
        remember(items) {
            val from =
                FlowSnapshot<T>().apply {
                    offsets = drawn.offsets
                    alphas = drawn.alphas
                    height = drawn.height
                }
            val leaving = from.alphas.filter { (item, alpha) -> item !in items && alpha > 0f }.keys
            val start = if (from.height == null) 1f else 0f
            FlowChange(from, leaving.toList(), Animatable(start, FLOW_THRESHOLD))
        }
    val spec = Awara.motion.layout.spec(FLOW_THRESHOLD)
    LaunchedEffect(change) {
        change.progress.animateTo(1f, spec)
        change.leaving = emptyList()
    }
    val leaving = change.leaving

    Layout(
        content = {
            // 去掉的排在前面，画在其他条目下面
            for (item in leaving) {
                key(item) {
                    Box(Modifier.clearAndSetSemantics {}.ignoreOverlayTouches(true)) {
                        itemContent(item)
                    }
                }
            }
            for (item in items) key(item) { Box { itemContent(item) } }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val staying = placeables.drop(leaving.size)

        var x = 0
        var y = 0
        var rowHeight = 0
        val targets =
            staying.map { placeable ->
                if (x > 0 && x + placeable.width > constraints.maxWidth) {
                    x = 0
                    y += rowHeight + verticalSpacing.roundToPx()
                    rowHeight = 0
                }
                IntOffset(x, y).also {
                    x += placeable.width + horizontalSpacing.roundToPx()
                    rowHeight = maxOf(rowHeight, placeable.height)
                }
            }
        val fullHeight = if (items.isEmpty()) 0 else y + rowHeight + bottomSpacing.roundToPx()

        val progress = change.progress.value
        val from = change.from
        val offsets = mutableMapOf<T, IntOffset>()
        val alphas = mutableMapOf<T, Float>()
        // 淡出要在别人滑过来之前结束
        leaving.forEach { item ->
            offsets[item] = from.offsets.getValue(item)
            alphas[item] =
                (from.alphas.getValue(item) * (1f - 2f * progress)).coerceIn(0f, 1f)
        }
        items.forEachIndexed { index, item ->
            val target = targets[index]
            offsets[item] = from.offsets[item]?.let { lerp(it, target, progress) } ?: target
            alphas[item] = lerp(from.alphas[item] ?: 0f, 1f, progress).coerceIn(0f, 1f)
        }
        val height = lerp(from.height ?: fullHeight, fullHeight, progress).coerceAtLeast(0)
        layout(constraints.maxWidth, height) {
            // 只量高度不摆放的时候不会走到这里
            drawn.offsets = offsets
            drawn.alphas = alphas
            drawn.height = height
            (leaving + items).forEachIndexed { index, item ->
                // 换行的要斜着穿过去，从别人后面走，字才不会叠在一起
                val target = targets.getOrNull(index - leaving.size)
                val changesRow = target != null && from.offsets[item].let { it != null && it.y != target.y }
                placeables[index].placeRelativeWithLayer(
                    position = offsets.getValue(item),
                    zIndex = if (changesRow) -1f else 0f,
                ) {
                    alpha = alphas.getValue(item)
                }
            }
        }
    }
}
