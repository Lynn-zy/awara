package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.Awara

/**
 * 左右滑动的分页器。重做的页面都用它，不直接用 `HorizontalPager`。
 *
 * 每次手势先看方向：横着走归分页器，竖着走归页面里的列表，换页没停稳、列表还在滑时也一样。平台的分页器和列表在自己没停稳时
 * 一碰就把整个手势拿走，不看方向，另一个方向的第一下就没有反应，所以横向的手势由这里接。
 * 松手后落在哪一页见 [pagerLandingPage]。
 *
 * @param isListMoving 当前这一页里的列表此刻是不是还在滑
 */
@Composable
fun AwaraPager(
    state: PagerState,
    isListMoving: () -> Boolean,
    modifier: Modifier = Modifier,
    pageContent: @Composable PagerScope.(page: Int) -> Unit,
) {
    val overscroll = rememberOverscrollEffect()
    HorizontalPager(
        state = state,
        modifier = modifier.turnsPages(state, overscroll, isListMoving),
        userScrollEnabled = false,
        overscrollEffect = overscroll,
        pageContent = pageContent,
    )
}

@Composable
private fun Modifier.turnsPages(
    pager: PagerState,
    overscroll: OverscrollEffect?,
    isListMoving: () -> Boolean,
): Modifier {
    val scope = rememberCoroutineScope()
    val spec = Awara.motion.page.spec(0.001f)
    val haptics = LocalHapticFeedback.current
    val currentIsListMoving by rememberUpdatedState(isListMoving)
    // 手指往左是往后翻，从右往左排的语言相反
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    return pointerInput(pager, spec, haptics, overscroll, forward) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // 滑动中的列表一碰就拿走手势，要抢在它前面看方向。平时让页面里的控件先挑
            val pass = if (currentIsListMoving()) PointerEventPass.Initial else PointerEventPass.Main
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            var last = awaitSidewaysDrag(down, tracker, pass) ?: return@awaitEachGesture

            val moved = (last.position - down.position).x
            val drags = Channel<Float>(Channel.UNLIMITED)
            drags.trySend(moved - sign(moved) * viewConfiguration.touchSlop)
            val startPage = pager.currentPage
            var velocity = 0f
            scope.launch {
                pager.scroll(MutatePriority.UserInput) {
                    val turn = { finger: Offset -> Offset(forward * scrollBy(forward * finger.x), 0f) }
                    for (drag in drags) {
                        val finger = Offset(drag, 0f)
                        overscroll?.applyToScroll(finger, NestedScrollSource.UserInput, turn)
                            ?: turn(finger)
                    }
                    val land: suspend (Velocity) -> Velocity = { finger ->
                        val speed = forward * finger.x / pager.pageStride
                        val target =
                            pagerLandingPage(startPage, pager.position, speed, pager.pageCount - 1)
                        if (target != startPage) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        settlePager(pager, target, speed, spec)
                        finger
                    }
                    val lifted = Velocity(velocity, 0f)
                    overscroll?.applyToFling(lifted, land) ?: land(lifted)
                }
            }
            try {
                while (last.pressed) {
                    last.consume()
                    last =
                        awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPointerInputChange(last)
                    drags.trySend(last.positionChange().x)
                }
                last.consume()
                velocity = tracker.calculateVelocity().x
            } finally {
                drags.close()
            }
        }
    }
}

/** 等手指走过触摸阈值，横着走得更多才返回那一刻的位置。竖着走、松手了，或者被页面里的控件拿走了，返回空。 */
private suspend fun AwaitPointerEventScope.awaitSidewaysDrag(
    down: PointerInputChange,
    tracker: VelocityTracker,
    pass: PointerEventPass,
): PointerInputChange? {
    while (true) {
        val finger = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id }
        if (finger == null || !finger.pressed) return null
        // 按下的那一下会被卡片的点按消费，不算被拿走
        if (finger.isConsumed && finger.previousPressed) return null
        tracker.addPointerInputChange(finger)
        val moved = finger.position - down.position
        if (moved.getDistance() > viewConfiguration.touchSlop) {
            return finger.takeIf { abs(moved.x) > abs(moved.y) }
        }
    }
}
