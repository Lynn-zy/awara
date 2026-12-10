package me.rerere.awara.ui.component.iwara.param.filter

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterOptionPill
import me.rerere.awara.ui.component.iwara.param.FilterValue

private const val IWARA_MIN_YEAR = 2014

/**
 * 日期筛选器：对应 `/videos` 与 `/images` 列表接口支持的按年（`YYYY`）及按月（`YYYY-M`）筛选。
 *
 * 年份与展开后的月份均采用单行横向滚动胶囊，避免小屏半屏态下将下方标签搜索栏挤出视野；
 * 再次点击已选月份保留年份，再次点击已选年份清空日期筛选。
 *
 * @param values 当前筛选条件列表
 * @param onValueAdd 新增筛选条件回调
 * @param onValueRemove 移除筛选条件回调
 * @param modifier 外部布局修饰符
 */
@Composable
fun DateFilter(
    values: List<FilterValue>,
    onValueAdd: (FilterValue) -> Unit,
    onValueRemove: (FilterValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 关联 values 作为 key，确保无论传入 SnapshotStateList 还是新 List 引用都能同步更新
    val currentValue: FilterValue? by remember(values) {
        derivedStateOf { values.firstOrNull { it.key == FilterKeys.DATE } }
    }
    val pickedYear: Int? by remember(values) {
        derivedStateOf { currentValue?.value?.split("-")?.getOrNull(0)?.toIntOrNull() }
    }
    val pickedMonth: Int? by remember(values) {
        derivedStateOf { currentValue?.value?.split("-")?.getOrNull(1)?.toIntOrNull() }
    }
    val today = remember { LocalDate.now() }
    val currentYear = today.year
    val years = remember(currentYear) { (currentYear downTo IWARA_MIN_YEAR).toList() }
    val locale =
        LocalConfiguration.current.locales.let { if (it.isEmpty) Locale.getDefault() else it[0] }
    val monthCount: Int by remember(pickedYear, today) {
        derivedStateOf {
            when (pickedYear) {
                null -> 0
                currentYear -> today.monthValue
                else -> 12
            }
        }
    }

    val showMonths = pickedYear != null && monthCount > 0
    // 缓存最近一次展开的年份与月数，供收起退场动画期间持续绘制，防止首帧内容归零瞬间塌陷。
    var lastExpandedYear by remember { mutableStateOf(pickedYear) }
    var lastExpandedMonthCount by remember { mutableIntStateOf(monthCount) }
    if (showMonths) {
        lastExpandedYear = pickedYear
        lastExpandedMonthCount = monthCount
    }

    // 外层不设 spacedBy，将顶部间距放进 AnimatedVisibility 内部随内容一同收缩，避免收起后残留间距突变导致二次回弹。
    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items = years, key = { it }) { year ->
                val selected = year == pickedYear
                FilterOptionPill(
                    label = year.toString(),
                    selected = selected,
                    onClick = {
                        if (selected) {
                            currentValue?.let(onValueRemove)
                        } else {
                            currentValue?.let(onValueRemove)
                            onValueAdd(FilterValue(FilterKeys.DATE, "$year"))
                        }
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showMonths,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            val activeYear = lastExpandedYear
            val activeMonthCount = lastExpandedMonthCount
            if (activeYear != null && activeMonthCount > 0) {
                val months = remember(activeMonthCount) { (1..activeMonthCount).toList() }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.filter_date_month_section, activeYear),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(items = months, key = { it }) { month ->
                            val selected = showMonths && month == pickedMonth
                            val monthLabel =
                                remember(month, locale) {
                                    Month.of(month).getDisplayName(TextStyle.SHORT, locale)
                                }
                            FilterOptionPill(
                                label = monthLabel,
                                selected = selected,
                                onClick = {
                                    if (!showMonths) return@FilterOptionPill
                                    currentValue?.let(onValueRemove)
                                    if (selected) {
                                        // 取消月份选择时保留已选年份，避免意外丢掉年份条件
                                        onValueAdd(FilterValue(FilterKeys.DATE, "$activeYear"))
                                    } else {
                                        onValueAdd(
                                            FilterValue(FilterKeys.DATE, "$activeYear-$month")
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
