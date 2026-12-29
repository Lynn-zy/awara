package me.rerere.awara.ui.page.video.layout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import me.rerere.awara.data.entity.Video
import me.rerere.awara.ui.component.awara.AwaraVideoIntroSkeleton
import me.rerere.awara.ui.component.awara.FingerSpeed
import me.rerere.awara.ui.component.awara.measures
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.style.Awara

private const val GROWTH_THRESHOLD = 0.002f

/**
 * 视频画面的宽高，从最准的来源取：播放器解码出来的、视频信息里的、打开页面时带过来的。
 *
 * @param fromPlayer 播放器上报的尺寸
 * @param video 视频信息，还没到时为空
 * @param fromRoute 打开页面时带过来的尺寸
 * @return 都不知道时返回 [PlayerState.VideoSize.UNKNOWN]
 */
internal fun resolveEffectiveVideoSize(
    fromPlayer: PlayerState.VideoSize,
    video: Video?,
    fromRoute: PlayerState.VideoSize,
): PlayerState.VideoSize {
    val fromInfo = PlayerState.VideoSize(video?.file?.width ?: 0, video?.file?.height ?: 0)
    return listOf(fromPlayer, fromInfo, fromRoute).firstOrNull { it.width > 0 && it.height > 0 }
        ?: PlayerState.VideoSize.UNKNOWN
}

/** 高大于宽。还不知道尺寸时按横屏算 */
internal val PlayerState.VideoSize.isPortrait: Boolean
    get() = width in 1 until height

/** 播放器收到底的高度，横屏视频一直是这么高：16:9，放不下时顶到 [availablePx]。 */
internal fun landscapePlayerHeightPx(widthPx: Int, availablePx: Int): Int =
    (widthPx * 9f / 16f).roundToInt().coerceAtMost(availablePx)

/**
 * 竖屏视频完全展开时的高度：下面刚好露出标题、作者卡和一行标签。
 *
 * 不超过画面铺满宽度时的高度，也不低于 16:9。
 *
 * @param size 视频的宽高
 * @param widthPx 播放器的宽度
 * @param availablePx 播放器和下面的内容一共有多高，已经去掉状态栏
 * @param reservedPx 下面要露出的内容有多高
 */
internal fun portraitPlayerHeightPx(
    size: PlayerState.VideoSize,
    widthPx: Int,
    availablePx: Int,
    reservedPx: Int,
): Int {
    val lowest = landscapePlayerHeightPx(widthPx, availablePx)
    val picture = (widthPx * size.height.toFloat() / size.width).roundToInt()
    return minOf(availablePx - reservedPx, picture).coerceAtLeast(lowest)
}

/**
 * 算出播放器能有多高，交给 [content] 里的播放器用。
 *
 * 高度只在布局阶段读，收起和展开时不重组，播放器的画面也不会重建。
 *
 * @param videoSize 视频的宽高。打开时就知道是竖屏的，第一帧就是竖屏高度；后来才知道的，平滑变高
 * @param collapse 播放器收起的程度
 * @param turnCollapse 翻页带来的收起，见 [VideoPageState.turnCollapse]
 * @param tabs 播放器和内容之间的标签栏，没有就不传；只用来量高度
 * @param belowStatusBar 这块区域是不是从屏幕顶端开始的，是的话要去掉状态栏
 * @param content 收到的修饰符要用在播放器上
 */
@Composable
internal fun VideoPlayerSizeBox(
    videoSize: PlayerState.VideoSize,
    collapse: VideoPlayerCollapseState,
    modifier: Modifier = Modifier,
    turnCollapse: () -> Float = { 0f },
    tabs: @Composable () -> Unit = {},
    belowStatusBar: Boolean = false,
    content: @Composable (playerHeight: Modifier) -> Unit,
) {
    val statusBars = WindowInsets.statusBars
    val navigationBars = WindowInsets.navigationBars
    val isPortrait = videoSize.isPortrait
    val grown =
        animateFloatAsState(
            targetValue = if (isPortrait) 1f else 0f,
            animationSpec = Awara.motion.layout.spec(GROWTH_THRESHOLD),
            label = "portrait_player_growth",
        )
    val currentTurn by rememberUpdatedState(turnCollapse)
    val playerHeight =
        remember(collapse, grown) {
            Modifier.layout { measurable, slot ->
                val height = collapse.heightPx(grown.value, currentTurn())
                val placeable = measurable.measure(slot.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, height) { placeable.place(0, 0) }
            }
        }
    val finger = remember { FingerSpeed() }
    SubcomposeLayout(modifier.measures(finger)) { constraints ->
        val widthPx = constraints.maxWidth
        val availablePx =
            constraints.maxHeight - if (belowStatusBar) statusBars.getTop(this) else 0
        val lowest = landscapePlayerHeightPx(widthPx, availablePx)
        val highest =
            if (isPortrait) {
                val loose = Constraints(maxWidth = widthPx)
                // 骨架屏正好是标题两行到一行标签，高度不随真实内容和加载状态变
                val below =
                    subcompose("below_player") {
                            tabs()
                            AwaraVideoIntroSkeleton(isAnimated = false)
                        }
                        .sumOf { it.measure(loose).height }
                val reserved = below + navigationBars.getBottom(this)
                portraitPlayerHeightPx(videoSize, widthPx, availablePx, reserved)
            } else lowest
        collapse.updateBounds(minHeightPx = lowest, maxHeightPx = highest)

        val placeables = subcompose("content") { content(playerHeight) }.map { it.measure(constraints) }
        layout(widthPx, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
    }
}
