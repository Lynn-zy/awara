package me.rerere.awara.ui.component.iwara

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.awaraHorizontalEdgeFade
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.workFilterCount
import me.rerere.awara.ui.style.Awara

private val CONTROLS_EDGE_FADE_WIDTH = 16.dp

/**
 * 作品列表排序项模型。
 *
 * @property apiValue 传给后端列表接口的排序参数值（如 `date`、`trending`）
 * @property labelRes 排序展示文案字符串资源
 */
@Immutable
data class WorkSortItem(
    val apiValue: String,
    @param:StringRes val labelRes: Int,
)

/** 发现页与作者主页常态作品列表的五项排序：日期、趋势、流行、播放量、喜欢。 */
val DefaultWorkSortItems: List<WorkSortItem> =
    listOf(
        WorkSortItem(SearchSort.DATE.apiValue, R.string.sort_date),
        WorkSortItem(SearchSort.TRENDING.apiValue, R.string.sort_trending),
        WorkSortItem(SearchSort.POPULARITY.apiValue, R.string.sort_popularity),
        WorkSortItem(SearchSort.VIEWS.apiValue, R.string.sort_views),
        WorkSortItem(SearchSort.LIKES.apiValue, R.string.sort_likes),
    )

/**
 * 将 [SearchSort] 映射为 [WorkSortItem]。
 *
 * @param useSearchDateLabel 搜索态下将 `date` 显示为「最新」而非「日期」
 * @return 对应排序展示项
 */
fun SearchSort.toWorkSortItem(useSearchDateLabel: Boolean = false): WorkSortItem {
    val labelRes =
        when (this) {
            SearchSort.RELEVANCE -> R.string.search_sort_relevance
            SearchSort.DATE -> if (useSearchDateLabel) R.string.search_sort_date else R.string.sort_date
            SearchSort.TRENDING -> R.string.sort_trending
            SearchSort.POPULARITY -> R.string.sort_popularity
            SearchSort.VIEWS -> R.string.sort_views
            SearchSort.LIKES -> R.string.sort_likes
        }
    return WorkSortItem(apiValue = apiValue, labelRes = labelRes)
}

/**
 * 根据当前排序参数值解析匹配的 [WorkSortItem]，未匹配时回退第一项。
 *
 * @param sortApiValue 当前排序参数值
 * @param options 可选排序项列表（非空）
 * @return 匹配的排序项
 */
fun resolveWorkSortItem(
    sortApiValue: String?,
    options: List<WorkSortItem> = DefaultWorkSortItems,
): WorkSortItem = options.firstOrNull { it.apiValue == sortApiValue } ?: options.first()

/**
 * 作品排序下拉菜单：基于 [AwaraDropdownMenu] 实现双风格统一外观并标出当前选中项。
 *
 * 将其放置在触发按钮所在的 `Box` 内即可自动锚定。
 *
 * @param expanded 是否展开菜单
 * @param currentSort 当前排序参数值
 * @param onSelectSort 选中某项排序后的回调（参数为对应 `apiValue`）
 * @param onDismissRequest 收起菜单回调
 * @param options 排序选项列表，默认使用 [DefaultWorkSortItems]
 */
@Composable
fun WorkSortMenu(
    expanded: Boolean,
    currentSort: String?,
    onSelectSort: (String) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    options: List<WorkSortItem> = DefaultWorkSortItems,
) {
    if (options.isEmpty()) return
    val current = resolveWorkSortItem(currentSort, options)
    val resolvedOptions = options.map { option -> option to stringResource(option.labelRes) }
    AwaraDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = stringResource(R.string.work_sort_menu_title),
    ) {
        resolvedOptions.forEach { (option, label) ->
            item(
                label = label,
                selected = option.apiValue == current.apiValue,
                onClick = { onSelectSort(option.apiValue) },
            )
        }
    }
}

/**
 * 作品排序与筛选组合控件：提供与发现页工具行一致的排序按钮、筛选按钮（带条件数徽标），
 * 并分别弹出 [WorkSortMenu] 与 [WorkFilterSheet]，用于发现页与作者主页。
 *
 * 在窄屏下支持横向滚动并渐隐溢出侧，防止长文案挤压旧版底栏的页码显示。
 *
 * @param sort 当前排序参数值
 * @param onSortChange 切换排序回调
 * @param filterValues 当前已生效的筛选条件列表（兼容不可变 List 替换与 SnapshotStateList 就地修改）
 * @param onFiltersApply 点击筛选抽屉「确认」后的提交回调
 * @param sortOptions 可选排序项列表，默认 [DefaultWorkSortItems]
 * @param showRating 是否显示评级筛选（发现页为 true，作者主页为 false）
 * @param tagSource 可选标签搜索数据源（默认使用 Koin 注入；单测可传入内存实现）
 */
@Composable
fun WorkSortAndFilterControls(
    sort: String?,
    onSortChange: (String) -> Unit,
    filterValues: List<FilterValue>,
    onFiltersApply: (List<FilterValue>) -> Unit,
    modifier: Modifier = Modifier,
    sortOptions: List<WorkSortItem> = DefaultWorkSortItems,
    showRating: Boolean = true,
    tagSource: WorkFilterTagSource? = null,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var filterSheetVisible by remember { mutableStateOf(false) }

    val icons = Awara.icons
    // 使用 derivedStateOf 订阅 SnapshotStateList 就地修改（如 IndexVM.videoFilters），避免引用不变导致角标不刷新
    val activeFilterCount by
        remember(filterValues, showRating) {
            derivedStateOf { workFilterCount(filterValues, showRating) }
        }
    val filterLabel = stringResource(R.string.filter_sheet_title)
    val filterA11y =
        if (activeFilterCount > 0) {
            stringResource(R.string.feed_filter_count_accessibility, activeFilterCount)
        } else {
            filterLabel
        }
    val scrollState = rememberScrollState()
    val maxRowWidth = (LocalConfiguration.current.screenWidthDp - 168).coerceAtLeast(156).dp

    // 外层统一包裹 Box，避免弹出菜单与抽屉影响外层 Row 的测量与间距
    Box(modifier = modifier) {
        Row(
            modifier =
                Modifier.widthIn(max = maxRowWidth)
                    .awaraHorizontalEdgeFade(scrollState, CONTROLS_EDGE_FADE_WIDTH)
                    .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sortOptions.isNotEmpty()) {
                val currentSort = resolveWorkSortItem(sort, sortOptions)
                val sortLabel = stringResource(currentSort.labelRes)
                val sortA11y = stringResource(R.string.feed_sort_accessibility, sortLabel)
                Box(contentAlignment = Alignment.CenterStart) {
                    AwaraFilterChip(
                        label = sortLabel,
                        selected = currentSort.apiValue != sortOptions.first().apiValue,
                        onClick = { sortMenuExpanded = true },
                        leadingIcon = icons.sort,
                        role = Role.Button,
                        contentDescription = sortA11y,
                    )
                    WorkSortMenu(
                        expanded = sortMenuExpanded,
                        currentSort = currentSort.apiValue,
                        onSelectSort = onSortChange,
                        onDismissRequest = { sortMenuExpanded = false },
                        options = sortOptions,
                    )
                }
            }

            AwaraFilterChip(
                label = filterLabel,
                selected = activeFilterCount > 0,
                onClick = { filterSheetVisible = true },
                leadingIcon = icons.filter,
                count = activeFilterCount.takeIf { it > 0 },
                role = Role.Button,
                contentDescription = filterA11y,
            )
        }

        WorkFilterSheet(
            visible = filterSheetVisible,
            initialFilters = filterValues,
            showRating = showRating,
            onApply = onFiltersApply,
            onDismissRequest = { filterSheetVisible = false },
            tagSource = tagSource,
        )
    }
}
