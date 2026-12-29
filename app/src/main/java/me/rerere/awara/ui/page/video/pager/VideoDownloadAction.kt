package me.rerere.awara.ui.page.video.pager

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.util.Locale
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.download.DownloadEnqueueAction
import me.rerere.awara.data.download.DownloadNamingPreferences
import me.rerere.awara.data.download.VideoDownloadStatus
import me.rerere.awara.data.download.downloadFileName
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.data.entity.SOURCE_QUALITY
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.downloadableVideoFiles
import me.rerere.awara.data.entity.fixUrl
import me.rerere.awara.data.entity.qualityKey
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.iwara.DownloadPermissionDialog
import me.rerere.awara.ui.component.iwara.rememberDownloadPermissionGate
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.style.Awara
import me.rerere.compose_setting.preference.mmkvPreference

/**
 * 点「下载」以后的事：选画质、要权限、加入下载任务，以及各自的提示。
 *
 * @param snackbar 提示显示在哪里
 * @param content 简介的内容，参数是点「下载」时做什么
 */
@Composable
internal fun VideoDownloadHost(
    vm: VideoVM,
    video: Video,
    snackbar: AwaraSnackbarState,
    content: @Composable (onDownloadClick: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val router = LocalRouterProvider.current
    val icons = Awara.icons
    val scope = rememberCoroutineScope()
    val permissions = rememberDownloadPermissionGate()
    val details = vm.state.details
    val files = remember(details.urls) { details.urls.downloadableVideoFiles() }

    var isOpen by remember(video.id) { mutableStateOf(false) }
    // 加入任务后下载情况马上会变，抽屉收起的过程里还照打开时的画
    var statusWhenOpened by remember(video.id) { mutableStateOf(VideoDownloadStatus()) }

    fun showWithTasksLink(message: Int) =
        snackbar.show(
            message = context.getString(message),
            actionLabel = context.getString(R.string.video_download_view_tasks),
            onAction = { router.navigate("download/manager") },
            icon = icons.downloading,
        )

    fun showDownloaded() =
        snackbar.show(context.getString(R.string.already_downloaded), icon = icons.checkCircle)

    fun download(file: VideoFile) {
        scope.launch {
            val failure = vm.download(video, file)
            if (failure == null) {
                showWithTasksLink(R.string.video_download_added)
            } else {
                snackbar.show(
                    context.getString(R.string.download_enqueue_failed, failure.asString(context)),
                    icon = icons.warning,
                )
            }
        }
    }

    content {
        val status = vm.state.download
        // 还没拿到播放地址时，只有已经下了原画才能确定没有更高的
        when (status.evaluate(files.firstOrNull()?.qualityKey ?: SOURCE_QUALITY)) {
            DownloadEnqueueAction.REJECT_ALREADY_DOWNLOADING ->
                showWithTasksLink(status.taskStatus.notice)
            DownloadEnqueueAction.REJECT_ALREADY_DOWNLOADED -> showDownloaded()
            DownloadEnqueueAction.ALLOW -> {
                vm.requestOnlineUrls()
                statusWhenOpened = status
                isOpen = true
            }
        }
    }

    val hasNothingBetter = files.isNotEmpty() && files.none { statusWhenOpened.allows(it) }
    LaunchedEffect(isOpen, hasNothingBetter) {
        if (isOpen && hasNothingBetter) {
            isOpen = false
            showDownloaded()
        }
    }

    val urls = details.onlineUrlsState
    val unavailable = stringResource(R.string.download_url_unavailable)
    DownloadQualitySheet(
        visible = isOpen,
        choices =
            when {
                files.isNotEmpty() -> DownloadChoices.Ready(files)
                urls.isLoading -> DownloadChoices.Loading
                else -> DownloadChoices.Failed(urls.errorOrNull ?: unavailable)
            },
        status = statusWhenOpened,
        original = video.file,
        preferredQuality =
            remember(isOpen) { mmkvPreference.getString("setting.player_quality", "").orEmpty() },
        fileNameOf = { quality ->
            video.downloadFileName(quality, DownloadNamingPreferences.readDownloadTemplate())
        },
        onRetry = { vm.requestOnlineUrls() },
        onDownload = { file ->
            // 抽屉正在收起时还点得到，只算第一下
            if (isOpen) {
                isOpen = false
                permissions.run { download(file) }
            }
        },
        onOpenInBrowser = { file ->
            if (isOpen) {
                isOpen = false
                context.openDownloadLink(file)?.let { snackbar.show(it, icon = icons.warning) }
            }
        },
        onDismissRequest = { isOpen = false },
    )
    DownloadPermissionDialog(permissions, snackbar)
}

/** 已经在下载任务里时的提示。 */
private val DownloadTaskStatus?.notice: Int
    get() =
        when (this) {
            DownloadTaskStatus.PAUSED -> R.string.video_download_paused
            DownloadTaskStatus.FAILED -> R.string.video_download_failed
            else -> R.string.already_downloading
        }

/** 用浏览器打开 [file] 的下载链接，打不开时返回原因。 */
private fun Context.openDownloadLink(file: VideoFile): String? {
    val uri =
        parseExternalDownloadUri(file.src.download.fixUrl())
            ?: return getString(R.string.download_url_unavailable)
    return try {
        startActivity(Intent(Intent.ACTION_VIEW, uri))
        null
    } catch (_: ActivityNotFoundException) {
        getString(R.string.download_no_handler)
    }
}

/** 校验并解析外链下载 URL；仅允许包含有效主机名的 http/https 链接。 */
internal fun parseExternalDownloadUri(rawUrl: String): Uri? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if ((scheme != "http" && scheme != "https") || uri.host.isNullOrBlank()) return null
    return uri
}
