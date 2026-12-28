package me.rerere.awara.ui.page.video

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as composeStringResource
import kotlinx.coroutines.flow.Flow
import me.rerere.awara.R
import me.rerere.awara.data.SettingKeys
import me.rerere.awara.data.source.stringResource
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.component.player.resolveFullscreenOrientation
import me.rerere.awara.ui.component.player.resolveToggledFullscreenOrientation
import me.rerere.awara.ui.hooks.rememberRequestedScreenOrientation
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.page.video.pager.PlaylistNoticeSeverity
import me.rerere.awara.ui.page.video.pager.resolvePlaylistEventNotice
import me.rerere.compose_setting.preference.rememberBooleanPreference

/**
 * 视频全屏与屏幕方向状态控制器，封装进入/退出全屏及全屏内横竖屏切换逻辑。
 */
@Stable
internal class VideoFullscreenController(
    private val playerState: PlayerState,
    private val onRequestOrientation: (Int) -> Unit,
) {
    var fullscreen by mutableStateOf(false)
        private set

    var videoSize: PlayerState.VideoSize = PlayerState.VideoSize.UNKNOWN
    var sensorRotationEnabled: Boolean = true
    var currentOrientation: Int = Configuration.ORIENTATION_UNDEFINED

    fun enter() {
        if (videoSize == PlayerState.VideoSize.UNKNOWN) return
        // 单击全屏按钮进入全屏时，立即收起顶部标题与底部进度条等全部控件
        playerState.controllerState.hide()
        fullscreen = true
        onRequestOrientation(
            resolveFullscreenOrientation(
                landscape = videoSize.width > videoSize.height,
                sensorRotationEnabled = sensorRotationEnabled,
            )
        )
    }

    fun exit() {
        onRequestOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
        fullscreen = false
    }

    fun rotate() {
        val isLandscape = currentOrientation == Configuration.ORIENTATION_LANDSCAPE
        onRequestOrientation(
            resolveToggledFullscreenOrientation(
                isCurrentlyLandscape = isLandscape,
                sensorRotationEnabled = sensorRotationEnabled,
            )
        )
    }
}

/** 创建全屏方向控制器，返回时退出全屏由页面处理。 */
@Composable
internal fun rememberVideoFullscreenController(
    playerState: PlayerState,
    videoSize: PlayerState.VideoSize,
): VideoFullscreenController {
    var requestOrientation by rememberRequestedScreenOrientation()
    val configuration = LocalConfiguration.current
    val sensorRotationEnabled by
        rememberBooleanPreference(key = SettingKeys.PLAYER_SENSOR_ROTATION, default = true)
    val controller =
        remember(playerState) {
            VideoFullscreenController(
                playerState = playerState,
                onRequestOrientation = { orientation -> requestOrientation = orientation },
            )
        }
    controller.videoSize = videoSize
    controller.sensorRotationEnabled = sensorRotationEnabled
    controller.currentOrientation = configuration.orientation
    return controller
}

/**
 * 集中承载视频详情页的播放器副作用：播放队列同步、本地文件失效提示及评论/播单事件提示。
 */
@Composable
internal fun VideoPlayerSideEffects(
    videoId: String,
    details: VideoDetailsState,
    playerState: PlayerState,
    events: Flow<VideoEvent>,
    isPlaylistSheetOpen: () -> Boolean = { false },
) {
    val message = LocalMessageProvider.current
    val context = LocalContext.current

    // 状态驱动播放器内容更新，本地播放加载本地URI，在线清晰度加载网络源，切换保持播放位置与播放状态
    LaunchedEffect(
        details.localDownload,
        details.urls,
        details.isLocalPlayback,
        details.isLoading,
    ) {
        resolvePlayerSyncItems(videoId, details)?.let { items ->
            playerState.updatePlayerItems(items)
        }
    }

    LaunchedEffect(details.localFileUnavailable) {
        if (details.localFileUnavailable) {
            message.warning { AwaraText(composeStringResource(R.string.video_local_file_unavailable)) }
        }
    }

    LaunchedEffect(events) {
        events.collect { event ->
            val playlistNotice = resolvePlaylistEventNotice(context, event)
            if (playlistNotice != null) {
                if (!isPlaylistSheetOpen()) {
                    when (playlistNotice.severity) {
                        PlaylistNoticeSeverity.SUCCESS ->
                            message.success { AwaraText(playlistNotice.message) }
                        PlaylistNoticeSeverity.WARNING ->
                            message.warning { AwaraText(playlistNotice.message) }
                        PlaylistNoticeSeverity.ERROR ->
                            message.error { AwaraText(playlistNotice.message) }
                    }
                }
                return@collect
            }
            when (event) {
                is VideoEvent.CommentPostException -> {
                    message.error {
                        AwaraText(
                            composeStringResource(
                                R.string.comment_failed,
                                event.throwable.message ?: event.throwable.javaClass.simpleName,
                            )
                        )
                    }
                }
                is VideoEvent.CommentPostFailed -> {
                    message.error {
                        AwaraText(
                            composeStringResource(R.string.comment_failed, stringResource(event.error))
                        )
                    }
                }
                VideoEvent.CommentPosted -> {
                    message.success { AwaraText(composeStringResource(R.string.comment_success)) }
                }
                else -> Unit
            }
        }
    }
}
