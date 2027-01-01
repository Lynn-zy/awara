package me.rerere.awara.ui.page.lab

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.HandlePageBack
import me.rerere.awara.ui.component.player.Player
import me.rerere.awara.ui.component.player.PlayerBackIconButton
import me.rerere.awara.ui.component.player.PlayerFullscreenIconButton
import me.rerere.awara.ui.component.player.PlayerScaffold
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.component.player.rememberPlayerState
import me.rerere.awara.ui.page.video.VideoPlayerQualityAction
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.rememberVideoFullscreenController
import me.rerere.awara.ui.style.Awara

/**
 * 实验页放的东西。两段短片是自己做的，画面上写着放到第几秒。
 *
 * @property asset Debug 包里的文件，空的那个不存在，用来看播放失败
 */
private enum class LabClip(val title: String, val asset: String?) {
    Landscape("横屏短片，标题故意写得长一些，看顶栏放不放得下", "lab/landscape.mp4"),
    Portrait("竖屏短片，点全屏看两行的顶栏", "lab/portrait.mp4"),
    Broken("放不了的视频", null);

    fun next() = entries[(ordinal + 1) % entries.size]

    fun previous() = entries[(ordinal + entries.size - 1) % entries.size]

    /** 拷到缓存目录再放，拖动时才有缩略图。要在后台线程调用。 */
    fun fileIn(context: Context): File {
        val file = File(context.cacheDir, "lab_videos/$name.mp4")
        if (asset != null && !file.exists()) {
            file.parentFile?.mkdirs()
            context.assets.open(asset).use { input -> file.outputStream().use(input::copyTo) }
        }
        return file
    }
}

/** 播放器控件的实验页：真的能放、能拖，不用打开网站上的视频。 */
@Composable
fun PlayerLabPage(onLeave: () -> Unit) {
    var isDownloaded by remember { mutableStateOf(false) }
    var autoPlay by remember { mutableStateOf(false) }
    // 播放器创建时就定下有没有「下一个」，换了要重新创建
    key(isDownloaded) {
        PlayerLab(
            isDownloaded = isDownloaded,
            onDownloadedChange = { isDownloaded = it },
            autoPlay = autoPlay,
            onAutoPlayChange = { autoPlay = it },
            onLeave = onLeave,
        )
    }
}

@Composable
private fun PlayerLab(
    isDownloaded: Boolean,
    onDownloadedChange: (Boolean) -> Unit,
    autoPlay: Boolean,
    onAutoPlayChange: (Boolean) -> Unit,
    onLeave: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    var clip by remember { mutableStateOf(LabClip.Landscape) }
    val state =
        rememberPlayerState(
            enableOnlineStreaming = false,
            allowPlayNext = isDownloaded,
            onAutoPlayNext = { clip = clip.next() },
        )
    val fullscreen = rememberVideoFullscreenController(state, state.videoSize)
    LaunchedEffect(clip, autoPlay) {
        val file = withContext(Dispatchers.IO) { clip.fileIn(context) }
        val media =
            MediaItem.Builder()
                .setMediaId("lab_${clip.name}")
                .setUri(Uri.fromFile(file))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(clip.title).build())
                .build()
        // 和「已下载」一样先清空再换
        if (isDownloaded) state.updatePlayerItems(emptyList())
        state.updatePlayerItems(
            listOf(PlayerState.PlayerItem("Source", media)),
            targetPlayWhenReady = autoPlay,
        )
    }
    HandlePageBack(fullscreen.fullscreen) { fullscreen.exit() }

    PlayerScaffold(
        fullscreen = fullscreen.fullscreen,
        player = {
            Player(
                modifier = Modifier.fillMaxSize(),
                state = state,
                fullscreen = fullscreen.fullscreen,
                navigationIcon = {
                    PlayerBackIconButton(
                        onClick = { if (fullscreen.fullscreen) fullscreen.exit() else onLeave() }
                    )
                },
                onRotateScreen = fullscreen::rotate,
                onPreviousVideo = if (isDownloaded) ({ clip = clip.previous() }) else null,
                onNextVideo = if (isDownloaded) ({ clip = clip.next() }) else null,
                canSwitchAdjacentVideo = true,
                actions = {
                    if (!isDownloaded) {
                        VideoPlayerQualityAction(
                            videoId = clip.name,
                            details = remember(clip) { VideoDetailsState.Local(clip.asDownload()) },
                            playerState = state,
                            onRequestOnlineUrls = {},
                            onSelectLocalPlayback = {},
                            onSelectOnlinePlayback = {},
                        )
                    }
                },
                controllerTrail = {
                    PlayerFullscreenIconButton(
                        fullscreen = fullscreen.fullscreen,
                        onClick = {
                            if (fullscreen.fullscreen) fullscreen.exit() else fullscreen.enter()
                        },
                    )
                },
            )
        },
    ) { player ->
        AwaraPage {
            Column(Modifier.fillMaxSize().background(Awara.colors.background)) {
                Box(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding()) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) { player() }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                    AwaraListGroup(title = "放哪一段") {
                        LabClip.entries.forEach {
                            item(title = it.title, selected = it == clip, onClick = { clip = it })
                        }
                    }
                    AwaraListGroup(
                        modifier = Modifier.padding(top = 16.dp),
                        title = "怎么放",
                        footer = "换一段再换回来，会从上次的位置接着放，左下角有提示。双击、长按、拖进度条都能试。",
                    ) {
                        switchItem("打开就播放", autoPlay, onAutoPlayChange)
                        switchItem(
                            title = "当作已下载的视频",
                            checked = isDownloaded,
                            onCheckedChange = onDownloadedChange,
                            subtitle = "多出上一个、下一个和自动连播",
                        )
                    }
                }
            }
        }
    }
}

private fun LabClip.asDownload() =
    DownloadItem(
        title = title,
        thumbnail = "",
        uri = "",
        type = DownloadType.VIDEO,
        resourceId = name,
        time = Instant.EPOCH,
        quality = "Source",
    )
