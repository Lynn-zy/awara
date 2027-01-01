package me.rerere.awara.ui.component.player

import android.content.res.Configuration
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle

/** 控制栏收起后的底部细条开关，默认开启且与缩略图偏好独立保存。 */
internal const val PREFERENCE_KEY_PLAYER_MINIMAL_PROGRESS = "setting.player_minimal_progress"

private val HTTP_STREAMING_SCHEMES = setOf("http", "https")

/**
 * 播放器初始加载、首帧待播与播完待重播单击交互派生状态。
 * 将单次重组与手势回调共用的待播提示、播完单击重播、初始加载拦截与双击可用性收敛为单点计算，避免多次重复求值。
 */
internal data class PlayerTapInteractionState(
    val showPlayPrompt: Boolean,
    val replayOnSingleTap: Boolean,
    val blockLoadingInteraction: Boolean,
    val enableDoubleTapGesture: Boolean,
)

/** 点一下画面会做什么。手指点和读屏点都照它来。 */
internal enum class PlayerTapAction {
    /** 第一次缓冲还没好，点了没反应 */
    None,

    /** 第一次放 */
    Start,

    /** 播完以后从头放 */
    Replay,

    /** 显示或收起控件 */
    ToggleControls,
}

internal val PlayerTapInteractionState.tapAction: PlayerTapAction
    get() =
        when {
            blockLoadingInteraction -> PlayerTapAction.None
            showPlayPrompt -> PlayerTapAction.Start
            replayOnSingleTap -> PlayerTapAction.Replay
            else -> PlayerTapAction.ToggleControls
        }

/** 手势安全区边界（合并边缘防误触与系统栏/手势栏安全内边距）。 */
internal data class PlayerGestureSafeBounds(
    val edgeMargin: Float,
    val safeLeft: Float,
    val safeRight: Float,
    val safeTop: Float,
    val safeBottom: Float,
)

/**
 * 判断播放器当前是否处于「初始加载已完成、待用户首次单击播放」的引导状态。
 *
 * 当未处于失败态（`playbackError == null`）、底层进入就绪态（[PlayerState.State.READY]）、
 * 中心 loading 已停止（`!showLoading`），且当前尚未开始播放或自动起播时展示右下角播放按钮并响应首次单击播放；
 * 即使切换清晰度/本地与在线源时首帧解码回调尚未抵达，也确保就绪态下不会陷入无按钮可点的黑屏。
 */
internal fun shouldShowInitialPlayPrompt(
    playing: Boolean,
    playWhenReady: Boolean,
    hasStartedPlayback: Boolean,
    showLoading: Boolean,
    playbackState: PlayerState.State,
    playbackError: PlayerState.PlaybackError? = null,
): Boolean =
    playbackError == null &&
        playbackState == PlayerState.State.READY &&
        !showLoading &&
        !playing &&
        !playWhenReady &&
        !hasStartedPlayback

/**
 * 判断播放器当前是否应展示「工作模式未起播遮罩」。
 *
 * 仅在开启工作模式、未发生播放错误且当前视频会话尚未实际开始播放（且无自动起播意图）时返回 `true`；
 * 点击播放或自动播放生效后立即撤下遮罩，后续暂停不再重新遮盖。
 *
 * @param workMode 是否已开启全局工作模式
 * @param hasStartedPlayback 当前视频会话是否已经实际起播过
 * @param playing 底层播放器当前是否正在播放
 * @param playWhenReady 底层播放器当前是否存在起播意图
 * @param playbackError 当前播放错误状态，非空时让位给错误重试浮层
 * @return 需要遮挡未起播首帧时返回 true
 */
internal fun shouldShowPlayerWorkModeMask(
    workMode: Boolean,
    hasStartedPlayback: Boolean,
    playing: Boolean,
    playWhenReady: Boolean,
    playbackError: PlayerState.PlaybackError? = null,
): Boolean =
    workMode &&
        playbackError == null &&
        !hasStartedPlayback &&
        !playing &&
        !playWhenReady

/**
 * 判断工作模式播放器遮罩内是否应展示「已隐藏画面，点击播放」提示。
 *
 * 仅在媒体进入就绪态、未处于加载中且无播放错误时返回 `true`，避免缓冲期与中心转圈重叠；
 * 不绑定 `playWhenReady`/`hasStartedPlayback`，使点击起播时提示内容随遮罩整体平滑淡出。
 *
 * @param playbackState 播放器当前状态
 * @param showLoading 当前是否正在展示加载态
 * @param playbackError 当前播放错误状态
 * @return 允许在遮罩内展示提示图标与文案时返回 true
 */
internal fun shouldShowPlayerWorkModeMaskHint(
    playbackState: PlayerState.State,
    showLoading: Boolean,
    playbackError: PlayerState.PlaybackError? = null,
): Boolean =
    playbackError == null &&
        playbackState == PlayerState.State.READY &&
        !showLoading

/**
 * 判断当前是否处于进入视频页后的「初始加载未就绪阶段」。
 *
 * 仅在未发生播放错误（`playbackError == null`）、视频尚未实际开始过播放（`!hasStartedPlayback`）、
 * 尚未满足就绪待播条件（`!initialPlayPromptReady`），且处于 [PlayerState.State.IDLE] 或
 * [PlayerState.State.BUFFERING] 时拦截点击、双击和手势；进入 [PlayerState.State.READY]、
 * [PlayerState.State.ENDED] 或错误态后立即放开交互，避免黑屏死锁。
 */
internal fun shouldBlockInitialLoadingInteraction(
    hasStartedPlayback: Boolean,
    playing: Boolean,
    initialPlayPromptReady: Boolean,
    playbackState: PlayerState.State,
    playbackError: PlayerState.PlaybackError? = null,
): Boolean =
    playbackError == null &&
        !hasStartedPlayback &&
        !playing &&
        !initialPlayPromptReady &&
        playbackState != PlayerState.State.READY &&
        playbackState != PlayerState.State.ENDED

/**
 * 判断播放器当前是否处于「播放完毕暂停、待单击画面直接重播」状态。
 *
 * 当未发生播放错误（`playbackError == null`）、底层处于 [PlayerState.State.ENDED] 且非播放态、
 * 且存在有效时长（`duration > 0L`）时，允许单击画面任意位置立即回到开头重新播放。
 */
internal fun shouldReplayOnSingleTap(
    playing: Boolean,
    playbackState: PlayerState.State,
    duration: Long,
    playbackError: PlayerState.PlaybackError? = null,
): Boolean =
    playbackError == null &&
        playbackState == PlayerState.State.ENDED &&
        !playing &&
        duration > 0L

/**
 * 判断当前是否应挂载双击暂停/播放手势回调。
 *
 * Compose 的 `detectTapGestures` 在传入非空 `onDoubleTap` 时，手指抬起后必须等待系统双击超时窗口
 * （`ViewConfiguration.doubleTapTimeoutMillis`，约 300ms）才能确认不是双击并回调 `onTap`。
 * 在「初始加载阶段」、「首帧就绪待单击起播阶段」与「播完暂停待单击重播阶段」下返回 `false`
 * （将 `onDoubleTap` 置为 `null`），使手指抬起瞬间（0ms 等待）即可立刻触发蒙层动效并开始/重新播放；
 * 进入正常播放阶段后再启用双击暂停/播放。
 */
internal fun shouldEnableDoubleTapGesture(
    hasStartedPlayback: Boolean,
    playing: Boolean,
    initialPlayPromptReady: Boolean,
    replayOnSingleTap: Boolean,
    playbackState: PlayerState.State,
    playbackError: PlayerState.PlaybackError? = null,
): Boolean =
    playbackError == null &&
        playbackState != PlayerState.State.IDLE &&
        !initialPlayPromptReady &&
        !replayOnSingleTap &&
        !shouldBlockInitialLoadingInteraction(
            hasStartedPlayback = hasStartedPlayback,
            playing = playing,
            initialPlayPromptReady = initialPlayPromptReady,
            playbackState = playbackState,
            playbackError = playbackError,
        )

/** 根据当前 [PlayerState] 快照统一派生初始加载与单击起播/重播交互控制状态。 */
internal fun resolvePlayerTapInteractionState(state: PlayerState): PlayerTapInteractionState {
    val showPrompt =
        shouldShowInitialPlayPrompt(
            playing = state.playing,
            playWhenReady = state.playWhenReady,
            hasStartedPlayback = state.hasStartedPlayback,
            showLoading = state.showLoading,
            playbackState = state.state,
            playbackError = state.playbackError,
        )
    val replayOnSingleTap =
        shouldReplayOnSingleTap(
            playing = state.playing,
            playbackState = state.state,
            duration = state.duration,
            playbackError = state.playbackError,
        )
    val blockLoading =
        shouldBlockInitialLoadingInteraction(
            hasStartedPlayback = state.hasStartedPlayback,
            playing = state.playing,
            initialPlayPromptReady = showPrompt,
            playbackState = state.state,
            playbackError = state.playbackError,
        )
    val enableDoubleTap =
        shouldEnableDoubleTapGesture(
            hasStartedPlayback = state.hasStartedPlayback,
            playing = state.playing,
            initialPlayPromptReady = showPrompt,
            replayOnSingleTap = replayOnSingleTap,
            playbackState = state.state,
            playbackError = state.playbackError,
        )
    return PlayerTapInteractionState(
        showPlayPrompt = showPrompt,
        replayOnSingleTap = replayOnSingleTap,
        blockLoadingInteraction = blockLoading,
        enableDoubleTapGesture = enableDoubleTap,
    )
}

/**
 * 判断播放器在收到生命周期事件时是否应自动暂停。
 *
 * 常规单窗口模式下于 [Lifecycle.Event.ON_PAUSE] 立即暂停（切后台、进多任务、锁屏及页内跳转无须等待窗口完全隐藏）；
 * 分屏/小窗多窗口模式下延后至 [Lifecycle.Event.ON_STOP] 暂停，避免操作另一分屏窗口时误暂停播放；
 * 配置变更重建期间始终不触发自动暂停。
 *
 * @param event 当前生命周期事件
 * @param isChangingConfigurations 宿主 Activity 是否正处于配置变更重建中
 * @param isInMultiWindowMode 宿主 Activity 是否处于分屏或小窗多窗口模式
 * @return 需要立即暂停播放时返回 true，否则返回 false
 */
internal fun shouldAutoPauseOnLifecycleEvent(
    event: Lifecycle.Event,
    isChangingConfigurations: Boolean,
    isInMultiWindowMode: Boolean,
): Boolean {
    if (isChangingConfigurations) return false
    return when (event) {
        Lifecycle.Event.ON_PAUSE -> !isInMultiWindowMode
        Lifecycle.Event.ON_STOP -> true
        else -> false
    }
}

/** 播完行为的按钮什么时候显示：有视频、已经能播、没有出错。第一次缓冲时不提前露出来。 */
internal fun shouldShowEndBehaviorButton(
    hasMediaItem: Boolean,
    blockLoadingInteraction: Boolean,
    playbackError: PlayerState.PlaybackError?,
): Boolean = hasMediaItem && !blockLoadingInteraction && playbackError == null

/** 竖屏全屏时顶栏、底栏都分两行，一行放不下标题和全部按钮。 */
internal fun shouldUseStackedControls(
    fullscreen: Boolean,
    playerSize: IntSize,
    orientation: Int,
): Boolean =
    fullscreen &&
        if (playerSize.width > 0 && playerSize.height > 0) {
            playerSize.width < playerSize.height
        } else {
            orientation == Configuration.ORIENTATION_PORTRAIT
        }

/** 校验触点是否位于允许响应播放器滑动/长按手势的安全区域内（避开系统返回手势区与状态栏边距）。 */
internal fun isWithinPlayerGestureSafeArea(
    touch: Offset,
    rootWidth: Float,
    rootHeight: Float,
    bounds: PlayerGestureSafeBounds,
): Boolean =
    !isWithinEdgeProtection(touch.x, touch.y, rootWidth, rootHeight, bounds.edgeMargin) &&
        touch.x >= bounds.safeLeft &&
        touch.y >= bounds.safeTop &&
        touch.x <= rootWidth - bounds.safeRight &&
        touch.y <= rootHeight - bounds.safeBottom

/** 判断当前播放地址是否为 HTTP/HTTPS 在线流媒体资源。 */
internal fun isHttpStreamingUri(uri: String?): Boolean =
    uri?.let { Uri.parse(it).scheme?.lowercase() in HTTP_STREAMING_SCHEMES } == true
