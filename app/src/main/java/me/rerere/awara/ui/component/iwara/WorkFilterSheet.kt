package me.rerere.awara.ui.component.iwara

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraCompactChoiceChip
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceItem
import me.rerere.awara.ui.component.awara.AwaraSheetChoiceList
import me.rerere.awara.ui.component.awara.AwaraSheetSectionTitle
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.component.awara.awaraHorizontalEdgeFade
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.WORK_FILTER_MIN_YEAR
import me.rerere.awara.ui.component.iwara.param.WorkDateFilter
import me.rerere.awara.ui.component.iwara.param.WorkFilterDraft
import me.rerere.awara.ui.component.iwara.param.WorkRatingFilter
import me.rerere.awara.ui.style.Awara

internal const val WORK_FILTER_BODY_TEST_TAG = "work_filter_body"
internal const val WORK_FILTER_YEAR_ROW_TEST_TAG = "work_filter_year_row"
internal const val WORK_FILTER_TAG_TITLE_TEST_TAG = "work_filter_tag_title"
internal const val WORK_FILTER_PICKED_TAGS_TEST_TAG = "work_filter_picked_tags"
internal const val WORK_FILTER_TAG_INPUT_TEST_TAG = "work_filter_tag_input"
internal const val WORK_FILTER_TAG_RESULTS_TEST_TAG = "work_filter_tag_results"

private val YEAR_EDGE_FADE_WIDTH = 20.dp
// 完整容纳两行 48dp 已选芯片 + 2dp 行间距，避免第 2 行被底部裁切
private val PICKED_TAGS_MAX_HEIGHT_WITH_IME = 100.dp
private val TAG_CANDIDATE_COMPACT_MIN_HEIGHT = 56.dp
private val TAG_CANDIDATE_FALLBACK_MAX_HEIGHT = 220.dp
private val TAG_BLOCK_BOTTOM_PADDING = 12.dp

/**
 * 作品筛选抽屉：发现页与作者主页共用，涵盖评级（作者页不显示）、年份（2014 至今年）、
 * 月份（选年后再展开，未来月份禁用）与多语言标签实时搜索。
 *
 * 抽屉内维护独立草稿：点「确认」才调用 [onApply] 生效，直接关掉抽屉保留原条件，「清空」仅重置草稿。
 * 软键盘弹出时，标签标题、已选标签、搜索框与候选列表整体保持可见，候选列表按剩余高度限高并独立滚动。
 *
 * @param visible 是否显示抽屉
 * @param initialFilters 当前已生效的筛选条件列表
 * @param showRating 是否显示评级一节（发现页为 true，作者主页为 false）
 * @param onApply 点击「确认」时提交归一化后的新筛选列表
 * @param onDismissRequest 关闭抽屉回调
 * @param today 当前日期基准，用于限定年份上限与未来月份禁用态（默认取系统当天，测试可注入固定日期）
 * @param tagSource 可选标签多语言检索源；传 null 时自动通过 Koin 注入默认实现
 */
@Composable
fun WorkFilterSheet(
    visible: Boolean,
    initialFilters: List<FilterValue>,
    showRating: Boolean,
    onApply: (List<FilterValue>) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = remember { LocalDate.now() },
    tagSource: WorkFilterTagSource? = null,
) {
    val years = remember(today.year) { (today.year downTo WORK_FILTER_MIN_YEAR).toList() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var wasVisible by remember { mutableStateOf(false) }
    var openSession by remember { mutableIntStateOf(0) }
    var draft by remember {
        mutableStateOf(WorkFilterDraft.fromFilterValues(initialFilters, showRating))
    }
    var tagQuery by remember { mutableStateOf("") }
    // 仅在由隐藏转为显示的边沿重建草稿，既保证每次打开与外部同步，又避免退场动画闪回旧态
    if (visible && !wasVisible) {
        draft = WorkFilterDraft.fromFilterValues(initialFilters, showRating)
        tagQuery = ""
        openSession++
    }
    wasVisible = visible

    val yearRowState = rememberLazyListState()
    val outerScrollState = rememberScrollState()
    val candidateScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    AwaraBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = stringResource(R.string.filter_sheet_title),
        scrollable = false,
        footer = {
            AwaraButton(
                text = stringResource(R.string.filter_clear),
                onClick = {
                    draft = WorkFilterDraft()
                    tagQuery = ""
                    scope.launch { yearRowState.scrollToItem(0) }
                },
                variant = AwaraButtonVariant.Subtle,
                size = AwaraButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
            AwaraButton(
                text = stringResource(R.string.confirm),
                onClick = {
                    // 点确认关闭抽屉时同步收起软键盘，与抽屉退场同帧开始
                    keyboardController?.hide()
                    onApply(draft.toFilterValues(showRating))
                    onDismissRequest()
                },
                variant = AwaraButtonVariant.Primary,
                size = AwaraButtonSize.Large,
                modifier = Modifier.weight(2f),
            )
        },
    ) {
        // 抽屉真正挂载时才解析默认 Koin 数据源，避免页面未打开抽屉时无谓注入或阻塞纯组件预览
        val resolvedTagSource = tagSource ?: rememberDefaultWorkFilterTagSource()
        WorkFilterSheetBody(
            draft = draft,
            updateDraft = { transform -> draft = draft.transform() },
            showRating = showRating,
            years = years,
            today = today,
            openSession = openSession,
            yearRowState = yearRowState,
            outerScrollState = outerScrollState,
            candidateScrollState = candidateScrollState,
            tagQuery = tagQuery,
            onTagQueryChange = { tagQuery = it },
            tagSource = resolvedTagSource,
        )
    }
}

@Composable
private fun WorkFilterSheetBody(
    draft: WorkFilterDraft,
    updateDraft: (WorkFilterDraft.() -> WorkFilterDraft) -> Unit,
    showRating: Boolean,
    years: List<Int>,
    today: LocalDate,
    openSession: Int,
    yearRowState: LazyListState,
    outerScrollState: ScrollState,
    candidateScrollState: ScrollState,
    tagQuery: String,
    onTagQueryChange: (String) -> Unit,
    tagSource: WorkFilterTagSource,
) {
    val density = LocalDensity.current
    val spacing = Awara.spacing
    val suggestionState = rememberWorkTagSuggestionState(query = tagQuery, tagSource = tagSource)

    // 打开抽屉时复位滚动到顶部，并将已选年份滚到可见行正中（扣除起止内边距）
    LaunchedEffect(openSession, years) {
        if (openSession == 0) return@LaunchedEffect
        outerScrollState.scrollTo(0)
        candidateScrollState.scrollTo(0)
        val targetYear = draft.date?.year
        val targetIndex =
            targetYear?.let { year ->
                val index = years.indexOf(year)
                if (index >= 0) index + 1 else 0
            } ?: 0
        snapshotFlow { yearRowState.layoutInfo.viewportSize.width }.first { it > 0 }
        yearRowState.scrollToItem(targetIndex)
        if (targetIndex > 0) {
            withFrameNanos {}
            val layoutInfo = yearRowState.layoutInfo
            val usableWidth =
                (layoutInfo.viewportSize.width -
                        layoutInfo.beforeContentPadding -
                        layoutInfo.afterContentPadding)
                    .coerceAtLeast(0)
            val itemWidth =
                layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }?.size
            if (itemWidth != null && itemWidth < usableWidth) {
                val centerOffset = -((usableWidth - itemWidth) / 2)
                yearRowState.scrollToItem(targetIndex, centerOffset)
            }
        }
    }

    // 切换搜索关键词时把候选列表滚回顶部，避免停留在上一次滚动位置
    LaunchedEffect(suggestionState.trimmedQuery) { candidateScrollState.scrollTo(0) }

    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    var isTagSearchFocused by remember { mutableStateOf(false) }
    var tagSectionTopPx by remember { mutableIntStateOf(0) }
    val latestTagSectionTopPx by rememberUpdatedState(tagSectionTopPx)
    var tagHeaderHeightPx by remember { mutableIntStateOf(0) }
    var tagBlockHeightPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().testTag(WORK_FILTER_BODY_TEST_TAG)) {
        val bodyViewportHeight = maxHeight
        val hasBoundedBodyHeight =
            bodyViewportHeight != Dp.Unspecified && bodyViewportHeight < Dp.Infinity
        val bodyViewportHeightPx =
            if (hasBoundedBodyHeight) with(density) { bodyViewportHeight.roundToPx() } else 0

        // 不把 tagSectionTopPx 放入 key：用户键盘开着往上滑去点年份展开月份时，不会因为上方高度变化被强行拽回标签区
        LaunchedEffect(
            imeVisible,
            isTagSearchFocused,
            tagBlockHeightPx,
            bodyViewportHeightPx,
        ) {
            if (!imeVisible || !isTagSearchFocused || bodyViewportHeightPx <= 0) return@LaunchedEffect
            val sectionTop = latestTagSectionTopPx
            val desiredScroll =
                (sectionTop + tagBlockHeightPx - bodyViewportHeightPx).coerceIn(0, sectionTop)
            if (outerScrollState.value < desiredScroll) {
                outerScrollState.scrollTo(desiredScroll)
            } else if (outerScrollState.value > sectionTop) {
                outerScrollState.scrollTo(sectionTop)
            }
        }

        val candidateMaxHeight: Dp? =
            if (imeVisible) {
                val headerHeightDp = with(density) { tagHeaderHeightPx.toDp() }
                if (hasBoundedBodyHeight) {
                    val minPanelHeight =
                        minOf(
                            TAG_CANDIDATE_COMPACT_MIN_HEIGHT,
                            (bodyViewportHeight * 0.35f).coerceAtLeast(48.dp),
                        )
                    (bodyViewportHeight - headerHeightDp - TAG_BLOCK_BOTTOM_PADDING)
                        .coerceAtLeast(minPanelHeight)
                } else {
                    TAG_CANDIDATE_FALLBACK_MAX_HEIGHT
                }
            } else {
                null
            }

        Column(modifier = Modifier.fillMaxWidth().verticalScroll(outerScrollState)) {
            if (showRating) {
                RatingSection(
                    rating = draft.rating,
                    onRatingChange = { next -> updateDraft { copy(rating = next) } },
                    pageEdge = spacing.pageEdge,
                )
            }

            YearAndMonthSection(
                date = draft.date,
                years = years,
                today = today,
                yearRowState = yearRowState,
                onDateChange = { next -> updateDraft { copy(date = next) } },
                pageEdge = spacing.pageEdge,
            )

            TagSearchSection(
                selectedTags = draft.tags,
                onToggleTag = { tagId ->
                    updateDraft {
                        val nextTags =
                            if (tagId in tags) tags.filterNot { it == tagId } else tags + tagId
                        copy(tags = nextTags)
                    }
                },
                query = tagQuery,
                onQueryChange = onTagQueryChange,
                suggestionState = suggestionState,
                tagSource = tagSource,
                imeVisible = imeVisible,
                candidateMaxHeight = candidateMaxHeight,
                candidateScrollState = candidateScrollState,
                onFocusChanged = { isTagSearchFocused = it },
                onHeaderHeightMeasured = { tagHeaderHeightPx = it },
                pageEdge = spacing.pageEdge,
                modifier =
                    Modifier.fillMaxWidth().onGloballyPositioned { coordinates ->
                        tagSectionTopPx = coordinates.positionInParent().y.roundToInt()
                        tagBlockHeightPx = coordinates.size.height
                    },
            )
        }
    }
}

@Composable
private fun FilterSectionHeader(
    text: String,
    pageEdge: Dp,
    modifier: Modifier = Modifier,
) {
    AwaraSheetSectionTitle(
        text = text,
        modifier = modifier.padding(start = pageEdge, end = pageEdge, top = 4.dp, bottom = 6.dp),
    )
}

@Composable
private fun RatingSection(
    rating: WorkRatingFilter,
    onRatingChange: (WorkRatingFilter) -> Unit,
    pageEdge: Dp,
) {
    val ratingOptions =
        listOf(
            stringResource(R.string.filter_rating_all),
            stringResource(R.string.rating_general),
            stringResource(R.string.rating_ecchi),
        )
    FilterSectionHeader(text = stringResource(R.string.rating), pageEdge = pageEdge)
    AwaraSegmentedControl(
        options = ratingOptions,
        selectedIndex = rating.ordinal,
        onSelect = { index -> onRatingChange(WorkRatingFilter.entries[index]) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = pageEdge),
    )
    Spacer(modifier = Modifier.height(10.dp))
}

@Composable
private fun YearAndMonthSection(
    date: WorkDateFilter?,
    years: List<Int>,
    today: LocalDate,
    yearRowState: LazyListState,
    onDateChange: (WorkDateFilter?) -> Unit,
    pageEdge: Dp,
) {
    val reduced = Awara.motion.reduced
    val layoutSpec = Awara.motion.layout.spec<IntSize>()
    val fadeSpec = Awara.motion.fade.spec<Float>()

    FilterSectionHeader(text = stringResource(R.string.filter_year_section), pageEdge = pageEdge)

    LazyRow(
        state = yearRowState,
        modifier =
            Modifier.fillMaxWidth()
                .testTag(WORK_FILTER_YEAR_ROW_TEST_TAG)
                .awaraHorizontalEdgeFade(yearRowState, YEAR_EDGE_FADE_WIDTH),
        contentPadding = PaddingValues(horizontal = pageEdge),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "year_any") {
            AwaraFilterChip(
                label = stringResource(R.string.filter_year_any),
                selected = date == null,
                onClick = { onDateChange(null) },
            )
        }
        items(items = years, key = { it }) { year ->
            val selected = date?.year == year
            AwaraFilterChip(
                label = stringResource(R.string.filter_year_item, year),
                selected = selected,
                onClick = {
                    // 再点一次已选年份即取消年份筛选
                    onDateChange(if (selected) null else WorkDateFilter(year = year, month = null))
                },
            )
        }
    }

    // 同时缓存最近展开的年份与月份，收起动画期间维持原高亮不闪灭，同时禁用点击防止误触复活
    var lastExpandedDate by remember { mutableStateOf(date) }
    if (date != null) {
        lastExpandedDate = date
    }
    val displayDate = date ?: lastExpandedDate
    val monthNames = stringArrayResource(R.array.filter_month_names)

    AnimatedVisibility(
        visible = date != null,
        enter =
            if (reduced) fadeIn(fadeSpec)
            else expandVertically(animationSpec = layoutSpec, expandFrom = Alignment.Top) +
                fadeIn(fadeSpec),
        exit =
            if (reduced) fadeOut(fadeSpec)
            else shrinkVertically(animationSpec = layoutSpec, shrinkTowards = Alignment.Top) +
                fadeOut(fadeSpec),
    ) {
        if (displayDate != null) {
            val displayYear = displayDate.year
            val interactive = date != null
            Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                FilterSectionHeader(
                    text = stringResource(R.string.filter_date_month_section, displayYear),
                    pageEdge = pageEdge,
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = pageEdge),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf(1..6, 7..12).forEach { range ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            range.forEach { month ->
                                val isFuture =
                                    displayYear > today.year ||
                                        (displayYear == today.year && month > today.monthValue)
                                val selected = displayDate.month == month
                                AwaraCompactChoiceChip(
                                    label = monthNames[month - 1],
                                    selected = selected,
                                    enabled = interactive && !isFuture,
                                    onClick = {
                                        if (date == null) return@AwaraCompactChoiceChip
                                        // 再点一次已选月份只取消月份，保留已选年份
                                        val nextMonth = if (selected) null else month
                                        onDateChange(
                                            WorkDateFilter(year = displayYear, month = nextMonth)
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagSearchSection(
    selectedTags: List<String>,
    onToggleTag: (String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    suggestionState: WorkTagSuggestionState,
    tagSource: WorkFilterTagSource,
    imeVisible: Boolean,
    candidateMaxHeight: Dp?,
    candidateScrollState: ScrollState,
    onFocusChanged: (Boolean) -> Unit,
    onHeaderHeightMeasured: (Int) -> Unit,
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

    Column(modifier = modifier) {
        // 头部整体量高（标签标题 + 已选标签 + 搜索框），供软键盘弹出时计算候选列表可用剩余高度
        Column(
            modifier =
                Modifier.fillMaxWidth().onSizeChanged { size ->
                    onHeaderHeightMeasured(size.height)
                }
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
                                    Modifier.heightIn(max = PICKED_TAGS_MAX_HEIGHT_WITH_IME)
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
                        .padding(start = pageEdge, end = pageEdge, bottom = 10.dp)
                        .testTag(WORK_FILTER_TAG_INPUT_TEST_TAG)
                        .onFocusChanged { onFocusChanged(it.hasFocus) },
            )
        }

        val resultsModifier =
            Modifier.fillMaxWidth()
                .testTag(WORK_FILTER_TAG_RESULTS_TEST_TAG)
                .then(
                    if (candidateMaxHeight != null) {
                        Modifier.heightIn(max = candidateMaxHeight)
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
        Spacer(modifier = Modifier.height(TAG_BLOCK_BOTTOM_PADDING))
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
