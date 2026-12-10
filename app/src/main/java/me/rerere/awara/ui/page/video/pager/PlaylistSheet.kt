package me.rerere.awara.ui.page.video.pager

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.ui.component.common.TwoStageBottomSheet
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.page.video.filterPlaylistsByQuery

/** Material3 `ModalBottomSheet` 默认顶部拖把区预留高度（垂直 22dp×2 + 4dp）。 */
private const val SHEET_DRAG_HANDLE_RESERVED_DP = 48f

/** 详情页横屏模式状态栏下方到标题首行的固定偏移：`48dp` Tab 栏 + `8dp` 列表顶距 + `8dp` 卡片内边距。 */
private const val VIDEO_DETAIL_TOP_TO_TITLE_OFFSET_DP = 64f

/** 横屏或小屏设备下的抽屉内容区保底高度，避免搜索与列表被过度挤压。 */
private const val PLAYLIST_SHEET_MIN_CONTENT_HEIGHT_DP = 220f

/**
 * 计算播单抽屉内容区目标高度，使横屏视频详情页中抽屉顶部（含拖把）恰好触及标题第一行文字。
 *
 * @param screenWidthDp 当前窗口可用宽度（dp）
 * @param screenHeightDp 当前窗口可用高度（dp，不含状态栏与导航栏）
 * @return 内容区高度（dp）
 */
internal fun calculatePlaylistSheetContentHeightDp(
    screenWidthDp: Int,
    screenHeightDp: Int,
): Float {
    val safeWidth = screenWidthDp.coerceAtLeast(0).toFloat()
    val safeHeight = screenHeightDp.coerceAtLeast(0).toFloat()
    if (safeHeight <= 0f) return PLAYLIST_SHEET_MIN_CONTENT_HEIGHT_DP
    val landscapePlayerHeight = safeWidth * 9f / 16f
    val topToTitleFirstLine = landscapePlayerHeight + VIDEO_DETAIL_TOP_TO_TITLE_OFFSET_DP
    val targetContentHeight = safeHeight - topToTitleFirstLine - SHEET_DRAG_HANDLE_RESERVED_DP
    val maxAllowed = (safeHeight - SHEET_DRAG_HANDLE_RESERVED_DP).coerceAtLeast(0f)
    val minAllowed = minOf(PLAYLIST_SHEET_MIN_CONTENT_HEIGHT_DP, maxAllowed)
    return targetContentHeight.coerceIn(minAllowed, maxAllowed)
}

internal enum class PlaylistNoticeSeverity {
    SUCCESS,
    WARNING,
    ERROR,
}

internal data class PlaylistEventNotice(
    val message: String,
    val severity: PlaylistNoticeSeverity,
)

/** 将播单操作事件统一映射为可展示的本地化文案与提示级别，供播单抽屉与详情页兜底提示共用。 */
internal fun resolvePlaylistEventNotice(
    context: Context,
    event: VideoEvent,
): PlaylistEventNotice? =
    when (event) {
        is VideoEvent.PlaylistToggleFailed -> {
            val resId =
                if (event.added) R.string.playlist_add_failed
                else R.string.playlist_remove_failed
            PlaylistEventNotice(
                message = context.getString(resId, event.title),
                severity = PlaylistNoticeSeverity.ERROR,
            )
        }
        is VideoEvent.PlaylistCreated -> {
            val resId =
                if (event.addedCurrentVideo) R.string.playlist_created_and_added
                else R.string.playlist_created
            PlaylistEventNotice(
                message = context.getString(resId, event.title),
                severity = PlaylistNoticeSeverity.SUCCESS,
            )
        }
        is VideoEvent.PlaylistCreatedButAddFailed ->
            PlaylistEventNotice(
                message = context.getString(R.string.playlist_created_add_failed, event.title),
                severity = PlaylistNoticeSeverity.WARNING,
            )
        is VideoEvent.PlaylistCreateFailed -> {
            val reason =
                event.reason?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.unknown_error)
            PlaylistEventNotice(
                message = context.getString(R.string.playlist_create_failed, reason),
                severity = PlaylistNoticeSeverity.ERROR,
            )
        }
        else -> null
    }

/**
 * 视频详情页「保存到播单」底部抽屉（整行即点即存 + 搜索定位 + 按需新建）。
 *
 * 初始半屏高度按横屏视频详情页几何对齐标题首行，上滑先铺满再滚动列表，触顶下拉先回半屏再收起；
 * 支持搜索框快速定位播单、单行乐观更新与行级并发锁（无整屏遮罩），以及新建后默认自动加入当前视频。
 */
@Composable
fun PlaylistSheet(
    vm: VideoVM,
    onDismissRequest: () -> Unit,
) {
    val state = vm.state
    val currentList = state.playlist
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var createExpanded by remember { mutableStateOf(false) }
    var createTitle by remember { mutableStateOf("") }
    var autoAddOnCreate by remember { mutableStateOf(true) }
    var inlineNotice by remember { mutableStateOf<PlaylistEventNotice?>(null) }
    val context = LocalContext.current

    DisposableEffect(vm) {
        vm.isPlaylistSheetOpen = true
        onDispose { vm.isPlaylistSheetOpen = false }
    }
    LaunchedEffect(Unit) { vm.loadPlaylistForVideo() }
    LaunchedEffect(vm.events) {
        vm.events.collect { event ->
            resolvePlaylistEventNotice(context, event)?.let { inlineNotice = it }
        }
    }
    LaunchedEffect(inlineNotice) {
        if (inlineNotice != null) {
            delay(2800)
            inlineNotice = null
        }
    }

    val addedCount = remember(currentList) { currentList.count { it.added == true } }
    val filteredList =
        remember(currentList, searchQuery) { filterPlaylistsByQuery(currentList, searchQuery) }
    val configuration = LocalConfiguration.current
    val sheetContentHeight =
        calculatePlaylistSheetContentHeightDp(
                screenWidthDp = configuration.screenWidthDp,
                screenHeightDp = configuration.screenHeightDp,
            )
            .dp

    val submitCreate: () -> Unit = {
        val trimmed = createTitle.trim()
        if (trimmed.isNotEmpty() && !state.playlistCreating) {
            scope.launch {
                val created = vm.createPlaylist(title = trimmed, addCurrentVideo = autoAddOnCreate)
                if (created) {
                    createTitle = ""
                    createExpanded = false
                    searchQuery = ""
                }
            }
        }
    }

    val listState = rememberLazyListState()
    TwoStageBottomSheet(
        halfContentHeight = sheetContentHeight,
        isListAtTop = {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        },
        onDismissRequest = onDismissRequest,
    ) { sheetScope ->
        Column(modifier = Modifier.fillMaxSize()) {
            PlaylistSheetHeader(
                addedCount = addedCount,
                createExpanded = createExpanded,
                onToggleCreate = { createExpanded = !createExpanded },
            )

            AnimatedVisibility(visible = createExpanded) {
                PlaylistCreateSection(
                    title = createTitle,
                    onTitleChange = { createTitle = it },
                    autoAddCurrentVideo = autoAddOnCreate,
                    onAutoAddChange = { autoAddOnCreate = it },
                    creating = state.playlistCreating,
                    onSubmit = submitCreate,
                )
            }

            AnimatedVisibility(visible = !createExpanded) {
                PlaylistSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).then(sheetScope.listContainerModifier),
                contentAlignment = Alignment.TopCenter,
            ) {
                when {
                    state.playlistInitialLoading && currentList.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.padding(vertical = 28.dp))
                    }
                    state.playlistLoadError != null && currentList.isEmpty() -> {
                        PlaylistEmptyOrErrorState(
                            message =
                                stringResource(
                                    R.string.playlist_load_failed,
                                    state.playlistLoadError,
                                ),
                            actionLabel = stringResource(R.string.retry),
                            onAction = vm::loadPlaylistForVideo,
                        )
                    }
                    currentList.isEmpty() -> {
                        PlaylistEmptyOrErrorState(
                            message = stringResource(R.string.playlist_sheet_empty),
                            actionLabel =
                                if (createExpanded) null
                                else stringResource(R.string.playlist_create_action),
                            onAction = { createExpanded = true },
                        )
                    }
                    filteredList.isEmpty() -> {
                        val trimmedQuery = searchQuery.trim()
                        PlaylistEmptyOrErrorState(
                            message = stringResource(R.string.playlist_search_empty),
                            actionLabel =
                                if (trimmedQuery.isNotEmpty()) {
                                    stringResource(
                                        R.string.playlist_search_create_with_query,
                                        trimmedQuery,
                                    )
                                } else {
                                    null
                                },
                            onAction = {
                                createTitle = trimmedQuery
                                createExpanded = true
                            },
                        )
                    }
                    else -> {
                        // 关闭透明窗口内易触发背景镂空的原生 EdgeEffect，由外层独立拉伸修饰符承接触底弹性动效。
                        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                            LazyColumn(
                                state = listState,
                                modifier =
                                    Modifier.fillMaxSize()
                                        .then(sheetScope.listContentStretchModifier),
                                userScrollEnabled = sheetScope.listScrollEnabled,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(items = filteredList, key = { it.id }) { playlist ->
                                    PlaylistSheetRow(
                                        playlist = playlist,
                                        pending = playlist.id in state.playlistPendingIds,
                                        onToggle = {
                                            if (playlist.added == true) {
                                                vm.removeVideoFromPlaylist(playlist.id)
                                            } else {
                                                vm.addVideoToPlaylist(playlist.id)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Divider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    inlineNotice?.let { notice ->
                        Text(
                            text = notice.message,
                            style = MaterialTheme.typography.bodySmall,
                            color =
                                if (notice.severity == PlaylistNoticeSeverity.SUCCESS) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Button(
                    onClick = sheetScope.dismiss,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text(text = stringResource(R.string.playlist_sheet_done))
                }
            }
        }
    }
}

@Composable
private fun PlaylistSheetHeader(
    addedCount: Int,
    createExpanded: Boolean,
    onToggleCreate: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.playlist_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text =
                    if (addedCount > 0) {
                        stringResource(R.string.playlist_sheet_subtitle_added, addedCount)
                    } else {
                        stringResource(R.string.playlist_sheet_subtitle_empty)
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalButton(
            onClick = onToggleCreate,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            if (!createExpanded) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text =
                    stringResource(
                        if (createExpanded) R.string.playlist_create_collapse
                        else R.string.playlist_create_action
                    ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun PlaylistCreateSection(
    title: String,
    onTitleChange: (String) -> Unit,
    autoAddCurrentVideo: Boolean,
    onAutoAddChange: (Boolean) -> Unit,
    creating: Boolean,
    onSubmit: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompactInputField(
                    value = title,
                    onValueChange = onTitleChange,
                    placeholder = stringResource(R.string.playlist_create_hint),
                    enabled = !creating,
                    imeAction = ImeAction.Done,
                    onImeAction = onSubmit,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onSubmit,
                    enabled = title.trim().isNotEmpty() && !creating,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    if (creating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(text = stringResource(R.string.playlist_create_submit))
                    }
                }
            }
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                            value = autoAddCurrentVideo,
                            enabled = !creating,
                            role = Role.Checkbox,
                            onValueChange = onAutoAddChange,
                        )
                        .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = autoAddCurrentVideo,
                    onCheckedChange = null,
                    enabled = !creating,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.playlist_create_auto_add),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PlaylistSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactInputField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = stringResource(R.string.playlist_search_hint),
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon =
            if (query.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.playlist_clear_search),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else {
                null
            },
        modifier = modifier,
    )
}

@Composable
private fun CompactInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Search,
    onImeAction: () -> Unit = {},
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leadingIcon?.invoke()
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    textStyle =
                        MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = imeAction),
                    keyboardActions =
                        KeyboardActions(
                            onDone = { onImeAction() },
                            onSearch = { onImeAction() },
                        ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            trailingIcon?.invoke()
        }
    }
}

@Composable
private fun PlaylistSheetRow(
    playlist: Playlist,
    pending: Boolean,
    onToggle: () -> Unit,
) {
    val checked = playlist.added == true
    val containerColor =
        if (checked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val contentColor =
        if (checked) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface
    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .toggleable(
                    value = checked,
                    enabled = !pending,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                ),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                enabled = !pending,
                modifier = Modifier.size(32.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.playlist_num_videos, playlist.numVideos),
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (checked) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (pending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

@Composable
private fun PlaylistEmptyOrErrorState(
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null) {
            OutlinedButton(onClick = onAction) { Text(text = actionLabel) }
        }
    }
}
