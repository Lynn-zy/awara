package me.rerere.awara.ui.component.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player as MediaPlayer
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.style.Awara

/** 竖屏全屏时进度条单独一行的高度，比按钮矮，和下面的按钮贴近一些 */
internal val PLAYER_STACKED_SLIDER_ROW_HEIGHT = 24.dp

/** A、B 小旗伸到底栏上面这么高。淡入淡出时只画得出自己范围里的东西，不留出来旗子会被切掉 */
private val AB_FLAG_OVERHANG = 14.dp

/** 底栏放了上一个、下一个时，三个按钮各收窄这么多，给进度条留地方 */
private val ADJACENT_SLOT_SHRINK = 8.dp

/**
 * 播放器底栏：播放、进度条、时间、倍速、全屏。
 *
 * 收起时仍占着原来的高度，画面中间的提示不会跟着上下移动。
 *
 * @param stacked 竖屏全屏时分两行，进度条在上、按钮在下
 * @param onPreviousVideo 上一个视频，只有已下载的播放器有
 * @param controllerTrail 最右边的全屏按钮
 */
@Composable
internal fun PlayerBottomControlBar(
    state: PlayerState,
    previewState: SeekPreviewState,
    bottomVisible: Boolean,
    stacked: Boolean,
    displayPosition: Long,
    progressFraction: Float,
    bufferedFraction: Float,
    abLoopStartFraction: Float?,
    abLoopEndFraction: Float?,
    inputEnabled: Boolean,
    sliderInteractionKey: Any,
    speedMenuExpanded: Boolean,
    onSpeedMenuExpandedChange: (Boolean) -> Unit,
    onSpeedSelected: (Float) -> Boolean,
    onSliderBoundsChanged: (Rect) -> Unit,
    onSliderTouch: () -> Unit,
    onSliderFinished: () -> Unit,
    onPreviousVideo: (() -> Unit)?,
    onNextVideo: (() -> Unit)?,
    canSwitchAdjacentVideo: Boolean,
    onAdjacentVideoClick: (() -> Unit) -> Unit,
    controllerTrail: (@Composable () -> Unit)?,
) {
    val rowHeight = LocalPlayerControlDimensions.current.slotSize
    val fade = Awara.motion.fade
    val transport: @Composable () -> Unit = {
        PlayerTransportButtons(
            state = state,
            onPreviousVideo = onPreviousVideo?.let { { onAdjacentVideoClick(it) } },
            onNextVideo = onNextVideo?.let { { onAdjacentVideoClick(it) } },
            canSwitch = canSwitchAdjacentVideo,
        )
    }
    val slider: @Composable (Modifier) -> Unit = { modifier ->
        ProgressSlider(
            state = state,
            previewState = previewState,
            positionMs = displayPosition,
            fraction = progressFraction,
            bufferedFraction = bufferedFraction,
            abLoopStartFraction = abLoopStartFraction,
            abLoopEndFraction = abLoopEndFraction,
            enabled =
                inputEnabled && state.duration > 0L && state.player.isCurrentMediaItemSeekable,
            interactionKey = sliderInteractionKey,
            minHeight = if (stacked) PLAYER_STACKED_SLIDER_ROW_HEIGHT else rowHeight,
            modifier = modifier.onGloballyPositioned { onSliderBoundsChanged(it.boundsInWindow()) },
            onTouch = onSliderTouch,
            onFinished = onSliderFinished,
        )
    }
    val trailing: @Composable () -> Unit = {
        PlayerSpeedSelector(
            currentSpeed = state.currentPlaybackSpeed,
            expanded = speedMenuExpanded,
            enabled = state.player.isCommandAvailable(MediaPlayer.COMMAND_SET_SPEED_AND_PITCH),
            onExpandedChange = onSpeedMenuExpandedChange,
            onSpeedSelected = onSpeedSelected,
        )
        controllerTrail?.invoke()
    }

    Box(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(
                    min = if (stacked) rowHeight + PLAYER_STACKED_SLIDER_ROW_HEIGHT else rowHeight
                ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = bottomVisible,
            enter = fadeIn(fade.spec()),
            exit = fadeOut(fade.spec()),
            modifier = Modifier.fillMaxWidth().overhangingTop(AB_FLAG_OVERHANG),
        ) {
            if (stacked) {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(top = AB_FLAG_OVERHANG)
                        .testTag("player_bottom_controls")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        slider(Modifier.weight(1f))
                        PlayerTime(displayPosition, state.duration, Modifier.padding(start = 8.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = rowHeight),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        transport()
                        Spacer(Modifier.weight(1f))
                        trailing()
                    }
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(top = AB_FLAG_OVERHANG)) {
                    val timeMaxWidth = maxWidth * 0.28f
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .heightIn(min = rowHeight)
                                .testTag("player_bottom_controls"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        transport()
                        slider(Modifier.weight(1f).padding(horizontal = 4.dp))
                        PlayerTime(
                            displayPosition,
                            state.duration,
                            Modifier.widthIn(max = timeMaxWidth),
                        )
                        trailing()
                    }
                }
            }
        }
    }
}

/** 顶上的 [overhang] 照样画，但不占地方，和上面的内容重叠。 */
private fun Modifier.overhangingTop(overhang: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val extra = overhang.roundToPx()
    layout(placeable.width, placeable.height - extra) { placeable.place(0, -extra) }
}

/** 播放和暂停；已下载的播放器两边还有上一个、下一个。 */
@Composable
private fun PlayerTransportButtons(
    state: PlayerState,
    onPreviousVideo: (() -> Unit)?,
    onNextVideo: (() -> Unit)?,
    canSwitch: Boolean,
) {
    val dimensions = LocalPlayerControlDimensions.current
    val hasAdjacent = onPreviousVideo != null || onNextVideo != null
    val slotWidth =
        if (hasAdjacent) dimensions.slotSize - ADJACENT_SLOT_SHRINK else dimensions.slotSize
    val isEnded = state.state == PlayerState.State.ENDED
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onPreviousVideo != null) {
            PlayerControlIconButton(
                icon = Awara.icons.skipPreviousFilled,
                contentDescription = stringResource(R.string.player_previous_video),
                onClick = onPreviousVideo,
                modifier = Modifier.testTag("player_previous_video"),
                iconSize = dimensions.playIconSize,
                slotWidth = slotWidth,
                enabled = canSwitch,
            )
        }
        PlayerControlIconButton(
            icon = if (state.playing) Awara.icons.pauseFilled else Awara.icons.playFilled,
            contentDescription =
                stringResource(
                    when {
                        state.playing -> R.string.player_pause
                        isEnded -> R.string.player_replay
                        else -> R.string.player_play
                    }
                ),
            onClick = {
                when {
                    state.playing -> state.pause()
                    isEnded -> state.replay()
                    else -> state.play()
                }
            },
            modifier = Modifier.testTag("player_play_pause"),
            iconSize = dimensions.playIconSize,
            slotWidth = slotWidth,
        )
        if (onNextVideo != null) {
            PlayerControlIconButton(
                icon = Awara.icons.skipNextFilled,
                contentDescription = stringResource(R.string.player_next_video),
                onClick = onNextVideo,
                modifier = Modifier.testTag("player_next_video"),
                iconSize = dimensions.playIconSize,
                slotWidth = slotWidth,
                enabled = canSwitch,
            )
        }
    }
}

/** 「01:23 / 03:39」，总时长淡一级。 */
@Composable
private fun PlayerTime(positionMs: Long, durationMs: Long, modifier: Modifier) {
    BasicText(
        text =
            buildAnnotatedString {
                append(formatTime(positionMs))
                withStyle(SpanStyle(color = AwaraOnMediaDefaults.SecondaryContentColor)) {
                    append(" / ${formatTime(durationMs)}")
                }
            },
        modifier = modifier.testTag("player_playback_time"),
        style =
            AwaraOnMediaDefaults.labelStyle.copy(
                color = AwaraOnMediaDefaults.ContentColor,
                shadow = AwaraOnMediaDefaults.TextShadow,
            ),
        overflow = TextOverflow.Ellipsis,
        maxLines = 2,
    )
}
