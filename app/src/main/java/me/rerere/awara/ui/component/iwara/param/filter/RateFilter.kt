package me.rerere.awara.ui.component.iwara.param.filter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterOptionPill
import me.rerere.awara.ui.component.iwara.param.FilterValue

private val ratingOptions =
    listOf(
        "general" to R.string.rating_general,
        "ecchi" to R.string.rating_ecchi,
    )

/**
 * 分级筛选器：仅提供常规/成人两个可选胶囊，未选中任何项时默认查询全部分级。
 *
 * @param values 当前筛选条件列表
 * @param onValueAdd 新增筛选条件回调
 * @param onValueRemove 移除筛选条件回调
 * @param modifier 外部布局修饰符
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatingFilter(
    values: List<FilterValue>,
    onValueAdd: (FilterValue) -> Unit,
    onValueRemove: (FilterValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 关联 values 作为 key，兼容外部不可变 List 替换与 SnapshotStateList 就地修改
    val currentValue: FilterValue? by remember(values) {
        derivedStateOf { values.firstOrNull { it.key == FilterKeys.RATING } }
    }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ratingOptions.forEach { (ratingKey, labelRes) ->
            val selected = currentValue?.value == ratingKey
            FilterOptionPill(
                label = stringResource(id = labelRes),
                selected = selected,
                showCheckWhenSelected = true,
                onClick = {
                    val activeValue = currentValue
                    if (activeValue?.value == ratingKey) {
                        onValueRemove(activeValue)
                    } else {
                        activeValue?.let(onValueRemove)
                        onValueAdd(FilterValue(FilterKeys.RATING, ratingKey))
                    }
                },
            )
        }
    }
}
