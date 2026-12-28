package me.rerere.awara.ui.page.video.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.pager.VideoCommentPage
import me.rerere.awara.ui.page.video.pager.VideoIntroPage
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/**
 * 手机上的详情页：播放器在上，下面是固定的「简介 | 评论」和可以左右翻的两页。
 *
 * 竖屏视频的播放器随内容滚动收起和展开。
 *
 * @param videoSize 视频的宽高，还不知道时按横屏排
 */
@Composable
internal fun VideoPagePhoneLayout(
    vm: VideoVM,
    page: VideoPageState,
    videoSize: PlayerState.VideoSize,
    player: @Composable () -> Unit,
) {
    val tabs =
        listOf(
            stringResource(R.string.video_tab_overview),
            commentsTabLabel(vm.state.displayCommentCount),
        )
    val pager = page.pager
    VideoPlayerSizeBox(
        videoSize = videoSize,
        collapse = page.collapse,
        modifier = Modifier.fillMaxSize(),
        turnCollapse = page::turnCollapse,
        tabs = { VideoTabs(tabs, pager) },
        belowStatusBar = true,
    ) { playerHeight ->
        Column(Modifier.fillMaxSize()) {
            VideoPlayerSlot(playerHeight, Modifier.background(Color.Black).statusBarsPadding(), player)
            VideoTabs(tabs, pager)
            AwaraPager(
                state = pager,
                isListMoving = { page.isMoving(pager.currentPage) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { tab ->
                val listModifier = Modifier.collapsesPlayer(page.collapse)
                when (tab) {
                    VIDEO_INTRO_TAB ->
                        VideoIntroPage(vm, page.intro, Modifier.fillMaxSize(), listModifier)
                    else -> VideoCommentPage(vm, page.comments, listModifier)
                }
            }
        }
    }
}

/** 放播放器的位置，[playerHeight] 来自 [VideoPlayerSizeBox]。 */
@Composable
internal fun VideoPlayerSlot(
    playerHeight: Modifier,
    modifier: Modifier,
    player: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().then(playerHeight).testTag("video_page_player_container")) {
        player()
    }
}

@Composable
private fun VideoTabs(tabs: List<String>, pager: PagerState) {
    val padding =
        when (Awara.style) {
            AwaraStyle.Material3 -> PaddingValues()
            AwaraStyle.Apple -> PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 8.dp)
        }
    AwaraTabRow(tabs, pager, Modifier.padding(padding))
}

/** @param count 评论数，还不知道时为空 */
@Composable
private fun commentsTabLabel(count: Int?): String {
    val name = stringResource(R.string.video_tab_comments)
    return if (count == null) name else "$name $count"
}
