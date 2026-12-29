package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 横排货架松手后的滑行。
 *
 * 平台的列表在滑行和越界回弹时一碰就拿走整个手势，不看方向，手指接着竖着滑页面就没有反应。
 * 这里让滑行在列表的滚动之外进行，列表一直算停着，每次手势都先看方向。
 *
 * [LazyListState] 所在的列表要同时用上 [behavior]、[edgeEffect] 和 [stopsOnTouch]。
 */
@Stable
internal class ShelfFling(
    private val list: LazyListState,
    private val scope: CoroutineScope,
    private val decay: DecayAnimationSpec<Float>,
    private val overscroll: OverscrollEffect?,
    private val fingerDirection: Float,
) {
    private var slide: Job? = null

    /** 松手后接着滑，速度全部接过来，不留给列表。 */
    val behavior =
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                slide?.cancel()
                slide = scope.launch { slide(initialVelocity) }
                return 0f
            }
        }

    /** 拉伸效果照旧，只是回弹时不算在滚动。 */
    val edgeEffect: OverscrollEffect? =
        overscroll?.let {
            object : OverscrollEffect by it {
                override val isInProgress = false
            }
        }

    private suspend fun slide(velocity: Float) {
        var last = 0f
        var left = 0f
        AnimationState(initialValue = 0f, initialVelocity = velocity).animateDecay(decay) {
            val delta = value - last
            last = value
            if (abs(delta - list.dispatchRawDelta(delta)) > 0.5f) {
                left = this.velocity
                cancelAnimation()
            }
        }
        // 滑到头还有剩的速度，交给拉伸效果
        if (left != 0f) {
            overscroll?.applyToFling(Velocity(left * fingerDirection, 0f)) { Velocity.Zero }
        }
    }

    /** 手指按下时停住。按的是滑行中的货架，抬手时不算点了下面的作品。 */
    val stopsOnTouch =
        Modifier.pointerInput(this) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (slide?.isActive != true) return@awaitEachGesture
                slide?.cancel()
                while (true) {
                    val finger =
                        awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull {
                            it.id == down.id
                        } ?: break
                    if (finger.pressed) continue
                    val moved = (finger.position - down.position).getDistance()
                    if (moved <= viewConfiguration.touchSlop) finger.consume()
                    break
                }
            }
        }
}

@Composable
internal fun rememberShelfFling(list: LazyListState): ShelfFling {
    val scope = rememberCoroutineScope()
    val decay = rememberSplineBasedDecay<Float>()
    val overscroll = rememberOverscrollEffect()
    // 手指往左是往后滚，从右往左排的语言相反
    val fingerDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    return remember(list, scope, decay, overscroll, fingerDirection) {
        ShelfFling(list, scope, decay, overscroll, fingerDirection)
    }
}
