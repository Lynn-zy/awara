package me.rerere.awara.ui.component.iwara.param

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.ui.component.common.TwoStageBottomSheet
import me.rerere.awara.ui.component.iwara.param.filter.DateFilter
import me.rerere.awara.ui.component.iwara.param.filter.RatingFilter
import me.rerere.awara.ui.component.iwara.param.filter.SelectedTagChipFlow
import me.rerere.awara.ui.component.iwara.param.filter.TagFilterSearchBar
import me.rerere.awara.ui.component.iwara.param.filter.rememberTagDisplayContext
import me.rerere.awara.ui.component.iwara.param.filter.rememberTagFilterSuggestionState
import me.rerere.awara.ui.component.iwara.param.filter.tagFilterSuggestionItems
import org.koin.compose.koinInject

/**
 * 底部栏排序与筛选组合按钮：点击筛选按钮打开本地草稿隔离的单页二段式筛选抽屉，
 * 仅在点击「确定」时通过 [onFiltersApply] 原子提交变更，关闭/取消不污染外层状态。
 *
 * @param modifier 外部布局修饰符
 * @param sort 当前排序参数值
 * @param onSortChange 切换排序回调
 * @param sortOptions 可选排序项列表
 * @param filterValues 当前已生效的筛选条件列表
 * @param onFiltersApply 确认应用新筛选条件列表回调
 * @param showRating 是否显示内容分级筛选区（作者页带 `user=` 查询时服务端忽略分级，可关闭）
 */
@Composable
fun FilterAndSort(
    modifier: Modifier = Modifier,
    sort: String?,
    onSortChange: (String) -> Unit,
    sortOptions: List<SortOption>,
    filterValues: List<FilterValue>,
    onFiltersApply: (List<FilterValue>) -> Unit,
    showRating: Boolean = true,
) {
    var showFilter by remember { mutableStateOf(false) }
    val visibleFilters =
        remember(filterValues, showRating) {
            if (showRating) filterValues else filterValues.filterNot { it.key == FilterKeys.RATING }
        }

    // 外层使用 Box 统一约束，防止抽屉弹窗泄漏到外部 Row 参与 item 测量导致间距抖动
    Box(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (sortOptions.isNotEmpty()) {
                SortButton(sort = sort, onSortChange = onSortChange, sortOptions = sortOptions)
            }
            Box {
                FilledTonalButton(onClick = { showFilter = true }) {
                    Icon(Icons.Outlined.FilterList, null)
                }

                if (visibleFilters.isNotEmpty()) {
                    Badge(
                        modifier = Modifier.align(Alignment.TopEnd),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Text(visibleFilters.size.toString())
                    }
                }
            }
        }

        if (showFilter) {
            MediaFilterSheet(
                initialFilters = visibleFilters,
                showRating = showRating,
                onApply = onFiltersApply,
                onDismissRequest = { showFilter = false },
            )
        }
    }
}

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalComposeUiApi::class,
)
@Composable
private fun MediaFilterSheet(
    initialFilters: List<FilterValue>,
    showRating: Boolean,
    onApply: (List<FilterValue>) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val displayContext = rememberTagDisplayContext()
    val mediaRepo = koinInject<MediaRepo>()
    val configuration = LocalConfiguration.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val halfContentHeight =
        remember(configuration.screenHeightDp) {
            (configuration.screenHeightDp * 0.58f).coerceIn(360f, 520f).dp
        }
    val listState = rememberLazyListState()

    // 抽屉内维护独立草稿，未点击确定前不写回外层状态，避免取消退出后脏写角标或静默带入翻页。
    val draftFilters = remember { mutableStateListOf<FilterValue>().apply { addAll(initialFilters) } }
    val currentTags by remember {
        derivedStateOf { draftFilters.filter { it.key == FilterKeys.TAGS } }
    }
    val selectedTagIds by remember {
        derivedStateOf { currentTags.mapTo(HashSet(currentTags.size)) { it.value } }
    }
    val activeDateValue by remember {
        derivedStateOf { draftFilters.firstOrNull { it.key == FilterKeys.DATE }?.value }
    }

    var tagQuery by remember { mutableStateOf("") }
    val suggestionState =
        rememberTagFilterSuggestionState(
            query = tagQuery,
            displayContext = displayContext,
            mediaRepo = mediaRepo,
        )

    val addDraftFilter: (FilterValue) -> Unit = { filterValue ->
        draftFilters.addNormalizedFilter(filterValue)
    }
    val removeDraftFilter: (FilterValue) -> Unit = { filterValue ->
        draftFilters.removeAll { it == filterValue }
    }

    TwoStageBottomSheet(
        halfContentHeight = halfContentHeight,
        isListAtTop = {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        },
        onDismissRequest = onDismissRequest,
    ) { sheetScope ->
        val tagSectionItemIndex = if (showRating) 2 else 1
        // 监听非空关键词每次变化，确保用户从全屏拉回半屏后继续改词也能重新平滑展开。
        LaunchedEffect(suggestionState.trimmedQuery, tagSectionItemIndex) {
            if (suggestionState.trimmedQuery.isNotEmpty()) {
                sheetScope.expandToFull()
                listState.animateScrollToItem(index = tagSectionItemIndex)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            MediaFilterSheetHeader(
                activeFilterCount = draftFilters.size,
                onClose = {
                    keyboardController?.hide()
                    sheetScope.dismiss()
                },
            )
            Divider(color = MaterialTheme.colorScheme.outlineVariant)

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).then(sheetScope.listContainerModifier)
            ) {
                // 关闭透明窗口内易触发背景镂空的原生 EdgeEffect，由外层独立拉伸修饰符承接触底弹性动效。
                CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                    LazyColumn(
                        state = listState,
                        modifier =
                            Modifier.fillMaxSize().then(sheetScope.listContentStretchModifier),
                        userScrollEnabled = sheetScope.listScrollEnabled,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (showRating) {
                            item(key = "section_rating") {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FilterSectionHeader(
                                        icon = Icons.Outlined.Shield,
                                        title = stringResource(R.string.rating),
                                    )
                                    RatingFilter(
                                        values = draftFilters,
                                        onValueAdd = addDraftFilter,
                                        onValueRemove = removeDraftFilter,
                                    )
                                }
                            }
                        }

                        item(key = "section_date") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterSectionHeader(
                                    icon = Icons.Outlined.CalendarMonth,
                                    title = stringResource(R.string.date),
                                    summary = activeDateValue,
                                )
                                DateFilter(
                                    values = draftFilters,
                                    onValueAdd = addDraftFilter,
                                    onValueRemove = removeDraftFilter,
                                )
                            }
                        }

                        item(key = "section_tags") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FilterSectionHeader(
                                    icon = Icons.Outlined.Tag,
                                    title =
                                        if (currentTags.isNotEmpty()) {
                                            "${stringResource(R.string.tag)} (${currentTags.size})"
                                        } else {
                                            stringResource(R.string.tag)
                                        },
                                )
                                TagFilterSearchBar(
                                    query = tagQuery,
                                    loading = suggestionState.remoteLoading,
                                    onQueryChange = { tagQuery = it },
                                    onClearQuery = { tagQuery = "" },
                                    onDone = { keyboardController?.hide() },
                                )
                                if (currentTags.isNotEmpty()) {
                                    SelectedTagChipFlow(
                                        selectedTags = currentTags,
                                        displayContext = displayContext,
                                        onRemove = removeDraftFilter,
                                    )
                                }
                            }
                        }

                        tagFilterSuggestionItems(
                            suggestionState = suggestionState,
                            selectedTagIds = selectedTagIds,
                            displayContext = displayContext,
                            onToggleTag = { tagId, currentlySelected ->
                                val target = FilterValue(FilterKeys.TAGS, tagId)
                                if (currentlySelected) removeDraftFilter(target)
                                else addDraftFilter(target)
                            },
                        )
                    }
                }
            }

            Divider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FilledTonalButton(
                    onClick = {
                        draftFilters.clear()
                        tagQuery = ""
                    },
                    enabled = draftFilters.isNotEmpty() || tagQuery.isNotEmpty(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ClearAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(stringResource(R.string.filter_clear))
                    }
                }

                Button(
                    onClick = {
                        keyboardController?.hide()
                        onApply(draftFilters.toList())
                        sheetScope.dismiss()
                    },
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(id = R.string.confirm))
                }
            }
        }
    }
}

@Composable
private fun MediaFilterSheetHeader(
    activeFilterCount: Int,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.filter_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text =
                    if (activeFilterCount > 0) {
                        stringResource(R.string.filter_sheet_subtitle_count, activeFilterCount)
                    } else {
                        stringResource(R.string.filter_sheet_subtitle_empty)
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.filter_close),
            )
        }
    }
}

@Composable
private fun FilterSectionHeader(
    icon: ImageVector,
    title: String,
    summary: String? = null,
) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
            )
        }
        if (!summary.isNullOrBlank()) {
            Text(
                text = summary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
