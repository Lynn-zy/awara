package me.rerere.awara.ui.page.index

import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import me.rerere.awara.BuildConfig
import me.rerere.awara.R
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.AppUpdateDialog
import me.rerere.awara.ui.component.common.rememberAppUpdateDownloader
import me.rerere.awara.ui.hooks.rememberWindowSizeClass
import me.rerere.awara.ui.page.index.layout.IndexPageShell
import me.rerere.awara.util.openUrl
import org.koin.androidx.compose.koinViewModel

@Composable
fun IndexPage(
    vm: IndexVM = koinViewModel()
) {
    val isCompact = rememberWindowSizeClass().widthSizeClass == WindowWidthSizeClass.Compact
    IndexPageShell(vm, useNavigationRail = !isCompact)
    UpdateCheck(vm)
}

/**
 * 监听首页版本更新状态，展示可滚动的结构化更新说明弹窗并支持应用内下载、关闭与忽略当前版本。
 */
@Composable
private fun UpdateCheck(vm: IndexVM) {
    val startUpdateDownload = rememberAppUpdateDownloader()
    val updateInfo = vm.state.availableUpdate ?: return
    val context = LocalContext.current
    val message = LocalMessageProvider.current
    AppUpdateDialog(
        updateInfo = updateInfo,
        currentVersion = BuildConfig.VERSION_NAME,
        onDismiss = vm::dismissUpdateDialog,
        onDownload = {
            vm.dismissUpdateDialog()
            startUpdateDownload(updateInfo)
        },
        onLinkClick = { link -> context.openUrl(link) },
        onIgnoreVersion = {
            vm.ignoreAvailableUpdate()?.let { ignoredVersion ->
                val ignoredText = context.getString(R.string.update_ignored_message, ignoredVersion)
                message.info { Text(ignoredText) }
            }
        },
    )
}
