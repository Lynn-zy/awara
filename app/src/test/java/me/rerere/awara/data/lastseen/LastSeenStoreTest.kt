package me.rerere.awara.data.lastseen

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 来了新作品，分界就移到看过的和新来的中间；没有新作品时，一次浏览期间不动。 */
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

    private fun LastSeenStore.see(list: LastSeenList, newestHour: Int) =
        markSeen(list, hour(newestHour))

    /** 列表换上一批作品，用户看到了最上面那一部 */
    private fun LastSeenStore.load(newestHour: Int) {
        onWorksLoaded(videos, hour(newestHour))
        see(videos, newestHour)
    }

    private fun LastSeenStore.boundary(
        vararg works: Int,
        page: Int = 1,
        conditions: Any = "全部",
    ): Int? = boundary(videos, works.toList(), page, conditions, ::hour)

    private fun LastSeenStore.leaveFor(duration: Duration) {
        onAppLeft()
        now += duration
        onAppReturned()
    }

    @Test
    fun theFirstVisitStartsWithoutABoundary() {
        val store = launch()
        assertNull("还没看到作品", store.divider(videos))
        store.see(videos, 5)
        assertNull("看过一批以后也不能冒出来", store.divider(videos))
    }

    @Test
    fun aVisitThatMarksWorksBeforeAskingStillHasNoBoundary() {
        val store = launch()
        store.see(videos, 5)
        assertNull(store.divider(videos))
    }

    @Test
    fun theBoundaryStaysWhileTheRecordMovesOn() {
        launch().see(videos, 5)
        val firstSeenAt = now
        now += Duration.ofHours(15)

        val second = launch()
        val boundary = LastSeen(hour(5), firstSeenAt)
        assertEquals(boundary, second.divider(videos))
        second.see(videos, 9)
        second.see(videos, 3)
        second.leaveFor(Duration.ofMinutes(30))
        assertEquals("往下看、离开一小会儿都不动", boundary, second.divider(videos))
        assertEquals("还是同一次浏览", 0, second.visit.value)

        assertEquals("重新启动后从看到过的最新一部开始", hour(9), launch().divider(videos)?.newestWorkAt)
    }

    @Test
    fun newWorksMoveTheBoundaryBelowThem() {
        launch().see(videos, 5)
        val yesterday = LastSeen(hour(5), now)
        now += Duration.ofHours(15)

        val store = launch()
        store.load(9)
        now += Duration.ofMinutes(40)
        store.load(3)
        store.load(9)
        assertEquals("翻到后面再翻回来，没有更新的", yesterday, store.divider(videos))

        store.load(11)
        val moved = LastSeen(hour(9), now)
        assertEquals("来了更新的，移到刚才看过的最新一部", moved, store.divider(videos))
        now += Duration.ofMinutes(5)
        store.load(11)
        assertEquals("再刷新没有更新的", moved, store.divider(videos))
        store.load(12)
        assertEquals("又来了更新的", LastSeen(hour(11), now), store.divider(videos))
    }

    @Test
    fun newWorksGiveTheFirstVisitABoundaryToo() {
        val store = launch()
        store.load(5)
        assertNull("第一批都是第一次看到", store.divider(videos))
        store.load(6)
        assertEquals(LastSeen(hour(5), now), store.divider(videos))
    }

    /** 隔了很久回来，列表还是走之前的内容，下拉刷新才有新作品 */
    @Test
    fun refreshingAfterALongAbsenceKeepsTheTimeOfLeaving() {
        val store = launch()
        store.load(5)
        val left = LastSeen(hour(5), now)
        store.leaveFor(Duration.ofHours(3))
        store.load(5)
        store.load(9)
        assertEquals(left, store.divider(videos))
    }

    @Test
    fun aMovedBoundaryCountsItsPagesFromTheStart() {
        launch().see(videos, 10)
        val store = launch()
        store.load(14)
        assertNull("前两页全是新的", store.boundary(14, 13) ?: store.boundary(12, 11, page = 2))
        assertEquals("第 3 页最上面", 10, store.boundary(10, 9, page = 3))

        store.load(16)
        assertNull("第 1 页全是新来的", store.boundary(16, 15))
        assertNull("直接跳到第 3 页，不能还有一条", store.boundary(12, 11, page = 3))
        assertEquals("移到了第 2 页", 14, store.boundary(14, 13, page = 2))
    }

    @Test
    fun comingBackAfterALongTimeStartsANewVisit() {
        val store = launch()
        store.see(videos, 5)
        val seenAt = now
        store.leaveFor(Duration.ofMinutes(31))
        assertEquals("通知界面重新读", 1, store.visit.value)
        assertEquals(LastSeen(hour(5), seenAt), store.divider(videos))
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

    /** 后台下载时进程不会退出，划掉应用再打开，对象还是原来那个 */
    @Test
    fun openingTheAppAgainStartsANewVisitEvenIfItNeverStopped() {
        val store = launch()
        store.see(videos, 5)
        store.onAppLeft()
        store.startVisit()
        store.onAppReturned()
        assertEquals("只算一次", 1, store.visit.value)
        assertEquals(hour(5), store.divider(videos)?.newestWorkAt)
    }

    @Test
    fun aBoundaryBetweenPagesIsRememberedDuringTheVisit() {
        launch().see(videos, 10)
        val store = launch()
        assertNull("第 1 页全是新的", store.boundary(13, 12, 11))
        assertEquals("第 2 页最上面", 10, store.boundary(10, 9, page = 2))
        assertNull("第 3 页都在分界后面", store.boundary(7, 6, page = 3))
        assertEquals("翻回来还在", 10, store.boundary(10, 9, page = 2))
    }

    @Test
    fun otherConditionsCountTheirPagesFromTheStart() {
        launch().see(videos, 10)
        val store = launch()
        assertNull(store.boundary(13, 12, 11))
        assertEquals("换了标签，第 1 页就有分界", 9, store.boundary(12, 9, conditions = "标签"))
        assertNull("第 2 页不能再有一条", store.boundary(8, 7, page = 2, conditions = "标签"))
    }

    @Test
    fun everyListAndAccountHasItsOwnRecord() {
        val alice = LastSeenList("subscribed_videos", accountId = "alice")
        val bob = alice.copy(accountId = "bob")
        val store = launch()
        store.see(videos, 5)
        store.see(alice, 7)
        val next = launch()
        assertEquals(hour(5), next.divider(videos)?.newestWorkAt)
        assertNull("图片没看过", next.divider(images))
        assertEquals(hour(7), next.divider(alice)?.newestWorkAt)
        assertNull("另一个账号没看过", next.divider(bob))
    }

    @Test
    fun anUnreadableRecordCountsAsNone() {
        launch().see(videos, 5)
        for (broken in listOf("乱码", "{}", """{"newestWorkAt":"昨天","seenAt":"今天"}""")) {
            saved.keys.toList().forEach { saved[it] = broken }
            assertNull(broken, launch().divider(videos))
        }
    }
}
