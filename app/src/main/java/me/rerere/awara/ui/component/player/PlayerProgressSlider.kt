package me.rerere.awara.ui.component.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import java.util.Locale
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.style.Awara

/** 进度条平时的粗细 */
private val TRACK_THICKNESS = 4.dp

/** 按住时变到这么粗 */
internal val PlayerTrackMaxThickness = 10.dp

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
 * 进度条：按住变粗，拖动时出预览，松手才跳过去。
 *
 * 拖到一半被取消（第二根手指按下、来电）时不跳。松手后先显示要去的位置，等播放器跟上，不会弹回去。
 *
 * @param positionMs 滑块现在指着哪里，读屏时读出来
 * @param enabled 时长还不知道、或者视频不能跳转时不能拖
 * @param interactionKey 变了就放弃正在进行的拖动
 * @param onTouch 手指按上来和拖动时
 * @param onFinished 手指离开后，不管跳没跳
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ProgressSlider(
    state: PlayerState,
    previewState: SeekPreviewState,
    positionMs: Long,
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

    val label = stringResource(R.string.player_progress)
    val spokenPosition =
        stringResource(
            R.string.player_progress_state,
            formatTime(positionMs),
            formatTime(state.duration),
        )
    // 0 是平时，1 是按住
    val grab =
        animateFloatAsState(
            targetValue = if (touchInProgress) 1f else 0f,
            animationSpec = Awara.motion.control.spec(),
            label = "player_slider_grab",
        )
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
                    // Material3 给滑块至少留 20dp，圆点画在正中间
                    Box(
                        modifier = Modifier.size(PlayerSeekThumbLayoutSize),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(PlayerSeekThumbDiameter)
                                .testTag("player_seek_thumb")
                                .graphicsLayer {
                                    val scale = 0.9f + 0.5f * grab.value
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .shadow(2.dp, CircleShape)
                                .background(AwaraOnMediaDefaults.ProgressColor, CircleShape)
                        )
                    }
                },
                track = {
                    PlayerProgressTrack(
                        playedFraction = fraction,
                        bufferedFraction = bufferedFraction,
                        abLoopStartFraction = abLoopStartFraction,
                        abLoopEndFraction = abLoopEndFraction,
                        thickness = { lerp(TRACK_THICKNESS, PlayerTrackMaxThickness, grab.value) },
                        showsAbFlags = true,
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(PlayerTrackMaxThickness)
                                .testTag("player_buffered_track"),
                    )
                },
                modifier =
                    Modifier.fillMaxWidth()
                        .testTag("player_seek_slider")
                        .semantics {
                            contentDescription = label
                            stateDescription = spokenPosition
                        }
                        .pointerInput(interactionKey, enabled) {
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

/**
 * 进度条的轨道：没播的、已缓冲、已播，设了 A-B 循环时中间一段是黄色。
 *
 * @param thickness 轨道画多粗，画在组件的正中间；不传就和组件一样高
 * @param isRounded 两头是不是圆的。收起控件时贴着底边的细条不用
 * @param showsAbFlags 在 A、B 两点上各画一面写着字的小旗
 */
@Composable
internal fun PlayerProgressTrack(
    playedFraction: Float,
    bufferedFraction: Float,
    modifier: Modifier = Modifier,
    thickness: (() -> Dp)? = null,
    isRounded: Boolean = true,
    abLoopStartFraction: Float? = null,
    abLoopEndFraction: Float? = null,
    showsAbFlags: Boolean = false,
    playedColor: Color = AwaraOnMediaDefaults.ProgressColor,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val flags =
        if (showsAbFlags && abLoopStartFraction != null) {
            val measurer = rememberTextMeasurer()
            val style =
                Awara.typography.caption2.copy(
                    color = OnPlayerAbLoopColor,
                    fontWeight = FontWeight.Bold,
                )
            remember(measurer, style) { listOf("A", "B").map { measurer.measure(it, style) } }
        } else {
            null
        }
    Canvas(modifier) {
        val trackHeight = thickness?.invoke()?.toPx() ?: size.height
        val top = center.y - trackHeight / 2
        val radius = if (isRounded) CornerRadius(trackHeight / 2) else CornerRadius.Zero
        val outline =
            Path().apply { addRoundRect(RoundRect(Rect(0f, top, size.width, top + trackHeight), radius)) }

        fun xOf(fraction: Float): Float {
            val clamped = fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            return size.width * if (isRtl) 1f - clamped else clamped
        }

        fun drawSpan(from: Float, to: Float, color: Color) {
            val start = xOf(from)
            val end = xOf(to)
            drawRect(
                color = color,
                topLeft = Offset(minOf(start, end), top),
                size = Size(maxOf(start, end) - minOf(start, end), trackHeight),
            )
        }

        clipPath(outline) {
            drawSpan(0f, 1f, AwaraOnMediaDefaults.TrackColor)
            drawSpan(0f, bufferedFraction, Color.White.copy(alpha = 0.34f))
            drawSpan(0f, playedFraction, playedColor)
            if (abLoopStartFraction != null && abLoopEndFraction != null) {
                drawSpan(
                    abLoopStartFraction,
                    abLoopEndFraction,
                    PlayerAbLoopColor.copy(alpha = 0.78f),
                )
            }
        }
        flags
            ?.zip(listOf(abLoopStartFraction, abLoopEndFraction))
            ?.forEach { (letter, fraction) -> fraction?.let { drawAbFlag(letter, xOf(it)) } }
    }
}

/** A、B 点上的小旗：一根竖线穿过轨道，上面顶着一小块写了字的牌子。 */
private fun DrawScope.drawAbFlag(letter: TextLayoutResult, x: Float) {
    val poleWidth = 2.dp.toPx()
    val poleHeight = 14.dp.toPx()
    val tagWidth = letter.size.width + 8.dp.toPx()
    val tagTop = center.y - poleHeight / 2 - 2.dp.toPx() - letter.size.height
    drawRoundRect(
        color = PlayerAbLoopColor,
        topLeft = Offset(x - poleWidth / 2, center.y - poleHeight / 2),
        size = Size(poleWidth, poleHeight),
        cornerRadius = CornerRadius(poleWidth / 2),
    )
    drawRoundRect(
        color = PlayerAbLoopColor,
        topLeft = Offset(x - tagWidth / 2, tagTop),
        size = Size(tagWidth, letter.size.height.toFloat()),
        cornerRadius = CornerRadius(3.dp.toPx()),
    )
    drawText(letter, topLeft = Offset(x - letter.size.width / 2f, tagTop))
}
