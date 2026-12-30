package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraCheckboxRow
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraSearchField
import me.rerere.awara.ui.component.awara.AwaraSheetCheckItem
import me.rerere.awara.ui.component.awara.AwaraSheetCheckList
import me.rerere.awara.ui.component.awara.AwaraSheetCheckListSkeleton
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.style.Awara
import org.koin.compose.koinInject

private val PLAYLIST_PLACEHOLDER_MIN_HEIGHT = 240.dp

/**
 * 全站共用的「保存到播单」底部抽屉，按 [videoId] 驱动，不绑定任何页面 ViewModel。
 *
 * - 打开时按当前归属勾好并刷新最新播单列表；直接划掉、点遮罩或按返回不会提交；
 * - 点「完成」只提交有变化的播单；部分失败时保留已成功项并说明失败播单名供重试；
 * - 全部保存成功后收起抽屉，并在外部 [snackbar] 提示已加入播单数；
 * - 支持按名字搜索、新建播单（可选创建后立即加入当前视频，防连点重复创建）。
 *
 * @param visible 是否展示抽屉
 * @param videoId 目标视频 ID
 * @param onDismissRequest 请求关闭抽屉回调
 * @param initialPlaylists 调用方已有缓存（如详情页预加载的播单），为空时先显示骨架屏
 * @param snackbar 外部页面提示条，用于保存成功关闭抽屉后提示加入了几个播单
 * @param onPlaylistsChanged 服务器确认态变化时回调，供调用方刷新「播单」按钮高亮等状态
 * @param scope 保存与列表刷新使用的协程作用域；调用方若可能随滚动回收，应传入更长生命周期的作用域（如 ViewModel 作用域）
 * @param mediaRepo 可选注入的播单仓库；传 null 时经 Koin 获取
 */
@Composable
fun SaveToPlaylistSheet(
    visible: Boolean,
    videoId: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    initialPlaylists: List<Playlist> = emptyList(),
    snackbar: AwaraSnackbarState? = null,
    onPlaylistsChanged: (List<Playlist>) -> Unit = {},
    scope: CoroutineScope = rememberCoroutineScope(),
    mediaRepo: MediaRepo? = null,
) {
    val resolvedMediaRepo = mediaRepo ?: koinInject()
    val context = LocalContext.current
    val icons = Awara.icons
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentOnPlaylistsChanged by rememberUpdatedState(onPlaylistsChanged)
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
    var inComposition by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { inComposition = false } }
    val controller =
        remember(videoId, resolvedMediaRepo, scope) {
            PlaylistPickerController(
                videoId = videoId,
                mediaRepo = resolvedMediaRepo,
                scope = scope,
                initialPlaylists = initialPlaylists,
                onPlaylistsChanged = { updated -> currentOnPlaylistsChanged(updated) },
            )
        }

    val sheetSnackbar = rememberAwaraSnackbarState()
    val listState = rememberLazyListState()
    val currentVisible by rememberUpdatedState(visible)
    var searchQuery by remember(videoId) { mutableStateOf("") }
    var createDialogVisible by remember(videoId) { mutableStateOf(false) }
    var createInitialTitle by remember(videoId) { mutableStateOf("") }
    val failureSeparator = stringResource(R.string.playlist_save_failed_separator)

    LaunchedEffect(visible, videoId) {
        if (visible) {
            if (!controller.isSaving && !controller.isCreating) {
                searchQuery = ""
                createDialogVisible = false
                sheetSnackbar.dismiss()
                if (
                    listState.firstVisibleItemIndex > 0 ||
                        listState.firstVisibleItemScrollOffset > 0
                ) {
                    listState.scrollToItem(0)
                }
                controller.open(initialPlaylists)
            }
        }
    }

    LaunchedEffect(searchQuery) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }

    val loadState = controller.loadState
    val playlists = controller.playlists
    val isReady = loadState is PlaylistLoadState.Ready
    val hasPlaylists = isReady && playlists.isNotEmpty()
    val filteredPlaylists =
        remember(playlists, searchQuery) { filterPlaylistsByQuery(playlists, searchQuery) }
    val checkItems =
        remember(filteredPlaylists, controller.selectedIds, controller.isSaving, controller.isCreating) {
            val interactive = !controller.isSaving && !controller.isCreating
            filteredPlaylists.map { playlist ->
                AwaraSheetCheckItem(
                    key = playlist.id,
                    title = playlist.title,
                    subtitle = context.getString(R.string.playlist_num_videos, playlist.numVideos),
                    checked = playlist.id in controller.selectedIds,
                    enabled = interactive,
                )
            }
        }

    fun openCreateDialog(prefill: String = "") {
        if (controller.isSaving || controller.isCreating) return
        createInitialTitle = prefill
        createDialogVisible = true
    }

    fun submitSave() {
        if (controller.isSaving || controller.isCreating) return
        keyboardController?.hide()
        scope.launch {
            val outcome = controller.saveChanges()
            val sheetOpen = inComposition && currentVisible
            when (outcome) {
                PlaylistSaveOutcome.Busy -> Unit
                PlaylistSaveOutcome.NoChanges -> if (sheetOpen) currentOnDismissRequest()
                is PlaylistSaveOutcome.Succeeded -> {
                    if (sheetOpen) currentOnDismissRequest()
                    val message =
                        if (outcome.addedCount > 0) {
                            context.getString(R.string.playlist_sheet_subtitle_added, outcome.addedCount)
                        } else {
                            context.getString(R.string.playlist_sheet_saved_none)
                        }
                    snackbar?.show(message = message, icon = icons.playlistCheck)
                }
                PlaylistSaveOutcome.PartialFailure -> {
                    if (sheetOpen) {
                        // LazyColumn 按 key 锚定原首项，插在顶部的失败横幅需在下次布局后滚回第 0 项才可见
                        listState.requestScrollToItem(0)
                    } else if (controller.failedItems.isNotEmpty()) {
                        val names = controller.failedItems.joinToString(failureSeparator) { it.title }
                        snackbar?.show(
                            message = context.getString(R.string.playlist_save_partial_failed, names),
                            icon = icons.warning,
                        )
                    }
                }
            }
        }
    }

    val busy = controller.isSaving || controller.isCreating

    AwaraBottomSheet(
        visible = visible,
        onDismissRequest = {
            if (!controller.isCreating) {
                createDialogVisible = false
                onDismissRequest()
            }
        },
        modifier = modifier,
        title = stringResource(R.string.playlist_sheet_title),
        headerAction =
            if (isReady) {
                {
                    AwaraButton(
                        text = stringResource(R.string.playlist_create_action),
                        onClick = { openCreateDialog() },
                        variant = AwaraButtonVariant.Text,
                        icon = Awara.icons.add,
                        enabled = !busy,
                    )
                }
            } else {
                null
            },
        footer =
            if (hasPlaylists) {
                {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AwaraText(
                            text =
                                stringResource(
                                    R.string.playlist_sheet_subtitle_added,
                                    controller.selectedCount,
                                ),
                            style = Awara.typography.footnote,
                            color = Awara.colors.labelSecondary,
                            maxLines = 1,
                        )
                        if (controller.isSaving) {
                            AwaraLoadingIndicator(
                                modifier = Modifier.size(16.dp),
                                prominent = false,
                            )
                        }
                    }
                    AwaraButton(
                        text = stringResource(R.string.playlist_sheet_done),
                        onClick = ::submitSave,
                        variant = AwaraButtonVariant.Primary,
                        size = AwaraButtonSize.Large,
                        enabled = !busy,
                    )
                }
            } else {
                null
            },
        scrollable = false,
        dismissOnScrimTap = !controller.isCreating,
        dismissOnBackPress = !controller.isCreating,
        snackbarHost = { AwaraSnackbarHost(sheetSnackbar) },
    ) {
        when (loadState) {
            PlaylistLoadState.Loading ->
                AwaraSheetCheckListSkeleton(
                    modifier = Modifier.heightIn(min = PLAYLIST_PLACEHOLDER_MIN_HEIGHT),
                )
            is PlaylistLoadState.Failed ->
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = PLAYLIST_PLACEHOLDER_MIN_HEIGHT)
                            .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraErrorState(
                        reason = loadState.reason.asString(),
                        onRetry = controller::reload,
                        scrollable = false,
                    )
                }
            PlaylistLoadState.Ready ->
                if (playlists.isEmpty()) {
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .heightIn(min = PLAYLIST_PLACEHOLDER_MIN_HEIGHT)
                                .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center,
                    ) {
                        AwaraEmptyState(
                            message = stringResource(R.string.playlist_sheet_empty),
                            icon = Awara.icons.playlist,
                            actionLabel = stringResource(R.string.playlist_create_dialog_title),
                            onAction = { openCreateDialog() },
                            scrollable = false,
                        )
                    }
                } else {
                    // 搜索框外层可垂直滚动但内容不溢出，把向下拖动自然交给抽屉的 nestedScrollConnection
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = Awara.spacing.pageEdge,
                                    end = Awara.spacing.pageEdge,
                                    top = 2.dp,
                                    bottom = 10.dp,
                                )
                    ) {
                        AwaraSearchField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = stringResource(R.string.playlist_search_hint),
                            onSearch = { keyboardController?.hide() },
                        )
                    }
                    if (filteredPlaylists.isEmpty()) {
                        val trimmed = searchQuery.trim()
                        Column(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (controller.failedItems.isNotEmpty()) {
                                PlaylistFailureBanner(
                                    failures = controller.failedItems,
                                    retrying = controller.isSaving,
                                    onRetry = ::submitSave,
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .padding(
                                                start = Awara.spacing.pageEdge,
                                                end = Awara.spacing.pageEdge,
                                                bottom = 8.dp,
                                            ),
                                )
                            }
                            AwaraEmptyState(
                                message = stringResource(R.string.playlist_search_empty),
                                icon = Awara.icons.search,
                                actionLabel =
                                    if (trimmed.isNotEmpty()) {
                                        stringResource(
                                            R.string.playlist_search_create_with_query,
                                            trimmed,
                                        )
                                    } else {
                                        null
                                    },
                                onAction =
                                    if (trimmed.isNotEmpty()) {
                                        { openCreateDialog(prefill = trimmed) }
                                    } else {
                                        null
                                    },
                                scrollable = false,
                            )
                        }
                    } else {
                        AwaraSheetCheckList(
                            items = checkItems,
                            onToggle = controller::toggle,
                            listState = listState,
                            modifier = Modifier.weight(1f, fill = false),
                            header =
                                if (controller.failedItems.isNotEmpty()) {
                                    {
                                        PlaylistFailureBanner(
                                            failures = controller.failedItems,
                                            retrying = controller.isSaving,
                                            onRetry = ::submitSave,
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                        )
                    }
                }
        }
    }

    CreatePlaylistDialog(
        visible = visible && createDialogVisible,
        initialTitle = createInitialTitle,
        creating = controller.isCreating,
        onDismissRequest = { if (!controller.isCreating) createDialogVisible = false },
        onCreate = { title, addCurrentVideo ->
            when (val outcome = controller.createPlaylist(title, addCurrentVideo)) {
                PlaylistCreateOutcome.Busy,
                PlaylistCreateOutcome.BlankTitle -> null
                is PlaylistCreateOutcome.Failed ->
                    context.getString(R.string.playlist_create_failed, outcome.reason.asString(context))
                is PlaylistCreateOutcome.Created -> {
                    createDialogVisible = false
                    searchQuery = ""
                    // 新建播单插在列表首位，用 requestScrollToItem 在布局插入新项后滚回顶部可见
                    listState.requestScrollToItem(0)
                    val notice =
                        when {
                            outcome.addedCurrentVideo ->
                                context.getString(R.string.playlist_created_and_added, outcome.title)
                            outcome.addFailed ->
                                context.getString(R.string.playlist_created_add_failed, outcome.title)
                            else -> context.getString(R.string.playlist_created, outcome.title)
                        }
                    sheetSnackbar.show(
                        message = notice,
                        icon = if (outcome.addFailed) icons.warning else icons.playlistCheck,
                    )
                    null
                }
            }
        },
    )
}

@Composable
private fun PlaylistFailureBanner(
    failures: List<PlaylistSaveFailure>,
    retrying: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val separator = stringResource(R.string.playlist_save_failed_separator)
    val names = failures.joinToString(separator) { it.title }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(Awara.shapes.medium))
                .background(colors.dangerSoft)
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            imageVector = Awara.icons.warning,
            contentDescription = null,
            colorFilter = ColorFilter.tint(colors.onDangerSoft),
            modifier = Modifier.size(18.dp),
        )
        AwaraText(
            text = stringResource(R.string.playlist_save_partial_failed, names),
            style = Awara.typography.footnote,
            color = colors.onDangerSoft,
            maxLines = 3,
            modifier = Modifier.weight(1f),
        )
        AwaraButton(
            text = stringResource(R.string.retry),
            onClick = onRetry,
            variant = AwaraButtonVariant.Destructive,
            size = AwaraButtonSize.Small,
            enabled = !retrying,
        )
    }
}

@Composable
private fun CreatePlaylistDialog(
    visible: Boolean,
    initialTitle: String,
    creating: Boolean,
    onDismissRequest: () -> Unit,
    onCreate: suspend (title: String, addCurrentVideo: Boolean) -> String?,
) {
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var lastVisible by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var autoAdd by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val currentVisible by rememberUpdatedState(visible)

    if (visible && !lastVisible) {
        title = initialTitle
        autoAdd = true
        errorMessage = null
    }
    lastVisible = visible

    fun submit() {
        if (!currentVisible || creating || title.trim().isEmpty()) return
        errorMessage = null
        scope.launch {
            val failure = onCreate(title, autoAdd)
            if (failure != null) {
                errorMessage = failure
            }
        }
    }

    AwaraAlertDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.playlist_create_dialog_title),
        dismissOnBackPress = !creating,
        dismissOnClickOutside = !creating,
        actions =
            listOf(
                AwaraDialogAction(
                    label = stringResource(R.string.cancel),
                    role = AwaraDialogActionRole.Cancel,
                    enabled = !creating,
                    onClick = onDismissRequest,
                ),
                AwaraDialogAction(
                    label = stringResource(R.string.playlist_create_submit),
                    preferred = true,
                    enabled = title.trim().isNotEmpty() && !creating,
                    onClick = ::submit,
                ),
            ),
    ) {
        LaunchedEffect(visible) {
            if (visible) {
                withFrameNanos {}
                if (currentVisible) focusRequester.requestFocus()
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AwaraTextField(
                value = title,
                onValueChange = { next ->
                    title = next
                    if (errorMessage != null) errorMessage = null
                },
                modifier = Modifier.focusRequester(focusRequester),
                label = stringResource(R.string.playlist_create_hint),
                supportingText = errorMessage,
                isError = errorMessage != null,
                enabled = !creating,
                singleLine = true,
                showClearButton = true,
            )
            AwaraCheckboxRow(
                checked = autoAdd,
                label = stringResource(R.string.playlist_create_auto_add),
                onCheckedChange = { autoAdd = it },
                enabled = !creating,
            )
        }
    }
}
