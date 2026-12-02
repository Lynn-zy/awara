package me.rerere.awara.ui.component.player

import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout

private class VideoTransformRenderHolder {
    var fullscreen: Boolean = false
    var videoSize: PlayerState.VideoSize = PlayerState.VideoSize.UNKNOWN
    var transform: PlayerVideoTransformState? = null
}

@OptIn(UnstableApi::class)
private class PlayerRenderHost(
    val rootView: FrameLayout,
    val contentFrame: AspectRatioFrameLayout,
    val surfaceSession: VideoSurfaceSession,
)

/**
 * 纯粹的播放器画面渲染组件，基于 [AspectRatioFrameLayout] 与 [SurfaceView]。
 *
 * - 固定 [AspectRatioFrameLayout.RESIZE_MODE_FIT] 作为基准缩放态，全屏三档缩放与双指平移直接作用在内容帧上；
 * - API 29+ 下由 [VideoSurfaceSession] 为 ExoPlayer 托管持久 `SurfaceControl` 输出层，
 *   切后台仅脱离父窗口隐藏而非销毁解码器输出 Surface，避免切回前台时已暂停视频向前推进一帧；
 * - 切换至 `libmpv` 软解兜底或 API 26–28 时自动回退为直连 [SurfaceView]。
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerBase(
    modifier: Modifier = Modifier,
    state: PlayerState,
    fullscreen: Boolean = false,
) {
    val renderHolder = remember { VideoTransformRenderHolder() }
    val transform = state.videoTransform
    val videoSize = state.videoSize
    val activePlayer = state.player

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { context ->
                val surfaceView =
                    SurfaceView(context).apply {
                        layoutParams =
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                    }
                val contentFrame =
                    AspectRatioFrameLayout(context).apply {
                        layoutParams =
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER,
                            )
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        addView(surfaceView)
                    }
                val rootView =
                    FrameLayout(context).apply {
                        layoutParams =
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        keepScreenOn = true
                        clipChildren = true
                        clipToPadding = true
                        clipToOutline = true
                        addView(contentFrame)
                    }
                val surfaceSession = VideoSurfaceSession(surfaceView = surfaceView)
                val host =
                    PlayerRenderHost(
                        rootView = rootView,
                        contentFrame = contentFrame,
                        surfaceSession = surfaceSession,
                    )
                rootView.tag = host

                val transformLayoutListener =
                    View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                        applyVideoTransformToContentFrame(
                            rootView = rootView,
                            contentFrame = contentFrame,
                            fullscreen = renderHolder.fullscreen,
                            transform = renderHolder.transform,
                            videoSize = renderHolder.videoSize,
                        )
                    }
                rootView.addOnLayoutChangeListener(transformLayoutListener)
                contentFrame.addOnLayoutChangeListener(transformLayoutListener)
                surfaceView.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                    surfaceSession.onLayoutSizeChanged(view.width, view.height)
                }

                surfaceSession.bindPlayer(activePlayer)
                rootView
            },
            update = { rootView ->
                val host = rootView.tag as? PlayerRenderHost ?: return@AndroidView
                host.surfaceSession.bindPlayer(activePlayer)
                val aspectRatio = resolveVideoAspectRatio(activePlayer, videoSize)
                if (aspectRatio > 0f) {
                    host.contentFrame.setAspectRatio(aspectRatio)
                }
                renderHolder.fullscreen = fullscreen
                renderHolder.videoSize = videoSize
                renderHolder.transform = transform
                applyVideoTransformToContentFrame(
                    rootView = host.rootView,
                    contentFrame = host.contentFrame,
                    fullscreen = fullscreen,
                    transform = transform,
                    videoSize = videoSize,
                )
            },
            onRelease = { rootView ->
                renderHolder.transform = null
                (rootView.tag as? PlayerRenderHost)?.surfaceSession?.release()
                rootView.tag = null
            },
            modifier = Modifier.matchParentSize(),
        )

        // 首帧尚未渲染完成前遮盖表面，防止切视频源时短暂残留上一视频的末帧；后台切回时 renderedFirstFrame 保持 true 不闪黑。
        if (!state.renderedFirstFrame) {
            Box(modifier = Modifier.matchParentSize().background(Color.Black))
        }
    }
}

/** 计算视频内容帧目标宽高比（优先采用底层带像素宽高比修正的尺寸）。 */
internal fun resolveVideoAspectRatio(
    player: Player,
    fallbackSize: PlayerState.VideoSize,
): Float {
    val raw = player.videoSize
    if (raw.width > 0 && raw.height > 0) {
        val ratio = (raw.width * raw.pixelWidthHeightRatio) / raw.height.toFloat()
        if (ratio.isFinite() && ratio > 0f) return ratio
    }
    if (fallbackSize.width > 0 && fallbackSize.height > 0) {
        return fallbackSize.width.toFloat() / fallbackSize.height.toFloat()
    }
    return 0f
}

/** 将当前缩放倍率与平移偏移同步到视频内容帧；非全屏时强制复位到 1x / 0 偏移。 */
private fun applyVideoTransformToContentFrame(
    rootView: View,
    contentFrame: View,
    fullscreen: Boolean,
    transform: PlayerVideoTransformState?,
    videoSize: PlayerState.VideoSize,
) {
    val containerSize = IntSize(rootView.width, rootView.height)
    val scale =
        if (fullscreen && transform != null) {
            transform.effectiveScale(containerSize, videoSize)
        } else {
            1f
        }
    val offset =
        if (fullscreen && transform != null) {
            transform.effectiveOffset(containerSize, videoSize)
        } else {
            Offset.Zero
        }
    if (contentFrame.width > 0 && contentFrame.height > 0) {
        contentFrame.pivotX = contentFrame.width / 2f
        contentFrame.pivotY = contentFrame.height / 2f
    }
    if (contentFrame.scaleX != scale) contentFrame.scaleX = scale
    if (contentFrame.scaleY != scale) contentFrame.scaleY = scale
    if (contentFrame.translationX != offset.x) contentFrame.translationX = offset.x
    if (contentFrame.translationY != offset.y) contentFrame.translationY = offset.y
}
