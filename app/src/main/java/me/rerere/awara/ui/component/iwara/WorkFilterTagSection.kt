package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AnimatedFlow
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraSearchField
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceItem
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceList
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara

internal const val WORK_FILTER_TAG_TITLE_TEST_TAG = "work_filter_tag_title"
internal const val WORK_FILTER_PICKED_TAGS_TEST_TAG = "work_filter_picked_tags"
internal const val WORK_FILTER_TAG_INPUT_TEST_TAG = "work_filter_tag_input"
internal const val WORK_FILTER_TAG_RESULTS_TEST_TAG = "work_filter_tag_results"

/** 可视区比这还矮时（多半是横屏加键盘），搜索框和候选之间收紧一点。 */
private val COMPACT_VIEWPORT_HEIGHT = 220.dp

/**
 * 筛选抽屉的标签区：标题、已选标签、搜索框和候选列表。
 *
 * @param onToggleTag 点候选或已选标签时调用，参数是标签 ID
 * @param viewportHeight 抽屉内容的可视高度
 * @param keyboardProgress 见 [TagSectionStack]
 * @param alignment 记录本区各部分的位置和焦点，键盘弹出时据此对齐
 */
@Composable
internal fun TagSearchSection(
    selectedTags: List<String>,
    onToggleTag: (String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    suggestionState: WorkTagSuggestionState,
    tagSource: WorkFilterTagSource,
    viewportHeight: Dp,
    keyboardProgress: Float,
    alignment: TagSectionAlignment,
    candidateScrollState: ScrollState,
    pageEdge: Dp,
    modifier: Modifier = Modifier,
) {
    val locales = LocalConfiguration.current.locales
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val selectedTagSet = remember(selectedTags) { selectedTags.toHashSet() }
    val pickedScrollState = rememberScrollState()
    val imeVisible = keyboardProgress > 0f
    var lastPickedCount by remember { mutableIntStateOf(selectedTags.size) }

    // 软键盘弹出期间连续新增已选标签导致超出两行上限时，自动滚到底部露出刚选中的新标签
    LaunchedEffect(selectedTags.size, imeVisible) {
        val grew = selectedTags.size > lastPickedCount
        lastPickedCount = selectedTags.size
        if (imeVisible && grew) {
            // 行数是慢慢撑开的，跟到底为止
            snapshotFlow { pickedScrollState.maxValue }.collect { pickedScrollState.scrollTo(it) }
        }
    }

    TagSectionStack(
        viewportHeight = viewportHeight,
        keyboardProgress = keyboardProgress,
        modifier = modifier.onGloballyPositioned(alignment::onSectionPlaced),
        heading = {
            FilterSectionHeader(
                text = stringResource(R.string.filter_tags_section),
                pageEdge = pageEdge,
                modifier = Modifier.testTag(WORK_FILTER_TAG_TITLE_TEST_TAG),
            )

            AnimatedFlow(
                items = selectedTags,
                horizontalSpacing = 8.dp,
                verticalSpacing = 2.dp,
                bottomSpacing = 8.dp,
                modifier =
                    Modifier.fillMaxWidth()
                        .testTag(WORK_FILTER_PICKED_TAGS_TEST_TAG)
                        .then(
                            if (imeVisible) {
                                Modifier.shrinksTo(
                                        pickedTagsMaxHeight(viewportHeight),
                                        keyboardProgress,
                                    )
                                    .verticalScroll(pickedScrollState)
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = pageEdge),
            ) { tagId ->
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
        },
        searchBox = {
            val isCompact = imeVisible && viewportHeight < COMPACT_VIEWPORT_HEIGHT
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
                        .padding(
                            start = pageEdge,
                            end = pageEdge,
                            bottom = if (isCompact) 6.dp else 10.dp,
                        )
            ) {
                AwaraSearchField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = stringResource(R.string.filter_tag_search_hint),
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                    modifier =
                        Modifier.fillMaxWidth()
                            .testTag(WORK_FILTER_TAG_INPUT_TEST_TAG)
                            .onFocusChanged { alignment.onSearchFocusChanged(it.hasFocus) },
                )
            }
        },
        candidates = {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .testTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)
                        .then(
                            if (imeVisible) Modifier.verticalScroll(candidateScrollState)
                            else Modifier
                        )
            ) {
                TagCandidateContent(
                    suggestionState = suggestionState,
                    selectedTagSet = selectedTagSet,
                    tagSource = tagSource,
                    onToggleTag = onToggleTag,
                    pageEdge = pageEdge,
                )
            }
        },
    )
}

/** 内容比 [limit] 高时压到 [limit]，[progress] 走到一半就压一半，键盘弹出和收起时才不会突然矮一截。 */
private fun Modifier.shrinksTo(limit: Dp, progress: Float): Modifier =
    layout { measurable, constraints ->
        val natural = measurable.maxIntrinsicHeight(constraints.maxWidth)
        val height = lerp(natural, minOf(natural, limit.roundToPx()), progress)
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = height))
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }

/** 键盘弹出时已选标签最高多少，超出后在自己的区域里滚动。竖屏放得下两行，矮视口至少一行，都含下面留的 8dp。 */
private fun pickedTagsMaxHeight(viewportHeight: Dp): Dp =
    (viewportHeight * 0.35f).coerceIn(48.dp, 98.dp) + 8.dp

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
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = pageEdge + SECTION_TEXT_INDENT, vertical = 4.dp),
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
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = pageEdge + SECTION_TEXT_INDENT, vertical = 8.dp),
            )
        }
    }
}
