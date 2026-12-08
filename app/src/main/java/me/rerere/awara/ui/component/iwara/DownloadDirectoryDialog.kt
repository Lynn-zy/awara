package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.download.DownloadStorage
import org.koin.compose.koinInject

/**
 * 视频下载保存目录配置弹窗。
 *
 * 仅负责选择或恢复新下载视频的默认保存路径；本地已有视频的扫描与导入由独立页面承担。
 *
 * @param onDismiss 弹窗关闭回调
 * @param downloadStorage 下载存储目录与 SAF 权限管理实例
 * @param onDirectoryChanged 下载目录成功变更后的新 URI 回调
 */
@Composable
fun DownloadDirectoryDialog(
    onDismiss: () -> Unit,
    downloadStorage: DownloadStorage = koinInject(),
    onDirectoryChanged: (String) -> Unit = {},
) {
    val (state, currentDirectoryLabel) =
        rememberDownloadDirectoryDialogState(
            downloadStorage = downloadStorage,
            onDismiss = onDismiss,
            onDirectoryChanged = onDirectoryChanged,
        )

    AlertDialog(
        onDismissRequest = state::dismissIfIdle,
        title = { Text(text = stringResource(R.string.download_directory_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.download_directory_path, currentDirectoryLabel),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.download_directory_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.saving) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                OutlinedButton(
                    onClick = state::openFolderPicker,
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.download_directory_choose))
                }
                if (state.selectedDirectoryUri.isNotBlank()) {
                    TextButton(
                        onClick = state::resetToDefaultDirectory,
                        enabled = !state.saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.download_directory_default))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = state::confirmDirectorySelection, enabled = !state.saving) {
                Text(text = stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = state::dismissIfIdle, enabled = !state.saving) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}
