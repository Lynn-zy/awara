package me.rerere.awara.ui.component.iwara.param.filter

import android.os.LocaleList
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import me.rerere.awara.R
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.search.mergeTagSuggestions
import me.rerere.awara.data.source.onError
import me.rerere.awara.data.source.onException
import me.rerere.awara.data.source.onSuccess
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.component.iwara.RemovableTagChip
import me.rerere.awara.ui.component.iwara.TagSuggestionRow
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import org.koin.compose.koinInject

private const val TAG_FILTER_SUGGEST_DEBOUNCE_MS = 250L
private const val TAG_FILTER_LOCAL_LIMIT = 15

/** 聚合标签多语言展示所需的解析器、当前系统语言列表与词库版本，避免多处结伴透传。 */
internal data class TagDisplayContext(
    val resolver: TagI18NResolver,
    val locales: LocaleList,
    val dictionaryVersion: Int,
)

/** 获取当前组合上下文对应的 [TagDisplayContext]。 */
@Composable
internal fun rememberTagDisplayContext(): TagDisplayContext {
    val resolver = koinInject<TagI18NResolver>()
    val dictionaryVersion by resolver.dictionaryVersion.collectAsState()
    val locales = LocalConfiguration.current.locales
    return remember(resolver, locales, dictionaryVersion) {
        TagDisplayContext(
            resolver = resolver,
            locales = locales,
            dictionaryVersion = dictionaryVersion,
        )
    }
}

/** 标签实时联想结果快照，供单页筛选抽屉与独立 [TagFilter] 复用。 */
internal data class TagFilterSuggestionState(
    val trimmedQuery: String,
    val suggestions: List<Tag>,
    val remoteLoading: Boolean,
    val remoteError: UiText?,
)

/**
 * 按当前输入词驱动本地多语言词库即时匹配 + 250ms 防抖远端标签补全，并返回按 ID 去重后的合并结果。
 *
 * @param query 标签搜索框原始输入文本
 * @param displayContext 标签本地化解析上下文
 * @param mediaRepo 远端标签补全仓库
 * @return 包含当前有效检索词、合并候选列表、远端加载态与错误信息的快照
 */
@Composable
internal fun rememberTagFilterSuggestionState(
    query: String,
    displayContext: TagDisplayContext,
    mediaRepo: MediaRepo,
): TagFilterSuggestionState {
    val trimmedQuery = query.trim()
    var remoteMatches by remember { mutableStateOf<List<Tag>>(emptyList()) }
    var remoteToken by remember { mutableStateOf("") }
    var remoteLoading by remember { mutableStateOf(false) }
    var remoteError by remember { mutableStateOf<UiText?>(null) }

    val localMatches =
        remember(trimmedQuery, displayContext) {
            if (trimmedQuery.isEmpty()) {
                emptyList()
            } else {
                displayContext.resolver.searchLocal(
                    query = trimmedQuery,
                    locales = displayContext.locales,
                    limit = TAG_FILTER_LOCAL_LIMIT,
                )
            }
        }

    LaunchedEffect(trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            remoteMatches = emptyList()
            remoteToken = ""
            remoteLoading = false
            remoteError = null
            return@LaunchedEffect
        }
        remoteMatches = emptyList()
        remoteToken = trimmedQuery
        remoteLoading = true
        remoteError = null
        try {
            delay(TAG_FILTER_SUGGEST_DEBOUNCE_MS)
            runAPICatching { mediaRepo.getTagsSuggestions(trimmedQuery) }
                .onSuccess { pager ->
                    if (remoteToken == trimmedQuery) {
                        remoteMatches = pager.results
                    }
                }
                .onError { error ->
                    if (remoteToken == trimmedQuery) {
                        remoteError = UiText.ApiError(error)
                    }
                }
                .onException { exception ->
                    if (exception.exception is CancellationException) throw exception.exception
                    if (remoteToken == trimmedQuery) {
                        remoteError = UiText.fromException(exception.exception)
                    }
                }
        } finally {
            if (isActive && remoteToken == trimmedQuery) {
                remoteLoading = false
            }
        }
    }

    val mergedSuggestions =
        remember(trimmedQuery, localMatches, remoteMatches, remoteToken) {
            if (trimmedQuery.isEmpty()) {
                emptyList()
            } else {
                val activeRemote = if (remoteToken == trimmedQuery) remoteMatches else emptyList()
                mergeTagSuggestions(localMatches = localMatches, remoteMatches = activeRemote)
            }
        }

    return TagFilterSuggestionState(
        trimmedQuery = trimmedQuery,
        suggestions = mergedSuggestions,
        remoteLoading = remoteLoading && trimmedQuery.isNotEmpty(),
        remoteError = remoteError,
    )
}

/**
 * 向 [LazyColumn] 注入统一的四态标签联想列表项（引导提示 / 候选列表 / 加载中 / 无结果或错误），
 * 供单页筛选抽屉与独立 [TagFilter] 共用，点击候选条目即切换勾选状态。
 *
 * @param suggestionState 当前标签联想状态快照
 * @param selectedTagIds 已选标签原始 ID 集合
 * @param displayContext 标签本地化解析上下文
 * @param onToggleTag 点击候选条目回调，参数依次为目标标签 ID 与当前是否已选中
 */
internal fun LazyListScope.tagFilterSuggestionItems(
    suggestionState: TagFilterSuggestionState,
    selectedTagIds: Set<String>,
    displayContext: TagDisplayContext,
    onToggleTag: (tagId: String, currentlySelected: Boolean) -> Unit,
) {
    when {
        suggestionState.trimmedQuery.isEmpty() -> {
            item(key = "tag_guide") {
                Text(
                    text = stringResource(R.string.filter_tag_empty_guide),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }

        suggestionState.suggestions.isNotEmpty() -> {
            items(
                items = suggestionState.suggestions,
                key = { "tag_suggest_${it.id}" },
            ) { tag ->
                val selected = tag.id in selectedTagIds
                val localizedName =
                    remember(tag.id, displayContext) {
                        displayContext.resolver.displayName(tag, displayContext.locales)
                    }
                TagSuggestionRow(
                    tag = tag,
                    selected = selected,
                    localizedName = localizedName,
                    highlightSelected = true,
                    selectedContentDescription = stringResource(R.string.search_remove_tag_chip),
                    onClick = { onToggleTag(tag.id, selected) },
                )
            }
        }

        suggestionState.remoteLoading -> {
            item(key = "tag_loading") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.2.dp,
                    )
                }
            }
        }

        else -> {
            item(key = "tag_empty") {
                val emptyText =
                    suggestionState.remoteError?.asString()
                        ?: stringResource(R.string.filter_tag_no_results)
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/**
 * 独立标签筛选器（供实验页等单独挂载场景复用）：
 * 顶部无边框实时搜索框 + 中部换行已选标签芯片 + 底部常驻本地/远端防抖联想候选列表。
 *
 * @param values 当前筛选条件列表
 * @param onValueAdd 新增筛选条件回调
 * @param onValueRemove 移除筛选条件回调
 * @param modifier 外部布局修饰符
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TagFilter(
    values: List<FilterValue>,
    onValueAdd: (FilterValue) -> Unit,
    onValueRemove: (FilterValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayContext = rememberTagDisplayContext()
    val mediaRepo = koinInject<MediaRepo>()
    val keyboardController = LocalSoftwareKeyboardController.current

    // 关联 values 作为 key，兼容 SnapshotStateList 就地修改与不可变 List 替换
    val currentTags by remember(values) {
        derivedStateOf { values.filter { it.key == FilterKeys.TAGS } }
    }
    val selectedTagIds by remember(values) {
        derivedStateOf { currentTags.mapTo(HashSet(currentTags.size)) { it.value } }
    }

    var query by remember { mutableStateOf("") }
    val suggestionState =
        rememberTagFilterSuggestionState(
            query = query,
            displayContext = displayContext,
            mediaRepo = mediaRepo,
        )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isBoundedHeight = constraints.hasBoundedHeight
        val containerModifier =
            if (isBoundedHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()

        Column(
            modifier = containerModifier.padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TagFilterSearchBar(
                query = query,
                loading = suggestionState.remoteLoading,
                onQueryChange = { query = it },
                onClearQuery = { query = "" },
                onDone = { keyboardController?.hide() },
            )

            if (currentTags.isNotEmpty()) {
                val selectedScrollState = rememberScrollState()
                SelectedTagChipFlow(
                    selectedTags = currentTags,
                    displayContext = displayContext,
                    onRemove = onValueRemove,
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(max = 112.dp)
                            .verticalScroll(selectedScrollState),
                )
            }

            val listModifier =
                if (isBoundedHeight) {
                    Modifier.weight(1f).fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth().heightIn(max = 320.dp)
                }

            LazyColumn(
                modifier = listModifier,
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                tagFilterSuggestionItems(
                    suggestionState = suggestionState,
                    selectedTagIds = selectedTagIds,
                    displayContext = displayContext,
                    onToggleTag = { tagId, currentlySelected ->
                        val target = FilterValue(FilterKeys.TAGS, tagId)
                        if (currentlySelected) onValueRemove(target) else onValueAdd(target)
                    },
                )
            }
        }
    }
}

/**
 * 筛选面板内可换行的已选标签芯片组。
 *
 * @param selectedTags 已选中的标签筛选条目列表
 * @param displayContext 标签本地化解析上下文
 * @param onRemove 点击芯片关闭按钮时的移除回调
 * @param modifier 外部布局修饰符
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectedTagChipFlow(
    selectedTags: List<FilterValue>,
    displayContext: TagDisplayContext,
    onRemove: (FilterValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        selectedTags.fastForEach { filterValue ->
            val chipLabel =
                remember(filterValue.value, displayContext) {
                    displayContext.resolver.displayName(filterValue.value, displayContext.locales)
                }
            RemovableTagChip(
                label = chipLabel,
                onRemove = { onRemove(filterValue) },
            )
        }
    }
}

/**
 * 筛选抽屉内通用的无边框圆角标签实时搜索框。
 *
 * @param query 当前搜索框输入文本
 * @param loading 远端标签补全是否请求中
 * @param onQueryChange 输入变更回调
 * @param onClearQuery 清空输入按钮回调
 * @param onDone 点击软键盘搜索/完成键回调
 * @param modifier 外部布局修饰符
 */
@Composable
internal fun TagFilterSearchBar(
    query: String,
    loading: Boolean,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.filter_tag_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle =
                        MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onDone() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
            }

            if (query.isNotEmpty()) {
                Box(
                    modifier =
                        Modifier.size(24.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClearQuery),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.filter_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
