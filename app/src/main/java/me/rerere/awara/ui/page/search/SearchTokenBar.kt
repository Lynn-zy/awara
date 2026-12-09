package me.rerere.awara.ui.page.search

import android.os.LocaleList
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.repo.SearchType
import me.rerere.awara.data.search.SearchDateRange
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.component.common.SelectButton
import me.rerere.awara.ui.component.common.SelectOption

/**
 * 单行横向滚动的复合搜索栏：左侧为类别切换下拉，中间将已选标签芯片与自由文本输入框并排，
 * 右侧提供一键清空与提交搜索按钮。
 */
@Composable
internal fun SearchTokenBar(
    query: String,
    selectedTags: List<String>,
    searchType: SearchType,
    searchOptions: List<SelectOption<SearchType>>,
    tagI18NResolver: TagI18NResolver,
    locales: LocaleList,
    dictionaryVersion: Int,
    inputFocused: Boolean,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onSearchTypeChange: (SearchType) -> Unit,
    onRemoveTag: (String) -> Unit,
    onRemoveLastTag: () -> Unit,
    onClearAll: () -> Unit,
    onSearch: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    var textFieldValue by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    // 派生当前受控文本值，避免在组合阶段直接写状态，外部改写 query 时自动将光标对齐至末尾。
    val resolvedFieldValue =
        if (textFieldValue.text == query) textFieldValue
        else TextFieldValue(text = query, selection = TextRange(query.length))

    val visibleTags = if (searchType.supportsTags) selectedTags else emptyList()
    val hasAnyInput = query.isNotEmpty() || visibleTags.isNotEmpty()
    // 记录初始已有标签数，避免从视频详情页带入单个标签进入时自动右滚把芯片挤出左侧视野；
    // 仅在用户主动新增芯片或聚焦打字时将待滚标志置位，待 maxValue 布局更新后平滑滚到末尾。
    var previousTagCount by remember { mutableIntStateOf(visibleTags.size) }
    var pendingScrollToEnd by remember { mutableStateOf(false) }

    LaunchedEffect(visibleTags.size) {
        if (visibleTags.size > previousTagCount) {
            pendingScrollToEnd = true
        }
        previousTagCount = visibleTags.size
    }

    LaunchedEffect(hasAnyInput, query, inputFocused, pendingScrollToEnd, scrollState.maxValue) {
        when {
            !hasAnyInput -> {
                pendingScrollToEnd = false
                if (scrollState.value != 0) scrollState.scrollTo(0)
            }
            pendingScrollToEnd || (inputFocused && query.isNotEmpty()) -> {
                if (scrollState.maxValue > 0) {
                    scrollState.animateScrollTo(scrollState.maxValue)
                    pendingScrollToEnd = false
                }
            }
        }
    }

    val placeholderText =
        when {
            !searchType.supportsTags -> stringResource(R.string.search_user_hint)
            visibleTags.isNotEmpty() -> stringResource(R.string.search_combo_more_hint)
            else -> stringResource(R.string.search_combo_hint)
        }

    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectButton(
                value = searchType,
                options = searchOptions,
                onValueChange = onSearchTypeChange,
            )

            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val viewportWidth = maxWidth
                val emptyAreaInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .horizontalScroll(scrollState)
                            .clickable(
                                interactionSource = emptyAreaInteraction,
                                indication = null,
                            ) {
                                focusRequester.requestFocus()
                            }
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    visibleTags.forEach { tagId ->
                        val label =
                            remember(tagId, locales, dictionaryVersion) {
                                tagI18NResolver.displayName(tagId, locales)
                            }
                        InlineTagTokenChip(
                            label = label,
                            onRemove = { onRemoveTag(tagId) },
                        )
                    }

                    // 有标签时收紧输入框最小宽度，避免无意义的空白撑大横向滚程。
                    val fieldMinWidth = if (visibleTags.isEmpty()) viewportWidth else 64.dp
                    Box(
                        modifier = Modifier.widthIn(min = fieldMinWidth),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = placeholderText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = viewportWidth),
                            )
                        }
                        BasicTextField(
                            value = resolvedFieldValue,
                            onValueChange = { updated ->
                                val textChanged = updated.text != resolvedFieldValue.text
                                textFieldValue = updated
                                if (textChanged) {
                                    onQueryChange(updated.text)
                                }
                            },
                            singleLine = true,
                            textStyle =
                                MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                            modifier =
                                Modifier.widthIn(min = fieldMinWidth)
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { focusState -> onFocusChange(focusState.isFocused) }
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (
                                            keyEvent.type == KeyEventType.KeyDown &&
                                                keyEvent.key == Key.Backspace &&
                                                query.isEmpty() &&
                                                visibleTags.isNotEmpty()
                                        ) {
                                            onRemoveLastTag()
                                            true
                                        } else {
                                            false
                                        }
                                    },
                        )
                    }
                }
            }

            if (hasAnyInput) {
                IconButton(onClick = onClearAll, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.search_clear_input),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(onClick = onSearch, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.search),
                )
            }
        }
    }
}

@Composable
private fun InlineTagTokenChip(
    label: String,
    onRemove: () -> Unit,
) {
    // 使用普通 Surface 而非 clickable Surface，避免 48dp 最小触控框把单行搜索栏撑高。
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "#$label",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
            Box(
                modifier =
                    Modifier.size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.search_remove_tag_chip),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * 搜索框下方的轻量选项栏：采用与全站一致的无边框柔和 tonal 胶囊，
 * 左侧放置日期范围与精确匹配开关，右侧居右放置 `?` 说明图标按钮。
 */
@Composable
internal fun SearchFilterToolbar(
    dateRange: SearchDateRange,
    exactMatch: Boolean,
    exactMatchEnabled: Boolean,
    onOpenDatePicker: () -> Unit,
    onClearDateRange: () -> Unit,
    onToggleExactMatch: () -> Unit,
    onOpenExactMatchHelp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasDate = !dateRange.isEmpty
    val dateLabel = formatSearchDateChipLabel(dateRange)
    val toolbarScrollState = rememberScrollState()

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧胶囊支持在窄屏或大字号下横向滚动，保证右侧 `?` 按钮始终固定不被挤出屏幕。
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(toolbarScrollState),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                tonalElevation = if (hasDate) 0.dp else 3.dp,
                color =
                    if (hasDate) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface,
                contentColor =
                    if (hasDate) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier =
                            Modifier.clickable(onClick = onOpenDatePicker)
                                .padding(
                                    start = 12.dp,
                                    end = if (hasDate) 4.dp else 12.dp,
                                    top = 6.dp,
                                    bottom = 6.dp,
                                ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                    if (hasDate) {
                        Box(
                            modifier =
                                Modifier.clickable(onClick = onClearDateRange)
                                    .padding(start = 2.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.search_date_clear),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            val exactActive = exactMatch && exactMatchEnabled
            Surface(
                shape = CircleShape,
                tonalElevation = if (exactActive || !exactMatchEnabled) 0.dp else 3.dp,
                color =
                    when {
                        !exactMatchEnabled ->
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        exactActive -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    },
                contentColor =
                    when {
                        !exactMatchEnabled ->
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        exactActive -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
            ) {
                Row(
                    modifier =
                        Modifier.clickable(enabled = exactMatchEnabled, onClick = onToggleExactMatch)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (exactActive) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.search_exact_match),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            tonalElevation = 3.dp,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Box(
                modifier = Modifier.size(28.dp).clickable(onClick = onOpenExactMatchHelp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.HelpOutline,
                    contentDescription = stringResource(R.string.search_exact_match_help_title),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 悬浮在结果列表顶部的候选标签菜单：与搜索栏同源的无边框圆角卡片，
 * 无生硬分割线与遮挡底栏，点击条目即可插入芯片并仅消费当前活跃词条。
 */
@Composable
internal fun SearchTagSuggestionMenu(
    activeToken: String,
    retainedPrefix: String,
    suggestions: List<Tag>,
    selectedTags: List<String>,
    remoteLoading: Boolean,
    tagI18NResolver: TagI18NResolver,
    locales: LocaleList,
    dictionaryVersion: Int,
    onSelectTag: (Tag) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text =
                        if (retainedPrefix.isNotEmpty()) {
                            stringResource(
                                R.string.search_tag_suggest_header_with_prefix,
                                activeToken,
                                retainedPrefix,
                            )
                        } else {
                            stringResource(R.string.search_tag_suggest_header, activeToken)
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (remoteLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                    )
                }
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.search_tag_suggest_collapse),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 264.dp),
                contentPadding = PaddingValues(horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items = suggestions, key = { it.id }) { tag ->
                    val selected = tag.id in selectedTags
                    val localizedName =
                        remember(tag.id, locales, dictionaryVersion) {
                            tagI18NResolver.displayName(tag, locales)
                        }
                    val showRawId = !localizedName.equals(tag.id, ignoreCase = true)

                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectTag(tag) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tag,
                            contentDescription = null,
                            tint =
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = localizedName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (tag.sensitive) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    ) {
                                        Text(
                                            text = "NSFW",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                            if (showRawId) {
                                Text(
                                    text = tag.id,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Icon(
                            imageVector = if (selected) Icons.Outlined.Check else Icons.Outlined.Add,
                            contentDescription =
                                stringResource(
                                    if (selected) R.string.search_tag_already_added
                                    else R.string.search_tag_insert_action
                                ),
                            tint =
                                if (selected) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 解释「精确匹配」开关用途与适用场景的说明弹窗。 */
@Composable
internal fun ExactMatchHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.search_exact_match_help_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.search_exact_match_help_summary),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.search_exact_match_help_on),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.search_exact_match_help_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.search_exact_match_help_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.confirm))
            }
        },
    )
}
