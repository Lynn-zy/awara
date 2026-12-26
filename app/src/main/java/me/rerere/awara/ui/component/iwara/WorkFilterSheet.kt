package me.rerere.awara.ui.component.iwara

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraCompactChoiceChip
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSheetSectionTitle
import me.rerere.awara.ui.component.awara.awaraHorizontalEdgeFade
import me.rerere.awara.ui.component.awara.performToggle
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.WORK_FILTER_MIN_YEAR
import me.rerere.awara.ui.component.iwara.param.WorkDateFilter
import me.rerere.awara.ui.component.iwara.param.WorkFilterDraft
import me.rerere.awara.ui.component.iwara.param.WorkRatingFilter
import me.rerere.awara.ui.style.Awara

internal const val WORK_FILTER_BODY_TEST_TAG = "work_filter_body"
internal const val WORK_FILTER_YEAR_ROW_TEST_TAG = "work_filter_year_row"

private val YEAR_EDGE_FADE_WIDTH = 20.dp

/** 小标题和说明文字比控件再往里缩这么多，左边和抽屉标题对齐。 */
internal val SECTION_TEXT_INDENT = 4.dp

/** 草稿按请求条件的写法存成一串「键、值」。 */
private val DraftSaver =
    listSaver<WorkFilterDraft, String>(
        save = { draft -> draft.toFilterValues().flatMap { listOf(it.key, it.value) } },
        restore = { saved ->
            WorkFilterDraft.fromFilterValues(
                saved.chunked(2) { (key, value) -> FilterValue(key, value) }
            )
        },
    )

/**
 * 作品筛选抽屉：发现页与作者主页共用，涵盖评级（作者页不显示）、年份（2014 至今年）、
 * 月份（选年后再展开，未来月份禁用）与多语言标签实时搜索。
 *
 * 抽屉内维护独立草稿：点「确认」才调用 [onApply] 生效，「清空」仅重置草稿。没点确认就关掉（往下划很容易误触）时，
 * 原条件不变，选到一半的内容留着，下次打开接着选；换了 [target]、外面的条件变了，或者已经清空，就从现在生效的条件重新开始。
 * 软键盘弹出时，竖屏保持标签标题、已选标签、搜索框与候选列表整体可见；横屏等矮视口放不下全部时，
 * 允许标题和已选标签滚出顶部，优先保住完整搜索框与搜索框下方的独立可滚动候选区。
 *
 * @param visible 是否显示抽屉
 * @param initialFilters 当前已生效的筛选条件列表
 * @param target 正在给第几个列表筛选。几个列表共用一个抽屉时传入，没确认的选择不会带到别的列表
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
    target: Int = 0,
    today: LocalDate = remember { LocalDate.now() },
    tagSource: WorkFilterTagSource? = null,
) {
    val years = remember(today.year) { (today.year downTo WORK_FILTER_MIN_YEAR).toList() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var wasVisible by remember { mutableStateOf(false) }
    var openSession by remember { mutableIntStateOf(0) }
    // 打开时才从生效的条件建草稿。去了别的页面再回来，没确认的选择也还在
    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(WorkFilterDraft()) }
    var draftBasis by rememberSaveable { mutableStateOf("") }
    var tagQuery by remember { mutableStateOf("") }
    // 只在打开的那一刻决定要不要重建草稿，退场动画期间内容不变
    if (visible && !wasVisible) {
        val basis = initialFilters.joinToString(prefix = "$target ") { "${it.key}=${it.value}" }
        if (draftBasis != basis || draft == WorkFilterDraft()) {
            draft = WorkFilterDraft.fromFilterValues(initialFilters, showRating)
            draftBasis = basis
        }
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
    val haptics = LocalHapticFeedback.current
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

    val keyboardProgress = keyboardProgress()
    val imeVisible = keyboardProgress > 0f
    val alignment = rememberTagSectionAlignment(outerScrollState, openSession, imeVisible)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().testTag(WORK_FILTER_BODY_TEST_TAG)) {
        val viewportHeight = maxHeight
        alignment.AlignEffect(viewportHeight, imeVisible)

        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .nestedScroll(alignment.userScrollDetector)
                    .verticalScroll(outerScrollState)
        ) {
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
                    alignment.resume()
                    haptics.performToggle(on = tagId !in draft.tags)
                    updateDraft {
                        val nextTags =
                            if (tagId in tags) tags.filterNot { it == tagId } else tags + tagId
                        copy(tags = nextTags)
                    }
                },
                query = tagQuery,
                onQueryChange = { next ->
                    alignment.resume()
                    onTagQueryChange(next)
                },
                suggestionState = suggestionState,
                tagSource = tagSource,
                viewportHeight = viewportHeight,
                keyboardProgress = keyboardProgress,
                alignment = alignment,
                candidateScrollState = candidateScrollState,
                pageEdge = spacing.pageEdge,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 软键盘弹出了多少：收起是 0，完全弹出是 1，弹出和收起途中跟着系统的动画走。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun keyboardProgress(): Float {
    val density = LocalDensity.current
    val from = WindowInsets.imeAnimationSource.getBottom(density)
    val to = WindowInsets.imeAnimationTarget.getBottom(density)
    val height = WindowInsets.ime.getBottom(density)
    return when {
        height == 0 -> 0f
        // 开着的键盘换高度，例如切到表情面板
        from > 0 && to > 0 -> 1f
        else -> (height.toFloat() / maxOf(from, to, height)).coerceAtMost(1f)
    }
}

/**
 * 筛选抽屉里每一节的标题，左边和抽屉标题对齐。
 *
 * @param pageEdge 抽屉里控件的左右边距
 */
@Composable
internal fun FilterSectionHeader(
    text: String,
    pageEdge: Dp,
    modifier: Modifier = Modifier,
) {
    AwaraSheetSectionTitle(
        text = text,
        modifier =
            modifier.padding(
                start = pageEdge + SECTION_TEXT_INDENT,
                end = pageEdge,
                top = 4.dp,
                bottom = 6.dp,
            ),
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
    val haptics = LocalHapticFeedback.current
    fun choose(next: WorkDateFilter?) {
        if (next != date) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onDateChange(next)
    }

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
                onClick = { choose(null) },
            )
        }
        items(items = years, key = { it }) { year ->
            val selected = date?.year == year
            AwaraFilterChip(
                label = stringResource(R.string.filter_year_item, year),
                selected = selected,
                onClick = {
                    // 再点一次已选年份即取消年份筛选
                    choose(if (selected) null else WorkDateFilter(year = year, month = null))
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
                                        choose(WorkDateFilter(year = displayYear, month = nextMonth))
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
