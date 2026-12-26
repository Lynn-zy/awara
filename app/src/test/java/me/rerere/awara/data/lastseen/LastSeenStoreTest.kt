package me.rerere.awara.data.lastseen

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 一次浏览期间分界不动，下次浏览从看到过的地方开始。 */
class LastSeenStoreTest {
    private val videos = LastSeenList.DiscoverVideos
    private val images = LastSeenList.DiscoverImages
    private val saved = mutableMapOf<String, String>()
    private var now = Instant.parse("2026-12-26T08:12:00Z")

    /** 每次调用相当于重新启动一次应用，保存的内容还在 */
    private fun launch() =
        LastSeenStore(
            readText = { saved[it].orEmpty() },
            writeText = { key, text -> saved[key] = text },
            now = { now },
        )

    private fun hour(value: Int): Instant = Instant.EPOCH + Duration.ofHours(value.toLong())

    private fun LastSeenStore.see(list: LastSeenList, vararg hours: Int) =
        markSeen(list, hours.map(::hour))

    private fun LastSeenStore.leaveFor(duration: Duration) {
        onAppLeft()
        now += duration
        onAppReturned()
    }

    @Test
    fun theFirstVisitNeverHasABoundary() {
        val store = launch()
        assertNull("还没看到作品", store.atVisitStart(videos))
        store.see(videos, 5, 4)
        assertNull("看过一批以后也不能冒出来", store.atVisitStart(videos))
    }

    @Test
    fun aVisitThatMarksWorksBeforeAskingStillHasNoBoundary() {
        val store = launch()
        store.see(videos, 5, 4)
        assertNull(store.atVisitStart(videos))
    }

    @Test
    fun theBoundaryStaysWhileTheRecordMovesOn() {
        launch().see(videos, 5, 4)
        val firstSeenAt = now
        now += Duration.ofHours(15)

        val second = launch()
        val boundary = LastSeen(hour(5), firstSeenAt)
        assertEquals(boundary, second.atVisitStart(videos))
        second.see(videos, 9, 8, 7)
        second.see(videos, 3, 2)
        second.leaveFor(Duration.ofMinutes(30))
        assertEquals("刷新、翻页、离开一小会儿都不动", boundary, second.atVisitStart(videos))
        assertEquals("还是同一次浏览", 0, second.visit.value)

        assertEquals("重新启动后从看到过的最新一部开始", hour(9), launch().atVisitStart(videos)?.newestWorkAt)
    }

    @Test
    fun comingBackAfterALongTimeStartsANewVisit() {
        val store = launch()
        store.see(videos, 5)
        val seenAt = now
        store.leaveFor(Duration.ofMinutes(31))
        assertEquals("通知界面重新读", 1, store.visit.value)
        assertEquals(LastSeen(hour(5), seenAt), store.atVisitStart(videos))
    }

    @Test
    fun returningWithoutLeavingChangesNothing() {
        val store = launch()
        store.onAppReturned()
        store.leaveFor(Duration.ofMinutes(5))
        now += Duration.ofHours(2)
        store.onAppReturned()
        assertEquals("刚启动，以及回来以后一直在前台放着，都不算新的一次", 0, store.visit.value)
    }

    @Test
    fun everyListAndAccountHasItsOwnRecord() {
        val alice = LastSeenList("subscribed_videos", accountId = "alice")
        val bob = alice.copy(accountId = "bob")
        val store = launch()
        store.see(videos, 5)
        store.see(alice, 7)
        val next = launch()
        assertEquals(hour(5), next.atVisitStart(videos)?.newestWorkAt)
        assertNull("图片没看过", next.atVisitStart(images))
        assertEquals(hour(7), next.atVisitStart(alice)?.newestWorkAt)
        assertNull("另一个账号没看过", next.atVisitStart(bob))
    }

    @Test
    fun anUnreadableRecordCountsAsNone() {
        launch().see(videos, 5)
        for (broken in listOf("乱码", "{}", """{"newestWorkAt":"昨天","seenAt":"今天"}""")) {
            saved.keys.toList().forEach { saved[it] = broken }
            assertNull(broken, launch().atVisitStart(videos))
        }
    }
}
