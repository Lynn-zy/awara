package me.rerere.awara.ui.page.video.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.LocalOfflineStatus
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.pager.VideoLocalInfo

/** 站上已删除、只剩本地文件的视频：播放器下面直接是文件信息，没有「简介 | 评论」。 */
@Composable
internal fun VideoPageLocalLayout(
    vm: VideoVM,
    item: DownloadItem,
    status: LocalOfflineStatus,
    page: VideoPageState,
    videoSize: PlayerState.VideoSize,
    player: @Composable () -> Unit,
) {
    VideoPlayerSizeBox(
        videoSize = videoSize,
        collapse = page.collapse,
        modifier = Modifier.fillMaxSize(),
        belowStatusBar = true,
    ) { playerHeight ->
        Column(Modifier.fillMaxSize()) {
            VideoPlayerSlot(playerHeight, Modifier.background(Color.Black).statusBarsPadding(), player)
            VideoLocalInfo(
                item = item,
                status = status,
                followLoading = vm.state.followLoading,
                onFollowClick = vm::followOrUnfollow,
                modifier = Modifier.weight(1f),
                listModifier = Modifier.collapsesPlayer(page.collapse),
            )
        }
    }
}
