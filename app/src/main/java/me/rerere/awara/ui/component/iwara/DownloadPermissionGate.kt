package me.rerere.awara.ui.component.iwara

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import me.rerere.awara.R
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import org.koin.compose.koinInject

/** 下载要用的权限，[denied] 是用户没给时的提示。 */
internal enum class DownloadPermission(
    @StringRes val title: Int,
    @StringRes val reason: Int,
    @StringRes val denied: Int,
) {
    Notification(
        R.string.download_notification_title,
        R.string.download_notification_reason,
        R.string.download_notification_denied,
    ),
    Storage(
        R.string.download_storage_title,
        R.string.download_storage_reason,
        R.string.download_storage_denied,
    ),
}

/**
 * 下载之前先看权限够不够。不够就说明原因再去要，给了以后接着做原来的事。
 *
 * 用 [rememberDownloadPermissionGate] 创建，页面上还要放一个 [DownloadPermissionDialog]。
 */
@Stable
class DownloadPermissionGate
internal constructor(private val context: Context, private val storage: DownloadStorage) {
    private var waiting: (() -> Unit)? = null
    private var asked: DownloadPermission? = null

    /** 正在向用户说明为什么需要的权限 */
    internal var explaining by mutableStateOf<DownloadPermission?>(null)
        private set

    /** 有权限就马上执行 [action]，没有就等用户给了再执行。 */
    fun run(action: () -> Unit) {
        waiting = action
        proceed()
    }

    private fun proceed() {
        explaining = missing()
        asked = explaining
        if (explaining == null) waiting?.also { waiting = null }?.invoke()
    }

    /**
     * 用户从系统的询问或设置回来了，给了就接着往下走。
     *
     * @return 刚问过、还是没给的权限，给了为空
     */
    internal fun onAnswered(): DownloadPermission? {
        val refused = missing()?.takeIf { it == asked }
        if (refused == null) proceed()
        return refused
    }

    internal fun stopExplaining() {
        explaining = null
    }

    /** 还缺的权限，都有了为空。 */
    private fun missing(): DownloadPermission? =
        when {
            askable(DownloadPermission.Notification) != null ||
                !NotificationManagerCompat.from(context).areNotificationsEnabled() ->
                DownloadPermission.Notification
            needsStoragePermission() -> DownloadPermission.Storage
            else -> null
        }

    /** 能弹系统的询问时返回要问的权限，为空时只能去系统设置里开。 */
    internal fun askable(permission: DownloadPermission): String? =
        when (permission) {
            DownloadPermission.Notification ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
                else Manifest.permission.POST_NOTIFICATIONS.takeUnless(::isGranted)
            DownloadPermission.Storage -> Manifest.permission.WRITE_EXTERNAL_STORAGE
        }

    internal fun settingsOf(permission: DownloadPermission): Intent =
        when (permission) {
            DownloadPermission.Notification ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            DownloadPermission.Storage ->
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
        }

    /** 安卓 9 及以下、又没有自己选过文件夹时，存进公共的下载文件夹要权限 */
    private fun needsStoragePermission() =
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            storage.directoryUri().isBlank() &&
            !isGranted(Manifest.permission.WRITE_EXTERNAL_STORAGE)

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

@Composable
fun rememberDownloadPermissionGate(): DownloadPermissionGate {
    val context = LocalContext.current
    val storage = koinInject<DownloadStorage>()
    return remember(context, storage) { DownloadPermissionGate(context, storage) }
}

/**
 * 说明为什么要权限，点了再弹系统的询问或打开系统设置。
 *
 * @param snackbar 用户没给时，提示显示在哪里
 */
@Composable
fun DownloadPermissionDialog(gate: DownloadPermissionGate, snackbar: AwaraSnackbarState) {
    val context = LocalContext.current
    lateinit var settings: ActivityResultLauncher<Intent>
    val onAnswered = {
        gate.onAnswered()?.let { refused ->
            snackbar.show(
                message = context.getString(refused.denied),
                actionLabel = context.getString(R.string.go_to_settings),
                onAction = { settings.launch(gate.settingsOf(refused)) },
            )
        }
    }
    settings =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            onAnswered()
        }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            onAnswered()
        }

    var shown by remember { mutableStateOf(gate.explaining) }
    gate.explaining?.let { shown = it }
    val permission = shown ?: return
    val askable = gate.askable(permission)
    AwaraAlertDialog(
        visible = gate.explaining != null,
        onDismissRequest = gate::stopExplaining,
        title = stringResource(permission.title),
        message = stringResource(permission.reason),
        actions =
            listOf(
                AwaraDialogAction(
                    label = stringResource(R.string.cancel),
                    onClick = gate::stopExplaining,
                    role = AwaraDialogActionRole.Cancel,
                ),
                AwaraDialogAction(
                    label =
                        stringResource(
                            if (askable != null) R.string.download_permission_allow
                            else R.string.go_to_settings
                        ),
                    onClick = {
                        gate.stopExplaining()
                        if (askable != null) request.launch(askable)
                        else settings.launch(gate.settingsOf(permission))
                    },
                    preferred = true,
                ),
            ),
    )
}
