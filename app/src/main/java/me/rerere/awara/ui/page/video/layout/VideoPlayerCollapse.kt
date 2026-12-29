package me.rerere.awara.ui.page.video.layout

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import me.rerere.awara.ui.component.awara.CollapsibleTop
import me.rerere.awara.ui.component.awara.REST_PX
import me.rerere.awara.ui.style.AwaraSpring

/**
 * 竖屏视频的播放器收起了多少。
 *
 * 记的是比例而不是像素：旋转屏幕、换成平板布局后能收起的距离会变，比例不变，转回来还是原来的样子。
 *
 * @param collapsed 收起的比例，0 为完全展开，1 为收到 16:9
 */
@Stable
internal class VideoPlayerCollapseState(collapsed: Float = 0f) : CollapsibleTop {
    /** 收起的比例，0 为完全展开，1 为收到 16:9 */
    var collapsed by mutableFloatStateOf(collapsed)
        private set

    /** 收到底时的高度，也就是 16:9 */
    var minHeightPx by mutableFloatStateOf(0f)
        private set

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

    private var autoCollapse: Job? = null

    /** 用 [spring] 收到 16:9，手指一拖就停在当时的位置。 */
    suspend fun animateCollapse(spring: AwaraSpring) = coroutineScope {
        autoCollapse = launch {
            animate(collapsed, 1f, animationSpec = spring.spec()) { value, _ -> collapsed = value }
        }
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

    override fun drag(deltaY: Float): Float {
        if (rangePx < REST_PX) return 0f
        autoCollapse?.cancel()
        val before = collapsed
        collapsed = (before - deltaY / rangePx).coerceIn(0f, 1f)
        return (before - collapsed) * rangePx
    }

    override fun canMove(directionY: Float): Boolean =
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
