package me.rerere.awara.ui.component.iwara.param

import androidx.compose.runtime.Immutable

/** 首页与作者主页媒体列表支持的筛选参数键常量，避免裸字符串散落于各筛选组件。 */
object FilterKeys {
    const val TAGS = "tags"
    const val DATE = "date"
    const val RATING = "rating"
}

/** Iwara 作品列表支持的起始年份。 */
const val WORK_FILTER_MIN_YEAR = 2014

private val SINGLE_VALUE_FILTER_KEYS = setOf(FilterKeys.DATE, FilterKeys.RATING)

/**
 * 单条筛选条件键值对，用于列表接口请求参数组装与抽屉草稿交互。
 *
 * @property key 筛选维度键（见 [FilterKeys]）
 * @property value 筛选参数值（如 `"general"`、`"2025-3"`、`"hatsune_miku"`）
 */
@Immutable
data class FilterValue(
    val key: String,
    val value: String,
)

/** 作品评级筛选选项；[All] 不传 `rating` 参数，表示全部内容。 */
enum class WorkRatingFilter(val apiValue: String?) {
    All(null),
    General("general"),
    Ecchi("ecchi");

    companion object {
        /**
         * 将接口参数值解析为 [WorkRatingFilter]，未匹配时回退 [All]。
         *
         * @param raw 接口原始评级参数值
         * @return 对应评级枚举
         */
        fun fromApiValue(raw: String?): WorkRatingFilter =
            when (raw?.trim()?.lowercase()) {
                General.apiValue -> General
                Ecchi.apiValue -> Ecchi
                else -> All
            }
    }
}

/** 作品年月筛选条件；[month] 为 null 表示整年，序列化格式与接口约定的 `YYYY` / `YYYY-M` 一致。 */
@Immutable
data class WorkDateFilter(
    val year: Int,
    val month: Int? = null,
) {
    /** 转换为列表接口 `date` 参数值（`YYYY` 或 `YYYY-M`）。 */
    fun toApiValue(): String = if (month == null) "$year" else "$year-$month"
}

/**
 * 解析列表接口的 `date` 参数（`YYYY` 或 `YYYY-M` / `YYYY-MM`）为强类型 [WorkDateFilter]。
 *
 * @param raw 原始参数字符串
 * @param minYear 允许的最小年份，默认 [WORK_FILTER_MIN_YEAR]
 * @param maxYear 可选最大年份上限；为 null 时不限制上限
 * @return 解析成功返回 [WorkDateFilter]，格式非法或超出范围时返回 `null`
 */
fun parseWorkDateFilter(
    raw: String?,
    minYear: Int = WORK_FILTER_MIN_YEAR,
    maxYear: Int? = null,
): WorkDateFilter? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split("-")
    if (parts.size > 2) return null
    val year = parts[0].toIntOrNull() ?: return null
    if (year < minYear || (maxYear != null && year > maxYear)) return null
    val month =
        if (parts.size == 2) {
            val parsed = parts[1].toIntOrNull() ?: return null
            if (parsed !in 1..12) return null
            parsed
        } else {
            null
        }
    return WorkDateFilter(year = year, month = month)
}

/**
 * 作品筛选抽屉的不可变草稿模型。
 *
 * 边界解析一次后在抽屉内部全部使用强类型操作，确认时再通过 [toFilterValues] 转换回归一化的请求条件列表。
 *
 * @property rating 评级选项
 * @property date 可选年份与月份
 * @property tags 去重且保序的已选标签原始 ID 列表
 */
@Immutable
data class WorkFilterDraft(
    val rating: WorkRatingFilter = WorkRatingFilter.All,
    val date: WorkDateFilter? = null,
    val tags: List<String> = emptyList(),
) {
    /**
     * 计算筛选按钮上显示的已选条件数量：
     * 评级非「全部」（仅在 [showRating] 为 true 时计入）、选了年份、每个已选标签，各算 1。
     *
     * @param showRating 是否包含评级维度（作者主页为 false）
     * @return 徽标显示数字
     */
    fun activeCount(showRating: Boolean = true): Int =
        (if (showRating && rating != WorkRatingFilter.All) 1 else 0) +
            (if (date != null) 1 else 0) +
            tags.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().count()

    /**
     * 将当前草稿转换为归一化的 [FilterValue] 列表。
     *
     * @param showRating 是否输出评级筛选条目（作者主页为 false）
     * @return 去重且无单值冲突的筛选列表
     */
    fun toFilterValues(showRating: Boolean = true): List<FilterValue> = buildList {
        if (showRating) {
            rating.apiValue?.let { add(FilterValue(FilterKeys.RATING, it)) }
        }
        date?.let { add(FilterValue(FilterKeys.DATE, it.toApiValue())) }
        tags.forEach { tagId ->
            val clean = tagId.trim()
            if (clean.isNotEmpty()) add(FilterValue(FilterKeys.TAGS, clean))
        }
    }.normalizedFilters()

    companion object {
        /**
         * 从已生效的 [FilterValue] 列表构造筛选草稿，自动做单值覆盖与标签去重。
         *
         * @param values 外部筛选条件列表
         * @param showRating 是否读取评级条件（作者主页传 false 以忽略评级）
         * @return 归一化后的筛选草稿
         */
        fun fromFilterValues(
            values: List<FilterValue>,
            showRating: Boolean = true,
        ): WorkFilterDraft {
            val normalized = values.normalizedFilters()
            val rating =
                if (showRating) {
                    WorkRatingFilter.fromApiValue(
                        normalized.lastOrNull { it.key == FilterKeys.RATING }?.value
                    )
                } else {
                    WorkRatingFilter.All
                }
            val date =
                parseWorkDateFilter(normalized.lastOrNull { it.key == FilterKeys.DATE }?.value)
            val tags =
                normalized.asSequence()
                    .filter { it.key == FilterKeys.TAGS }
                    .map { it.value }
                    .distinct()
                    .toList()
            return WorkFilterDraft(rating = rating, date = date, tags = tags)
        }
    }
}

/**
 * 计算筛选按钮徽标数量：评级不是「全部」、选了年份、每个标签，各算一个。
 *
 * @param filters 当前筛选条件列表
 * @param showRating 是否计入评级维度（作者主页为 false）
 * @return 已生效条件数
 */
fun workFilterCount(filters: List<FilterValue>, showRating: Boolean = true): Int =
    WorkFilterDraft.fromFilterValues(filters, showRating = showRating).activeCount(showRating)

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
