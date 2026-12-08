package me.rerere.awara.ui.page.download

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.awara.R
import me.rerere.awara.data.download.CustomScanRule
import me.rerere.awara.data.download.DownloadFolderScanner
import me.rerere.awara.data.download.DownloadNamingPreferences
import me.rerere.awara.data.download.DownloadScanRuleEngine
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.download.ScanFolderSummary
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.BackButton
import me.rerere.awara.ui.component.iwara.formatDialogThrowableReason
import org.koin.compose.koinInject

/**
 * 独立的「导入本地 Iwara 视频」页面。
 *
 * 集中承载多文件夹选择（不修改当前下载目录）、可选子目录递归扫描、当前下载命名规则展示、
 * 折叠式自定义扫描规则管理与匹配测试，以及底部固定的扫描导入入口。
 *
 * @param downloadStorage 下载目录存储与 SAF 权限管理器
 * @param downloadFolderScanner 本地文件夹扫描与导入协调器
 */
@Composable
fun LocalVideoImportPage(
    downloadStorage: DownloadStorage = koinInject(),
    downloadFolderScanner: DownloadFolderScanner = koinInject(),
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val message = LocalMessageProvider.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollState = rememberScrollState()
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isImeVisible = imeBottomPx > 0

    val configuredDownloadDirUri = remember(downloadStorage) { downloadStorage.directoryUri() }
    var targetFolderUri by remember(configuredDownloadDirUri) { mutableStateOf(configuredDownloadDirUri) }
    var includeSubfolders by remember { mutableStateOf(DownloadNamingPreferences.readIncludeSubfolders()) }
    val downloadTemplate = remember { DownloadNamingPreferences.readDownloadTemplate() }
    var customRules by remember { mutableStateOf(DownloadNamingPreferences.readCustomScanRules()) }
    var customRulesExpanded by remember { mutableStateOf(false) }

    var scanning by remember { mutableStateOf(false) }
    var lastSummary by remember { mutableStateOf<ScanFolderSummary?>(null) }
    var hasRequestedNotificationPermission by remember { mutableStateOf(false) }

    var showRuleEditor by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<CustomScanRule?>(null) }
    var testFileName by remember { mutableStateOf("") }

    val targetFolderLabel by
        produceState(
            initialValue =
                if (targetFolderUri.isBlank()) DownloadStorage.DEFAULT_DIRECTORY_LABEL
                else targetFolderUri,
            key1 = targetFolderUri,
            key2 = downloadStorage,
        ) {
            value = withContext(Dispatchers.IO) { downloadStorage.directoryLabel(targetFolderUri) }
        }

    val ruleEngine =
        remember(downloadTemplate, customRules) {
            DownloadScanRuleEngine(
                downloadTemplate = downloadTemplate,
                customRules = customRules,
            )
        }
    val testMatchResult =
        remember(ruleEngine, testFileName) {
            testFileName.takeIf { it.isNotBlank() }?.let { ruleEngine.matchFileName(it) }
        }

    fun persistRules(updated: List<CustomScanRule>) {
        customRules = updated
        DownloadNamingPreferences.saveCustomScanRules(updated)
    }

    fun showScanError(error: Throwable) {
        val errorText =
            context.getString(
                R.string.download_scan_failed_message,
                formatDialogThrowableReason(error),
            )
        message.error { Text(errorText) }
    }

    fun showDirectorySelectError(error: Throwable) {
        val errorText =
            context.getString(
                R.string.download_directory_select_failed,
                formatDialogThrowableReason(error),
            )
        message.error { Text(errorText) }
    }

    fun runScan(scanTreeUri: String?) {
        if (scanning) return
        scope.launch {
            scanning = true
            try {
                val summary =
                    downloadFolderScanner.scanAndImport(
                        treeUriString = scanTreeUri,
                        includeSubfolders = includeSubfolders,
                    )
                lastSummary = summary
                val notice = resolveScanSummaryNotice(summary)
                val noticeText =
                    notice.countArg?.let { count -> context.getString(notice.messageResId, count) }
                        ?: context.getString(notice.messageResId)
                if (notice.isSuccess) {
                    message.success { Text(noticeText) }
                } else {
                    message.info { Text(noticeText) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                showScanError(e)
            } finally {
                scanning = false
            }
        }
    }

    val pickScanFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
            onResult = { pickedUri ->
                if (pickedUri == null || scanning) return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            // 仅持久化该目录的 SAF 读写权限供扫描和后续管理，不改动默认下载保存目录
                            downloadStorage.persistTreeReadWritePermission(pickedUri)
                        }
                        targetFolderUri = pickedUri.toString()
                        lastSummary = null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        showDirectorySelectError(e)
                    }
                }
            },
        )

    val defaultFolderAuthLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
            onResult = { grantedUri ->
                if (grantedUri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            downloadStorage.persistTreeReadWritePermission(grantedUri)
                        }
                        runScan(grantedUri.toString())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        showScanError(e)
                    }
                }
            },
        )

    val legacyStoragePermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = { granted ->
                if (granted) {
                    runScan(null)
                } else {
                    val warnText = context.getString(R.string.download_storage_permission_required)
                    message.warning { Text(warnText) }
                }
            },
        )

    fun dispatchScan() {
        val plan =
            resolveDirectoryScanDispatchPlan(
                targetDirectoryUri = targetFolderUri,
                canScanDefaultDirectly = downloadStorage.canScanDefaultDirectoryDirectly(),
            )
        when (plan) {
            is DirectoryScanDispatchPlan.ScanSavedTree -> runScan(plan.treeUri)
            DirectoryScanDispatchPlan.ScanDefaultDirect -> runScan(null)
            DirectoryScanDispatchPlan.RequestLegacyStoragePermission ->
                legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            DirectoryScanDispatchPlan.RequestDefaultTreeAuthorization ->
                runCatching {
                        defaultFolderAuthLauncher.launch(downloadStorage.buildDefaultAwaraInitialUri())
                    }
                    .onFailure(::showScanError)
        }
    }

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = { dispatchScan() },
        )

    fun startScanWorkflow() {
        if (scanning) return
        val notificationGranted =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
        if (
            shouldRequestNotificationPermissionForScan(
                sdkInt = Build.VERSION.SDK_INT,
                hasRequestedInSession = hasRequestedNotificationPermission,
                isPermissionGranted = notificationGranted,
            )
        ) {
            hasRequestedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        dispatchScan()
    }

    if (showRuleEditor) {
        ScanRuleEditorDialog(
            editingRule = editingRule,
            existingRules = customRules,
            onConfirm = { savedRule ->
                persistRules(upsertCustomScanRule(customRules, savedRule))
                showRuleEditor = false
                editingRule = null
            },
            onDismiss = {
                showRuleEditor = false
                editingRule = null
            },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.ime),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.download_import_page_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            // 输入法弹起时立即让出底部按钮栏高度，避免与键盘动画竞争视口并遮挡下方测试框
            if (!isImeVisible) {
                ImportBottomActionBar(
                    scanning = scanning,
                    lastSummary = lastSummary,
                    onStartScan = ::startScanWorkflow,
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ImportPrimaryConfigCard(
                folderLabel = targetFolderLabel,
                isUsingCurrentDownloadDir = targetFolderUri == configuredDownloadDirUri,
                includeSubfolders = includeSubfolders,
                downloadTemplate = downloadTemplate,
                hasAutoDownloadTemplateRule = ruleEngine.hasAutoDownloadTemplateRule,
                scanning = scanning,
                onPickFolder = {
                    val initialUri =
                        targetFolderUri
                            .takeIf { it.isNotBlank() }
                            ?.let { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
                            ?: downloadStorage.buildDefaultAwaraInitialUri()
                    runCatching { pickScanFolderLauncher.launch(initialUri) }
                        .onFailure(::showDirectorySelectError)
                },
                onUseDownloadDir = {
                    targetFolderUri = configuredDownloadDirUri
                    lastSummary = null
                },
                onIncludeSubfoldersChange = { enabled ->
                    includeSubfolders = enabled
                    DownloadNamingPreferences.saveIncludeSubfolders(enabled)
                },
            )

            CollapsibleCustomRulesCard(
                expanded = customRulesExpanded,
                customRules = customRules,
                testFileName = testFileName,
                testMatchResult = testMatchResult,
                imeBottomPx = imeBottomPx,
                scrollMaxValue = scrollState.maxValue,
                onToggleExpanded = { customRulesExpanded = !customRulesExpanded },
                onAddRuleClick = {
                    editingRule = null
                    showRuleEditor = true
                },
                onAddPresetClick = { preset ->
                    val updated =
                        upsertCustomScanRule(
                            customRules,
                            createCustomScanRule(
                                pattern = preset.pattern,
                                mode = preset.mode,
                            ),
                        )
                    if (updated === customRules) return@CollapsibleCustomRulesCard
                    persistRules(updated)
                    if (testFileName.isBlank()) {
                        testFileName = preset.sampleFileName
                    }
                },
                onMoveRuleUp = { ruleId ->
                    persistRules(moveCustomScanRule(customRules, ruleId, -1))
                },
                onMoveRuleDown = { ruleId ->
                    persistRules(moveCustomScanRule(customRules, ruleId, 1))
                },
                onEditRule = { rule ->
                    editingRule = rule
                    showRuleEditor = true
                },
                onDeleteRule = { ruleId ->
                    persistRules(removeCustomScanRule(customRules, ruleId))
                },
                onTestFileNameChange = { testFileName = it },
            )
        }
    }
}
