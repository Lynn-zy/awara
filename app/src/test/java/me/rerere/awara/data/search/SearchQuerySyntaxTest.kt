package me.rerere.awara.data.search

import java.time.LocalDate
import java.time.ZoneOffset
import me.rerere.awara.data.entity.Tag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQuerySyntaxTest {
    @Test
    fun cjkExactMatchQuotesOnlySafeCjkTermsAndPreservesOthers() {
        assertEquals("\"初音ミク\"", applyCjkExactMatch("初音ミク", enabled = true))
        assertEquals("\"原神\" \"甘雨\"", applyCjkExactMatch("原神 甘雨", enabled = true))
        assertEquals("\"甘雨\" -\"原画\" dance", applyCjkExactMatch("甘雨 -原画 dance", enabled = true))
        // 含平假名的整句不盲目加引号或切碎
        assertEquals("原神の甘雨", applyCjkExactMatch("原神の甘雨", enabled = true))
        // 英文词与关闭开关均保持原样
        assertEquals("miku dance", applyCjkExactMatch("miku dance", enabled = true))
        assertEquals("初音ミク", applyCjkExactMatch("初音ミク", enabled = false))
        // 奇数孤立引号会被清理并重新补全；已成对引号保持用户原样
        assertEquals("\"甘雨\"", applyCjkExactMatch("\"甘雨", enabled = true))
        assertEquals("\"白金ディスコ\" 踊", applyCjkExactMatch("\"白金ディスコ\" 踊", enabled = true))
    }

    @Test
    fun dateRangeGeneratesExpectedFilterTokensAndValidatesOrder() {
        val zone = ZoneOffset.UTC
        val from = LocalDate.of(2026, 1, 2)
        val to = LocalDate.of(2026, 3, 5)
        val expectedStartSec = from.atStartOfDay(zone).toEpochSecond()
        val expectedEndSec = to.atTime(23, 59, 59).atZone(zone).toEpochSecond()

        val range = SearchDateRange(fromEpochDay = from.toEpochDay(), toEpochDay = to.toEpochDay())
        assertTrue(range.isValid)
        assertEquals("{date: [$expectedStartSec..$expectedEndSec]}", range.toFilterToken(zone))

        val fromOnly = SearchDateRange(fromEpochDay = from.toEpochDay())
        assertEquals("{date>=$expectedStartSec}", fromOnly.toFilterToken(zone))

        val toOnly = SearchDateRange(toEpochDay = to.toEpochDay())
        assertEquals("{date<=$expectedEndSec}", toOnly.toFilterToken(zone))

        val invalid = SearchDateRange(fromEpochDay = to.toEpochDay(), toEpochDay = from.toEpochDay())
        assertFalse(invalid.isValid)
        assertNull(invalid.toFilterToken(zone))

        val preset30 = SearchDateRange.fromPreset(SearchDatePreset.LAST_30_DAYS, today = to)
        assertEquals(to.minusDays(29).toEpochDay(), preset30.fromEpochDay)
        assertEquals(to.toEpochDay(), preset30.toEpochDay)
        assertEquals(SearchDatePreset.LAST_30_DAYS, preset30.preset)
    }

    @Test
    fun composeSearchQueryPlacesKeywordBeforeTagAndDateFilters() {
        val zone = ZoneOffset.UTC
        val day = LocalDate.of(2026, 2, 1)
        val startSec = day.atStartOfDay(zone).toEpochSecond()

        val composed =
            composeIwaraSearchQuery(
                keyword = "甘雨",
                tags = listOf("genshin_impact", "dance", "genshin_impact"),
                dateRange = SearchDateRange(fromEpochDay = day.toEpochDay()),
                exactMatch = true,
                zoneId = zone,
            )
        assertEquals(
            "\"甘雨\" {tags:[genshin_impact]} {tags:[dance]} {date>=$startSec}",
            composed,
        )

        val noKeywordWithDate =
            composeIwaraSearchQuery(
                keyword = "   ",
                tags = listOf("hatsune_miku"),
                dateRange = SearchDateRange(fromEpochDay = day.toEpochDay()),
                exactMatch = true,
                zoneId = zone,
            )
        assertEquals("{tags:[hatsune_miku]} {date>=$startSec}", noKeywordWithDate)
    }

    @Test
    fun suggestContextHandlesTrailingSpaceWholeMatchAndSpaceSeparatedTailToken() {
        val danceTag = Tag(id = "dance", type = "general")
        val mikuTag = Tag(id = "hatsune_miku", type = "character")
        val searchLocal: (String) -> List<Tag> = { query ->
            when (query.lowercase()) {
                "hatsune miku", "miku" -> listOf(mikuTag)
                "舞", "dance" -> listOf(danceTag)
                else -> emptyList()
            }
        }

        // 尾部刚敲完空格时不弹候选
        assertEquals(
            TagSuggestInputContext.EMPTY,
            resolveTagSuggestInputContext("甘雨 ", searchLocal),
        )

        // 整段带空格的英文标签名优先整段命中且不留前缀
        val whole = resolveTagSuggestInputContext("hatsune miku", searchLocal)
        assertEquals("hatsune miku", whole.queryToken)
        assertEquals("", whole.retainedPrefix)
        assertEquals(listOf(mikuTag), whole.localMatches)

        // 先输关键词再空格敲新词：命中尾词并保留前置关键词
        val tailHit = resolveTagSuggestInputContext("甘雨 舞", searchLocal)
        assertEquals("舞", tailHit.queryToken)
        assertEquals("甘雨", tailHit.retainedPrefix)
        assertEquals(listOf(danceTag), tailHit.localMatches)

        // 尾词本地未命中时仍提取尾词供远端 /autocomplete/tags 补全并保留前置关键词
        val tailRemote = resolveTagSuggestInputContext("甘雨 rare_tag", searchLocal)
        assertEquals("rare_tag", tailRemote.queryToken)
        assertEquals("甘雨", tailRemote.retainedPrefix)
        assertTrue(tailRemote.localMatches.isEmpty())
    }

    @Test
    fun mergeTagSuggestionsPrefersLocalOrderAndDeduplicatesById() {
        val local = listOf(Tag(id = "hatsune_miku", type = "character"), Tag(id = "dance", type = "general"))
        val remote = listOf(Tag(id = "dance", type = "general", sensitive = true), Tag(id = "mmd", type = "general"))

        val merged = mergeTagSuggestions(localMatches = local, remoteMatches = remote)

        assertEquals(listOf("hatsune_miku", "dance", "mmd"), merged.map { it.id })
        assertEquals(false, merged[1].sensitive)
        assertEquals(emptyList<Tag>(), mergeTagSuggestions(emptyList(), emptyList()))
    }
}
