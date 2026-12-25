package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.min

/**
 * 为横向 [ScrollState] 容器添加起止边缘透明渐隐，适配任意底色与 RTL 布局方向，
 * 渐隐宽度随对应方向的可滚余量平滑增减。
 *
 * @param scrollState 横向滚动状态
 * @param fadeWidth 单侧最大渐隐宽度
 * @return 应用边缘透明渐隐后的修饰符
 */
fun Modifier.awaraHorizontalEdgeFade(scrollState: ScrollState, fadeWidth: Dp): Modifier =
    horizontalEdgeFadeMask(
        fadeWidth = fadeWidth,
        startFadePx = { maxFadePx, _ -> min(maxFadePx, scrollState.value.toFloat()) },
        endFadePx = { maxFadePx, _ ->
            min(maxFadePx, (scrollState.maxValue - scrollState.value).coerceAtLeast(0).toFloat())
        },
    )

/**
 * 为横向 [LazyListState] 容器添加起止边缘透明渐隐，适配任意底色与 RTL 布局方向，
 * 仅在对应方向仍可继续滚动时绘制渐隐。
 *
 * @param listState 横向惰性列表状态
 * @param fadeWidth 单侧最大渐隐宽度
 * @return 应用边缘透明渐隐后的修饰符
 */
fun Modifier.awaraHorizontalEdgeFade(listState: LazyListState, fadeWidth: Dp): Modifier =
    horizontalEdgeFadeMask(
        fadeWidth = fadeWidth,
        startFadePx = { maxFadePx, width ->
            if (listState.canScrollBackward) min(maxFadePx, width / 2f) else 0f
        },
        endFadePx = { maxFadePx, width ->
            if (listState.canScrollForward) min(maxFadePx, width / 2f) else 0f
        },
    )

private fun Modifier.horizontalEdgeFadeMask(
    fadeWidth: Dp,
    startFadePx: (maxFadePx: Float, width: Float) -> Float,
    endFadePx: (maxFadePx: Float, width: Float) -> Float,
): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        val maxFadePx = fadeWidth.toPx()
        if (maxFadePx <= 0f || size.width <= 0f) return@drawWithContent
        val startPx = startFadePx(maxFadePx, size.width)
        val endPx = endFadePx(maxFadePx, size.width)
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val leftFadePx = if (isRtl) endPx else startPx
        val rightFadePx = if (isRtl) startPx else endPx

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
