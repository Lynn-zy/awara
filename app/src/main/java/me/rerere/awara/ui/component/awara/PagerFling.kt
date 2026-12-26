package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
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

/** 现在滑到哪，单位是页。 */
internal val PagerState.position: Float
    get() = currentPage + currentPageOffsetFraction

/** 换一页要走多少像素。 */
internal val PagerState.pageStride: Int
    get() = layoutInfo.run { pageSize + pageSpacing }

/**
 * 松手后带着手指的速度停到 [target] 页。
 *
 * @param velocity 松手时每秒滑过几页，往后翻为正
 */
internal suspend fun ScrollScope.settlePager(
    pager: PagerState,
    target: Int,
    velocity: Float,
    spec: AnimationSpec<Float>,
) {
    with(pager) { updateTargetPage(target) }
    animate(pager.position, target.toFloat(), velocity, spec) { value, _ ->
        scrollBy((value - pager.position) * pager.pageStride)
    }
}
