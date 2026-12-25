package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceItem
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceList
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.style.Awara

internal const val WORK_FILTER_TAG_TITLE_TEST_TAG = "work_filter_tag_title"
internal const val WORK_FILTER_PICKED_TAGS_TEST_TAG = "work_filter_picked_tags"
internal const val WORK_FILTER_TAG_INPUT_TEST_TAG = "work_filter_tag_input"
internal const val WORK_FILTER_TAG_RESULTS_TEST_TAG = "work_filter_tag_results"

/**
 * 筛选抽屉的标签区：标题、已选标签、搜索框和候选列表。
 *
 * @param onToggleTag 点候选或已选标签时调用，参数是标签 ID
 * @param imeVisible 软键盘是否弹出
 * @param alignment 记录本区各部分的位置和焦点，键盘弹出时据此对齐
 * @param layout 键盘弹出时各部分能占的高度
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagSearchSection(
    selectedTags: List<String>,
    onToggleTag: (String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    suggestionState: WorkTagSuggestionState,
    tagSource: WorkFilterTagSource,
    imeVisible: Boolean,
    alignment: TagSectionAlignment,
    layout: TagSectionLayout,
    candidateScrollState: ScrollState,
    pageEdge: Dp,
    modifier: Modifier = Modifier,
) {
    val locales = LocalConfiguration.current.locales
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val selectedTagSet = remember(selectedTags) { selectedTags.toHashSet() }
    val pickedScrollState = rememberScrollState()
    var lastPickedCount by remember { mutableIntStateOf(selectedTags.size) }

    // 软键盘弹出期间连续新增已选标签导致超出两行上限时，自动滚到底部露出刚选中的新标签
    LaunchedEffect(selectedTags.size, imeVisible) {
        val grew = selectedTags.size > lastPickedCount
        lastPickedCount = selectedTags.size
        if (imeVisible && grew) {
            withFrameNanos {}
            pickedScrollState.scrollTo(pickedScrollState.maxValue)
        }
    }

    Column(modifier = modifier.onGloballyPositioned(alignment::onSectionPlaced)) {
        // 头部整体量高（标签标题 + 已选标签 + 搜索框），供软键盘弹出时计算候选列表可用剩余高度
        Column(
            modifier =
                Modifier.fillMaxWidth().onSizeChanged { alignment.headerHeightPx = it.height }
        ) {
            FilterSectionHeader(
                text = stringResource(R.string.filter_tags_section),
                pageEdge = pageEdge,
                modifier = Modifier.testTag(WORK_FILTER_TAG_TITLE_TEST_TAG),
            )

            if (selectedTags.isNotEmpty()) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .testTag(WORK_FILTER_PICKED_TAGS_TEST_TAG)
                            .then(
                                if (imeVisible) {
                                    Modifier.heightIn(max = layout.pickedTagsMaxHeight)
                                        .verticalScroll(pickedScrollState)
                                } else {
                                    Modifier
                                }
                            )
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = pageEdge),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        selectedTags.forEach { tagId ->
                            val label =
                                remember(tagId, locales, tagSource, tagSource.version) {
                                    tagSource.displayName(tagId, locales)
                                }
                            AwaraFilterChip(
                                label = label,
                                selected = true,
                                onClick = { onToggleTag(tagId) },
                                trailingIcon = Awara.icons.close,
                                role = Role.Button,
                                contentDescription =
                                    stringResource(R.string.filter_remove_tag_accessibility, label),
                            )
                        }
                    }
                }
            }

            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .onGloballyPositioned(alignment::onSearchBoxPlaced)
                        // 用户滚走但输入框未失焦时，轻点搜索框也能恢复对齐；不消费事件且忽略拖动
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var maxTravel = 0f
                                do {
                                    val event = awaitPointerEvent()
                                    event.changes
                                        .firstOrNull { it.id == down.id }
                                        ?.let { change ->
                                            val distance =
                                                (change.position - down.position).getDistance()
                                            if (distance > maxTravel) maxTravel = distance
                                        }
                                } while (event.changes.any { it.pressed })
                                if (maxTravel <= viewConfiguration.touchSlop) {
                                    alignment.resume()
                                }
                            }
                        }
                        .padding(start = pageEdge, end = pageEdge, bottom = layout.inputBottomPadding)
            ) {
                AwaraTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = stringResource(R.string.filter_tag_search_hint),
                    leadingIcon = Awara.icons.search,
                    showClearButton = true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions =
                        KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            }
                        ),
                    modifier =
                        Modifier.fillMaxWidth()
                            .testTag(WORK_FILTER_TAG_INPUT_TEST_TAG)
                            .onFocusChanged { alignment.onSearchFocusChanged(it.hasFocus) },
                )
            }
        }

        val resultsModifier =
            Modifier.fillMaxWidth()
                .testTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)
                .then(
                    if (layout.candidateMaxHeight != null) {
                        Modifier.heightIn(max = layout.candidateMaxHeight)
                            .verticalScroll(candidateScrollState)
                    } else {
                        Modifier
                    }
                )

        Box(modifier = resultsModifier) {
            TagCandidateContent(
                suggestionState = suggestionState,
                selectedTagSet = selectedTagSet,
                tagSource = tagSource,
                onToggleTag = onToggleTag,
                pageEdge = pageEdge,
            )
        }
        Spacer(modifier = Modifier.height(layout.blockBottomPadding))
    }
}

@Composable
private fun TagCandidateContent(
    suggestionState: WorkTagSuggestionState,
    selectedTagSet: Set<String>,
    tagSource: WorkFilterTagSource,
    onToggleTag: (String) -> Unit,
    pageEdge: Dp,
) {
    val colors = Awara.colors
    val locales = LocalConfiguration.current.locales
    when {
        suggestionState.trimmedQuery.isEmpty() -> {
            AwaraText(
                text = stringResource(R.string.filter_tag_empty_guide),
                style = Awara.typography.footnote,
                color = colors.labelSecondary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = pageEdge, vertical = 4.dp),
            )
        }

        suggestionState.suggestions.isNotEmpty() -> {
            val choiceItems =
                remember(
                    suggestionState.suggestions,
                    selectedTagSet,
                    locales,
                    tagSource,
                    tagSource.version,
                ) {
                    suggestionState.suggestions.map { tag ->
                        val localizedName = tagSource.displayName(tag.id, locales)
                        val showSubtitle =
                            !tag.id.equals(localizedName, ignoreCase = true) &&
                                !tag.id.replace('_', ' ').equals(localizedName, ignoreCase = true)
                        AwaraSheetChoiceItem(
                            key = tag.id,
                            title = localizedName,
                            subtitle = tag.id.takeIf { showSubtitle },
                            selected = tag.id in selectedTagSet,
                        )
                    }
                }
            AwaraSheetChoiceList(items = choiceItems, onItemClick = onToggleTag)
        }

        suggestionState.remoteLoading -> {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AwaraLoadingIndicator(prominent = false)
            }
        }

        else -> {
            val emptyText =
                suggestionState.remoteError?.asString()
                    ?: stringResource(R.string.filter_tag_no_results)
            AwaraText(
                text = emptyText,
                style = Awara.typography.footnote,
                color = colors.labelSecondary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = pageEdge, vertical = 8.dp),
            )
        }
    }
}
