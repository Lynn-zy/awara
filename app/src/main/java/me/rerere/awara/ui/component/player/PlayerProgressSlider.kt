package me.rerere.awara.ui.component.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale

/** 使用浮点除法归一化时间，拒绝未知时长并夹紧内核可能报告的越界端点。 */
internal fun playerProgressFraction(positionMs: Long, durationMs: Long): Float =
    if (durationMs <= 0L || positionMs <= 0L) 0f
    else (positionMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)

/**
 * 计算进度条已缓冲比例：本地文件或已完整写入磁盘缓存的在线视频直接返回 1f，
 * 避免重播或回拖时把播放器有限的内存预读窗口误显示为未缓冲完全。
 *
 * @param bufferedPositionMs 播放器上报的内存缓冲终点（毫秒）
 * @param durationMs 媒体总时长（毫秒）
 * @param sourceUri 当前播放媒体 URI 字符串
 * @param isSourceFullyCached 当前在线媒体是否已完整缓存在本地磁盘缓存中
 * @return 归一化到 `[0f, 1f]` 的缓冲进度比例
 */
internal fun playerBufferedProgressFraction(
    bufferedPositionMs: Long,
    durationMs: Long,
    sourceUri: String?,
    isSourceFullyCached: Boolean = false,
): Float {
    val scheme = extractUriScheme(sourceUri)
    if (scheme == "file" || scheme == "content") return 1f
    if (isSourceFullyCached && durationMs > 0L) return 1f
    return playerProgressFraction(bufferedPositionMs, durationMs)
}

private fun extractUriScheme(sourceUri: String?): String? {
    val trimmed = sourceUri?.trim().orEmpty()
    val colonIndex = trimmed.indexOf(':')
    if (colonIndex <= 0) return null
    val scheme = trimmed.substring(0, colonIndex)
    if (scheme.any { !it.isLetterOrDigit() && it != '+' && it != '-' && it != '.' }) return null
    return scheme.lowercase(Locale.ROOT)
}

/**
 * 进度条与缓冲组件。
 *
 * 规格要求：
 * 1. buffering 时不卸载 Slider，未知/非正时长禁用；
 * 2. 进度始终 0..1，时间非负；
 * 3. 监听 DragInteraction.Cancel，手势取消不误触发 onValueChangeFinished 提交 seek；
 * 4. 结合 pendingSeekTarget 防止松手后因轮询旧位置导致 slider 回弹。
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ProgressSlider(
    state: PlayerState,
    previewState: SeekPreviewState,
    fraction: Float,
    bufferedFraction: Float,
    enabled: Boolean,
    interactionKey: Any,
    onTouch: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = LocalPlayerControlDimensions.current.slotSize,
    abLoopStartFraction: Float? = null,
    abLoopEndFraction: Float? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var isDragCancelled by remember { mutableStateOf(false) }
    var touchInProgress by remember { mutableStateOf(false) }
    var touchReleased by remember { mutableStateOf(false) }

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    onTouch()
                }
                is DragInteraction.Cancel -> {
                    isDragCancelled = true
                    previewState.cancel()
                    onFinished()
                }
                is DragInteraction.Stop -> Unit
            }
        }
    }

    val dimensions = LocalPlayerControlDimensions.current
    val sliderState = remember { SliderState(fraction) }
    sliderState.value = fraction

    Box(
        modifier = modifier.heightIn(min = minHeight),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Slider(
                state = sliderState,
                onValueChange = { ratio ->
                    if (!enabled || (touchInProgress && isDragCancelled)) return@Slider
                    if (!touchInProgress) isDragCancelled = false
                    if (!previewState.isActive) {
                        previewState.startSlider(state.player.currentPosition, state.duration)
                    }
                    previewState.updateSlider(ratio)
                    onTouch()
                },
                onValueChangeFinished = {
                    if (enabled && !isDragCancelled && (!touchInProgress || touchReleased)) {
                        val target = previewState.commit()
                        if (target != null) {
                            state.seekTo(target)
                        }
                        onTouch()
                        onFinished()
                    }
                },
                enabled = enabled,
                interactionSource = interactionSource,
                thumb = {
                    // Material3 为滑块保留至少 20dp，需在槽内居中当前规格对应的圆球直径。
                    Box(
                        modifier = Modifier.size(PlayerSeekThumbLayoutSize),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayerSeekThumb(
                            interactionSource = interactionSource,
                            enabled = enabled,
                            modifier =
                                Modifier.size(dimensions.thumbSize).testTag("player_seek_thumb"),
                        )
                    }
                },
                track = {
                    PlayerProgressTrack(
                        playedFraction = fraction,
                        bufferedFraction = bufferedFraction,
                        abLoopStartFraction = abLoopStartFraction,
                        abLoopEndFraction = abLoopEndFraction,
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(dimensions.trackHeight)
                                .testTag("player_buffered_track"),
                    )
                },
                modifier =
                    Modifier.fillMaxWidth().testTag("player_seek_slider").pointerInput(
                        interactionKey,
                        enabled,
                    ) {
                        if (!enabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(false, PointerEventPass.Initial)
                            touchInProgress = true
                            touchReleased = false
                            isDragCancelled = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pointer = event.changes.firstOrNull { it.id == down.id }
                                    if (pointer == null || event.changes.size > 1) {
                                        isDragCancelled = true
                                        previewState.cancel()
                                        // 保持取消门控至所有触点抬起，禁止剩余手指重新启动 Slider。
                                        if (event.changes.any { it.pressed }) continue
                                        break
                                    }
                                    if (!pointer.pressed) {
                                        touchReleased = !isDragCancelled
                                        awaitPointerEvent(PointerEventPass.Final)
                                        break
                                    }
                                }
                            } finally {
                                if (!touchReleased) {
                                    isDragCancelled = true
                                    previewState.cancel()
                                }
                                touchInProgress = false
                                onFinished()
                            }
                        }
                    },
            )
        }
    }
}

/** 进度条的圆形滑块。Material3 自带的滑块是竖条，按下时还会变窄，与播放器的圆球样式不符。 */
@Composable
private fun PlayerSeekThumb(
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val isDragged by interactionSource.collectIsDraggedAsState()
    val colors = SliderDefaults.colors()
    val elevation =
        when {
            !enabled -> 0.dp
            isDragged -> 6.dp
            else -> 1.dp
        }
    Box(
        modifier
            .indication(
                interactionSource,
                ripple(bounded = false, radius = 20.dp, enablePressIndication = false),
            )
            .hoverable(interactionSource)
            .shadow(elevation, CircleShape, clip = false)
            .background(if (enabled) colors.thumbColor else colors.disabledThumbColor, CircleShape)
    )
}

/** 三层轨道区分未播放、已缓冲与已播放；若已设置 A-B 循环则叠加区间高亮与端点标记。 */
@Composable
internal fun PlayerProgressTrack(
    playedFraction: Float,
    bufferedFraction: Float,
    modifier: Modifier = Modifier,
    rounded: Boolean = true,
    abLoopStartFraction: Float? = null,
    abLoopEndFraction: Float? = null,
) {
    val playedColor = MaterialTheme.colorScheme.primary
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val start = if (isRtl) size.width else 0f
        val end = if (isRtl) 0f else size.width
        val cap = if (rounded) StrokeCap.Round else StrokeCap.Butt
        fun clampFraction(fraction: Float): Float =
            fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f

        fun fractionToX(clampedFraction: Float): Float = start + (end - start) * clampedFraction

        fun drawProgress(fraction: Float, color: Color) {
            val progress = clampFraction(fraction)
            if (progress > 0f) {
                drawLine(
                    color,
                    Offset(start, center.y),
                    Offset(fractionToX(progress), center.y),
                    strokeWidth = size.height,
                    cap = cap,
                )
            }
        }
        drawProgress(1f, Color.White.copy(alpha = 0.24f))
        drawProgress(bufferedFraction, Color.White.copy(alpha = 0.6f))
        drawProgress(playedFraction, playedColor)

        val loopStart = abLoopStartFraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
        val loopEnd = abLoopEndFraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
        if (loopStart != null) {
            val startX = fractionToX(loopStart)
            val markerRadius = (size.height * 0.9f).coerceAtLeast(2.dp.toPx())
            if (loopEnd != null && loopEnd > loopStart) {
                val endX = fractionToX(loopEnd)
                drawLine(
                    color = PLAYER_AB_LOOP_TRACK_COLOR.copy(alpha = 0.85f),
                    start = Offset(startX, center.y),
                    end = Offset(endX, center.y),
                    strokeWidth = size.height,
                    cap = StrokeCap.Butt,
                )
                drawCircle(
                    color = PLAYER_AB_LOOP_TRACK_COLOR,
                    radius = markerRadius,
                    center = Offset(endX, center.y),
                )
            }
            drawCircle(
                color = PLAYER_AB_LOOP_TRACK_COLOR,
                radius = markerRadius,
                center = Offset(startX, center.y),
            )
        }
    }
}
