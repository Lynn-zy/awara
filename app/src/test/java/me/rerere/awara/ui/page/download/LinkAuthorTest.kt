package me.rerere.awara.ui.page.download

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.canLinkAuthor
import me.rerere.awara.data.source.Pager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证未知作者与手动关联作者的权限判定、`@xxx` 输入净化及已销号作者默认头像回退逻辑。
 */
class LinkAuthorTest {

    @Test
    fun canLinkAuthorOnlyAllowsUnknownOrManuallyLinkedItems() {
        val unknownItem =
            DownloadItem(
                id = 1,
                title = "未知作者视频",
                thumbnail = "",
                uri = "content://1",
                type = DownloadType.VIDEO,
                resourceId = "res1",
                time = Instant.EPOCH,
                authorId = "",
                manualAuthor = false,
            )
        val officialAuthorItem =
            unknownItem.copy(id = 2, authorId = "official_user", manualAuthor = false)
        val manualLinkedItem =
            unknownItem.copy(id = 3, authorId = "linked_user", manualAuthor = true)

        assertTrue(unknownItem.canLinkAuthor)
        assertFalse(officialAuthorItem.canLinkAuthor)
        assertTrue(manualLinkedItem.canLinkAuthor)
    }

    @Test
    fun normalizeAuthorHandleExtractsUsernameAndRejectsInvalidInput() {
        assertEquals("mmd_creator", normalizeAuthorHandle("@mmd_creator"))
        assertEquals("mmd_creator", normalizeAuthorHandle("  @@mmd_creator  "))
        assertEquals(
            "mmd_creator",
            normalizeAuthorHandle("https://www.iwara.tv/profile/mmd_creator/videos"),
        )
        assertEquals("user.test", normalizeAuthorHandle("https://iwara.tv/user/user.test"))

        assertNull(normalizeAuthorHandle(""))
        assertNull(normalizeAuthorHandle("   @@@   "))
        assertNull(normalizeAuthorHandle("bad handle with space"))
        assertNull(normalizeAuthorHandle("bad/slash"))
    }

    @Test
    fun searchOnlineAuthorsPrioritizesExactProfileAndBuildsExplicitFallbackOnlyWhenUnmatched() =
        runBlocking {
            val now = Instant.ofEpochSecond(1700000000L)
            val exactUser =
                User(
                    id = "u1",
                    username = "active_author",
                    name = "在线真实昵称",
                    createdAt = now,
                    deletedAt = null,
                    followedBy = false,
                    following = false,
                    friend = false,
                    premium = true,
                    role = "user",
                    seenAt = null,
                    updatedAt = now,
                    avatar =
                        File(
                            id = "av99",
                            mime = "image/jpeg",
                            name = "me.jpg",
                            path = "",
                            type = "image",
                        ),
                )
            val fuzzyUser = exactUser.copy(id = "u2", username = "active_author_2", name = "相似作者")

            // 1. 精确 ID 命中：置顶去重，不生成离线兜底项
            val activeSearch =
                searchOnlineAuthorsForLink(
                    rawQuery = "@active_author",
                    searchUsers = { query ->
                        assertEquals("active_author", query)
                        Pager(count = 2, limit = 32, page = 0, results = listOf(fuzzyUser, exactUser))
                    },
                    fetchProfile = {
                        ProfileDto(user = exactUser, header = null, updatedAt = now, body = null)
                    },
                )
            assertEquals(
                listOf("active_author", "active_author_2"),
                activeSearch.candidates.map { it.authorId },
            )
            assertEquals("在线真实昵称", activeSearch.candidates.first().authorName)
            assertEquals(
                "https://i.iwara.tv/image/avatar/av99/me.jpg",
                activeSearch.candidates.first().authorAvatar,
            )
            assertNull(activeSearch.fallbackAuthor)
            assertNull(activeSearch.errorMessage)

            // 2. 模糊昵称命中在线候选（无精确同名 handle）时，不追加矛盾的兜底卡，并透传总匹配数
            val fuzzyOnly =
                searchOnlineAuthorsForLink(
                    rawQuery = "相似作者",
                    searchUsers = { Pager(count = 45, limit = 32, page = 0, results = listOf(fuzzyUser)) },
                    fetchProfile = { throw IOException("HTTP 404 Not Found") },
                )
            assertEquals(listOf("active_author_2"), fuzzyOnly.candidates.map { it.authorId })
            assertEquals(45, fuzzyOnly.totalOnlineCount)
            assertNull(fuzzyOnly.fallbackAuthor)

            // 3. 已销号作者（搜索为空且档案 404）：生成显式兜底项，使用 Iwara 默认头像
            val deletedSearch =
                searchOnlineAuthorsForLink(
                    rawQuery = "@gone_creator",
                    searchUsers = { Pager(count = 0, limit = 32, page = 0, results = emptyList()) },
                    fetchProfile = { throw IOException("HTTP 404 Not Found") },
                )
            assertTrue(deletedSearch.candidates.isEmpty())
            assertNotNull(deletedSearch.fallbackAuthor)
            assertFalse(deletedSearch.fallbackAuthor!!.resolvedOnline)
            assertTrue(deletedSearch.fallbackAuthor!!.usesDefaultAvatar)
            assertEquals("gone_creator", deletedSearch.fallbackAuthor!!.authorId)
            assertEquals("gone_creator", deletedSearch.fallbackAuthor!!.authorName)
            assertEquals(
                "https://iwara.tv/images/default-avatar.jpg",
                deletedSearch.fallbackAuthor!!.authorAvatar,
            )

            // 4. 兜底命中本地已有分组的真实头像时，usesDefaultAvatar 为 false
            val cachedLocalGroup =
                DownloadAuthorGroup(
                    authorId = "gone_creator",
                    authorName = "缓存昵称",
                    avatar = "https://i.iwara.tv/image/avatar/local/a.jpg",
                    items = emptyList(),
                    totalBytes = 100L,
                    latestDownloadTime = now,
                )
            val localFallbackSearch =
                searchOnlineAuthorsForLink(
                    rawQuery = "@gone_creator",
                    existingAuthors = listOf(cachedLocalGroup),
                    searchUsers = { Pager(count = 0, limit = 32, page = 0, results = emptyList()) },
                    fetchProfile = { throw IOException("HTTP 404 Not Found") },
                )
            assertNotNull(localFallbackSearch.fallbackAuthor)
            assertFalse(localFallbackSearch.fallbackAuthor!!.usesDefaultAvatar)
            assertEquals("缓存昵称", localFallbackSearch.fallbackAuthor!!.authorName)
            assertEquals(
                "https://i.iwara.tv/image/avatar/local/a.jpg",
                localFallbackSearch.fallbackAuthor!!.authorAvatar,
            )

            // 5. 含空格的昵称模糊搜索失败时，不生成非法 handle 兜底项，并保留错误原因
            val nicknameFailed =
                searchOnlineAuthorsForLink(
                    rawQuery = "Miku Dance",
                    searchUsers = { throw IOException("network timeout") },
                    fetchProfile = { error("should not fetch profile for nickname with spaces") },
                )
            assertTrue(nicknameFailed.candidates.isEmpty())
            assertNull(nicknameFailed.fallbackAuthor)
            assertEquals("network timeout", nicknameFailed.errorMessage)
        }

    @Test
    fun sortAndFilterExistingAuthorGroupsSortsAtoZAndMatchesNameOrId() {
        val now = Instant.ofEpochSecond(1700000000L)
        fun group(id: String, name: String): DownloadAuthorGroup =
            DownloadAuthorGroup(
                authorId = id,
                authorName = name,
                avatar = "",
                items = emptyList(),
                totalBytes = 0L,
                latestDownloadTime = now,
            )

        val raw =
            listOf(
                group(id = "", name = ""),
                group(id = "z_creator", name = "Zeta"),
                group(id = "b_id", name = "beta_artist"),
                group(id = "a_id", name = "Alpha"),
                group(id = "c_only_id", name = ""),
            )

        val sortedAll = sortAndFilterExistingAuthorGroups(raw)
        assertEquals(listOf("a_id", "b_id", "c_only_id", "z_creator"), sortedAll.map { it.authorId })

        val byName = sortAndFilterExistingAuthorGroups(raw, "ALPHA")
        assertEquals(listOf("a_id"), byName.map { it.authorId })

        val byIdWithAt = sortAndFilterExistingAuthorGroups(raw, "@c_only")
        assertEquals(listOf("c_only_id"), byIdWithAt.map { it.authorId })

        val byIdPlain = sortAndFilterExistingAuthorGroups(raw, "z_cre")
        assertEquals(listOf("z_creator"), byIdPlain.map { it.authorId })

        assertTrue(sortAndFilterExistingAuthorGroups(raw, "nonexistent").isEmpty())
    }
}
