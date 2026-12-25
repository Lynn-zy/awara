package me.rerere.awara.data.search

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import me.rerere.awara.data.entity.Tag

/** 搜索日期范围快捷预设。 */
enum class SearchDatePreset {
    LAST_7_DAYS,
    LAST_30_DAYS,
    LAST_YEAR,
    THIS_YEAR,
}

/**
 * 搜索发布/注册日期范围条件（基于本地日历的 epochDay）。
 *
 * 仅填写起始日期时生成 `{date>=...}`，仅填写截止日期时生成 `{date<=...}`，
 * 起止日期均填写时生成闭区间 `{date: [from..to]}`（截止日取当天 23:59:59 避免遗漏当天作品）。
 */
data class SearchDateRange(
    val fromEpochDay: Long? = null,
    val toEpochDay: Long? = null,
    val preset: SearchDatePreset? = null,
) {
    /** 当前是否未限定任何日期条件。 */
    val isEmpty: Boolean
        get() = fromEpochDay == null && toEpochDay == null

    /** 起止日期顺序是否合法。 */
    val isValid: Boolean
        get() = fromEpochDay == null || toEpochDay == null || fromEpochDay <= toEpochDay

    /**
     * 将日期范围转换为 Iwara `/search` 引擎可识别的花括号筛选片段。
     *
     * @param zoneId 用于将本地日历边界转换为 Unix 秒时间戳的时区
     * @return 合法且非空时返回 `{date:...}` 片段，否则返回 `null`
     */
    fun toFilterToken(zoneId: ZoneId = ZoneId.systemDefault()): String? {
        if (isEmpty || !isValid) return null
        val startSec =
            fromEpochDay?.let { epochDay ->
                LocalDate.ofEpochDay(epochDay).atStartOfDay(zoneId).toEpochSecond()
            }
        val endSec =
            toEpochDay?.let { epochDay ->
                LocalDate.ofEpochDay(epochDay)
                    .atTime(LocalTime.of(23, 59, 59))
                    .atZone(zoneId)
                    .toEpochSecond()
            }
        return when {
            startSec != null && endSec != null -> "{date: [$startSec..$endSec]}"
            startSec != null -> "{date>=$startSec}"
            endSec != null -> "{date<=$endSec}"
            else -> null
        }
    }

    companion object {
        val EMPTY = SearchDateRange()

        /**
         * 根据给定快捷预设与基准日期计算具体起止日期范围。
         *
         * @param preset 快捷预设类型
         * @param today 基准当前日期
         * @return 对应的起止日期范围
         */
        fun fromPreset(
            preset: SearchDatePreset,
            today: LocalDate = LocalDate.now(),
        ): SearchDateRange {
            val fromDate =
                when (preset) {
                    SearchDatePreset.LAST_7_DAYS -> today.minusDays(6)
                    SearchDatePreset.LAST_30_DAYS -> today.minusDays(29)
                    SearchDatePreset.LAST_YEAR -> today.minusYears(1)
                    SearchDatePreset.THIS_YEAR -> LocalDate.of(today.year, 1, 1)
                }
            return SearchDateRange(
                fromEpochDay = fromDate.toEpochDay(),
                toEpochDay = today.toEpochDay(),
                preset = preset,
            )
        }
    }
}

/**
 * 标签输入框当前用于联想的词条上下文。
 *
 * @property queryToken 实际用于本地与远端补全查询的活跃词条；为空时不弹出候选面板
 * @property retainedPrefix 点击插入候选标签后需要保留在输入框中的前置关键词文本
 * @property localMatches 本地词库按 [queryToken] 命中的候选标签列表
 */
data class TagSuggestInputContext(
    val queryToken: String,
    val retainedPrefix: String,
    val localMatches: List<Tag>,
) {
    companion object {
        val EMPTY = TagSuggestInputContext(queryToken = "", retainedPrefix = "", localMatches = emptyList())
    }
}

/** 连续长度 ≥ 2 的纯汉字/片假名/谚文词（不含平假名），用于安全补双引号而不误切日语整句。 */
private val CJK_TERM_RUN_REGEX =
    Regex("""^[々\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF\u30A0-\u30FF\u31F0-\u31FF\uFF66-\uFF9F\uAC00-\uD7AF・ー]{2,}$""")

private val WHITESPACE_SPLIT_REGEX = Regex("""\s+""")
private val TAIL_TOKEN_REGEX = Regex("""^(.*?)(\s+)(\S+)$""")

/**
 * 按精确匹配开关为不含平假名的中文/日文词自动补充双引号，规避 Iwara `/search` 对裸 CJK 词拆碎做 OR 的行为。
 *
 * @param rawKeyword 用户输入的原始关键词文本
 * @param enabled 是否启用精确匹配
 * @return 处理后的关键词文本；关闭开关或用户已手动加过成对引号时原样返回
 */
fun applyCjkExactMatch(rawKeyword: String, enabled: Boolean): String {
    var text = rawKeyword.trim()
    if (text.isEmpty() || !enabled) return text
    // 奇数个引号会被服务端整体忽略并退回松散匹配，先剥离再按规则补全。
    if (text.count { it == '"' } % 2 == 1) {
        text = text.replace("\"", " ").trim()
    }
    if (text.contains('"')) return text
    return text
        .split(WHITESPACE_SPLIT_REGEX)
        .filter { it.isNotEmpty() }
        .joinToString(" ") { token ->
            val negated = token.length > 1 && token.startsWith("-")
            val body = if (negated) token.substring(1) else token
            if (CJK_TERM_RUN_REGEX.matches(body)) {
                if (negated) "-\"$body\"" else "\"$body\""
            } else {
                token
            }
        }
}

private val YEAR_MONTH_FILTER_REGEX = Regex("""^(\d{4})(?:-(\d{1,2}))?$""")

/**
 * 将 `WorkDateFilter` 产出的 `YYYY` 或 `YYYY-MM` 字符串转换为搜索日期区间；格式非法时返回 [SearchDateRange.EMPTY]。
 *
 * @param rawDate 年或年月筛选值（如 `"2025"`、`"2025-03"`）
 * @return 对应的闭区间 [SearchDateRange]，无法解析时返回空区间
 */
fun parseYearMonthToSearchDateRange(rawDate: String): SearchDateRange {
    val match = YEAR_MONTH_FILTER_REGEX.matchEntire(rawDate.trim()) ?: return SearchDateRange.EMPTY
    val year = match.groupValues[1].toInt()
    val monthText = match.groupValues[2]
    if (monthText.isEmpty()) {
        return SearchDateRange(
            fromEpochDay = LocalDate.of(year, 1, 1).toEpochDay(),
            toEpochDay = LocalDate.of(year, 12, 31).toEpochDay(),
        )
    }
    val month = monthText.toInt()
    if (month !in 1..12) return SearchDateRange.EMPTY
    val yearMonth = YearMonth.of(year, month)
    return SearchDateRange(
        fromEpochDay = yearMonth.atDay(1).toEpochDay(),
        toEpochDay = yearMonth.atEndOfMonth().toEpochDay(),
    )
}

/**
 * 将自由关键词、作者用户名、已选标签与日期范围拼装为 Iwara `/search` 接口所需的 `query` 字符串。
 *
 * 自由文本必须位于花括号筛选之前，否则服务端会静默丢弃花括号之后的自由文本；
 * 多个标签拆分为独立 `{tags:[...]}` 块以表示交集（AND）。
 *
 * @param keyword 自由文本关键词
 * @param tags 参与交集筛选的原始标签 ID 列表
 * @param dateRange 发布/注册日期范围条件
 * @param exactMatch 是否对中文/日文关键词自动补双引号
 * @param author 限定作者精确 `@username`（不含 `@`），为空时不拼接 `{author:...}`
 * @param zoneId 日期边界换算时区
 * @return 拼装后的完整 `query` 字符串；所有条件均为空时返回空串
 */
fun composeIwaraSearchQuery(
    keyword: String,
    tags: List<String>,
    dateRange: SearchDateRange = SearchDateRange.EMPTY,
    exactMatch: Boolean = true,
    author: String? = null,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val processedKeyword = applyCjkExactMatch(keyword, enabled = exactMatch)
    val cleanAuthor = author?.trim().orEmpty()
    val tagFilters =
        tags.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .map { "{tags:[$it]}" }
            .toList()
    val dateFilter = dateRange.toFilterToken(zoneId)
    return buildList {
            if (processedKeyword.isNotEmpty()) add(processedKeyword)
            if (cleanAuthor.isNotEmpty()) add("{author:$cleanAuthor}")
            addAll(tagFilters)
            if (dateFilter != null) add(dateFilter)
        }
        .joinToString(" ")
}

/**
 * 按本地词库优先顺序合并本地与远端标签候选，并按原始标签 ID 去重。
 *
 * @param localMatches 本地多语言词库命中的标签列表
 * @param remoteMatches 远端 `/autocomplete/tags` 返回的标签列表
 * @return 去重后的合并候选列表
 */
fun mergeTagSuggestions(
    localMatches: List<Tag>,
    remoteMatches: List<Tag>,
): List<Tag> {
    if (localMatches.isEmpty() && remoteMatches.isEmpty()) return emptyList()
    val seen = HashSet<String>(localMatches.size + remoteMatches.size)
    return buildList(localMatches.size + remoteMatches.size) {
        for (tag in localMatches) {
            if (seen.add(tag.id)) add(tag)
        }
        for (tag in remoteMatches) {
            if (seen.add(tag.id)) add(tag)
        }
    }
}

/**
 * 解析当前输入框内容用于弹出候选标签菜单的活跃词条与保留前缀。
 *
 * 规则：
 * 1. 输入为空或以空白结尾（刚敲完空格准备输入下一个词）时不弹出候选；
 * 2. 优先尝试整段文本匹配本地词库（兼容 `hatsune miku` 这类含空格的英文标签名）；
 * 3. 整段未命中且包含空白分隔时，提取最后一个空格后的词条作为活跃词条，
 *    点击插入标签后仅消费该尾词并保留前面的关键词文本。
 *
 * @param rawInput 输入框当前完整原始文本（保留尾部空格以判断是否正在起新词）
 * @param searchLocal 本地多语言标签检索回调
 * @return 包含活跃检索词、保留前缀与本地匹配结果的上下文
 */
fun resolveTagSuggestInputContext(
    rawInput: String,
    searchLocal: (String) -> List<Tag>,
): TagSuggestInputContext {
    if (rawInput.isEmpty() || rawInput.last().isWhitespace()) {
        return TagSuggestInputContext.EMPTY
    }
    val trimmedWhole = rawInput.trim()
    if (trimmedWhole.isEmpty()) return TagSuggestInputContext.EMPTY

    val wholeMatches = searchLocal(trimmedWhole)
    if (wholeMatches.isNotEmpty()) {
        return TagSuggestInputContext(
            queryToken = trimmedWhole,
            retainedPrefix = "",
            localMatches = wholeMatches,
        )
    }

    val tailMatch = TAIL_TOKEN_REGEX.matchEntire(trimmedWhole)
    if (tailMatch != null) {
        val prefix = tailMatch.groupValues[1].trim()
        val tailToken = tailMatch.groupValues[3]
        return TagSuggestInputContext(
            queryToken = tailToken,
            retainedPrefix = prefix,
            localMatches = searchLocal(tailToken),
        )
    }

    return TagSuggestInputContext(
        queryToken = trimmedWhole,
        retainedPrefix = "",
        localMatches = emptyList(),
    )
}
