package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.download.DownloadEnqueueAction
import me.rerere.awara.data.download.VideoDownloadStatus
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.SOURCE_QUALITY
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.qualityKey
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceItem
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceList
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.player.matchVideoQuality
import me.rerere.awara.ui.component.player.videoQualityDisplayName
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.prettyFileSize

/** 加载中和加载失败时留出的高度，和三档画质加文件名差不多，加载完抽屉不会猛地变高 */
private val PLACEHOLDER_HEIGHT = 227.dp

/** 抽屉里能选的画质，要先拿到播放地址才知道。 */
internal sealed interface DownloadChoices {
    data object Loading : DownloadChoices

    data class Failed(val reason: String) : DownloadChoices

    /** @property files 从高到低，至少有一档能下载 */
    data class Ready(val files: List<VideoFile>) : DownloadChoices
}

/**
 * 选下载画质的抽屉。已下载过的只能选更高的，下完替换原来的文件。
 *
 * @param status 打开抽屉时的下载情况
 * @param original 原画文件的信息，用来写分辨率和大小
 * @param preferredQuality 能选的话先选中这一档，否则选最高的
 * @param fileNameOf 某一档下载后的文件名
 */
@Composable
internal fun DownloadQualitySheet(
    visible: Boolean,
    choices: DownloadChoices,
    status: VideoDownloadStatus,
    original: File?,
    preferredQuality: String,
    fileNameOf: (quality: String) -> String,
    onRetry: () -> Unit,
    onDownload: (VideoFile) -> Unit,
    onOpenInBrowser: (VideoFile) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val files = (choices as? DownloadChoices.Ready)?.files.orEmpty()
    val allowed = files.filter { status.allows(it) }
    var picked by remember { mutableStateOf<String?>(null) }
    // 上次选了又划掉的不算
    LaunchedEffect(visible) { if (visible) picked = null }
    val selected =
        allowed.firstOrNull { it.qualityKey == picked }
            ?: allowed.firstOrNull { matchVideoQuality(it.qualityKey, preferredQuality) }
            ?: allowed.firstOrNull()
    AwaraBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title =
            stringResource(
                if (status.downloadedQuality == null) R.string.video_quality_choose_download
                else R.string.video_download_better_title
            ),
        footer = {
            FooterButtons(status.downloadedQuality, selected, onDownload, onOpenInBrowser)
        },
    ) {
        when (choices) {
            DownloadChoices.Loading ->
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = PLACEHOLDER_HEIGHT),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraLoadingIndicator()
                }
            is DownloadChoices.Failed ->
                AwaraErrorState(
                    reason = choices.reason,
                    onRetry = onRetry,
                    modifier = Modifier.heightIn(min = PLACEHOLDER_HEIGHT),
                    scrollable = false,
                )
            is DownloadChoices.Ready -> {
                val haptics = LocalHapticFeedback.current
                AwaraSheetChoiceList(
                    items = files.map { choiceItem(it, status, original, it == selected) },
                    onItemClick = { quality ->
                        if (quality != selected?.qualityKey) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            picked = quality
                        }
                    },
                    singleChoice = true,
                )
                if (selected != null) {
                    AwaraText(
                        text =
                            stringResource(
                                R.string.video_download_save_as,
                                fileNameOf(selected.qualityKey),
                            ),
                        modifier =
                            Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 8.dp),
                        style = Awara.typography.footnote,
                        color = Awara.colors.labelSecondary,
                    )
                }
            }
        }
    }
}

/** @param selected 选中的一档，还没拿到时为空，两个按钮都不能点 */
@Composable
private fun RowScope.FooterButtons(
    downloadedQuality: String?,
    selected: VideoFile?,
    onDownload: (VideoFile) -> Unit,
    onOpenInBrowser: (VideoFile) -> Unit,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AwaraButton(
            text = downloadLabel(downloadedQuality),
            onClick = { selected?.let(onDownload) },
            modifier = Modifier.fillMaxWidth(),
            size = AwaraButtonSize.Large,
            enabled = selected != null,
        )
        AwaraButton(
            text = stringResource(R.string.video_download_open_in_browser),
            onClick = { selected?.let(onOpenInBrowser) },
            modifier = Modifier.fillMaxWidth(),
            variant = AwaraButtonVariant.Text,
            enabled = selected != null,
        )
    }
}

internal fun VideoDownloadStatus.allows(file: VideoFile): Boolean =
    evaluate(file.qualityKey) == DownloadEnqueueAction.ALLOW

@Composable
private fun choiceItem(
    file: VideoFile,
    status: VideoDownloadStatus,
    original: File?,
    isSelected: Boolean,
): AwaraSheetChoiceItem {
    val isDownloaded =
        status.downloadedQuality?.let { matchVideoQuality(it, file.qualityKey) } == true
    return AwaraSheetChoiceItem(
        key = file.qualityKey,
        title = videoQualityDisplayName(file.name),
        // 540、360 的名字就是分辨率，站上也不给它们的大小
        subtitle = if (file.qualityKey == SOURCE_QUALITY) original?.let(::describeOriginal) else null,
        selected = isSelected,
        enabled = status.allows(file),
        trailingText = if (isDownloaded) stringResource(R.string.already_downloaded) else null,
    )
}

/** 例如「1080p　979.8 MiB」，不知道的就不写。 */
private fun describeOriginal(file: File): String? {
    val shortSide = minOf(file.width ?: 0, file.height ?: 0)
    return joinFacts(
            if (shortSide > 0) "${shortSide}p" else null,
            file.size?.takeIf { it > 0 }?.let(::prettyFileSize),
        )
        .ifEmpty { null }
}

@Composable
private fun downloadLabel(downloadedQuality: String?): String =
    when {
        downloadedQuality == null -> stringResource(R.string.video_action_download)
        downloadedQuality.isBlank() -> stringResource(R.string.video_download_replace)
        else ->
            stringResource(
                R.string.video_download_replace_quality,
                videoQualityDisplayName(downloadedQuality),
            )
    }
