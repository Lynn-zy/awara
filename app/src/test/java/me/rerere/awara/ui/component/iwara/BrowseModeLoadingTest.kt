package me.rerere.awara.ui.component.iwara

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.component.common.UiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PAGE_SIZE = 4

/** 分页和瀑布两种浏览方式的加载规则。每页 4 条，由测试决定每个请求何时返回、返回什么。 */
class BrowseModeLoadingTest {
    private data class Work(val id: Int, val author: String = "visible")

    private class Request(val page: Int) {
        val response = CompletableDeferred<Pager<Work>>()
    }

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var savedMode = BrowseMode.Waterfall.value
    private val requests = mutableListOf<Request>()
    private var feed = PagedFeedState<Work>(limit = PAGE_SIZE)
    private lateinit var store: BrowseModeStore

    @After fun tearDown() = scope.cancel()

    private fun createLoader(mode: BrowseMode): PagedListLoader<Work> {
        savedMode = mode.value
        store = BrowseModeStore(readValue = { savedMode }, writeValue = { savedMode = it })
        return PagedListLoader(
            scope = scope,
            getState = { feed },
            updateState = { feed = it },
            // 不理会取消，模拟取消后结果仍然返回的请求
            fetchPage = { page ->
                val request = Request(page).also { requests += it }
                withContext(NonCancellable) { request.response.await() }
            },
            waterfall =
                WaterfallOptions(
                    mode = store.mode,
                    keyOf = { it.id },
                    isVisible = { it.author != "blocked" },
                ),
        )
    }

    private fun works(ids: IntRange, author: String = "visible") = ids.map { Work(it, author) }

    private fun Request.returns(works: List<Work>, total: Int = 40) {
        response.complete(Pager(count = total, limit = PAGE_SIZE, page = page - 1, results = works))
    }

    private fun Request.fails() {
        response.completeExceptionally(IOException("断网"))
    }

    private val shownIds
        get() = feed.items.map { it.id }

    private val requestedPages
        get() = requests.map { it.page }

    // ---- 分页 ----

    @Test
    fun rapidTurnsOnlyShowTheLastPage() {
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4))

        loader.jumpPage(2)
        loader.jumpPage(3)
        loader.jumpPage(4)
        assertEquals("页码马上显示目标页，才能接着点", 4, feed.page)

        requests[3].returns(works(13..16))
        requests[1].returns(works(5..8))
        requests[2].returns(works(9..12))
        assertEquals(4, feed.page)
        assertEquals((13..16).toList(), shownIds)
    }

    @Test
    fun turningBackToTheShownPageCancelsTheRequest() {
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4))

        loader.jumpPage(2)
        assertNull(loader.jumpPage(1))
        assertEquals(UiState.Success, feed.uiState)
        requests[1].returns(works(5..8))

        assertEquals(1, feed.page)
        assertEquals((1..4).toList(), shownIds)
        assertEquals("第 1 页还显示着，不用再请求", listOf(1, 2), requestedPages)
    }

    @Test
    fun turningBackAfterConditionsChangedLoadsThePageAgain() {
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4))
        loader.jumpPage(3)
        requests[1].returns(works(9..12))

        // 换了排序，显示着的第 3 页是旧排序的内容，不能当成新排序的第 3 页
        loader.reloadFromFirstPage()
        loader.jumpPage(3)
        assertEquals(listOf(1, 3, 1, 3), requestedPages)
        requests[3].returns(works(29..32))
        assertEquals((29..32).toList(), shownIds)
    }

    @Test
    fun failedProbeDuringTurnStaysOnTheShownPage() {
        feed = feed.copy(allowProbeBeyondMaxPage = true)
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4))

        loader.jumpPage(2)
        loader.jumpPage(99)
        requests[2].returns(emptyList())

        assertEquals(1, feed.page)
        assertEquals(UiState.Success, feed.uiState)
        assertEquals((1..4).toList(), shownIds)
    }

    /** 总数只估算到下一页，正在翻到的那一页看起来就是最后一页，其实后面还有。 */
    @Test
    fun jumpingBeyondEstimateDuringTurnStillProbes() {
        feed = feed.copy(allowProbeBeyondMaxPage = true)
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4), total = 8)

        loader.jumpPage(2)
        loader.jumpPage(5)
        assertEquals(listOf(1, 2, 5), requestedPages)
        requests[2].returns(works(17..20), total = 24)
        requests[1].returns(works(5..8), total = 12)

        assertEquals(5, feed.page)
        assertEquals((17..20).toList(), shownIds)
    }

    /** 超出估算的页还没确认存在，但页码条要显示它，也要能从它点回来 */
    @Test
    fun aProbeShowsItsTargetAndCanBeTurnedBack() {
        feed = feed.copy(allowProbeBeyondMaxPage = true)
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4), total = 8)

        loader.jumpPage(5)
        assertEquals(5, feed.targetPage)
        assertTrue(feed.isTurningPage)
        assertEquals("确认之前还算在原来那一页", 1, feed.page)
        assertNull(loader.jumpPage(1))
        assertFalse(feed.isTurningPage)
        requests[1].returns(works(17..20), total = 24)
        assertEquals(1, feed.targetPage)
        assertEquals((1..4).toList(), shownIds)
    }

    @Test
    fun aNewBatchKnowsWhichSideItComesFrom() {
        val loader = createLoader(BrowseMode.Paged)
        fun Request.entrance(): BatchEntrance {
            returns(works(1..4))
            return feed.batchEntrance
        }
        loader.load()
        assertEquals("第一批", BatchEntrance.InPlace, requests.last().entrance())
        loader.jumpPage(3)
        assertEquals(BatchEntrance.FromNextPage, requests.last().entrance())
        loader.load(refresh = true)
        assertEquals("刷新当前页", BatchEntrance.InPlace, requests.last().entrance())
        loader.jumpPage(2)
        assertEquals(BatchEntrance.FromPreviousPage, requests.last().entrance())
        loader.reloadFromFirstPage()
        assertEquals("换条件回到第 1 页不算往前翻", BatchEntrance.InPlace, requests.last().entrance())
        loader.jumpPage(3)
        requests.last().returns(works(1..4))
        store.select(BrowseMode.Waterfall)
        assertEquals("换浏览方式", BatchEntrance.InPlace, requests.last().entrance())
    }

    @Test
    fun jumpingBeyondKnownLastPageDuringTurnIsRejectedWithoutRequest() {
        feed = feed.copy(allowProbeBeyondMaxPage = true)
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4), total = 12)
        loader.jumpPage(3)
        requests[1].returns(works(9..12), total = 12)

        loader.jumpPage(2)
        assertTrue(loader.jumpPage(99)!!.isCompleted)
        requests[2].returns(works(5..8), total = 12)
        assertEquals(listOf(1, 3, 2), requestedPages)
        assertEquals("无效的页码不影响正在进行的翻页", 2, feed.page)
    }

    @Test
    fun failedRefreshDoesNotPresentOldContentAsTheNewPage() {
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4))

        loader.jumpPage(2)
        loader.load(force = true, refresh = true)
        requests[2].fails()
        assertTrue("第 2 页没加载出来，不能算成功", feed.uiState is UiState.Error)

        loader.load(force = true)
        requests[3].returns(works(5..8))
        loader.reloadFromFirstPage()
        loader.load(force = true, refresh = true)
        requests[5].fails()
        assertTrue("新排序没加载出来，不能算成功", feed.uiState is UiState.Error)
    }

    @Test
    fun pagedModeDoesNotFillHiddenPages() {
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4, author = "blocked"))

        assertNull(loader.loadNext())
        assertEquals(listOf(1), requestedPages)
        assertEquals("总数和页数不受过滤影响", 10, feed.maxPage)
    }

    // ---- 瀑布 ----

    @Test
    fun waterfallAppendsUntilTheEnd() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4), total = 10)
        assertTrue(feed.loadsNextAutomatically)
        val batch = feed.batch

        loader.loadNext()
        assertEquals(FeedTail.Loading, feed.tail)
        assertNull("正在加载时不重复请求", loader.loadNext())
        requests[1].returns(works(5..8), total = 10)
        loader.loadNext()
        requests[2].returns(works(9..10), total = 10)

        assertEquals((1..10).toList(), shownIds)
        assertEquals(FeedTail.End, feed.tail)
        assertNull(loader.loadNext())
        assertEquals(listOf(1, 2, 3), requestedPages)
        assertEquals("接上下一页不能让列表回到开头", batch, feed.batch)
    }

    @Test
    fun emptyPageEndsTheListEvenWhenTotalSaysThereIsMore() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4), total = 40)
        loader.loadNext()
        requests[1].returns(emptyList(), total = 40)
        assertEquals(FeedTail.End, feed.tail)
    }

    @Test
    fun emptyFirstPageEndsTheList() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(emptyList(), total = 40)
        assertEquals(UiState.Empty, feed.uiState)
        assertEquals(FeedTail.End, feed.tail)
    }

    @Test
    fun onlyRefreshInterruptsTheNextPage() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        loader.loadNext()
        assertNull("普通加载不能把列表重置回第 1 页", loader.load())
        requests[1].returns(works(5..8))
        assertEquals((1..8).toList(), shownIds)
    }

    @Test
    fun failedNextPageKeepsTheListAndRetriesTheSamePage() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        loader.loadNext()
        requests[1].fails()

        assertEquals(FeedTail.Failed(UiText.Dynamic("断网")), feed.tail)
        assertEquals(UiState.Success, feed.uiState)
        assertEquals((1..4).toList(), shownIds)
        assertEquals("失败后等用户点重试", false, feed.loadsNextAutomatically)

        loader.loadNext()
        requests[2].returns(works(5..8))
        assertEquals(listOf(1, 2, 2), requestedPages)
        assertEquals((1..8).toList(), shownIds)
        assertEquals(FeedTail.Ready, feed.tail)
    }

    @Test
    fun workPushedToTheNextPageAppearsOnce() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        // 服务端插入 2 件新作品，原来第 1 页末尾的 3、4 被挤到第 2 页
        loader.loadNext()
        requests[1].returns(works(3..6))
        assertEquals((1..6).toList(), shownIds)
    }

    @Test
    fun threeHiddenPagesInARowPauseAutomaticLoading() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        loader.loadNext()
        requests[1].returns(works(5..8, author = "blocked"))
        loader.loadNext()
        requests[2].returns(works(9..12, author = "blocked"))
        assertTrue(feed.loadsNextAutomatically)
        loader.loadNext()
        // 整页都是重复的内容，同样什么都没多出来
        requests[3].returns(works(1..4))
        assertEquals(FeedTail.Paused, feed.tail)
        assertEquals(false, feed.loadsNextAutomatically)

        // 手动继续后重新数
        loader.loadNext()
        requests[4].returns(works(17..20, author = "blocked"))
        assertEquals(FeedTail.Ready, feed.tail)
        assertEquals(listOf(1, 2, 3, 4, 5), requestedPages)
    }

    @Test
    fun visiblePageRestartsTheHiddenPageCount() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4, author = "blocked"))
        loader.loadNext()
        requests[1].returns(works(5..8, author = "blocked"))
        loader.loadNext()
        requests[2].returns(works(9..12))
        loader.loadNext()
        requests[3].returns(works(13..16, author = "blocked"))
        assertEquals(FeedTail.Ready, feed.tail)
    }

    @Test
    fun firstPagesCountAsHiddenToo() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4, author = "blocked"))
        loader.loadNext()
        requests[1].returns(works(5..8, author = "blocked"))
        loader.loadNext()
        requests[2].returns(works(9..12, author = "blocked"))
        assertEquals(FeedTail.Paused, feed.tail)
    }

    // ---- 旧请求不能覆盖新内容 ----

    @Test
    fun refreshReplacesTheListAndDropsTheNextPageStillLoading() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        loader.loadNext()
        requests[1].returns(works(5..8))
        loader.loadNext()
        val batch = feed.batch

        loader.load(refresh = true)
        assertEquals("新内容到之前旧列表还在", (1..8).toList(), shownIds)
        requests[3].returns(works(101..104))
        requests[2].returns(works(9..12))

        assertEquals(listOf(1, 2, 3, 1), requestedPages)
        assertEquals((101..104).toList(), shownIds)
        assertEquals(1, feed.page)
        assertEquals(batch + 1, feed.batch)
    }

    @Test
    fun failedRefreshKeepsTheListAndCanGoOnLoading() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        loader.loadNext()
        loader.load(refresh = true)
        requests[2].fails()

        assertEquals(UiState.Success, feed.uiState)
        assertEquals((1..4).toList(), shownIds)
        assertTrue(feed.loadsNextAutomatically)
        loader.loadNext()
        assertEquals("接着加载刚才被打断的第 2 页", 2, requests.last().page)
    }

    @Test
    fun changedConditionsDropTheNextPageStillLoading() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        loader.loadNext()

        loader.reloadFromFirstPage()
        requests[2].returns(works(201..204))
        requests[1].returns(works(5..8))
        assertEquals((201..204).toList(), shownIds)
        assertEquals(1, feed.page)
    }

    // ---- 切换浏览方式 ----

    @Test
    fun switchingFromFirstPageReusesItWithoutRequest() {
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4))
        val batch = feed.batch

        store.select(BrowseMode.Waterfall)
        assertEquals(BrowseMode.Waterfall, feed.mode)
        assertEquals("换了浏览方式要回到列表开头", batch + 1, feed.batch)
        loader.loadNext()
        requests[1].returns(works(5..8))
        assertEquals((1..8).toList(), shownIds)

        store.select(BrowseMode.Paged)
        assertEquals((1..4).toList(), shownIds)
        assertEquals(1, feed.page)
        assertEquals(1, feed.loadedPage)
        assertEquals(listOf(1, 2), requestedPages)
    }

    /** 私享或已删除的作品会让一页不满。 */
    @Test
    fun switchingBackToPagedKeepsOnlyTheShortFirstPage() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..3))
        loader.loadNext()
        requests[1].returns(works(5..8))

        store.select(BrowseMode.Paged)
        assertEquals((1..3).toList(), shownIds)
    }

    @Test
    fun switchingToWaterfallFromLaterPageStartsOver() {
        val loader = createLoader(BrowseMode.Paged)
        loader.load()
        requests[0].returns(works(1..4))
        loader.jumpPage(3)
        requests[1].returns(works(9..12))

        store.select(BrowseMode.Waterfall)
        requests[2].returns(works(1..4))
        assertEquals(listOf(1, 3, 1), requestedPages)
        assertEquals((1..4).toList(), shownIds)
        assertTrue(feed.loadsNextAutomatically)
    }

    @Test
    fun switchingDropsRequestsFromTheOtherMode() {
        val loader = createLoader(BrowseMode.Waterfall)
        loader.load()
        requests[0].returns(works(1..4))
        loader.loadNext()
        store.select(BrowseMode.Paged)
        requests[1].returns(works(5..8))
        assertEquals("瀑布没加载完的下一页不能混进分页", (1..4).toList(), shownIds)

        loader.jumpPage(2)
        store.select(BrowseMode.Waterfall)
        requests[3].returns(works(1..4))
        requests[2].returns(works(5..8))
        assertEquals("分页没翻完的页不能盖掉瀑布", (1..4).toList(), shownIds)
        assertEquals(1, feed.page)
    }

    @Test
    fun switchingBeforeFirstLoadOnlyChangesTheMode() {
        createLoader(BrowseMode.Paged)
        store.select(BrowseMode.Waterfall)
        assertEquals(BrowseMode.Waterfall, feed.mode)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun modeIsSharedAndSaved() {
        createLoader(BrowseMode.Paged)
        var otherFeed = PagedFeedState<Work>()
        PagedListLoader(
            scope = scope,
            getState = { otherFeed },
            updateState = { otherFeed = it },
            fetchPage = { error("还没加载过的列表不应该发请求") },
            waterfall = WaterfallOptions(mode = store.mode, keyOf = { it.id }),
        )
        store.select(BrowseMode.Waterfall)
        assertEquals(BrowseMode.Waterfall, feed.mode)
        assertEquals(BrowseMode.Waterfall, otherFeed.mode)

        val reopened = BrowseModeStore(readValue = { savedMode }, writeValue = {})
        assertEquals(BrowseMode.Waterfall, reopened.mode.value)
        assertEquals(BrowseMode.Paged, BrowseMode.fromValue(42))
    }

    /** 请求立刻返回，并在成功回调里又发起新请求；新请求之后仍然要能被取消。 */
    @Test
    fun requestStartedFromSuccessCallbackCanStillBeCancelled() {
        val gate = CompletableDeferred<Pager<Work>>()
        var state = PagedFeedState<Work>(limit = PAGE_SIZE)
        var reloaded = false
        lateinit var loader: PagedListLoader<Work>
        loader =
            PagedListLoader(
                scope = scope,
                getState = { state },
                updateState = { state = it },
                fetchPage = { page ->
                    if (reloaded && page == 1) withContext(NonCancellable) { gate.await() }
                    else Pager(count = 40, limit = PAGE_SIZE, page = page - 1, results = works(page..page))
                },
                onSuccess = {
                    if (!reloaded) {
                        reloaded = true
                        loader.reloadFromFirstPage()
                    }
                },
            )
        loader.load()
        loader.jumpPage(3)
        gate.complete(Pager(count = 40, limit = PAGE_SIZE, page = 0, results = works(1..1)))
        assertEquals(3, state.page)
        assertEquals(listOf(3), state.items.map { it.id })
    }
}
