package me.rerere.awara.ui.page.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as composeStringResource
import kotlinx.coroutines.flow.Flow
import me.rerere.awara.R
import me.rerere.awara.data.source.stringResource
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.page.video.pager.PlaylistNoticeSeverity
import me.rerere.awara.ui.page.video.pager.resolvePlaylistEventNotice

/** 喜欢、关注、评论和播单的结果，在页面上弹出提示。 */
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
                is VideoEvent.LikeFailed ->
                    message.error {
                        val text =
                            if (event.liked) R.string.video_like_failed
                            else R.string.video_unlike_failed
                        AwaraText(composeStringResource(text, event.reason.asString()))
                    }
                is VideoEvent.FollowFailed ->
                    message.error {
                        val text =
                            if (event.following) R.string.video_follow_failed
                            else R.string.video_unfollow_failed
                        AwaraText(composeStringResource(text, event.reason.asString()))
                    }
                VideoEvent.CommentPosted -> {
                    message.success { AwaraText(composeStringResource(R.string.comment_success)) }
                }
                else -> Unit
            }
        }
    }
}
