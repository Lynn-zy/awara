package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import me.rerere.awara.ui.style.Awara

/**
 * 左右滑动松手后落在哪一页，算法和原型 `nav.js` 的 `Pager` 一致：按松手速度推算还会滑多远，取最近的一页。
 *
 * @param startPage 开始拖的时候在哪一页，一次最多离开它一页
 * @param position 松手时的位置，单位是页，`0.35` 表示第 0 页已经滑过 35%
 * @param velocity 松手时每秒滑过几页，往后翻为正
 * @param lastPage 最后一页的序号
 */
internal fun pagerLandingPage(
    startPage: Int,
    position: Float,
    velocity: Float,
    lastPage: Int,
): Int =
    (position + velocity * DRAG_MOMENTUM_SECONDS)
        .roundToInt()
        .coerceIn(startPage - 1, startPage + 1)
        .coerceIn(0, lastPage)

/**
 * 左右滑动的分页器松手后的走法。重做的页面凡是用 `HorizontalPager` 都传它，手感才一致。
 *
 * 平台默认在速度不够快时只看有没有拖过半屏，拖三分之一屏、手还在动就松开会弹回去；这里换成 [pagerLandingPage]。
 * 松手后带着手指的速度用页面弹簧停稳。
 */
@Composable
fun rememberAwaraPagerFling(pager: PagerState): TargetedFlingBehavior {
    val spec = Awara.motion.page.spec<Float>()
    val snapping = remember(pager) { PagerSnapping(pager) }
    LaunchedEffect(snapping) {
        pager.interactionSource.interactions.collect { interaction ->
            // 上一次还没停稳就又拖起来，也从手指按住的那一页算
            if (interaction is DragInteraction.Start) snapping.startPage = pager.currentPage
        }
    }
    return remember(snapping, spec) {
        snapFlingBehavior(snapping, decayAnimationSpec = exponentialDecay(), snapAnimationSpec = spec)
    }
}

private class PagerSnapping(private val pager: PagerState) : SnapLayoutInfoProvider {
    var startPage = pager.currentPage

    /** 不先滑行一段，松手直接进弹簧。 */
    override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float = 0f

    override fun calculateSnapOffset(velocity: Float): Float {
        val pageWidth = with(pager.layoutInfo) { pageSize + pageSpacing }
        if (pageWidth == 0) return 0f
        val position = pager.currentPage + pager.currentPageOffsetFraction
        val target =
            pagerLandingPage(startPage, position, velocity / pageWidth, pager.pageCount - 1)
        return (target - position) * pageWidth
    }
}
