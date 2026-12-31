package me.rerere.awara.ui.component.iwara

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/** 验证共享分页加载器的状态迁移、互斥取消、手势刷新回滚以及页码边界保护。 */
class PagedListLoaderTest {
    @Test
    fun loadTransitionsToSuccessOrEmptyBasedOnResults() = runBlocking {
        var state = PagedFeedState<String>()
        var nextPager = Pager(count = 2, limit = 32, page = 0, results = listOf("a", "b"))
        val loader =
            PagedListLoader(
                scope = this,
                getState = { state },
                updateState = { state = it },
                fetchPage = { nextPager },
            )

        val firstOutcome = loader.load()?.await()
        assertTrue(firstOutcome is RefreshResult.Success)
        assertEquals(UiState.Success, state.uiState)
        assertEquals(listOf("a", "b"), state.items)
        assertEquals(2, state.total)
        assertEquals(1, state.loadedPage)

        nextPager = Pager(count = 0, limit = 32, page = 0, results = emptyList())
        val emptyOutcome = loader.load(force = true)?.await()
        assertTrue(emptyOutcome is RefreshResult.Success)
        assertEquals(UiState.Empty, state.uiState)
        assertTrue(state.items.isEmpty())
    }

    @Test
    fun refreshFailureRestoresOldItemsWhileNormalLoadEntersError() = runBlocking {
        var state =
            PagedFeedState(
                items = listOf("cached-1", "cached-2"),
                page = 1,
                limit = 32,
                total = 2,
                loadedPage = 1,
                uiState = UiState.Success,
            )
        var failRequest = true
        val loader =
            PagedListLoader(
                scope = this,
                getState = { state },
                updateState = { state = it },
                fetchPage = {
                    if (failRequest) throw IOException("network down")
                    Pager(count = 1, limit = 32, page = 0, results = listOf("fresh"))
                },
            )

        // 手势刷新失败：恢复已有条目与成功状态，并返回 Failure 提示事件
        val refreshOutcome = loader.load(refresh = true)?.await()
        assertTrue(refreshOutcome is RefreshResult.Failure)
        assertEquals(UiState.Success, state.uiState)
        assertEquals(listOf("cached-1", "cached-2"), state.items)
        assertEquals(2, state.total)

        // 非手势刷新失败：进入 Error 状态供 UiStateBox 展示重试入口
        val normalOutcome = loader.load(force = true, refresh = false)?.await()
        assertTrue(normalOutcome is RefreshResult.Failure)
        assertTrue(state.uiState is UiState.Error)

        // 重试恢复成功
        failRequest = false
        val retryOutcome = loader.load(force = true)?.await()
        assertTrue(retryOutcome is RefreshResult.Success)
        assertEquals(UiState.Success, state.uiState)
        assertEquals(listOf("fresh"), state.items)
    }

    /** 翻页失败后屏幕上是失败页，再加载时不能把上一页的作品摆回来 */
    @Test
    fun loadingAgainAfterAFailedPageDoesNotShowThePreviousPage() = runBlocking {
        val retries =
            mapOf<String, (PagedListLoader<String>) -> Deferred<RefreshResult>?>(
                "下拉刷新" to { it.load(refresh = true) },
                "点重试" to { it.load() },
                "翻到另一页" to { it.jumpPage(3) },
            )
        for ((name, retry) in retries) {
            var state = PagedFeedState<String>()
            var online = true
            val loader =
                PagedListLoader(
                    scope = this,
                    getState = { state },
                    updateState = { state = it },
                    fetchPage = { page ->
                        if (!online) throw IOException("network down")
                        Pager(count = 100, limit = 32, page = page, results = listOf("第 $page 页"))
                    },
                )
            loader.load()?.await()
            val nextPage = loader.jumpPage(2)
            assertFalse("正常翻页时留着上一页", state.waitsForFirstBatch)
            nextPage?.await()
            loader.jumpPage(1)?.await()

            online = false
            loader.jumpPage(2)?.await()
            assertTrue(state.uiState is UiState.Error)

            val failing = retry(loader)
            assertTrue("$name：等结果时显示骨架", state.waitsForFirstBatch)
            assertTrue("$name：失败要有提示", failing?.await() is RefreshResult.Failure)
            assertTrue("$name：再失败还是失败页", state.uiState is UiState.Error)

            online = true
            loader.load()?.await()
            assertEquals(name, UiState.Success, state.uiState)
            assertEquals(name, listOf("第 ${state.page} 页"), state.items)
        }
    }

    @Test
    fun nonForceLoadIsIgnoredWhileInFlightAndForceLoadCancelsPreviousRequest() = runBlocking {
        var state = PagedFeedState<String>()
        val page1Gate = CompletableDeferred<Pager<String>>()
        val page2Gate = CompletableDeferred<Pager<String>>()
        val loader =
            PagedListLoader(
                scope = this,
                getState = { state },
                updateState = { state = it },
                fetchPage = { page ->
                    when (page) {
                        1 -> page1Gate.await()
                        2 -> page2Gate.await()
                        else -> error("unexpected page $page")
                    }
                },
            )

        val firstDeferred = loader.load()
        yield()
        assertEquals(UiState.Loading, state.uiState)
        // 未指定 force 时在途并发请求应直接忽略
        assertNull(loader.load(force = false))

        // jumpPage 触发 force = true，取消第 1 页请求并加载第 2 页
        val secondDeferred = loader.jumpPage(2)
        yield()
        page2Gate.complete(Pager(count = 50, limit = 32, page = 1, results = listOf("p2")))
        page1Gate.complete(Pager(count = 50, limit = 32, page = 0, results = listOf("stale-p1")))

        assertTrue(firstDeferred!!.isCancelled)
        assertTrue(secondDeferred?.await() is RefreshResult.Success)
        assertEquals(2, state.page)
        assertEquals(2, state.loadedPage)
        assertEquals(listOf("p2"), state.items)
    }

    @Test
    fun jumpPageIgnoresInvalidOrSamePageAndReloadFromFirstPageResetsPage() = runBlocking {
        var state = PagedFeedState<String>(page = 3, loadedPage = 3)
        val requestedPages = mutableListOf<Int>()
        val loader =
            PagedListLoader(
                scope = this,
                getState = { state },
                updateState = { state = it },
                fetchPage = { page ->
                    requestedPages.add(page)
                    Pager(count = 100, limit = 32, page = page - 1, results = listOf("page-$page"))
                },
            )

        assertNull(loader.jumpPage(0))
        assertNull(loader.jumpPage(3))
        assertTrue(requestedPages.isEmpty())

        loader.reloadFromFirstPage()?.await()
        assertEquals(listOf(1), requestedPages)
        assertEquals(1, state.page)
        assertEquals(1, state.loadedPage)
        assertEquals(listOf("page-1"), state.items)
    }

    @Test
    fun probeJumpSwitchesPageWhenTargetHasResultsAndRollsBackWhenEmptyOrBadRequest() = runBlocking {
        var state =
            PagedFeedState(
                items = listOf("p1-a", "p1-b"),
                page = 1,
                limit = 24,
                total = 48, // 估算为 1/2 页，存在下一页
                loadedPage = 1,
                uiState = UiState.Success,
                allowProbeBeyondMaxPage = true,
            )
        val requestedPages = mutableListOf<Int>()
        val loader =
            PagedListLoader(
                scope = this,
                getState = { state },
                updateState = { state = it },
                fetchPage = { page ->
                    requestedPages.add(page)
                    when (page) {
                        99_999_999 -> Pager(count = 48, limit = 24, page = page - 1, results = emptyList())
                        88_888_888 ->
                            throw HttpException(
                                Response.error<Unit>(
                                    400,
                                    """{"message":"errors.badRequest"}"""
                                        .toResponseBody("application/json".toMediaType()),
                                )
                            )
                        5 -> Pager(count = 144, limit = 24, page = 4, results = listOf("p5-a"))
                        else -> error("unexpected page $page")
                    }
                },
            )

        // 1. 极端无效页码返回空列表：不切页、原列表保留、probeTarget 复原、返回 Failure
        val emptyProbe = loader.jumpPage(99_999_999)?.await()
        assertTrue(emptyProbe is RefreshResult.Failure)
        assertEquals(1, state.page)
        assertEquals(1, state.loadedPage)
        assertEquals(listOf("p1-a", "p1-b"), state.items)
        assertEquals(UiState.Success, state.uiState)
        assertNull(state.probeTarget)

        // 2. 服务端返回 400 参数越界：同样不切页并保留原列表
        val badRequestProbe = loader.jumpPage(88_888_888)?.await()
        assertTrue(badRequestProbe is RefreshResult.Failure)
        assertEquals(1, state.page)
        assertEquals(listOf("p1-a", "p1-b"), state.items)
        assertNull(state.probeTarget)

        // 3. 目标第 5 页有数据：正式切换至第 5 页并更新估算总数
        val validProbe = loader.jumpPage(5)?.await()
        assertTrue(validProbe is RefreshResult.Success)
        assertEquals(5, state.page)
        assertEquals(5, state.loadedPage)
        assertEquals(listOf("p5-a"), state.items)
        assertEquals(144, state.total)
        assertEquals(UiState.Success, state.uiState)
        assertNull(state.probeTarget)
        assertEquals(listOf(99_999_999, 88_888_888, 5), requestedPages)
    }

    @Test
    fun probeJumpRejectsLocallyOnTrueLastPageWithoutNetworkRequest() = runBlocking {
        var state =
            PagedFeedState(
                items = listOf("last-page-item"),
                page = 3,
                limit = 24,
                total = 60, // maxPage == 3，已到达真实尾页
                loadedPage = 3,
                uiState = UiState.Success,
                allowProbeBeyondMaxPage = true,
            )
        var networkCalls = 0
        val loader =
            PagedListLoader(
                scope = this,
                getState = { state },
                updateState = { state = it },
                fetchPage = {
                    networkCalls++
                    Pager(count = 60, limit = 24, page = it - 1, results = emptyList())
                },
            )

        val outcome = loader.jumpPage(4)?.await()
        assertTrue(outcome is RefreshResult.Failure)
        assertEquals(0, networkCalls)
        assertEquals(3, state.page)
        assertEquals(listOf("last-page-item"), state.items)
        assertNull(state.probeTarget)
    }

    @Test
    fun cancellingInFlightProbeForNewProbePreservesNewProbingState() = runBlocking {
        var state =
            PagedFeedState(
                items = listOf("p1"),
                page = 1,
                limit = 24,
                total = 48,
                loadedPage = 1,
                uiState = UiState.Success,
                allowProbeBeyondMaxPage = true,
            )
        val firstProbeGate = CompletableDeferred<Pager<String>>()
        val secondProbeGate = CompletableDeferred<Pager<String>>()
        val loader =
            PagedListLoader(
                scope = this,
                getState = { state },
                updateState = { state = it },
                fetchPage = { page ->
                    when (page) {
                        10 -> firstProbeGate.await()
                        4 -> secondProbeGate.await()
                        else -> error("unexpected page $page")
                    }
                },
            )

        val firstProbe = loader.jumpPage(10)
        yield()
        assertNotNull("探测期间应记下 probeTarget 并保持停留在原页", state.probeTarget)
        assertEquals(1, state.page)

        val secondProbe = loader.jumpPage(4)
        yield()
        assertTrue("旧探测应被取消", firstProbe!!.isCancelled)
        assertNotNull("旧探测取消的 finally 不得清掉新探测的 probeTarget", state.probeTarget)

        secondProbeGate.complete(Pager(count = 120, limit = 24, page = 3, results = listOf("p4")))
        val result = secondProbe?.await()
        assertTrue(result is RefreshResult.Success)
        assertNull(state.probeTarget)
        assertEquals(4, state.page)
        assertEquals(listOf("p4"), state.items)
    }

    /** 能用瀑布看的列表，每页两部，一共 10 页 */
    private class Works(scope: CoroutineScope) {
        val mode = MutableStateFlow(BrowseMode.Waterfall)
        var state = PagedFeedState<String>()
        val requested = mutableListOf<Int>()
        var isOffline = false
        var running = 0
        var mostAtOnce = 0
        val loader =
            PagedListLoader(
                scope = scope,
                getState = { state },
                updateState = { state = it },
                fetchPage = { page ->
                    requested += page
                    mostAtOnce = maxOf(mostAtOnce, ++running)
                    yield()
                    running--
                    if (isOffline) throw IOException("断网")
                    Pager(count = 20, limit = 2, page = page - 1, listOf("${page}a", "${page}b"))
                },
                waterfall = WaterfallOptions(mode, keyOf = { it }),
            )
    }

    private fun onWorks(block: suspend (Works) -> Unit) = runBlocking {
        // 列表会一直跟着浏览方式变，测试完要停下
        val following = Job()
        block(Works(CoroutineScope(coroutineContext + following)))
        following.cancel()
    }

    @Test
    fun resumingAWaterfallLoadsEveryPageUpToThere() = onWorks { works ->
        works.loader.resume(page = 3)?.await()
        assertEquals(listOf(1, 2, 3), works.requested)
        assertEquals(listOf("1a", "1b", "2a", "2b", "3a", "3b"), works.state.items)
        works.loader.loadNext()?.await()
        assertEquals("接着第 4 页", 4, works.requested.last())

        works.mode.value = BrowseMode.Paged
        yield()
        assertEquals("换成分页只留第 1 页", listOf("1a", "1b"), works.state.items)
    }

    @Test
    fun retryingAFailedResumeStillGoesBackToTheSamePlace() = onWorks { works ->
        works.isOffline = true
        works.loader.resume(page = 2)?.await()
        assertTrue(works.state.uiState is UiState.Error)
        works.isOffline = false
        works.loader.load(force = true)?.await()
        assertEquals(listOf("1a", "1b", "2a", "2b"), works.state.items)

        works.requested.clear()
        works.loader.load(refresh = true)?.await()
        assertEquals("下拉刷新照旧从第 1 页来", listOf(1), works.requested)
    }

    @Test
    fun resumingFarDownAWaterfallAsksForAFewPagesAtATime() = onWorks { works ->
        works.loader.resume(page = 9)?.await()
        assertEquals((1..9).toList(), works.requested)
        assertEquals(18, works.state.items.size)
        assertEquals(5, works.mostAtOnce)
    }
}
