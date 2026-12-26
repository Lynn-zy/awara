package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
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
    return remember(pager, spec) {
        snapFlingBehavior(
            snapLayoutInfoProvider = PagerSnapping(pager),
            decayAnimationSpec = exponentialDecay(),
            snapAnimationSpec = spec,
        )
    }
}

private class PagerSnapping(private val pager: PagerState) : SnapLayoutInfoProvider {
    /** 不先滑行一段，松手直接进弹簧。 */
    override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float = 0f

    override fun calculateSnapOffset(velocity: Float): Float {
        val pageWidth = with(pager.layoutInfo) { pageSize + pageSpacing }
        if (pageWidth == 0) return 0f
        val position = pager.currentPage + pager.currentPageOffsetFraction
        val target =
            pagerLandingPage(
                // 半路按住时平台会把它改成按住的那一页
                startPage = pager.settledPage,
                position = position,
                velocity = velocity / pageWidth,
                lastPage = pager.pageCount - 1,
            )
        return (target - position) * pageWidth
    }
}

/**
 * 列表还在滑的时候，横着滑也能换页，挂在 `HorizontalPager` 上。
 *
 * 平台的列表在惯性没停时一碰就开始跟手，不看方向，横着滑的手势也全归它。这里抢在列表前面看一眼：横着走得更多，
 * 就从列表手里接过来翻页；竖着走、或者只是按住，都不管，列表照样能停下。
 *
 * @param fling 松手后的走法，和分页器自己用的是同一个
 * @param isListMoving 当前这一页的列表此刻是不是还在滑
 */
@Composable
fun Modifier.turnsPagesOverMovingList(
    pager: PagerState,
    fling: TargetedFlingBehavior,
    isListMoving: () -> Boolean,
): Modifier {
    val scope = rememberCoroutineScope()
    val currentIsListMoving by rememberUpdatedState(isListMoving)
    // 手指往左是往后翻，从右往左排的语言相反
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    return pointerInput(pager, fling, forward) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentIsListMoving()) return@awaitEachGesture
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            var last = awaitSidewaysDrag(down, tracker) ?: return@awaitEachGesture

            val moved = (last.position - down.position).x
            val deltas = Channel<Float>(Channel.UNLIMITED)
            deltas.trySend(forward * (moved - sign(moved) * viewConfiguration.touchSlop))
            var velocity = 0f
            scope.launch {
                pager.scroll(MutatePriority.UserInput) {
                    for (delta in deltas) scrollBy(delta)
                    with(fling) { performFling(velocity) }
                }
            }
            try {
                while (last.pressed) {
                    last.consume()
                    last =
                        awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull {
                            it.id == down.id
                        } ?: break
                    tracker.addPointerInputChange(last)
                    deltas.trySend(forward * last.positionChange().x)
                }
                last.consume()
                velocity = forward * tracker.calculateVelocity().x
            } finally {
                deltas.close()
            }
        }
    }
}

/** 等手指走过触摸阈值，横着走得更多才返回那一刻的位置，竖着走或者松手了返回空。 */
private suspend fun AwaitPointerEventScope.awaitSidewaysDrag(
    down: PointerInputChange,
    tracker: VelocityTracker,
): PointerInputChange? {
    while (true) {
        val finger =
            awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
        if (finger == null || !finger.pressed) return null
        tracker.addPointerInputChange(finger)
        val moved = finger.position - down.position
        if (moved.getDistance() > viewConfiguration.touchSlop) {
            return finger.takeIf { abs(moved.x) > abs(moved.y) }
        }
    }
}
