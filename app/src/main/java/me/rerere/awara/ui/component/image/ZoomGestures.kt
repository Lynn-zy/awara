package me.rerere.awara.ui.component.image

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastForEach
import kotlin.math.abs
import kotlin.math.exp
import me.rerere.awara.ui.component.awara.LinearVelocityTracker

/** 捏完以后剩下的手指要再动这么久（毫秒）才算甩。两根手指很难同时抬起，后抬的那根蹭的一下不能让图片飞走 */
private const val SETTLE_AFTER_PINCH_MS = 80L

/** 双击后按住上下拖，手指每走 1dp 放大多少（取对数） */
private const val HOLD_ZOOM_PER_DP = 0.006f

/** 手指碰到图片以后做了什么 */
private sealed interface Touch {
    /** 点了一下，没有动 */
    class Tapped(val up: PointerInputChange) : Touch

    /** 拖动、捏合过，或者按住不放，或者这一下归外面的翻页和下拉管 */
    data object Finished : Touch
}

/**
 * 让一张图片能双指缩放、双击放大、拖动平移，并按 [state] 画出来。
 *
 * 放进左右翻页里时，没放大的拖动留给外面；放大后先平移图片，拖到边以后再拖才留给外面翻页。
 * 放大的图片裁在自己的区域里：翻页容器上下会多留一截给阴影，不裁就会盖住旁边的顶栏。
 *
 * @param onTap 点了一下。为了区分双击，会等一小会儿才调用
 */
@Composable
fun Modifier.zoomable(state: ZoomableState, onTap: (() -> Unit)? = null): Modifier =
    zoomGestures(state, onTap).clipToBounds().graphicsLayer {
        scaleX = state.transform.scale
        scaleY = state.transform.scale
        translationX = state.transform.offset.x
        translationY = state.transform.offset.y
    }

/** 只接手势，不管画。飞行中的大图预览自己决定画在哪里。参数同 [zoomable]。 */
@Composable
internal fun Modifier.zoomGestures(state: ZoomableState, onTap: (() -> Unit)?): Modifier {
    val currentOnTap by rememberUpdatedState(onTap)
    return onSizeChanged { state.resize(viewport = it.toSize()) }
        .pointerInput(state) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val stoppedFling = state.touch()
                val first = trackTouch(state, down, isSecondTap = false)
                if (first !is Touch.Tapped || stoppedFling) return@awaitEachGesture
                first.up.consume()
                val again = awaitSecondDown(first.up)
                if (again == null) {
                    currentOnTap?.invoke()
                    return@awaitEachGesture
                }
                val second = trackTouch(state, again, isSecondTap = true)
                if (second is Touch.Tapped) {
                    second.up.consume()
                    state.toggleZoom(again.position)
                }
            }
        }
}

/**
 * 跟着手指直到全部抬起。
 *
 * @param isSecondTap 是双击的第二下：按住上下拖动改成缩放，一只手也能操作。横着拖还是平移或者翻页
 */
private suspend fun AwaitPointerEventScope.trackTouch(
    state: ZoomableState,
    down: PointerInputChange,
    isSecondTap: Boolean,
): Touch {
    val slop = viewConfiguration.touchSlop
    val velocityX = LinearVelocityTracker()
    val velocityY = LinearVelocityTracker()
    var traveled = Offset.Zero
    var fingers = 1
    var centroid = down.position
    // 这一下由图片接管了，外面的翻页和下拉都收不到
    var mine = false
    // 这一下留给外面了。第二根手指按下时再拿回来
    var theirs = false
    // 双击的第二下正按着上下拖
    var holdZoom = false
    var fingersChangedAt: Long? = null
    var last = down
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.count { it.pressed }
        if (pressed == 0) {
            last = event.changes.first()
            break
        }
        if (pressed != fingers) {
            // 换了几根手指，中点会跳到别处，速度重新量
            fingers = pressed
            fingersChangedAt = event.changes.first().uptimeMillis
            velocityX.reset()
            velocityY.reset()
            traveled = Offset.Zero
        }
        val pan = event.calculatePan()
        val zoom = event.calculateZoom()
        traveled += pan
        event.calculateCentroid(useCurrent = false).let { if (it.isSpecified) centroid = it }
        velocityX.add(event.changes.first().uptimeMillis, traveled.x)
        velocityY.add(event.changes.first().uptimeMillis, traveled.y)

        if (mine) {
            if (holdZoom && fingers == 1) {
                val zoomed = exp(pan.y.toDp().value * HOLD_ZOOM_PER_DP)
                state.move(down.position, Offset.Zero, zoomed)
            } else {
                state.move(centroid, pan, zoom)
            }
            event.consumeMoves()
        } else if (fingers > 1) {
            mine = true
            state.grab()
            state.move(centroid, pan, zoom)
            event.consumeMoves()
        } else if (!theirs && traveled.getDistance() > slop) {
            val sideways = abs(traveled.x) > abs(traveled.y)
            holdZoom = isSecondTap && !sideways
            theirs =
                when {
                    event.changes.fastAny { it.isConsumed } -> true
                    holdZoom -> false
                    !state.isZoomed -> true
                    else -> sideways && state.isAtEdge(traveled.x)
                }
            if (!theirs) {
                mine = true
                state.grab()
                // 越过触摸阈值之前的那一段不补，免得一下子跳过去
                if (!holdZoom) {
                    state.move(centroid, traveled * (1 - slop / traveled.getDistance()), 1f)
                }
                event.consumeMoves()
            }
        }
    }
    if (mine) {
        // 系统半路收走手势（例如侧滑返回）时，抬手这一下是消费过的，不算甩
        val justPinched =
            fingersChangedAt?.let { last.uptimeMillis - it < SETTLE_AFTER_PINCH_MS } ?: false
        val thrown = !last.isConsumed && !holdZoom && !justPinched
        val velocity =
            if (!thrown) Offset.Zero
            else
                Offset(
                    velocityX.calculateVelocity(last.uptimeMillis),
                    velocityY.calculateVelocity(last.uptimeMillis),
                )
        last.consume()
        state.release(centroid, velocity)
        return Touch.Finished
    }
    state.untouch()
    val held = last.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
    return if (theirs || held || last.isConsumed || traveled.getDistance() > slop) Touch.Finished
    else Touch.Tapped(last)
}

/** 等双击的第二下。太快的是手指抖动，不算；等不到返回空。 */
private suspend fun AwaitPointerEventScope.awaitSecondDown(
    up: PointerInputChange
): PointerInputChange? =
    withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
        val earliest = up.uptimeMillis + viewConfiguration.doubleTapMinTimeMillis
        var down: PointerInputChange
        do {
            down = awaitFirstDown(requireUnconsumed = false)
        } while (down.uptimeMillis < earliest)
        down
    }

private fun PointerEvent.consumeMoves() = changes.fastForEach { if (it.pressed) it.consume() }
