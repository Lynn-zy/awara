package me.rerere.awara.ui.page.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.Flow
import me.rerere.awara.R
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.page.video.pager.PlaylistNoticeSeverity
import me.rerere.awara.ui.page.video.pager.resolvePlaylistEventNotice

/** 喜欢、关注、换画质和播单的结果，弹出提示，全屏时浮在播放器上面。 */
@Composable
internal fun VideoEventMessages(events: Flow<VideoEvent>, isPlaylistSheetOpen: () -> Boolean) {
    val message = LocalMessageProvider.current
    val context = LocalContext.current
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
                is VideoEvent.LikeFailed ->
                    message.error {
                        val text =
                            if (event.liked) R.string.video_like_failed
                            else R.string.video_unlike_failed
                        AwaraText(stringResource(text, event.reason.asString()))
                    }
                is VideoEvent.FollowFailed ->
                    message.error {
                        val text =
                            if (event.following) R.string.video_follow_failed
                            else R.string.video_unfollow_failed
                        AwaraText(stringResource(text, event.reason.asString()))
                    }
                is VideoEvent.SourceFailed ->
                    message.error {
                        AwaraText(stringResource(R.string.video_source_load_failed, event.reason))
                    }
                else -> Unit
            }
        }
    }
}
