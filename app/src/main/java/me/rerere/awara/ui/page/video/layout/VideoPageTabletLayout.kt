package me.rerere.awara.ui.page.video.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.component.awara.collapses
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.pager.VideoCommentPage
import me.rerere.awara.ui.page.video.pager.VideoIntroPage
import me.rerere.awara.ui.style.Awara

/** 宽屏时右边那一栏的宽度 */
internal val VIDEO_SIDE_WIDTH = 300.dp

/**
 * 宽屏的详情页：左边是播放器和简介，右边一直显示评论。
 *
 * 竖屏视频的播放器随简介滚动收起和展开。
 */
@Composable
internal fun VideoPageTabletLayout(
    vm: VideoVM,
    page: VideoPageState,
    videoSize: PlayerState.VideoSize,
    player: @Composable () -> Unit,
) {
    LaunchedEffect(page) { page.follow(VIDEO_INTRO_TAB) }
    Row(
        Modifier.fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .background(Awara.colors.backgroundPlain)
    ) {
        VideoPlayerSizeBox(
            videoSize = videoSize,
            collapse = page.collapse,
            modifier = Modifier.fillMaxHeight().weight(1f),
        ) { playerHeight ->
            Column(Modifier.fillMaxSize()) {
                VideoPlayerSlot(playerHeight, Modifier.background(Color.Black), player)
                VideoIntroPage(
                    vm = vm,
                    gridState = page.intro,
                    modifier = Modifier.weight(1f),
                    listModifier = Modifier.collapses(page.collapse),
                )
            }
        }
        Box(Modifier.width(VIDEO_SIDE_WIDTH).fillMaxHeight()) {
            VideoCommentPage(vm, page, isActive = true)
        }
    }
}
