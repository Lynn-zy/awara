package me.rerere.awara.ui.page.video

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource as composeStringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.playableVideoFiles
import me.rerere.awara.data.entity.qualityKey
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.player.PlayerOptionButton
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.component.player.matchVideoQuality
import me.rerere.awara.ui.component.player.videoQualityDisplayName
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState

/**
 * 播放器顶栏清晰度与本地/在线播放模式切换菜单。
 */
@Composable
internal fun VideoPlayerQualityAction(
    videoId: String,
    details: VideoDetailsState,
    playerState: PlayerState,
    onRequestOnlineUrls: () -> Unit,
    onSelectLocalPlayback: () -> Unit,
    onSelectOnlinePlayback: () -> Unit,
) {
    val localDownload = details.localDownload
    val playableUrls = details.urls.playableVideoFiles()
    val onlineUrlsState = details.onlineUrlsState
    val showQualityAction =
        localDownload != null ||
            playableUrls.isNotEmpty() ||
            onlineUrlsState.isLoading ||
            onlineUrlsState.errorOrNull != null
    if (!showQualityAction) return

    var expanded by remember { mutableStateOf(false) }
    val title = composeStringResource(R.string.video_quality_choose_playback)
    val localLabel = localDownload?.let { localQualityLabel(it) }
    // 菜单的内容不是可组合函数，画质的叫法要先取好
    val onlineLabels = playableUrls.map { videoQualityDisplayName(it.name) }
    val retry = composeStringResource(R.string.retry)
    Box {
        PlayerOptionButton(
            text = playingQualityLabel(details, localDownload, playerState.currentQuality),
            description = title,
            onClick = {
                expanded = true
                if (
                    details.urls.isEmpty() &&
                        details.interactiveVideo != null &&
                        !onlineUrlsState.isLoading
                ) {
                    onRequestOnlineUrls()
                }
            },
            modifier = Modifier.widthIn(max = 140.dp).testTag("player_quality_selector"),
            outlined = true,
        )
        AwaraDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("player_quality_menu"),
            title = title,
        ) {
            if (localDownload != null && localLabel != null) {
                item(
                    label = localLabel,
                    selected = details.isLocalPlayback,
                    onClick = {
                        playLocal(videoId, details, localDownload, playerState, onSelectLocalPlayback)
                    },
                )
            }
            when {
                playableUrls.isNotEmpty() ->
                    playableUrls.zip(onlineLabels).forEach { (file, label) ->
                        item(
                            label = label,
                            selected =
                                !details.isLocalPlayback &&
                                    matchVideoQuality(file.qualityKey, playerState.currentQuality),
                            onClick = {
                                onSelectOnlinePlayback()
                                switchPlayerItemsPreservingPosition(
                                    playerState = playerState,
                                    items =
                                        buildOnlinePlayerItems(
                                            videoId = videoId,
                                            title = details.displayVideo?.title,
                                            files = playableUrls,
                                        ),
                                    targetQuality = file.name,
                                    persistQualitySelection = true,
                                )
                            },
                        )
                    }
                onlineUrlsState.isLoading -> item(label = "…", onClick = {}, enabled = false)
                onlineUrlsState.errorOrNull != null ->
                    item(
                        label = retry,
                        onClick = {
                            // 点了重试菜单不收，等着看有哪些画质
                            expanded = true
                            onRequestOnlineUrls()
                        },
                    )
            }
        }
    }
}

/** 换成放本地文件，从现在的位置接着放；已经在放就只收起控件。 */
private fun playLocal(
    videoId: String,
    details: VideoDetailsState,
    localDownload: DownloadItem,
    playerState: PlayerState,
    onSelectLocalPlayback: () -> Unit,
) {
    if (details.isLocalPlayback) {
        playerState.controllerState.hide()
        return
    }
    val item =
        buildLocalPlayerItem(
            videoId = videoId,
            title = details.displayVideo?.title ?: localDownload.title,
            localDownload = localDownload,
        ) ?: return
    onSelectLocalPlayback()
    switchPlayerItemsPreservingPosition(
        playerState = playerState,
        items = listOf(item),
        targetQuality = item.quality,
        persistQualitySelection = false,
    )
}

/** 菜单里本地文件那一项，例如「原画（本地视频）」。 */
@Composable
private fun localQualityLabel(localDownload: DownloadItem): String {
    val local = composeStringResource(R.string.video_local_playback)
    val quality = localDownload.quality.takeIf { it.isNotBlank() } ?: return local
    return composeStringResource(
        R.string.video_quality_local_option,
        videoQualityDisplayName(quality),
        local,
    )
}

/** 按钮上写的，现在放的是哪个画质。 */
@Composable
private fun playingQualityLabel(
    details: VideoDetailsState,
    localDownload: DownloadItem?,
    currentQuality: String,
): String {
    if (!details.isLocalPlayback) {
        return videoQualityDisplayName(currentQuality)
    }
    return localDownload
        ?.quality
        ?.takeIf { it.isNotBlank() }
        ?.let {
            composeStringResource(
                R.string.video_local_playback_quality,
                videoQualityDisplayName(it),
            )
        } ?: composeStringResource(R.string.video_local_playback)
}

private fun switchPlayerItemsPreservingPosition(
    playerState: PlayerState,
    items: List<PlayerState.PlayerItem>,
    targetQuality: String,
    persistQualitySelection: Boolean,
) {
    val currentPos = playerState.player.currentPosition.coerceAtLeast(0L)
    val targetPlayWhenReady = playerState.playbackError != null || playerState.player.playWhenReady
    playerState.updatePlayerItems(
        items = items,
        targetQuality = targetQuality,
        persistQualitySelection = persistQualitySelection,
        preservePositionMs = currentPos,
        targetPlayWhenReady = targetPlayWhenReady,
        syncControllerVisibility = true,
    )
}
