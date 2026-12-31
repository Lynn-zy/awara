package me.rerere.awara.ui.page.video

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.onError
import me.rerere.awara.data.source.onException
import me.rerere.awara.data.source.onSuccess
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.ui.page.video.VideoVM.VideoState

private const val TAG = "VideoPlaylist"

/**
 * 这个视频在哪些播单里。打开页面时先拿好，「播单」按钮才知道要不要高亮。
 *
 * 播单的编辑、差量提交与新建由共享组件 [me.rerere.awara.ui.component.iwara.SaveToPlaylistSheet] 承担。
 */
internal class VideoPlaylistDelegate(
    private val videoId: String,
    private val mediaRepo: MediaRepo,
    private val scope: CoroutineScope,
    private val updateState: ((VideoState) -> VideoState) -> Unit,
) {
    private var playlistMutationVersion = 0L

    /** 抽屉保存或新建播单后写回详情页已确认播单列表，并推进代次防止早先的预拉响应覆盖。 */
    fun onPlaylistsUpdated(playlists: List<Playlist>) {
        playlistMutationVersion++
        updateState { current -> current.copy(playlist = playlists) }
    }

    /** 加载当前视频所属的轻量播放列表（驱动详情页「播单」按钮高亮）；代次落后时跳过覆写。 */
    fun loadPlaylistForVideo() {
        val requestVersion = playlistMutationVersion
        scope.launch {
            runAPICatching { mediaRepo.getLightPlaylist(videoId) }
                .onSuccess { playlists ->
                    Log.i(TAG, "loadPlaylistForVideo: ${playlists.size} items")
                    updateState { current ->
                        if (requestVersion != playlistMutationVersion) current
                        else current.copy(playlist = playlists)
                    }
                }
                .onError { error -> Log.w(TAG, "loadPlaylistForVideo: $error") }
                .onException { exception ->
                    if (exception.exception is CancellationException) throw exception.exception
                    Log.w(TAG, "loadPlaylistForVideo: ${exception.exception}")
                }
        }
    }
}
