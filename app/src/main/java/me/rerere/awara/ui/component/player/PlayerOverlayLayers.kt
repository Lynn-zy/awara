package me.rerere.awara.ui.component.player

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.data.diagnostics.CdnConnectionSnapshot
import me.rerere.awara.ui.style.Awara

/** 竖屏全屏时顶栏、底栏各有两行，后面的渐变跟着加高 */
private val STACKED_TOP_SCRIM_HEIGHT = 160.dp
private val STACKED_BOTTOM_SCRIM_HEIGHT = 110.dp
private val TOP_SCRIM_HEIGHT = 74.dp
private val BOTTOM_SCRIM_HEIGHT = 84.dp

/** 收起控件时贴着底边的细进度条有多粗 */
private val MINIMAL_PROGRESS_HEIGHT = 2.5.dp

/**
 * 计算全屏播放器控制栏与悬浮提示的安全区内边距：
 * - 隐藏系统栏后仅在系统栏可见时避让 [systemBars]；
 * - 竖屏全屏保留顶部 [displayCutout] 避让，防止标题栏与前置摄像头挖孔重叠；
 * - 横屏全屏不叠加左右 [displayCutout]，使顶底控制栏与两侧边缘保持对称贴边。
 *
 * @param isPortraitFullscreen 当前是否为竖屏全屏模式
 * @param systemBars 当前可见系统栏边距
 * @param displayCutout 当前屏幕刘海/挖孔边距
 * @return 应作用于全屏控制栏容器的 [WindowInsets]
 */
internal fun resolveFullscreenControlWindowInsets(
    isPortraitFullscreen: Boolean,
    systemBars: WindowInsets,
    displayCutout: WindowInsets,
): WindowInsets =
    if (isPortraitFullscreen) {
        systemBars.union(displayCutout.only(WindowInsetsSides.Top))
    } else {
        systemBars
    }

/** 顶栏、底栏后面的渐变，亮的画面上也看得清控件。 */
@Composable
private fun BoxScope.PlayerControlScrims(
    topVisible: Boolean,
    bottomVisible: Boolean,
    stacked: Boolean,
) {
    ControlScrim(
        visible = topVisible,
        height = if (stacked) STACKED_TOP_SCRIM_HEIGHT else TOP_SCRIM_HEIGHT,
        colors = listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent),
        modifier = Modifier.align(Alignment.TopCenter),
    )
    ControlScrim(
        visible = bottomVisible,
        height = if (stacked) STACKED_BOTTOM_SCRIM_HEIGHT else BOTTOM_SCRIM_HEIGHT,
        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)),
        modifier = Modifier.align(Alignment.BottomCenter),
    )
}

@Composable
private fun ControlScrim(
    visible: Boolean,
    height: Dp,
    colors: List<Color>,
    modifier: Modifier,
) {
    val fade = Awara.motion.fade
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn(fade.spec()),
        exit = fadeOut(fade.spec()),
    ) {
        Box(Modifier.fillMaxWidth().height(height).background(Brush.verticalGradient(colors)))
    }
}

/**
 * 播放器的控件层：顶栏、中间的提示、底栏，还有长按倍速和双击的提示。
 *
 * @param stacked 竖屏全屏，顶栏、底栏都分两行
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerControlChromeLayer(
    state: PlayerState,
    session: PlayerFeedbackSessionState,
    previewState: SeekPreviewState,
    controls: PlayerGestureControlState,
    initialInteraction: PlayerTapInteractionState,
    controlDimensions: PlayerControlDimensions,
    fullscreen: Boolean,
    stacked: Boolean,
    inputEnabled: Boolean,
    thumbnail: SeekThumbnailState<Bitmap>,
    previewPosition: SeekPreviewPosition,
    connections: CdnConnectionSnapshot?,
    displayPosition: Long,
    progressFraction: Float,
    bufferedFraction: Float,
    abLoopStartFraction: Float?,
    abLoopEndFraction: Float?,
    sliderBoundsInWindow: Rect,
    previewOriginInWindowX: Float,
    sliderInteractionKey: Any,
    onPreviewOriginXChanged: (Float) -> Unit,
    onSliderBoundsChanged: (Rect) -> Unit,
    navigationIcon: (@Composable () -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    controllerTrail: (@Composable () -> Unit)?,
    onRotateScreen: (() -> Unit)?,
    onPreviousVideo: (() -> Unit)?,
    onNextVideo: (() -> Unit)?,
    canSwitchAdjacentVideo: Boolean,
) {
    val controller = state.controllerState
    val haptics = LocalHapticFeedback.current
    Box(modifier = Modifier.fillMaxSize()) {
        PlayerControlScrims(controller.topVisible, controller.bottomVisible, stacked)

        CompositionLocalProvider(LocalPlayerControlDimensions provides controlDimensions) {
            Box(
                modifier =
                    Modifier.fullscreenControlInsets(fullscreen, isPortrait = stacked)
                        .padding(horizontal = 8.dp)
                        .fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PlayerTopControlBar(
                        state = state,
                        fullscreen = fullscreen,
                        stacked = stacked,
                        topVisible = controller.topVisible,
                        showsEndBehavior =
                            shouldShowEndBehaviorButton(
                                hasMediaItem = state.currentMediaItem != null,
                                blockLoadingInteraction =
                                    initialInteraction.blockLoadingInteraction,
                                playbackError = state.playbackError,
                            ),
                        loopMenuExpanded = session.loopMenuExpanded,
                        connections = connections,
                        navigationIcon = navigationIcon,
                        actions = actions,
                        onCycleScaleMode = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            session.cycleScaleMode(state)
                        },
                        onRotateClick =
                            onRotateScreen?.let { rotateScreen ->
                                {
                                    session.markInteraction()
                                    session.loopMenuExpanded = false
                                    rotateScreen()
                                }
                            },
                        onLoopMenuExpandedChange = { session.setLoopMenuExpanded(it, state) },
                        onSetAbLoopPointA = { session.applyAbLoopPointA(state) },
                        onToggleAbLoopPointB = { session.toggleAbLoopPointB(state) },
                        onClearAbLoop = { session.clearAbLoop(state) },
                        onCycleEndBehavior = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            session.cycleEndBehavior(state)
                        },
                    )

                    PlayerMiddleStageOverlay(
                        previewState = previewState,
                        thumbnail = thumbnail,
                        progressFraction = progressFraction,
                        videoSize = state.videoSize,
                        previewPosition = previewPosition,
                        sliderBoundsLeft = sliderBoundsInWindow.left,
                        sliderBoundsWidth = sliderBoundsInWindow.width,
                        previewOriginInWindowX = previewOriginInWindowX,
                        onPreviewOriginXChanged = onPreviewOriginXChanged,
                        gestureFeedback = controls.feedback,
                        fullscreen = fullscreen,
                        scaleFeedback = session.scaleFeedback,
                        loopFeedback = session.loopFeedback,
                        modifier = Modifier.weight(1f),
                    )

                    PlayerBottomControlBar(
                        state = state,
                        previewState = previewState,
                        bottomVisible = controller.bottomVisible,
                        stacked = stacked,
                        displayPosition = displayPosition,
                        progressFraction = progressFraction,
                        bufferedFraction = bufferedFraction,
                        abLoopStartFraction = abLoopStartFraction,
                        abLoopEndFraction = abLoopEndFraction,
                        inputEnabled = inputEnabled,
                        sliderInteractionKey = sliderInteractionKey,
                        speedMenuExpanded = session.speedMenuExpanded,
                        onSpeedMenuExpandedChange = { session.setSpeedMenuExpanded(it, state) },
                        onSpeedSelected = { speed ->
                            // 显式选择先结束临时加速，防止旧长按结束时覆盖新配置。
                            controls.finishGesture()
                            state.dismissResumedPositionNotice()
                            state.updatePlaybackSpeed(speed)
                        },
                        onSliderBoundsChanged = onSliderBoundsChanged,
                        onSliderTouch = {
                            state.dismissResumedPositionNotice()
                            controller.showSeek()
                            session.markInteraction()
                        },
                        onSliderFinished = {
                            if (state.player.playWhenReady) controller.hide()
                            session.markInteraction()
                        },
                        onPreviousVideo = onPreviousVideo,
                        onNextVideo = onNextVideo,
                        canSwitchAdjacentVideo = canSwitchAdjacentVideo,
                        onAdjacentVideoClick = { action ->
                            session.markInteraction()
                            action()
                        },
                        controllerTrail = controllerTrail,
                    )
                }

                // 长按倍速时顶栏会收起，提示贴着顶边放，少挡画面
                controls.feedback
                    ?.takeIf { it.kind == PlayerControlKind.Speed }
                    ?.let { PlayerGestureFeedback(it, fullscreen, Modifier.matchParentSize()) }
            }
        }

        session.doubleTapSeekFeedback?.let { PlayerDoubleTapSeekFeedback(it) }
    }
}

/** 顶栏和底栏中间的提示：拖动预览、亮度和音量、换了缩放档位或播完行为。 */
@Composable
private fun PlayerMiddleStageOverlay(
    previewState: SeekPreviewState,
    thumbnail: SeekThumbnailState<Bitmap>,
    progressFraction: Float,
    videoSize: PlayerState.VideoSize,
    previewPosition: SeekPreviewPosition,
    sliderBoundsLeft: Float,
    sliderBoundsWidth: Float,
    previewOriginInWindowX: Float,
    onPreviewOriginXChanged: (Float) -> Unit,
    gestureFeedback: PlayerControlFeedback?,
    fullscreen: Boolean,
    scaleFeedback: PlayerScaleFeedback?,
    loopFeedback: PlayerLoopFeedback?,
    modifier: Modifier = Modifier,
) {
    // 预览只用中间剩下的地方，不挤进度条和按钮
    Box(
        modifier =
            modifier.fillMaxWidth().onGloballyPositioned {
                onPreviewOriginXChanged(it.positionInWindow().x)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (previewState.isActive) {
            PlayerSeekPreview(
                targetTime = previewState.targetTimeText,
                deltaTime = previewState.deltaTimeText,
                thumbnail = thumbnail,
                fraction = progressFraction,
                videoSize = videoSize,
                position = previewPosition,
                trackLeft = sliderBoundsLeft - previewOriginInWindowX,
                trackWidth = sliderBoundsWidth,
            )
        }
        gestureFeedback
            ?.takeIf { it.kind != PlayerControlKind.Speed }
            ?.let { PlayerGestureFeedback(it, fullscreen) }
        // 手指正在调东西时，中间只留它的提示
        val showsNotices = !previewState.isActive && gestureFeedback == null
        val noticeModifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
        PlayerScaleNotice(scaleFeedback.takeIf { showsNotices }, noticeModifier)
        PlayerLoopNotice(
            loopFeedback.takeIf { showsNotices && scaleFeedback == null },
            noticeModifier,
        )
    }
}

/** 不随控件收起的东西：底边的细进度条、「已定位到」、第一次放的按钮、画面正中的状态。 */
@Composable
internal fun BoxScope.PlayerFloatingOverlays(
    state: PlayerState,
    session: PlayerFeedbackSessionState,
    previewState: SeekPreviewState,
    controls: PlayerGestureControlState,
    initialInteraction: PlayerTapInteractionState,
    fullscreen: Boolean,
    minimalProgressEnabled: Boolean,
    stacked: Boolean,
    controlDimensions: PlayerControlDimensions,
    progressFraction: Float,
    bufferedFraction: Float,
    abLoopStartFraction: Float?,
    abLoopEndFraction: Float?,
) {
    val controller = state.controllerState
    if (
        !controller.bottomVisible &&
            minimalProgressEnabled &&
            state.duration > 0L &&
            (state.hasStartedPlayback || state.playing)
    ) {
        PlayerProgressTrack(
            playedFraction = progressFraction,
            bufferedFraction = bufferedFraction,
            abLoopStartFraction = abLoopStartFraction,
            abLoopEndFraction = abLoopEndFraction,
            isRounded = false,
            playedColor = Awara.colors.mediaAccent,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(MINIMAL_PROGRESS_HEIGHT)
                    .testTag("player_minimal_progress")
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(progressFraction, 0f..1f)
                    },
        )
    }

    session.startGlow?.let { glow ->
        PlayerStartGlowLayer(glow, onFinished = session::clearStartGlow)
    }

    PlayerResumedNotice(
        notice = state.resumedPositionNotice,
        modifier =
            Modifier.align(Alignment.BottomStart)
                .fullscreenControlInsets(fullscreen, isPortrait = stacked)
                .padding(
                    start = 12.dp,
                    bottom =
                        when {
                            !controller.bottomVisible -> 14.dp
                            stacked ->
                                controlDimensions.slotSize + PLAYER_STACKED_SLIDER_ROW_HEIGHT + 6.dp
                            else -> controlDimensions.slotSize + 10.dp
                        },
                ),
    )

    val isAdjusting = previewState.isActive || controls.feedback != null
    var startButtonCenter by remember { mutableStateOf(Offset.Unspecified) }
    val popup = Awara.motion.popup
    val fade = Awara.motion.fade
    AnimatedVisibility(
        visible = initialInteraction.showPlayPrompt && !controller.bottomVisible && !isAdjusting,
        enter = fadeIn(fade.spec()) + scaleIn(popup.spec(), initialScale = 0.9f),
        exit = fadeOut(fade.spec()) + scaleOut(Awara.motion.popupOut.spec(), targetScale = 0.9f),
        modifier =
            Modifier.align(Alignment.BottomEnd)
                .fullscreenControlInsets(fullscreen, isPortrait = stacked)
                .padding(
                    end = if (fullscreen) 24.dp else 16.dp,
                    bottom = if (fullscreen) 24.dp else 14.dp,
                )
                .onGloballyPositioned { startButtonCenter = it.boundsInParent().center },
    ) {
        PlayerStartButton(onStart = { session.start(state, startButtonCenter) })
    }

    PlayerCenterStatus(
        state = state,
        showsLoading = session.delayedLoading,
        isSuppressed = isAdjusting,
        onReplay = { session.replay(state, glowCenter = Offset.Unspecified) },
        modifier = Modifier.align(Alignment.Center),
    )
}

/** 全屏时躲开系统栏和竖屏顶上的挖孔，半屏不用。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Modifier.fullscreenControlInsets(fullscreen: Boolean, isPortrait: Boolean): Modifier =
    if (fullscreen) {
        windowInsetsPadding(
            resolveFullscreenControlWindowInsets(
                isPortraitFullscreen = isPortrait,
                systemBars = WindowInsets.systemBars,
                displayCutout = WindowInsets.displayCutout,
            )
        )
    } else {
        this
    }
