package me.rerere.awara.ui.page.video.pager

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewModelScope
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.iwara.SaveToPlaylistSheet
import me.rerere.awara.ui.page.video.VideoVM

/**
 * 视频详情页的「保存到播单」入口，薄封装全站共享的 [SaveToPlaylistSheet] 并同步详情页播单状态。
 *
 * @param visible 是否展示抽屉
 * @param vm 视频详情页 ViewModel
 * @param snackbar 页面级提示条，用于保存成功关闭抽屉后的结果反馈
 * @param onDismissRequest 抽屉关闭回调
 */
@Composable
internal fun PlaylistSheet(
    visible: Boolean,
    vm: VideoVM,
    snackbar: AwaraSnackbarState,
    onDismissRequest: () -> Unit,
) {
    SaveToPlaylistSheet(
        visible = visible,
        videoId = vm.id,
        initialPlaylists = vm.state.playlist,
        snackbar = snackbar,
        onPlaylistsChanged = vm::onPlaylistsUpdated,
        onDismissRequest = onDismissRequest,
        scope = vm.viewModelScope,
        mediaRepo = vm.mediaRepo,
    )
}
