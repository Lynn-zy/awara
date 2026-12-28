package me.rerere.awara.ui.page.video

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.page.video.VideoVM.OnlineUrlsState
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyleProvider

/** 播放器还没有东西可放时，盖在它上面显示什么。 */
internal sealed interface PlayerCover {
    /** 视频信息或播放地址还在路上 */
    data object Loading : PlayerCover

    /** 不会有画面了，原因写在下面的简介里 */
    data object Blank : PlayerCover

    /** 视频信息有了，播放地址没拿到 */
    data class SourceFailed(val reason: String) : PlayerCover
}

/** @return 有东西可放时为空 */
internal fun playerCoverOf(details: VideoDetailsState): PlayerCover? =
    when (details) {
        is VideoDetailsState.Idle,
        is VideoDetailsState.Loading -> PlayerCover.Loading
        is VideoDetailsState.Online.PartialSourceError ->
            when (val urls = details.onlineUrlsState) {
                is OnlineUrlsState.Loading -> PlayerCover.Loading
                is OnlineUrlsState.Failed -> PlayerCover.SourceFailed(urls.reason.orEmpty())
                else -> PlayerCover.SourceFailed(details.errorReason.orEmpty())
            }
        is VideoDetailsState.Online.Private,
        is VideoDetailsState.Online.Failed -> PlayerCover.Blank
        is VideoDetailsState.Online.Loaded,
        is VideoDetailsState.Local -> null
    }

/**
 * 盖住整个播放器，挡住下面的手势。左上角的返回一直能点。
 *
 * @param onRetrySource 只重新获取播放地址，视频信息和评论不动
 */
@Composable
internal fun VideoPlayerCover(
    cover: PlayerCover,
    onBack: () -> Unit,
    onRetrySource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AwaraStyleProvider(Awara.style, darkTheme = true, reducedMotion = Awara.motion.reduced) {
        Box(modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures() }) {
            when (cover) {
                PlayerCover.Loading ->
                    AwaraLoadingIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        prominent = false,
                        color = Color.White,
                    )
                PlayerCover.Blank -> Unit
                is PlayerCover.SourceFailed ->
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AwaraText(
                            text = stringResource(R.string.video_source_load_failed, cover.reason),
                            style = Awara.typography.subhead.copy(textAlign = TextAlign.Center),
                            color = Awara.colors.labelSecondary,
                            maxLines = 3,
                        )
                        AwaraButton(
                            text = stringResource(R.string.retry),
                            onClick = onRetrySource,
                            variant = AwaraButtonVariant.Secondary,
                            size = AwaraButtonSize.Small,
                            icon = Awara.icons.refresh,
                        )
                    }
            }
            AwaraIconButton(
                icon = Awara.icons.back,
                contentDescription = stringResource(R.string.navigate_back),
                onClick = onBack,
                modifier = Modifier.padding(4.dp),
                tint = Color.White,
            )
        }
    }
}
