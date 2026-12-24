package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange

/**
 * 从 [down] 起等一次横向拖动，跟到松手为止。竖着拖、或者被里面的控件先拿走时什么也不做。
 *
 * 不用 `horizontalDrag`：它只拿走横向有位移的事件，手指停住或者上下抖动时外层的列表和分页器会半路接手。
 *
 * @param accepts 刚超过触摸阈值时调用，参数的正负表示往哪边拖；返回 `false` 就让给外层
 * @param onStart 开始拖动
 * @param onDrag 每次移动的像素数
 * @param onEnd 松手，参数是当时的速度（像素每秒）；中途被系统打断时是 `null`，这时应当回到拖动之前
 */
internal suspend fun AwaitPointerEventScope.trackHorizontalDrag(
    down: PointerInputChange,
    accepts: (Float) -> Boolean = { true },
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: (Float?) -> Unit,
) {
    val tracker = VelocityTracker()
    tracker.addPointerInputChange(down)
    awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
        if (accepts(overSlop)) {
            change.consume()
            tracker.addPointerInputChange(change)
            onStart()
            onDrag(overSlop)
        }
    } ?: return
    var velocity: Float? = null
    try {
        while (true) {
            val finger = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (finger.isConsumed) break
            // 停住时的事件和抬手都要算进去，否则停一会儿再松手，速度还是之前的
            tracker.addPointerInputChange(finger)
            onDrag(finger.positionChange().x)
            finger.consume()
            if (!finger.pressed) {
                velocity = tracker.calculateVelocity().x
                break
            }
        }
    } finally {
        onEnd(velocity)
    }
}
