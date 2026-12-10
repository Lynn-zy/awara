package me.rerere.awara.ui.component.iwara.param

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** 首页媒体列表支持的筛选参数键常量，避免裸字符串散落于各筛选组件。 */
object FilterKeys {
    const val TAGS = "tags"
    const val DATE = "date"
    const val RATING = "rating"
}

private val SINGLE_VALUE_FILTER_KEYS = setOf(FilterKeys.DATE, FilterKeys.RATING)

data class FilterValue(
    val key: String,
    val value: String,
)

/**
 * 将已选筛选条目规整为接口查询参数；同键多值（如 `tags`）自动去重并以逗号拼接。
 *
 * @receiver 筛选条件列表
 * @return 可直接合入接口请求体的查询参数映射
 */
fun List<FilterValue>.toParams(): Map<String, String> =
    groupBy { it.key }
        .mapNotNull { (key, values) ->
            val joined =
                values.asSequence()
                    .map { it.value.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(separator = ",")
            if (joined.isEmpty()) null else key to joined
        }
        .toMap()

/**
 * 向筛选列表归一化写入筛选值：
 * - 忽略空键或空值；
 * - 对单值筛选键（`date`、`rating`）自动替换旧值，避免产生互斥冲突；
 * - 对多值筛选键（如 `tags`）按 `(key, value)` 去重。
 *
 * @param filterValue 待添加的筛选值
 * @return 列表实际发生变更时返回 `true`
 */
fun MutableList<FilterValue>.addNormalizedFilter(filterValue: FilterValue): Boolean {
    val cleanKey = filterValue.key.trim()
    val cleanValue = filterValue.value.trim()
    if (cleanKey.isEmpty() || cleanValue.isEmpty()) return false
    val normalized = FilterValue(key = cleanKey, value = cleanValue)
    if (cleanKey in SINGLE_VALUE_FILTER_KEYS) {
        val existing = filter { it.key == cleanKey }
        if (existing.size == 1 && existing[0] == normalized) return false
        if (existing.isNotEmpty()) removeAll { it.key == cleanKey }
        add(normalized)
        return true
    }
    if (any { it.key == cleanKey && it.value == cleanValue }) {
        return false
    }
    add(normalized)
    return true
}

/**
 * 归一化整批筛选条件列表，供确认提交草稿时一次性去重与校验单值互斥。
 *
 * @receiver 原始筛选条件列表
 * @return 归一化后的不可变筛选条件列表
 */
fun List<FilterValue>.normalizedFilters(): List<FilterValue> {
    val result = ArrayList<FilterValue>(size)
    for (item in this) {
        result.addNormalizedFilter(item)
    }
    return result
}

/**
 * 筛选抽屉内可交互选项胶囊：采用高对比 `surfaceVariant` 实体底色与柔和轮廓描边，
 * 避免在暗色抽屉底板上与背景融为一体，并与小号低对比分区标题形成清晰视觉层级。
 *
 * @param label 胶囊展示文本
 * @param selected 是否处于选中态
 * @param onClick 点击回调
 * @param modifier 外部布局修饰符
 * @param showCheckWhenSelected 选中态是否前置勾号图标
 */
@Composable
internal fun FilterOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCheckWhenSelected: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color =
            if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        contentColor =
            if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
        border =
            BorderStroke(
                width = 1.dp,
                color =
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            ),
    ) {
        Row(
            modifier =
                Modifier.clickable(onClick = onClick)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected && showCheckWhenSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
