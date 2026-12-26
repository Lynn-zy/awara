package me.rerere.awara.data.lastseen

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 什么时候算新的一次浏览、分界在哪一部前面、记录怎么往前推。 */
class LastSeenTest {
    private val seenAt = Instant.parse("2026-12-25T08:12:00Z")
    private val now = Instant.parse("2026-12-26T09:00:00Z")

    /** 发布时间就是第几小时，数字越大越新；上次看到第 10 小时的作品 */
    private val lastSeen = LastSeen(newestWorkAt = hour(10), seenAt = seenAt)

    private fun hour(value: Int): Instant = Instant.EPOCH + Duration.ofHours(value.toLong())

    private fun boundary(vararg works: Int, page: Int = 1, newPages: Int = 0): Int? =
        lastSeen.firstSeenWork(works.toList(), page, newPages, ::hour)

    private fun newPages(known: Int, page: Int, vararg works: Int): Int =
        lastSeen.newPagesAfter(known, works.toList(), page, ::hour)

    @Test
    fun onlyLeavingForMoreThanHalfAnHourStartsANewVisit() {
        assertFalse("刚离开就回来", startsNewVisit(now, now))
        assertFalse("正好 30 分钟", startsNewVisit(now, now + Duration.ofMinutes(30)))
        assertTrue("超过 30 分钟", startsNewVisit(now, now + Duration.ofMinutes(30) + Duration.ofMillis(1)))
        assertTrue("隔天", startsNewVisit(now, now + Duration.ofDays(1)))
        assertFalse("离开期间时钟被往回调", startsNewVisit(now, now - Duration.ofHours(1)))
    }

    @Test
    fun theFirstRecordKeepsTheNewestWorkAndTheTime() {
        val none: LastSeen? = null
        assertEquals(LastSeen(hour(7), now), none.afterSeeing(listOf(hour(5), hour(7), hour(6)), now))
        assertNull("一部作品都没看到", none.afterSeeing(emptyList(), now))
    }

    @Test
    fun theRecordOnlyMovesToNewerWorks() {
        assertEquals("看到更新的", LastSeen(hour(12), now), lastSeen.afterSeeing(listOf(hour(12), hour(9)), now))
        assertEquals("翻看旧作品只更新时间", LastSeen(hour(10), now), lastSeen.afterSeeing(listOf(hour(3), hour(2)), now))
        assertEquals("空列表不算浏览过", lastSeen, lastSeen.afterSeeing(emptyList(), now))
    }

    @Test
    fun theBoundaryIsTheNewestWorkAlreadySeen() {
        assertEquals("上次最新的那一部还在", 10, boundary(12, 11, 10, 9))
        assertEquals("上次最新的那一部被删了", 9, boundary(12, 11, 9, 8))
        assertEquals("没有新作品时在最上面", 10, boundary(10, 9, 8))
        assertNull("一整页都是新的，分界在后面", boundary(14, 13, 12))
        assertNull("空列表", boundary())
    }

    @Test
    fun aWorkOutOfOrderDoesNotPushNewWorksBelowTheBoundary() {
        assertEquals(10, boundary(13, 4, 12, 10, 9))
    }

    @Test
    fun laterPagesShowTheBoundaryOnlyWhereItReallyIs() {
        assertEquals("分界在第 2 页中间", 10, boundary(11, 10, 9, page = 2, newPages = 1))
        assertEquals("跳过了前面的页，分界也在这一页中间", 10, boundary(11, 10, 9, page = 5, newPages = 1))
        assertEquals("第 1 页全是新的，分界正好在两页之间", 10, boundary(10, 9, page = 2, newPages = 1))
        assertNull("第 1 页已经有分界", boundary(9, 8, page = 2, newPages = 0))
        assertNull("中间隔着没看过的页，不能乱放", boundary(9, 8, page = 4, newPages = 1))
    }

    @Test
    fun pagesFullOfNewWorksAreCountedFromTheFirst() {
        assertEquals("第 1 页全是新的", 1, newPages(0, page = 1, 14, 13))
        assertEquals("直接跳到第 3 页还全是新的，前面两页也是", 3, newPages(1, page = 3, 12, 11))
        assertEquals("往回翻不会变少", 3, newPages(3, page = 1, 16, 15))
        assertEquals("这一页有看过的", 1, newPages(1, page = 2, 11, 10))
        assertEquals("空页什么都说明不了", 1, newPages(1, page = 2))
    }
}
