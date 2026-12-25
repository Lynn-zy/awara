package me.rerere.awara.ui.page.lab

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraFeedToolRow
import me.rerere.awara.ui.component.awara.AwaraFeedTopBar
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraJumpPageDialog
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPaginationBar
import me.rerere.awara.ui.component.awara.AwaraScrollToTopButton
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTitleTabs
import me.rerere.awara.ui.component.ext.plus
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.DefaultWorkSortItems
import me.rerere.awara.ui.component.iwara.WorkFilterSheet
import me.rerere.awara.ui.component.iwara.WorkSortMenu
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.workFilterCount
import me.rerere.awara.ui.component.iwara.resolveWorkSortItem
import me.rerere.awara.ui.style.Awara

internal const val DISCOVER_GALLERY_TOTAL_PAGES = 48

internal enum class DiscoverFloatingPreview {
    None,
    PaginationBar,
    ScrollToTop,
}

internal data class DiscoverFloatingPreviewState(
    val mode: DiscoverFloatingPreview,
    val onModeChange: (DiscoverFloatingPreview) -> Unit,
    val page: Int,
    val totalPages: Int,
    val loading: Boolean,
    val onTurnPage: (Int) -> Unit,
    val scrollTopVisible: Boolean,
    val onScrollTopVisibleChange: (Boolean) -> Unit,
)

/**
 * 实验室发现页控件展示区：核对标题标签、工具行（含 360dp 英/日文窄屏渐隐与禁用态）、页码条（含常驻转圈态）、回顶按钮与跳页弹窗。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscoverControlsShowcase(
    env: GalleryPreviewEnv,
    listState: LazyListState,
    contentPadding: PaddingValues,
    snackbarState: AwaraSnackbarState,
    floating: DiscoverFloatingPreviewState,
) {
    val colors = Awara.colors
    val spacing = Awara.spacing
    val icons = Awara.icons
    val scope = rememberCoroutineScope()

    var tabProgress by remember { mutableFloatStateOf(0f) }
    var shrinkProgress by remember { mutableFloatStateOf(0f) }
    var toolCollapseProgress by remember { mutableFloatStateOf(0f) }

    var sortApiValue by remember { mutableStateOf(DefaultWorkSortItems.first().apiValue) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var filterSheetVisible by remember { mutableStateOf(false) }
    var authorFilterSheetVisible by remember { mutableStateOf(false) }
    var appliedFilters by remember {
        mutableStateOf(
            listOf(
                FilterValue(FilterKeys.RATING, "general"),
                FilterValue(FilterKeys.DATE, "2024"),
            )
        )
    }
    var authorFilters by remember { mutableStateOf<List<FilterValue>>(emptyList()) }
    val currentSort = resolveWorkSortItem(sortApiValue, DefaultWorkSortItems)
    val filterCount = remember(appliedFilters) { workFilterCount(appliedFilters, showRating = true) }
    var browseMode by remember { mutableStateOf(BrowseMode.Paged) }
    var subBrowseMode by remember { mutableStateOf(BrowseMode.Waterfall) }

    var demoPage by remember { mutableIntStateOf(2) }
    var demoLoading by remember { mutableStateOf(false) }
    var slowNetwork by remember { mutableStateOf(true) }
    var pageJob by remember { mutableStateOf<Job?>(null) }
    var standaloneJumpOpen by remember { mutableStateOf(false) }
    var inlineTopVisible by remember { mutableStateOf(true) }

    fun triggerDemoTurn(target: Int) {
        demoPage = target.coerceIn(1, DISCOVER_GALLERY_TOTAL_PAGES)
        pageJob?.cancel()
        demoLoading = true
        pageJob =
            scope.launch {
                delay(if (slowNetwork) 700L else 200L)
                demoLoading = false
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding =
            contentPadding +
                PaddingValues(
                    start = spacing.pageEdge,
                    top = spacing.content,
                    end = spacing.pageEdge,
                    bottom = spacing.content + 64.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(spacing.group),
    ) {
        item { ThemePreviewPanel(env = env) }

        item {
            GallerySection("标题标签与两段收起顶栏") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.content)) {
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(Awara.shapes.large))
                                .border(
                                    spacing.hairline,
                                    colors.separator,
                                    RoundedCornerShape(Awara.shapes.large),
                                )
                                .background(colors.background)
                    ) {
                        AwaraFeedTopBar(
                            tabs =
                                listOf(
                                    stringResource(R.string.index_nav_video),
                                    stringResource(R.string.index_nav_image),
                                ),
                            tabProgress = { tabProgress },
                            onSelectTab = { tabProgress = it.toFloat() },
                            shrinkProgress = { shrinkProgress },
                            windowInsets = WindowInsets(0),
                            actions = {
                                AwaraIconButton(
                                    icon = icons.search,
                                    contentDescription = "搜索",
                                    onClick = {},
                                )
                                AwaraIconButton(
                                    icon = icons.message,
                                    contentDescription = "私信",
                                    onClick = {},
                                )
                                AwaraIconButton(
                                    icon = icons.notifications,
                                    contentDescription = "通知",
                                    onClick = {},
                                )
                            },
                            toolRow = {
                                AwaraFeedToolRow(
                                    browseMode = browseMode,
                                    onBrowseModeChange = { browseMode = it },
                                    sortLabel = stringResource(currentSort.labelRes),
                                    sortSelected =
                                        currentSort.apiValue != DefaultWorkSortItems.first().apiValue,
                                    onSortClick = { sortMenuExpanded = true },
                                    sortMenu = {
                                        WorkSortMenu(
                                            expanded = sortMenuExpanded,
                                            currentSort = currentSort.apiValue,
                                            onSelectSort = { sortApiValue = it },
                                            onDismissRequest = { sortMenuExpanded = false },
                                        )
                                    },
                                    filterCount = filterCount,
                                    onFilterClick = { filterSheetVisible = true },
                                    collapseProgress = { toolCollapseProgress },
                                )
                            },
                        )
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .height(36.dp)
                                    .background(colors.card)
                                    .padding(horizontal = spacing.pageEdge),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            AwaraText(
                                text =
                                    "滑动进度 ${(tabProgress * 100).toInt()}% · 标题收小 ${(shrinkProgress * 100).toInt()}% · 工具行收起 ${(toolCollapseProgress * 100).toInt()}%",
                                style = Awara.typography.caption,
                                color = colors.labelSecondary,
                                maxLines = 1,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(0f, 0.35f, 0.7f, 1f).forEach { value ->
                            AwaraButton(
                                text = "滑至 ${(value * 100).toInt()}%",
                                onClick = { tabProgress = value },
                                variant = AwaraButtonVariant.Subtle,
                                size = AwaraButtonSize.Small,
                                selected = tabProgress == value,
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(0f to "大标题", 0.5f to "半收小", 1f to "紧凑标题").forEach { (value, text) ->
                            AwaraButton(
                                text = text,
                                onClick = { shrinkProgress = value },
                                variant = AwaraButtonVariant.Secondary,
                                size = AwaraButtonSize.Small,
                                selected = shrinkProgress == value,
                            )
                        }
                        listOf(0f to "工具行展开", 0.5f to "收起一半", 1f to "工具行收起").forEach {
                            (value, text) ->
                            AwaraButton(
                                text = text,
                                onClick = { toolCollapseProgress = value },
                                variant = AwaraButtonVariant.Subtle,
                                size = AwaraButtonSize.Small,
                                selected = toolCollapseProgress == value,
                            )
                        }
                    }
                }
            }
        }

        item {
            GallerySection("工具行：订阅、禁用与 360dp 英/日文渐隐") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.content)) {
                    AwaraText(
                        text = "订阅页工具行（仅保留瀑布 | 分页）",
                        style = Awara.typography.footnote,
                        color = colors.labelSecondary,
                    )
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(Awara.shapes.medium))
                                .background(colors.card)
                    ) {
                        AwaraFeedToolRow(
                            browseMode = subBrowseMode,
                            onBrowseModeChange = { subBrowseMode = it },
                        )
                    }

                    AwaraText(
                        text = "禁用态（标题标签与工具行均不可交互）",
                        style = Awara.typography.footnote,
                        color = colors.labelSecondary,
                    )
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(Awara.shapes.medium))
                                .background(colors.card)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = spacing.content)) {
                            AwaraTitleTabs(
                                tabs =
                                    listOf(
                                        stringResource(R.string.index_nav_video),
                                        stringResource(R.string.index_nav_image),
                                    ),
                                selectedIndex = 0,
                                onSelect = {},
                                enabled = false,
                            )
                        }
                        AwaraFeedToolRow(
                            browseMode = BrowseMode.Paged,
                            onBrowseModeChange = {},
                            sortLabel = "日期",
                            onSortClick = {},
                            filterCount = 1,
                            onFilterClick = {},
                            enabled = false,
                        )
                    }

                    AwaraText(
                        text = "360dp 宽 · 英文与日文长文案（左侧可横向滚动渐隐，右侧始终完整）",
                        style = Awara.typography.footnote,
                        color = colors.labelSecondary,
                    )
                    LocalizedNarrowToolRowPreview(
                        locale = Locale.ENGLISH,
                        sortLabel = "Most Popular",
                        browseMode = browseMode,
                        onBrowseModeChange = { browseMode = it },
                    )
                    LocalizedNarrowToolRowPreview(
                        locale = Locale.JAPANESE,
                        sortLabel = "人気順（再生数）",
                        browseMode = browseMode,
                        onBrowseModeChange = { browseMode = it },
                    )
                }
            }
        }

        item {
            GallerySection("页码条与延迟转圈") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.content)) {
                    AwaraListGroup(footer = "翻页立即显示目标页；正常网络 200ms 不出转圈，慢速网络 700ms 超过 300ms 才显示并至少停留 400ms") {
                        switchItem(
                            title = "模拟慢速网络（700ms）",
                            subtitle = "关闭时为正常网络（200ms），用于对照 300ms 延迟阈值",
                            checked = slowNetwork,
                            onCheckedChange = { slowNetwork = it },
                        )
                        item(
                            title = "打开独立跳页弹窗",
                            subtitle = "数字键盘输入、错误原因内联提示与回车确认",
                            leadingIcon = icons.edit,
                            onClick = { standaloneJumpOpen = true },
                        )
                    }

                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(Awara.shapes.large))
                                .background(colors.card)
                                .padding(spacing.pageEdge),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        PaginationPreviewRow("可交互翻页") {
                            AwaraPaginationBar(
                                currentPage = demoPage,
                                totalPages = DISCOVER_GALLERY_TOTAL_PAGES,
                                isLoading = demoLoading,
                                onPageChange = ::triggerDemoTurn,
                                onScrollToTop = { snackbarState.show("已触发回到顶部") },
                            )
                        }
                        PaginationPreviewRow("加载转圈态") {
                            AwaraPaginationBar(
                                currentPage = 16,
                                totalPages = DISCOVER_GALLERY_TOTAL_PAGES,
                                isLoading = true,
                                onPageChange = {},
                                onScrollToTop = {},
                            )
                        }
                        PaginationPreviewRow("第 1 页（左禁）") {
                            AwaraPaginationBar(
                                currentPage = 1,
                                totalPages = 12,
                                onPageChange = {},
                                onScrollToTop = {},
                            )
                        }
                        PaginationPreviewRow("末页（右禁）") {
                            AwaraPaginationBar(
                                currentPage = 12,
                                totalPages = 12,
                                onPageChange = {},
                                onScrollToTop = {},
                            )
                        }
                    }
                }
            }
        }

        item {
            GallerySection("回顶按钮与悬浮区位置") {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.content)) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(Awara.shapes.large))
                                .background(colors.card)
                                .padding(spacing.pageEdge),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AwaraButton(
                            text = if (inlineTopVisible) "隐藏回顶按钮" else "显示回顶按钮",
                            onClick = { inlineTopVisible = !inlineTopVisible },
                            variant = AwaraButtonVariant.Secondary,
                            size = AwaraButtonSize.Small,
                        )
                        Box(modifier = Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                            AwaraScrollToTopButton(
                                visible = inlineTopVisible,
                                onClick = { snackbarState.show("已触发回顶按钮") },
                            )
                        }
                    }

                    AwaraListGroup(footer = "切换右下角真实悬浮区，可核对页码条/回顶按钮与底栏及 Snackbar 的层级避让") {
                        customItem {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AwaraText(
                                    "右下角真实悬浮控件",
                                    style = Awara.typography.subhead,
                                    color = colors.labelSecondary,
                                )
                                AwaraSegmentedControl(
                                    options = listOf("隐藏", "页码条", "回顶按钮"),
                                    selectedIndex = floating.mode.ordinal,
                                    onSelect = {
                                        floating.onModeChange(DiscoverFloatingPreview.entries[it])
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (floating.mode == DiscoverFloatingPreview.ScrollToTop) {
                            switchItem(
                                title = "悬浮回顶按钮可见",
                                subtitle = "快速连续切换可验证从当前进度平滑反向",
                                checked = floating.scrollTopVisible,
                                onCheckedChange = floating.onScrollTopVisibleChange,
                            )
                        }
                        if (floating.mode == DiscoverFloatingPreview.PaginationBar) {
                            item(
                                title = "当前悬浮页码：${floating.page} / ${floating.totalPages}",
                                subtitle = if (floating.loading) "加载中…" else "点此模拟翻到下一页",
                                onClick = {
                                    floating.onTurnPage(
                                        if (floating.page >= floating.totalPages) 1
                                        else floating.page + 1
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }

        item {
            GallerySection("作品筛选抽屉") {
                AwaraListGroup {
                    item(
                        title = "发现页筛选抽屉（含评级）",
                        subtitle = "已选 $filterCount 项，支持键盘避让与候选区独立滚动",
                        onClick = { filterSheetVisible = true },
                    )
                    item(
                        title = "作者主页筛选抽屉（无评级）",
                        subtitle =
                            "已选 ${workFilterCount(authorFilters, showRating = false)} 项，不显示评级一节",
                        onClick = { authorFilterSheetVisible = true },
                    )
                }
            }
        }
    }

    AwaraJumpPageDialog(
        visible = standaloneJumpOpen,
        currentPage = demoPage,
        totalPages = DISCOVER_GALLERY_TOTAL_PAGES,
        onDismissRequest = { standaloneJumpOpen = false },
        onJump = { target ->
            triggerDemoTurn(target)
            snackbarState.show("正在跳转到第 $target 页")
        },
    )

    WorkFilterSheet(
        visible = filterSheetVisible,
        initialFilters = appliedFilters,
        showRating = true,
        onApply = { appliedFilters = it },
        onDismissRequest = { filterSheetVisible = false },
    )

    WorkFilterSheet(
        visible = authorFilterSheetVisible,
        initialFilters = authorFilters,
        showRating = false,
        onApply = { authorFilters = it },
        onDismissRequest = { authorFilterSheetVisible = false },
    )
}

@Composable
private fun PaginationPreviewRow(label: String, bar: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(label, style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
        bar()
    }
}

@Composable
private fun LocalizedNarrowToolRowPreview(
    locale: Locale,
    sortLabel: String,
    browseMode: BrowseMode,
    onBrowseModeChange: (BrowseMode) -> Unit,
) {
    val colors = Awara.colors
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val localizedConfig =
        remember(baseConfig, locale) { Configuration(baseConfig).apply { setLocale(locale) } }
    val localizedContext =
        remember(baseContext, localizedConfig) {
            baseContext.createConfigurationContext(localizedConfig)
        }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
    ) {
        Box(
            modifier =
                Modifier.width(360.dp)
                    .clip(RoundedCornerShape(Awara.shapes.medium))
                    .border(
                        Awara.spacing.hairline,
                        colors.separator,
                        RoundedCornerShape(Awara.shapes.medium),
                    )
                    .background(colors.card)
        ) {
            AwaraFeedToolRow(
                browseMode = browseMode,
                onBrowseModeChange = onBrowseModeChange,
                sortLabel = sortLabel,
                sortSelected = true,
                onSortClick = {},
                filterCount = 4,
                onFilterClick = {},
            )
        }
    }
}
