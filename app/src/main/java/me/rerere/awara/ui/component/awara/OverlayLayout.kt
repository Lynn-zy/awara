package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** 浮层外边距自动收紧的视口高度门槛（覆盖横屏弹出软键盘场景）。 */
internal val COMPACT_OVERLAY_HEIGHT_THRESHOLD = 220.dp

private enum class OverlaySlot {
    Header,
    Body,
    Footer,
}

/**
 * 在可用高度充足时应用 [normal] 竖向间距，高度低于 [threshold]（如横屏弹出软键盘）时自动收紧为 [compact]。
 * 仅在 Layout 阶段生效，不会切换组合树或导致输入框丢失焦点。
 */
internal fun Modifier.compactAdaptiveVerticalPadding(
    normal: Dp,
    compact: Dp,
    threshold: Dp = COMPACT_OVERLAY_HEIGHT_THRESHOLD,
    topOnly: Boolean = false,
): Modifier =
    layout { measurable, constraints ->
        val maxH = constraints.maxHeight
        val isCompact = maxH != Constraints.Infinity && maxH < threshold.roundToPx()
        val padPx = (if (isCompact) compact else normal).roundToPx()
        val totalVerticalPad = if (topOnly) padPx else padPx * 2
        val childConstraints = constraints.offset(vertical = -totalVerticalPad)
        val placeable = measurable.measure(childConstraints)
        val width = constraints.constrainWidth(placeable.width)
        val height = constraints.constrainHeight(placeable.height + totalVerticalPad)
        layout(width, height) { placeable.placeRelative(0, padPx) }
    }

/**
 * 浮层共用的三段式（顶栏/标题 + 主体 + 底栏/按钮）优先布局。
 *
 * 未弹出软键盘时，顶栏与底栏始终显示、主体在剩余空间内滚动，避免小屏横屏藏掉弹窗操作按钮；
 * 仅当软键盘弹出且剩余高度小于 [minBodyHeight] 时，按「先底栏、再顶栏」顺序跳过摆放，
 * 把可视空间优先让给主体输入行。全程保持同一组合树结构，避免输入框重建丢焦点。
 */
@Composable
internal fun OverlayHeaderBodyFooterLayout(
    minBodyHeight: Dp,
    fillBodyHeight: Boolean,
    modifier: Modifier = Modifier,
    topPaddingWhenHeaderHidden: Dp = 0.dp,
    bottomPaddingWhenFooterHidden: Dp = 0.dp,
    header: (@Composable () -> Unit)?,
    body: (@Composable () -> Unit)?,
    footer: (@Composable () -> Unit)?,
) {
    val imeInsets = WindowInsets.ime
    Layout(
        modifier = modifier,
        content = {
            if (header != null) {
                Box(Modifier.layoutId(OverlaySlot.Header)) { header() }
            }
            if (body != null) {
                Box(Modifier.layoutId(OverlaySlot.Body)) { body() }
            }
            if (footer != null) {
                Box(Modifier.layoutId(OverlaySlot.Footer)) { footer() }
            }
        },
    ) { measurables, constraints ->
        val headerMeasurable = measurables.firstOrNull { it.layoutId == OverlaySlot.Header }
        val bodyMeasurable = measurables.firstOrNull { it.layoutId == OverlaySlot.Body }
        val footerMeasurable = measurables.firstOrNull { it.layoutId == OverlaySlot.Footer }
        val looseConstraints = constraints.copy(minHeight = 0)
        val maxH = constraints.maxHeight

        if (bodyMeasurable == null) {
            val headerPlaceable = headerMeasurable?.measure(looseConstraints)
            val remAfterHeader =
                if (maxH == Constraints.Infinity) Constraints.Infinity
                else (maxH - (headerPlaceable?.height ?: 0)).coerceAtLeast(0)
            val footerPlaceable =
                footerMeasurable?.measure(looseConstraints.copy(maxHeight = remAfterHeader))
            val totalH =
                ((headerPlaceable?.height ?: 0) + (footerPlaceable?.height ?: 0))
                    .coerceIn(constraints.minHeight, maxH)
            val width =
                maxOf(
                        constraints.minWidth,
                        headerPlaceable?.width ?: 0,
                        footerPlaceable?.width ?: 0,
                    )
                    .coerceAtMost(constraints.maxWidth)
            return@Layout layout(width, totalH) {
                headerPlaceable?.placeRelative(0, 0)
                footerPlaceable?.placeRelative(0, totalH - footerPlaceable.height)
            }
        }

        val headerPlaceable = headerMeasurable?.measure(looseConstraints)
        val footerPlaceable = footerMeasurable?.measure(looseConstraints)
        val headerH = headerPlaceable?.height ?: 0
        val footerH = footerPlaceable?.height ?: 0
        val topFallbackPx = if (headerMeasurable != null) topPaddingWhenHeaderHidden.roundToPx() else 0
        val bottomFallbackPx =
            if (footerMeasurable != null) bottomPaddingWhenFooterHidden.roundToPx() else 0
        val minBodyPx =
            if (maxH == Constraints.Infinity) minBodyHeight.roundToPx()
            else
                minBodyHeight
                    .roundToPx()
                    .coerceAtMost((maxH - topFallbackPx - bottomFallbackPx).coerceAtLeast(0))

        val imeVisible = imeInsets.getBottom(this) > 0
        val showHeader: Boolean
        val showFooter: Boolean
        if (!imeVisible || maxH == Constraints.Infinity || maxH - headerH - footerH >= minBodyPx) {
            showHeader = headerPlaceable != null
            showFooter = footerPlaceable != null
        } else if (maxH - headerH - bottomFallbackPx >= minBodyPx) {
            showHeader = headerPlaceable != null
            showFooter = false
        } else {
            showHeader = false
            showFooter = false
        }

        val activeHeader = if (showHeader) headerPlaceable else null
        val activeFooter = if (showFooter) footerPlaceable else null
        val topSpace = activeHeader?.height ?: topFallbackPx
        val bottomSpace = activeFooter?.height ?: bottomFallbackPx
        val bodyMaxH =
            if (maxH == Constraints.Infinity) Constraints.Infinity
            else (maxH - topSpace - bottomSpace).coerceAtLeast(0)
        val bodyMinH = if (fillBodyHeight && bodyMaxH != Constraints.Infinity) bodyMaxH else 0
        val bodyPlaceable =
            bodyMeasurable.measure(looseConstraints.copy(minHeight = bodyMinH, maxHeight = bodyMaxH))

        val totalH = (topSpace + bodyPlaceable.height + bottomSpace).coerceIn(constraints.minHeight, maxH)
        val width =
            maxOf(
                    constraints.minWidth,
                    activeHeader?.width ?: 0,
                    bodyPlaceable.width,
                    activeFooter?.width ?: 0,
                )
                .coerceAtMost(constraints.maxWidth)

        layout(width, totalH) {
            activeHeader?.placeRelative(0, 0)
            bodyPlaceable.placeRelative(0, topSpace)
            activeFooter?.placeRelative(0, totalH - activeFooter.height)
        }
    }
}
