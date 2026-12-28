package me.rerere.awara.ui.page.video.layout

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 剩下不到这么多像素就当作已经到头 */
private const val REST_PX = 0.5f

/**
 * 竖屏视频的播放器收起了多少。
 *
 * 记的是比例而不是像素：旋转屏幕、换成平板布局后能收起的距离会变，比例不变，转回来还是原来的样子。
 *
 * @param collapsed 收起的比例，0 为完全展开，1 为收到 16:9
 */
@Stable
internal class VideoPlayerCollapseState(collapsed: Float = 0f) {
    /** 收起的比例，0 为完全展开，1 为收到 16:9 */
    var collapsed by mutableFloatStateOf(collapsed)
        private set

    /** 收到底时的高度，也就是 16:9 */
    var minHeightPx by mutableFloatStateOf(0f)
        private set

    /** 手指的速度，由 [VideoPlayerSizeBox] 量 */
    val finger = FingerSpeed()

    /** 一共能收起多少像素，横屏视频为 0 */
    var rangePx by mutableFloatStateOf(0f)
        private set

    /** 布局时更新播放器的高度范围。 */
    fun updateBounds(minHeightPx: Int, maxHeightPx: Int) {
        this.minHeightPx = minHeightPx.toFloat()
        rangePx = (maxHeightPx - minHeightPx).coerceAtLeast(0).toFloat()
    }

    /** 收到 16:9。 */
    fun collapse() {
        collapsed = 1f
    }

    /**
     * 播放器现在该多高。
     *
     * @param grown 从 16:9 变高的进度。事先不知道是竖屏的视频，知道以后从 0 走到 1
     * @param turn 正在翻去的那一页已经往下滚过时，翻过去了多少；播放器跟着收到底
     */
    fun heightPx(grown: Float, turn: Float): Int {
        val hidden = collapsed + (1f - collapsed) * turn
        return (minHeightPx + rangePx * grown * (1f - hidden)).roundToInt()
    }

    /**
     * 跟着手指收起或展开。
     *
     * @param deltaY 手指走的距离，往上为负（收起），往下为正（展开）
     * @return 用掉的距离
     */
    fun drag(deltaY: Float): Float {
        if (rangePx < REST_PX) return 0f
        val before = collapsed
        collapsed = (before - deltaY / rangePx).coerceIn(0f, 1f)
        return (before - collapsed) * rangePx
    }

    /** 往这个方向还能不能动，[directionY] 的正负同 [drag]。 */
    fun canMove(directionY: Float): Boolean =
        if (directionY < 0f) (1f - collapsed) * rangePx > REST_PX
        else collapsed * rangePx > REST_PX

    companion object {
        val Saver =
            Saver<VideoPlayerCollapseState, Float>(
                save = { it.collapsed },
                restore = { VideoPlayerCollapseState(it) },
            )
    }
}

/**
 * 量手指的速度，挂在收起时自己不会移动的外层。
 *
 * 播放器收起和展开时，下面的内容整块跟着手指走，手指相对内容几乎没动，列表自己量出来的速度接近 0，
 * 一松手就会停死。
 */
@Stable
internal class FingerSpeed {
    private val tracker = VelocityTracker()

    /** 松手那一刻竖着的速度，单位像素每秒，往下为正。手指还按着时没有意义 */
    fun liftedAt(limit: Float): Float = tracker.calculateVelocity(Velocity(limit, limit)).y

    internal suspend fun AwaitPointerEventScope.follow(down: PointerInputChange) {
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
    pointerInput(speed) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            with(speed) { follow(down) }
        }
    }

/**
 * 挂在详情页的滚动内容外面：往上推先把播放器收到 16:9 再滚内容，内容滚回开头后再展开。
 *
 * 要放在下拉刷新里面，这样往下拉时先展开播放器，展开到底了才轮到刷新。
 */
@Composable
internal fun Modifier.collapsesPlayer(state: VideoPlayerCollapseState): Modifier {
    val decay = rememberSplineBasedDecay<Float>()
    val limit = LocalViewConfiguration.current.maximumFlingVelocity
    val connection = remember(state, decay, limit) { PlayerCollapseConnection(state, decay, limit) }
    return pointerInput(connection) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                connection.onPress()
            }
        }
        .nestedScroll(connection)
}

/** @param speedLimit 甩动最快多快，单位像素每秒 */
internal class PlayerCollapseConnection(
    private val state: VideoPlayerCollapseState,
    private val decay: DecayAnimationSpec<Float>,
    private val speedLimit: Float,
) : NestedScrollConnection {
    private var coast: Job? = null
    private var isDragged = false

    /** 手指按下来，停住还没走完的惯性。 */
    fun onPress() {
        coast?.cancel()
        isDragged = false
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && available.y != 0f) isDragged = true
        return if (available.y < 0f) Offset(0f, state.drag(available.y)) else Offset.Zero
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (available.y > 0f) Offset(0f, state.drag(available.y)) else Offset.Zero

    /** 列表会用减去返回值以后的速度滑行，这里把它量错的速度换成手指真正的速度。 */
    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!isDragged) return Velocity.Zero
        isDragged = false
        return Velocity(0f, available.y - state.finger.liftedAt(speedLimit))
    }

    /** 内容滚到头还有剩下的速度，或者内容太短滚不动时，播放器接着走完惯性。 */
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val speed = available.y
        if (speed == 0f || !state.canMove(speed)) return Velocity.Zero
        var left = speed
        coroutineScope {
            coast = launch {
                var travelled = 0f
                AnimationState(initialValue = 0f, initialVelocity = speed).animateDecay(decay) {
                    val delta = value - travelled
                    travelled = value
                    val used = state.drag(delta)
                    left = velocity
                    if (abs(delta - used) > REST_PX) cancelAnimation()
                }
            }
        }
        return Velocity(0f, speed - left)
    }
}
