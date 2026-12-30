package me.rerere.awara.ui.page.download

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.iwara.AwaraUserRoleBadges

/**
 * 对已有作者分组执行固定 A→Z 名称排序并按名称或作者 ID 筛选。
 *
 * 排序规则优先按展示名（昵称非空时取昵称，否则回退至作者 ID）不区分大小写升序排列，
 * 相同名称再依次按区分大小写展示名与作者 ID 稳定兜底；筛选同时兼容原始输入及带 `@` 前缀的 ID。
 *
 * @param authors 待排序与筛选的作者分组列表
 * @param query 用户输入的筛选关键词
 * @return 过滤未知作者、按 A→Z 排序并匹配关键词的作者分组列表
 */
internal fun sortAndFilterExistingAuthorGroups(
    authors: List<DownloadAuthorGroup>,
    query: String = "",
): List<DownloadAuthorGroup> {
    val trimmedQuery = query.trim()
    val normalizedIdQuery = trimmedQuery.trimStart('@').trim()
    return authors
        .asSequence()
        .filterNot { it.isUnknownAuthor }
        .filter { group ->
            trimmedQuery.isEmpty() ||
                group.authorName.contains(trimmedQuery, ignoreCase = true) ||
                "@${group.authorId}".contains(trimmedQuery, ignoreCase = true) ||
                (normalizedIdQuery.isNotEmpty() &&
                    group.authorName.contains(normalizedIdQuery, ignoreCase = true))
        }
        .sortedWith(
            Comparator { a, b ->
                val nameA = a.authorName.trim().ifEmpty { a.authorId.trim() }
                val nameB = b.authorName.trim().ifEmpty { b.authorId.trim() }
                val insensitiveName = String.CASE_INSENSITIVE_ORDER.compare(nameA, nameB)
                if (insensitiveName != 0) return@Comparator insensitiveName
                val exactName = nameA.compareTo(nameB)
                if (exactName != 0) return@Comparator exactName
                val insensitiveId = String.CASE_INSENSITIVE_ORDER.compare(a.authorId, b.authorId)
                if (insensitiveId != 0) insensitiveId else a.authorId.compareTo(b.authorId)
            }
        )
        .toList()
}

private fun pickDefaultAuthorGroup(
    authors: List<DownloadAuthorGroup>,
    initialAuthorId: String,
): DownloadAuthorGroup? =
    authors.firstOrNull { initialAuthorId.isNotBlank() && it.authorId == initialAuthorId }
        ?: authors.firstOrNull()

/** 关联作者弹窗的两种操作模式 */
private enum class LinkAuthorMode {
    EXISTING_GROUP,
    ONLINE_SEARCH,
}

/** 弹窗内站内作者搜索状态。 */
private sealed interface AuthorSearchUiState {
    data object Idle : AuthorSearchUiState

    data class Loading(val query: String) : AuthorSearchUiState

    data class Loaded(val result: AuthorSearchResult) : AuthorSearchUiState
}

/**
 * 关联或修改视频作者的交互弹窗组件。
 *
 * 支持两种关联方式：
 * 1. 直接选择已下载列表中已有的作者分组（固定按名称 A→Z 排序并支持名称/ID 筛选），自动沿用该分组的作者资料；
 * 2. 复用 Iwara 站内作者搜索，由用户手动触发搜索后预览作者卡片并点选确认；无在线匹配时显式提供离线/已销号兜底卡片供主动勾选。
 */
@Composable
internal fun LinkAuthorDialog(
    targetCount: Int,
    isRelink: Boolean,
    existingAuthors: List<DownloadAuthorGroup>,
    linking: Boolean,
    initialAuthorId: String = "",
    onSearchOnlineAuthors: suspend (rawQuery: String) -> AuthorSearchResult,
    onSelectExistingGroup: (DownloadAuthorGroup) -> Unit,
    onSelectResolvedAuthor: (ResolvedManualAuthor) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val sortedAuthors =
        remember(existingAuthors) { sortAndFilterExistingAuthorGroups(existingAuthors) }
    val hasExistingGroups = sortedAuthors.isNotEmpty()
    var mode by
        remember(hasExistingGroups) {
            mutableStateOf(
                if (hasExistingGroups) LinkAuthorMode.EXISTING_GROUP else LinkAuthorMode.ONLINE_SEARCH
            )
        }
    var groupFilterQuery by remember(sortedAuthors) { mutableStateOf("") }
    val filteredAuthors =
        remember(sortedAuthors, groupFilterQuery) {
            sortAndFilterExistingAuthorGroups(sortedAuthors, groupFilterQuery)
        }
    var selectedGroupId by
        remember(sortedAuthors, initialAuthorId) {
            mutableStateOf(
                pickDefaultAuthorGroup(sortedAuthors, initialAuthorId)?.authorId.orEmpty()
            )
        }

    var onlineSearchQuery by
        remember(initialAuthorId) {
            mutableStateOf(if (initialAuthorId.isNotBlank()) "@$initialAuthorId" else "")
        }
    var onlineSearchState by remember { mutableStateOf<AuthorSearchUiState>(AuthorSearchUiState.Idle) }
    var selectedOnlineAuthor by remember { mutableStateOf<ResolvedManualAuthor?>(null) }
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }

    val triggerOnlineSearch: () -> Unit = {
        val trimmed = onlineSearchQuery.trim()
        if (trimmed.isNotEmpty() && !linking) {
            focusManager.clearFocus()
            activeSearchJob?.cancel()
            // 新搜索发起前清空旧选中，避免误将上一次搜索结果绑定给新关键词。
            selectedOnlineAuthor = null
            onlineSearchState = AuthorSearchUiState.Loading(trimmed)
            activeSearchJob =
                scope.launch {
                    try {
                        val result = onSearchOnlineAuthors(trimmed)
                        onlineSearchState = AuthorSearchUiState.Loaded(result)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val reason =
                            e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                        val fallback =
                            normalizeAuthorHandle(trimmed)?.let { handle ->
                                buildFallbackManualAuthor(handle, sortedAuthors)
                            }
                        onlineSearchState =
                            AuthorSearchUiState.Loaded(
                                AuthorSearchResult(
                                    query = trimmed,
                                    candidates = emptyList(),
                                    fallbackAuthor = fallback,
                                    errorMessage = reason,
                                )
                            )
                    }
                }
        }
    }

    val selectedGroup =
        remember(filteredAuthors, selectedGroupId, initialAuthorId) {
            filteredAuthors.firstOrNull { it.authorId == selectedGroupId }
                ?: pickDefaultAuthorGroup(filteredAuthors, initialAuthorId)
        }
    val canConfirm =
        !linking &&
            when (mode) {
                LinkAuthorMode.EXISTING_GROUP -> selectedGroup != null
                LinkAuthorMode.ONLINE_SEARCH -> selectedOnlineAuthor != null
            }

    AlertDialog(
        onDismissRequest = { if (!linking) onDismiss() },
        title = {
            val baseTitle =
                stringResource(
                    if (isRelink) R.string.download_relink_author else R.string.download_link_author
                )
            Text(
                text =
                    if (targetCount > 1) {
                        stringResource(
                            R.string.download_link_author_batch_title,
                            baseTitle,
                            targetCount,
                        )
                    } else {
                        baseTitle
                    }
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LinkAuthorModeSwitcher(
                    mode = mode,
                    hasExistingGroups = hasExistingGroups,
                    enabled = !linking,
                    onModeChange = { mode = it },
                )

                if (linking) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                when (mode) {
                    LinkAuthorMode.EXISTING_GROUP -> {
                        ExistingAuthorGroupSection(
                            groupFilterQuery = groupFilterQuery,
                            onFilterChange = { groupFilterQuery = it },
                            filteredAuthors = filteredAuthors,
                            selectedGroup = selectedGroup,
                            enabled = !linking,
                            onSelectGroup = { selectedGroupId = it.authorId },
                        )
                    }
                    LinkAuthorMode.ONLINE_SEARCH -> {
                        OnlineAuthorSearchSection(
                            query = onlineSearchQuery,
                            onQueryChange = { nextQuery ->
                                onlineSearchQuery = nextQuery
                                // 修改搜索词立即取消在途请求并清空旧选中，防止未重新搜索即误点确认静默绑错。
                                activeSearchJob?.cancel()
                                selectedOnlineAuthor = null
                                if (
                                    nextQuery.isBlank() ||
                                        onlineSearchState is AuthorSearchUiState.Loading
                                ) {
                                    onlineSearchState = AuthorSearchUiState.Idle
                                }
                            },
                            onClearQuery = {
                                activeSearchJob?.cancel()
                                onlineSearchQuery = ""
                                onlineSearchState = AuthorSearchUiState.Idle
                                selectedOnlineAuthor = null
                            },
                            searchState = onlineSearchState,
                            selectedAuthor = selectedOnlineAuthor,
                            enabled = !linking,
                            onTriggerSearch = triggerOnlineSearch,
                            onSelectAuthor = { selectedOnlineAuthor = it },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!canConfirm) return@TextButton
                    when (mode) {
                        LinkAuthorMode.EXISTING_GROUP -> {
                            selectedGroup?.let(onSelectExistingGroup)
                        }
                        LinkAuthorMode.ONLINE_SEARCH -> {
                            selectedOnlineAuthor?.let(onSelectResolvedAuthor)
                        }
                    }
                },
                enabled = canConfirm,
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !linking) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ExistingAuthorGroupSection(
    groupFilterQuery: String,
    onFilterChange: (String) -> Unit,
    filteredAuthors: List<DownloadAuthorGroup>,
    selectedGroup: DownloadAuthorGroup?,
    enabled: Boolean,
    onSelectGroup: (DownloadAuthorGroup) -> Unit,
) {
    OutlinedTextField(
        value = groupFilterQuery,
        onValueChange = onFilterChange,
        enabled = enabled,
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("link_author_existing_search"),
        placeholder = { Text(stringResource(R.string.search_author_hint)) },
        leadingIcon = { Icon(imageVector = Icons.Outlined.Search, contentDescription = null) },
        trailingIcon =
            if (groupFilterQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onFilterChange("") }, enabled = enabled) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription =
                                stringResource(R.string.download_link_author_search_clear),
                        )
                    }
                }
            } else null,
    )

    if (filteredAuthors.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.list_search_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(
                items = filteredAuthors,
                key = { group -> "pick_author_${group.authorId}" },
            ) { group ->
                val isSelected = group.authorId == selectedGroup?.authorId
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .selectable(
                                selected = isSelected,
                                enabled = enabled,
                                role = Role.RadioButton,
                                onClick = { onSelectGroup(group) },
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = isSelected, onClick = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    AuthorCircularAvatar(avatarUrl = group.avatar, isOfflineFallback = false)
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = group.authorName.ifBlank { group.authorId },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text =
                                joinFacts(
                                    "@${group.authorId}",
                                    stringResource(R.string.download_video_count, group.count),
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineAuthorSearchSection(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    searchState: AuthorSearchUiState,
    selectedAuthor: ResolvedManualAuthor?,
    enabled: Boolean,
    onTriggerSearch: () -> Unit,
    onSelectAuthor: (ResolvedManualAuthor) -> Unit,
) {
    // 加载中仍允许用户修改关键词或重新触发搜索以取消慢请求，避免界面卡死。
    val canSearch = enabled && query.trim().isNotEmpty()

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        enabled = enabled,
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("link_author_online_search"),
        placeholder = { Text(stringResource(R.string.download_link_author_online_search_label)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { if (canSearch) onTriggerSearch() }),
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery, enabled = enabled) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription =
                                stringResource(R.string.download_link_author_search_clear),
                        )
                    }
                }
                IconButton(onClick = onTriggerSearch, enabled = canSearch) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription =
                            stringResource(R.string.download_link_author_online_search_action),
                    )
                }
            }
        },
    )

    when (searchState) {
        AuthorSearchUiState.Idle -> {
            Text(
                text = stringResource(R.string.download_link_author_online_idle_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        is AuthorSearchUiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
            }
        }
        is AuthorSearchUiState.Loaded -> {
            val result = searchState.result
            val hasCandidates = result.candidates.isNotEmpty()
            val fallback = result.fallbackAuthor

            if (result.errorMessage != null) {
                Text(
                    text =
                        stringResource(
                            R.string.download_link_author_online_search_failed,
                            result.errorMessage,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else if (!hasCandidates) {
                Text(
                    text = stringResource(R.string.download_link_author_online_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (hasCandidates || fallback != null) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(
                        items = result.candidates,
                        key = { candidate -> "online_author_${candidate.authorId.lowercase()}" },
                    ) { candidate ->
                        val resolved = candidate.toResolvedManualAuthor()
                        val isSelected =
                            selectedAuthor?.resolvedOnline == true &&
                                selectedAuthor.authorId.equals(candidate.authorId, ignoreCase = true)
                        OnlineAuthorCandidateCard(
                            candidate = candidate,
                            selected = isSelected,
                            enabled = enabled,
                            onClick = { onSelectAuthor(resolved) },
                        )
                    }
                    if (result.totalOnlineCount > result.candidates.size) {
                        item(key = "online_author_truncated_hint") {
                            Text(
                                text =
                                    stringResource(
                                        R.string.download_link_author_online_truncated_hint,
                                        result.candidates.size,
                                        result.totalOnlineCount,
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (fallback != null) {
                        item(key = "fallback_author_${fallback.authorId.lowercase()}") {
                            val isSelected =
                                selectedAuthor?.resolvedOnline == false &&
                                    selectedAuthor.authorId.equals(
                                        fallback.authorId,
                                        ignoreCase = true,
                                    )
                            FallbackAuthorCandidateCard(
                                author = fallback,
                                selected = isSelected,
                                enabled = enabled,
                                onClick = { onSelectAuthor(fallback) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableAuthorCard(
    selected: Boolean,
    enabled: Boolean,
    isFallbackStyle: Boolean,
    avatarUrl: String,
    usesDefaultAvatar: Boolean,
    onClick: () -> Unit,
    body: @Composable () -> Unit,
) {
    val containerColor =
        when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            isFallbackStyle -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        }
    val border =
        when {
            selected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            isFallbackStyle -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            else -> null
        }
    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = border,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(modifier = Modifier.width(6.dp))
            AuthorCircularAvatar(
                avatarUrl = avatarUrl,
                isOfflineFallback = usesDefaultAvatar,
            )
            Column(
                modifier = Modifier.weight(1f).padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                body()
            }
        }
    }
}

@Composable
private fun OnlineAuthorCandidateCard(
    candidate: OnlineAuthorCandidate,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    SelectableAuthorCard(
        selected = selected,
        enabled = enabled,
        isFallbackStyle = false,
        avatarUrl = candidate.authorAvatar,
        usesDefaultAvatar = false,
        onClick = onClick,
    ) {
        Text(
            text = candidate.authorName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "@${candidate.authorId}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            AwaraUserRoleBadges(user = candidate.user)
        }
    }
}

@Composable
private fun FallbackAuthorCandidateCard(
    author: ResolvedManualAuthor,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    SelectableAuthorCard(
        selected = selected,
        enabled = enabled,
        isFallbackStyle = true,
        avatarUrl = author.authorAvatar,
        usesDefaultAvatar = author.usesDefaultAvatar,
        onClick = onClick,
    ) {
        Text(
            text =
                stringResource(
                    R.string.download_link_author_fallback_title,
                    "@${author.authorId}",
                ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text =
                stringResource(
                    if (author.usesDefaultAvatar) {
                        R.string.download_link_author_fallback_subtitle
                    } else {
                        R.string.download_link_author_fallback_local_subtitle
                    }
                ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AuthorCircularAvatar(
    avatarUrl: String,
    isOfflineFallback: Boolean,
) {
    if (avatarUrl.isNotBlank() && !isOfflineFallback) {
        AsyncImage(
            model = avatarUrl,
            placeholder = painterResource(R.drawable.default_background),
            error = painterResource(R.drawable.default_background),
            contentDescription = null,
            modifier = Modifier.size(38.dp).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier =
                Modifier.size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isOfflineFallback) Icons.Outlined.PersonOff else Icons.Outlined.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 双选项平滑胶囊切换组件。
 *
 * 移除默认涟漪叠加遮挡，通过底层高亮滑块平滑位移与文字色彩同步过渡，提供干净跟手的切换反馈。
 */
@Composable
private fun LinkAuthorModeSwitcher(
    mode: LinkAuthorMode,
    hasExistingGroups: Boolean,
    enabled: Boolean,
    onModeChange: (LinkAuthorMode) -> Unit,
) {
    BoxWithConstraints(
        modifier =
            Modifier.fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / 2
        val indicatorOffset by
            animateDpAsState(
                targetValue =
                    if (mode == LinkAuthorMode.EXISTING_GROUP) 0.dp else segmentWidth,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "link_author_mode_offset",
            )

        Box(
            modifier =
                Modifier.offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            ModeSegmentTab(
                text = stringResource(R.string.download_link_author_tab_existing),
                selected = mode == LinkAuthorMode.EXISTING_GROUP,
                enabled = enabled && hasExistingGroups,
                onClick = { onModeChange(LinkAuthorMode.EXISTING_GROUP) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            ModeSegmentTab(
                text = stringResource(R.string.download_link_author_tab_online_search),
                selected = mode == LinkAuthorMode.ONLINE_SEARCH,
                enabled = enabled,
                onClick = { onModeChange(LinkAuthorMode.ONLINE_SEARCH) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun ModeSegmentTab(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetTextColor =
        when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            selected -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    val textColor by
        animateColorAsState(
            targetValue = targetTextColor,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            label = "link_author_tab_text_color",
        )
    Box(
        modifier =
            modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style =
                MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}
