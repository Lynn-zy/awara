package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 剩下不到这么多像素就当作已经到头 */
internal const val REST_PX = 0.5f

/** 列表上方能收起和展开的一块，例如竖屏视频的播放器、作者主页的头图和资料。 */
internal interface CollapsibleTop {
    /**
     * 跟着手指收起或展开。
     *
     * @param deltaY 手指走的距离，往上为负（收起），往下为正（展开）
     * @return 用掉的距离
     */
    fun drag(deltaY: Float): Float

    /** 往这个方向还能不能动，[directionY] 的正负同 [drag]。 */
    fun canMove(directionY: Float): Boolean
}

/**
 * 量手指的速度，松手时把里面列表量错的速度换掉。
 *
 * 上面那一块收起和展开时，下面的内容整块跟着手指走，手指相对内容几乎没动，列表自己量出来的速度接近 0，
 * 一松手就会停死。
 *
 * 要挂在下拉刷新外面，自己也不会移动的那一层。刷新会吃掉往下的速度，放在它里面就分不清
 * 收到的 0 是量错了，还是已经被吃掉了。
 */
internal class FingerSpeed : NestedScrollConnection {
    private val tracker = VelocityTracker()
    private var limit = Float.MAX_VALUE
    private var isDragging = false

    /** 松手那一刻竖着的速度，单位像素每秒，往下为正。手指还按着时没有意义 */
    fun lifted(): Float = tracker.calculateVelocity(Velocity(limit, limit)).y

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && available.y != 0f) isDragging = true
        return Offset.Zero
    }

    /** 里面每一层拿到的是减去返回值以后的速度。 */
    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!isDragging) return Velocity.Zero
        isDragging = false
        return Velocity(0f, available.y - lifted())
    }

    internal suspend fun AwaitPointerEventScope.follow(down: PointerInputChange) {
        limit = viewConfiguration.maximumFlingVelocity
        isDragging = false
        tracker.resetTracking()
        tracker.addPointerInputChange(down)
        var tracked = down.id
        while (true) {
            val fingers = awaitPointerEvent(PointerEventPass.Initial).changes
            val finger = fingers.firstOrNull { it.id == tracked } ?: return
            tracker.addPointerInputChange(finger)
            if (finger.pressed) continue
            // 换手接着滑时，列表会改跟还按着的那根，这里也跟着换
            val next = fingers.firstOrNull { it.pressed } ?: return
            tracked = next.id
            tracker.resetTracking()
        }
    }
}

/** 用这块不会移动的区域量手指的速度。 */
internal fun Modifier.measures(speed: FingerSpeed): Modifier =
    nestedScroll(speed).pointerInput(speed) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            with(speed) { follow(down) }
        }
    }

/**
 * 挂在滚动内容外面：往上推先把上面那一块 [top] 收起来再滚内容，内容滚回开头后再展开。
 *
 * 要放在下拉刷新里面，这样往下拉时先展开，展开到底了才轮到刷新。放在外面的话，手指拖动会先被刷新拿走，
 * 惯性却不会，同一个动作就有两种结果。外面还要用 [measures] 量手指的速度。
 */
@Composable
internal fun Modifier.collapses(top: CollapsibleTop): Modifier {
    val decay = rememberSplineBasedDecay<Float>()
    val connection = remember(top, decay) { CollapseConnection(top, decay) }
    return pointerInput(connection) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                connection.onPress()
            }
        }
        .nestedScroll(connection)
}

private class CollapseConnection(
    private val top: CollapsibleTop,
    private val decay: DecayAnimationSpec<Float>,
) : NestedScrollConnection {
    private var coast: Job? = null

    /** 手指按下来，停住还没走完的惯性。 */
    fun onPress() {
        coast?.cancel()
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) Offset(0f, top.drag(available.y)) else Offset.Zero

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (available.y > 0f) Offset(0f, top.drag(available.y)) else Offset.Zero

    /** 内容滚到头还有剩下的速度，或者内容太短滚不动时，上面那一块接着走完惯性。 */
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val speed = available.y
        if (speed == 0f || !top.canMove(speed)) return Velocity.Zero
        var left = speed
        coroutineScope {
            coast = launch {
                var travelled = 0f
                AnimationState(initialValue = 0f, initialVelocity = speed).animateDecay(decay) {
                    val delta = value - travelled
                    travelled = value
                    val used = top.drag(delta)
                    left = velocity
                    if (abs(delta - used) > REST_PX) cancelAnimation()
                }
            }
        }
        return Velocity(0f, speed - left)
    }
}
