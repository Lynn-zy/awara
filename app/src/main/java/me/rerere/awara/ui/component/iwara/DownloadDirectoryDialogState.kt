package me.rerere.awara.ui.component.iwara

import android.content.Context
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.awara.R
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.compose_setting.preference.rememberStringPreference

internal fun formatDialogThrowableReason(throwable: Throwable): String =
    throwable.localizedMessage?.takeIf { it.isNotBlank() } ?: throwable.javaClass.simpleName

/**
 * 下载目录配置弹窗的状态协调器，仅负责选择、重置并持久化新视频的保存目录。
 */
@Stable
internal class DownloadDirectoryDialogState(
    private val context: Context,
    private val message: MessageHolder,
    private val scope: CoroutineScope,
    private val downloadStorage: DownloadStorage,
    private val directoryPreferenceHolder: State<androidx.compose.runtime.MutableState<String>>,
    private val readStoredDirectoryUriState: State<() -> String>,
    private val onDismissState: State<() -> Unit>,
    private val onDirectoryChangedState: State<(String) -> Unit>,
) {
    var directoryUri: String
        get() = directoryPreferenceHolder.value.value
        set(value) {
            directoryPreferenceHolder.value.value = value
        }

    var selectedDirectoryUri by mutableStateOf(directoryPreferenceHolder.value.value)
    var saving by mutableStateOf(false)

    lateinit var folderPickerLauncher: ManagedActivityResultLauncher<Uri?, Uri?>

    fun syncStoredDirectory() {
        val current = readStoredDirectoryUriState.value()
        if (directoryUri != current) {
            directoryUri = current
        }
        selectedDirectoryUri = current
    }

    fun onFolderPicked(selectedUri: Uri?) {
        if (selectedUri != null && !saving) {
            selectedDirectoryUri = selectedUri.toString()
        }
    }

    fun openFolderPicker() {
        if (saving) return
        val initialUri =
            selectedDirectoryUri
                .takeIf { it.isNotBlank() }
                ?.let { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
                ?: downloadStorage.buildDefaultAwaraInitialUri()
        runCatching { folderPickerLauncher.launch(initialUri) }
            .onFailure { showError(R.string.download_directory_select_failed, it) }
    }

    fun resetToDefaultDirectory() {
        if (!saving) {
            selectedDirectoryUri = ""
        }
    }

    fun confirmDirectorySelection() {
        if (saving) return
        if (selectedDirectoryUri == directoryUri) {
            onDismissState.value()
            return
        }
        scope.launch {
            saving = true
            try {
                val savedUri =
                    withContext(Dispatchers.IO) {
                        if (selectedDirectoryUri.isBlank()) {
                            downloadStorage.resetDirectory()
                        } else {
                            downloadStorage.setDirectory(Uri.parse(selectedDirectoryUri))
                        }
                        downloadStorage.directoryUri()
                    }
                directoryUri = savedUri
                selectedDirectoryUri = savedUri
                onDirectoryChangedState.value(savedUri)
                onDismissState.value()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                showError(R.string.download_directory_select_failed, e)
            } finally {
                saving = false
            }
        }
    }

    fun dismissIfIdle() {
        if (!saving) {
            onDismissState.value()
        }
    }

    private fun showError(@StringRes templateRes: Int, throwable: Throwable) {
        val errorText = context.getString(templateRes, formatDialogThrowableReason(throwable))
        message.error { Text(errorText) }
    }
}

/** 创建并绑定与宿主生命周期一致的下载目录弹窗状态及系统文件夹选择器回调。 */
@Composable
internal fun rememberDownloadDirectoryDialogState(
    downloadStorage: DownloadStorage,
    onDismiss: () -> Unit,
    onDirectoryChanged: (String) -> Unit,
    directoryPreferenceState: androidx.compose.runtime.MutableState<String> =
        rememberStringPreference(key = DownloadStorage.PREFERENCE_KEY_DIRECTORY, default = ""),
    readStoredDirectoryUri: () -> String = downloadStorage::directoryUri,
): Pair<DownloadDirectoryDialogState, String> {
    val context = LocalContext.current
    val message = LocalMessageProvider.current
    val scope = rememberCoroutineScope()
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val currentOnDirectoryChanged = rememberUpdatedState(onDirectoryChanged)
    // compose-setting 每次重组都会创建新的 MutableState 包装实例，使用 rememberUpdatedState 避免触发 remember 重建
    val currentDirectoryPreferenceState = rememberUpdatedState(directoryPreferenceState)
    val currentReadStoredDirectoryUri = rememberUpdatedState(readStoredDirectoryUri)

    val dialogState =
        remember(
            context,
            message,
            scope,
            downloadStorage,
            currentDirectoryPreferenceState,
            currentReadStoredDirectoryUri,
            currentOnDismiss,
            currentOnDirectoryChanged,
        ) {
            DownloadDirectoryDialogState(
                context = context,
                message = message,
                scope = scope,
                downloadStorage = downloadStorage,
                directoryPreferenceHolder = currentDirectoryPreferenceState,
                readStoredDirectoryUriState = currentReadStoredDirectoryUri,
                onDismissState = currentOnDismiss,
                onDirectoryChangedState = currentOnDirectoryChanged,
            )
        }

    LaunchedEffect(downloadStorage) { dialogState.syncStoredDirectory() }

    // 在 IO 线程解析目录显示名称，避免 SAF DocumentFile 查询阻塞主线程
    val currentDirectoryLabel by
        produceState(
            initialValue =
                if (dialogState.selectedDirectoryUri.isBlank()) {
                    DownloadStorage.DEFAULT_DIRECTORY_LABEL
                } else {
                    dialogState.selectedDirectoryUri
                },
            key1 = dialogState.selectedDirectoryUri,
            key2 = downloadStorage,
        ) {
            value =
                withContext(Dispatchers.IO) {
                    downloadStorage.directoryLabel(dialogState.selectedDirectoryUri)
                }
        }

    dialogState.folderPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
            onResult = dialogState::onFolderPicked,
        )

    return dialogState to currentDirectoryLabel
}
