package me.rerere.awara.ui.page.video.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.ui.component.awara.collapses
import me.rerere.awara.ui.component.iwara.reactionClick
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.LocalOfflineStatus
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.pager.VideoLocalInfo
import me.rerere.awara.ui.style.Awara

/**
 * 站上已删除、只剩本地文件的视频：播放器和文件信息，没有「简介 | 评论」。
 *
 * @param isWide 宽屏时文件信息放在右边。放在下面的话，手机横过来时播放器占满高度，就看不到了
 */
@Composable
internal fun VideoPageLocalLayout(
    vm: VideoVM,
    item: DownloadItem,
    status: LocalOfflineStatus,
    page: VideoPageState,
    videoSize: PlayerState.VideoSize,
    isWide: Boolean,
    player: @Composable () -> Unit,
) {
    val onFollowClick = reactionClick(vm.state.isFollowing, vm::followOrUnfollow)
    val info =
        @Composable { modifier: Modifier, listModifier: Modifier ->
            VideoLocalInfo(
                item = item,
                status = status,
                isFollowing = vm.state.isFollowing,
                onFollowClick = onFollowClick,
                modifier = modifier,
                listModifier = listModifier,
            )
        }
    if (isWide) {
        Row(
            Modifier.fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .background(Awara.colors.background)
        ) {
            VideoPlayerSlot(Modifier.fillMaxHeight(), Modifier.weight(1f).background(Color.Black), player)
            info(Modifier.width(VIDEO_SIDE_WIDTH), Modifier)
        }
        return
    }
    VideoPlayerSizeBox(
        videoSize = videoSize,
        collapse = page.collapse,
        modifier = Modifier.fillMaxSize(),
        belowStatusBar = true,
    ) { playerHeight ->
        Column(Modifier.fillMaxSize()) {
            VideoPlayerSlot(playerHeight, Modifier.background(Color.Black).statusBarsPadding(), player)
            info(Modifier.weight(1f), Modifier.collapses(page.collapse))
        }
    }
}
