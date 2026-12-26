package me.rerere.awara.ui.page.user

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.search.composeIwaraSearchQuery
import me.rerere.awara.data.search.parseYearMonthToSearchDateRange
import me.rerere.awara.ui.component.iwara.IwaraAdminBadgeColor
import me.rerere.awara.ui.component.iwara.IwaraModeratorBadgeColor
import me.rerere.awara.ui.component.iwara.IwaraPremiumBadgeColor
import me.rerere.awara.ui.component.iwara.UserRoleBadge
import me.rerere.awara.ui.component.iwara.UserRoleBadgeKind
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.resolveUserRoleBadgeColors
import me.rerere.awara.ui.component.iwara.resolveUserRoleBadges
import me.rerere.awara.ui.page.follow.FollowTab
import me.rerere.awara.util.formatCompactCount
import me.rerere.awara.util.formatShortDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证作者详情页的作品列表参数构建、作者内搜索查询拼装、排序退化、路由枚举与计数格式化行为。 */
class UserAuthorProfileFeaturesTest {

    @Test
    fun buildAuthorMediaListParamsStripsRatingAndNormalizesTagsAndSort() {
        val params =
            buildAuthorMediaListParams(
                userId = "author-1",
                page = 2,
                sort = SearchSort.LIKES,
                filters =
                    listOf(
                        FilterValue(FilterKeys.RATING, "ecchi"),
                        FilterValue(FilterKeys.TAGS, "mmd"),
                        FilterValue(FilterKeys.TAGS, "dance"),
                        FilterValue(FilterKeys.TAGS, "mmd"),
                        FilterValue(FilterKeys.DATE, "2025-03"),
                    ),
            )
        assertEquals(
            mapOf(
                "tags" to "mmd,dance",
                "date" to "2025-03",
                "page" to "2",
                "sort" to "likes",
                "user" to "author-1",
                "limit" to "32",
            ),
            params,
        )

        // 搜索模式专属的 relevance 排序在普通列表接口下回退为 date
        val fallbackParams =
            buildAuthorMediaListParams(
                userId = "author-1",
                page = 0,
                sort = SearchSort.RELEVANCE,
                filters = emptyList(),
            )
        assertEquals("date", fallbackParams["sort"])
    }

    @Test
    fun parseYearMonthToSearchDateRangeHandlesYearMonthLeapYearAndInvalidInput() {
        val fullYear = parseYearMonthToSearchDateRange("2025")
        assertEquals(LocalDate.of(2025, 1, 1).toEpochDay(), fullYear.fromEpochDay)
        assertEquals(LocalDate.of(2025, 12, 31).toEpochDay(), fullYear.toEpochDay)

        val leapFeb = parseYearMonthToSearchDateRange("2024-02")
        assertEquals(LocalDate.of(2024, 2, 1).toEpochDay(), leapFeb.fromEpochDay)
        assertEquals(LocalDate.of(2024, 2, 29).toEpochDay(), leapFeb.toEpochDay)

        assertTrue(parseYearMonthToSearchDateRange("2025-13").isEmpty)
        assertTrue(parseYearMonthToSearchDateRange("invalid").isEmpty)
    }

    @Test
    fun composeAuthorSearchQueryKeepsKeywordBeforeBraceFilters() {
        val query =
            composeIwaraSearchQuery(
                keyword = "初音",
                tags = listOf("mmd", "4k"),
                dateRange = parseYearMonthToSearchDateRange("2025-01"),
                exactMatch = true,
                author = "creator_name",
                zoneId = ZoneOffset.UTC,
            )
        assertEquals(
            """"初音" {author:creator_name} {tags:[mmd]} {tags:[4k]} {date: [1735689600..1738367999]}""",
            query,
        )

        val viaHelper =
            buildAuthorSearchQuery(
                keyword = "dance",
                username = "creator_name",
                filters =
                    listOf(
                        FilterValue(FilterKeys.TAGS, "mmd"),
                        FilterValue(FilterKeys.RATING, "general"),
                    ),
            )
        assertEquals("dance {author:creator_name} {tags:[mmd]}", viaHelper)
    }

    @Test
    fun resolveAuthorSearchSortMapsUnsupportedListSortsToRelevance() {
        assertEquals(SearchSort.DATE, resolveAuthorSearchSort(SearchSort.DATE))
        assertEquals(SearchSort.VIEWS, resolveAuthorSearchSort(SearchSort.VIEWS))
        assertEquals(SearchSort.LIKES, resolveAuthorSearchSort(SearchSort.LIKES))
        assertEquals(SearchSort.RELEVANCE, resolveAuthorSearchSort(SearchSort.TRENDING))
        assertEquals(SearchSort.RELEVANCE, resolveAuthorSearchSort(SearchSort.POPULARITY))
        assertEquals(SearchSort.RELEVANCE, resolveAuthorSearchSort(SearchSort.RELEVANCE))
    }

    @Test
    fun followTabResolvesRouteParamWithFallbackToFollowing() {
        assertEquals(FollowTab.FOLLOWER, FollowTab.fromRouteParam("follower"))
        assertEquals(FollowTab.FOLLOWER, FollowTab.fromRouteParam("FOLLOWER"))
        assertEquals(FollowTab.FOLLOWING, FollowTab.fromRouteParam("following"))
        assertEquals(FollowTab.FOLLOWING, FollowTab.fromRouteParam(null))
        assertEquals(FollowTab.FOLLOWING, FollowTab.fromRouteParam("unknown"))
        assertEquals(0, FollowTab.FOLLOWING.pageIndex)
        assertEquals(1, FollowTab.FOLLOWER.pageIndex)
    }

    @Test
    fun formatCompactCountFormatsHundredsThousandsAndMillions() {
        assertEquals("0", formatCompactCount(0))
        assertEquals("999", formatCompactCount(999))
        assertEquals("1K", formatCompactCount(1_000))
        assertEquals("1.5K", formatCompactCount(1_500))
        assertEquals("12.3K", formatCompactCount(12_345))
        assertEquals("1M", formatCompactCount(1_000_000))
        assertEquals("2.4M", formatCompactCount(2_400_000))
    }

    @Test
    fun shortDateTimeOmitsSecondsAndUsesDateAcrossYears() {
        val now = Instant.parse("2026-12-11T09:30:00Z")
        val sameYear = Instant.parse("2026-12-11T08:18:49Z")
        val previousYear = Instant.parse("2025-04-05T14:22:10Z")

        assertEquals("12-11 08:18", formatShortDateTime(sameYear, now = now, zoneId = ZoneOffset.UTC))
        assertEquals(
            "2025-04-05",
            formatShortDateTime(previousYear, now = now, zoneId = ZoneOffset.UTC),
        )
    }

    @Test
    fun resolveUserProfileBadgesHidesDefaultUserRoleAndMapsSpecialRoles() {
        fun sampleUser(role: String, premium: Boolean = false) =
            User(
                id = "u1",
                username = "tester",
                name = "Tester",
                createdAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH,
                deletedAt = null,
                followedBy = false,
                following = false,
                friend = false,
                premium = premium,
                role = role,
                seenAt = null,
                avatar = null,
            )

        assertTrue(resolveUserRoleBadges(sampleUser("user")).isEmpty())
        assertEquals(
            listOf(UserRoleBadge(UserRoleBadgeKind.LIMITED, labelResId = R.string.user_role_limited)),
            resolveUserRoleBadges(sampleUser("limited")),
        )
        assertEquals(
            listOf(
                UserRoleBadge(UserRoleBadgeKind.MODERATOR, labelResId = R.string.user_role_officer),
                UserRoleBadge(UserRoleBadgeKind.PREMIUM, labelResId = R.string.premium),
            ),
            resolveUserRoleBadges(sampleUser("officer", premium = true)),
        )
        assertEquals(
            listOf(UserRoleBadge(UserRoleBadgeKind.MODERATOR, labelResId = R.string.user_role_moderator)),
            resolveUserRoleBadges(sampleUser("moderator")),
        )
        assertEquals(
            listOf(UserRoleBadge(UserRoleBadgeKind.MODERATOR, labelResId = R.string.user_role_janitor)),
            resolveUserRoleBadges(sampleUser("janitor")),
        )
        assertEquals(
            listOf(UserRoleBadge(UserRoleBadgeKind.RESTRICTED, labelResId = R.string.user_role_restricted)),
            resolveUserRoleBadges(sampleUser("restricted")),
        )
        assertEquals(
            listOf(UserRoleBadge(UserRoleBadgeKind.ADMIN, labelResId = R.string.user_role_admin)),
            resolveUserRoleBadges(sampleUser("admin")),
        )
        assertEquals(
            listOf(UserRoleBadge(UserRoleBadgeKind.CUSTOM, rawLabel = "creator")),
            resolveUserRoleBadges(sampleUser("creator")),
        )
    }

    @Test
    fun resolveUserRoleBadgeColorsFollowsOfficialIwaraPalette() {
        val darkScheme = darkColorScheme()
        val lightScheme = lightColorScheme()

        val adminDark = resolveUserRoleBadgeColors(UserRoleBadgeKind.ADMIN, true, darkScheme)
        assertEquals(IwaraAdminBadgeColor.red, adminDark.containerColor.red, 0.001f)
        assertEquals(IwaraAdminBadgeColor.green, adminDark.containerColor.green, 0.001f)
        assertEquals(IwaraAdminBadgeColor.blue, adminDark.containerColor.blue, 0.001f)

        val modDark = resolveUserRoleBadgeColors(UserRoleBadgeKind.MODERATOR, true, darkScheme)
        assertEquals(IwaraModeratorBadgeColor.red, modDark.containerColor.red, 0.001f)
        assertEquals(IwaraModeratorBadgeColor.green, modDark.containerColor.green, 0.001f)
        assertEquals(IwaraModeratorBadgeColor.blue, modDark.containerColor.blue, 0.001f)

        val premiumLight = resolveUserRoleBadgeColors(UserRoleBadgeKind.PREMIUM, false, lightScheme)
        assertEquals(IwaraPremiumBadgeColor.red, premiumLight.containerColor.red, 0.001f)
        assertEquals(IwaraPremiumBadgeColor.green, premiumLight.containerColor.green, 0.001f)
        assertEquals(IwaraPremiumBadgeColor.blue, premiumLight.containerColor.blue, 0.001f)

        val restricted = resolveUserRoleBadgeColors(UserRoleBadgeKind.RESTRICTED, true, darkScheme)
        assertEquals(darkScheme.errorContainer, restricted.containerColor)
        assertEquals(darkScheme.onErrorContainer, restricted.contentColor)
    }
}
