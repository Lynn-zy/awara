package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.pager.PagerState
import kotlin.math.roundToInt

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
 * 松手后带着手指的速度用 [spec] 停到 [pagerLandingPage] 算出的那一页。
 *
 * @param startPage 开始拖的时候在哪一页
 * @param velocity 松手时每秒滑过多少像素，往后翻为正
 * @param onTurn 定下来要换到另一页时调用，这时还没停稳
 * @return 停稳时还剩的速度
 */
internal suspend fun ScrollScope.settlePager(
    pager: PagerState,
    startPage: Int,
    velocity: Float,
    spec: AnimationSpec<Float>,
    onTurn: () -> Unit,
): Float {
    val pageWidth = with(pager.layoutInfo) { pageSize + pageSpacing }
    if (pageWidth == 0) return velocity
    val position = pager.currentPage + pager.currentPageOffsetFraction
    val target = pagerLandingPage(startPage, position, velocity / pageWidth, pager.pageCount - 1)
    if (target != startPage) onTurn()
    with(pager) { updateTargetPage(target) }
    var travelled = 0f
    val motion = AnimationState(initialValue = 0f, initialVelocity = velocity)
    motion.animateTo((target - position) * pageWidth, spec) {
        travelled += scrollBy(value - travelled)
    }
    // 弹簧停下时可能还差不到一像素
    scrollBy((target - pager.currentPage - pager.currentPageOffsetFraction) * pageWidth)
    return motion.velocity
}
