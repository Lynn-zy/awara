package me.rerere.awara.ui.page.search

import android.os.Looper
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.outlined.Star
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.SavedStateHandle
import java.net.InetAddress
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.SearchType
import me.rerere.awara.data.search.SearchDateRange
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.iwara.DefaultWorkSortItems
import me.rerere.awara.ui.component.iwara.param.calculateSortMenuPosition
import me.rerere.awara.ui.component.iwara.param.sort.sortOptionIcon
import me.rerere.awara.ui.component.iwara.param.sort.toSortOption
import me.rerere.awara.util.SerializationConverterFactory
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import retrofit2.Retrofit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SearchSortTest {
    private fun viewModel(
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        baseUrl: String = "http://127.0.0.1:1/",
        exactMatchStore: MutableList<Boolean> = mutableListOf(true),
    ): SearchVM {
        val api =
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .addConverterFactory(SerializationConverterFactory.create())
                .build()
                .create(IwaraAPI::class.java)
        return SearchVM.createForTest(
            savedStateHandle = savedStateHandle,
            mediaRepo = MediaRepo(OkHttpClient(), api),
            readExactMatch = { exactMatchStore.last() },
            writeExactMatch = { exactMatchStore.add(it) },
        )
    }

    private fun drainMainLooperUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun sortMenuStaysAnchoredCloseAboveBottomBarAndFlipsBelowNearTop() {
        val windowSize = IntSize(width = 1080, height = 2200)
        val popupSize = IntSize(width = 320, height = 560)
        val gapPx = 18
        val edgeMarginPx = 24

        // 底部 PaginationBar 按钮（距底边仅 120px）：应紧贴按钮上方 gapPx，而非被 48dp 安全距顶飞
        val bottomAnchor = IntRect(left = 24, top = 2040, right = 300, bottom = 2160)
        val abovePos =
            calculateSortMenuPosition(
                anchorBounds = bottomAnchor,
                windowSize = windowSize,
                popupContentSize = popupSize,
                gapPx = gapPx,
                edgeMarginPx = edgeMarginPx,
            )
        assertEquals(IntOffset(x = 24, y = 2040 - 560 - 18), abovePos)

        // 顶部空间不足时自动下翻紧贴按钮下方
        val topAnchor = IntRect(left = 24, top = 120, right = 300, bottom = 240)
        val belowPos =
            calculateSortMenuPosition(
                anchorBounds = topAnchor,
                windowSize = windowSize,
                popupContentSize = popupSize,
                gapPx = gapPx,
                edgeMarginPx = edgeMarginPx,
            )
        assertEquals(IntOffset(x = 24, y = 240 + 18), belowPos)
    }

    @Test
    fun availableSortsMatchSearchAndPureTagModes() {
        assertEquals(
            listOf(SearchSort.RELEVANCE, SearchSort.DATE, SearchSort.VIEWS, SearchSort.LIKES),
            SearchType.VIDEO.availableSorts(isPureTagList = false),
        )
        assertEquals(
            listOf(
                SearchSort.DATE,
                SearchSort.TRENDING,
                SearchSort.POPULARITY,
                SearchSort.VIEWS,
                SearchSort.LIKES,
            ),
            SearchType.VIDEO.availableSorts(isPureTagList = true),
        )
        assertEquals(
            SearchType.VIDEO.availableSorts(isPureTagList = true),
            SearchType.IMAGE.availableSorts(isPureTagList = true),
        )
        assertEquals(
            listOf(SearchSort.RELEVANCE, SearchSort.DATE),
            SearchType.USER.availableSorts(isPureTagList = false),
        )
    }

    @Test
    fun everySearchSortOptionProvidesIconAndDefaultWorkSortItemsMatchOrder() {
        SearchSort.values().forEach { sort ->
            val option = sort.toSortOption()
            assertEquals(sort.apiValue, option.name)
            assertNotNull("排序项 ${sort.name} 应配置左侧图标", option.icon)
        }
        assertEquals(Icons.Outlined.AutoAwesome, sortOptionIcon(SearchSort.RELEVANCE.apiValue))
        assertEquals(Icons.Outlined.CalendarMonth, sortOptionIcon(SearchSort.DATE.apiValue))
        assertEquals(Icons.Outlined.LocalFireDepartment, sortOptionIcon(SearchSort.TRENDING.apiValue))
        assertEquals(Icons.Outlined.Star, sortOptionIcon(SearchSort.POPULARITY.apiValue))
        assertEquals(Icons.Outlined.RemoveRedEye, sortOptionIcon(SearchSort.VIEWS.apiValue))
        assertEquals(Icons.Outlined.Favorite, sortOptionIcon(SearchSort.LIKES.apiValue))
        assertEquals(
            listOf("date", "trending", "popularity", "views", "likes"),
            DefaultWorkSortItems.map { it.apiValue },
        )
        assertTrue(DefaultWorkSortItems.all { it.labelRes != 0 })
    }

    @Test
    fun changingSortStartsAtFirstPageAndIgnoresUnsupportedValues() {
        val vm = viewModel()
        vm.updateQuery("miku")
        vm.jumpToPage(5)
        vm.updateSort(SearchSort.LIKES)
        assertEquals(SearchSort.LIKES, vm.state.sort)
        assertEquals(1, vm.state.page)
        vm.updateSearchType(SearchType.USER)
        vm.updateSort(SearchSort.VIEWS)
        assertEquals(SearchSort.RELEVANCE, vm.state.sort)
    }

    @Test
    fun blankDraftAndIsolatedQuoteSearchReturnNullAndBlockPagination() {
        val vm = viewModel()
        vm.updateQuery("   ")
        assertNull(vm.search())
        vm.jumpToPage(3)
        assertEquals(1, vm.state.page)

        // 仅输入单个双引号在精确匹配剥离后为空串，不应发出空 /search 请求
        vm.updateQuery("\"")
        assertNull(vm.search())
    }

    @Test
    fun remoteTagSuggestionsClearStaleResultsWhenTokenChangesOrFails() {
        val server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{"count":1,"limit":32,"page":0,"results":[{"id":"hatsune_miku","type":"character"}]}"""
                    )
            )
            server.enqueue(MockResponse().setResponseCode(500).setBody("""{"message":"error"}"""))

            val vm = viewModel(baseUrl = "http://127.0.0.1:${server.port}/")
            vm.requestRemoteTagSuggestions("mi")
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            val firstReq = server.takeRequest(3, TimeUnit.SECONDS)
            drainMainLooperUntil { !vm.state.remoteTagSuggestionsLoading }
            assertNotNull(firstReq)
            assertEquals("mi", firstReq!!.requestUrl?.queryParameter("query"))
            assertEquals(listOf("hatsune_miku"), vm.state.remoteTagSuggestions.map { it.id })

            // 切换到新词条时立即清空旧词的远端候选，即使新词请求失败也不得串显旧词结果
            vm.requestRemoteTagSuggestions("mix")
            assertTrue(vm.state.remoteTagSuggestions.isEmpty())
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            val secondReq = server.takeRequest(3, TimeUnit.SECONDS)
            drainMainLooperUntil { !vm.state.remoteTagSuggestionsLoading }
            assertNotNull(secondReq)
            assertEquals("mix", secondReq!!.requestUrl?.queryParameter("query"))
            assertTrue(vm.state.remoteTagSuggestions.isEmpty())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun initialTagAutoSearchesAndDraftEditsWaitForExplicitSubmit() {
        val server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        try {
            val emptyPagerJson = """{"count":0,"limit":32,"page":0,"results":[]}"""
            repeat(4) {
                server.enqueue(MockResponse().setResponseCode(200).setBody(emptyPagerJson))
            }

            val exactStore = mutableListOf(true)
            val baseUrl = "http://127.0.0.1:${server.port}/"
            val vm =
                viewModel(
                    savedStateHandle = SavedStateHandle(mapOf("tag" to "genshin_impact")),
                    baseUrl = baseUrl,
                    exactMatchStore = exactStore,
                )

            // 1. 视频页点标签跳入：默认视频模式 + 自动走 /videos?tags=...
            assertEquals(SearchType.VIDEO, vm.state.searchType)
            assertEquals(SearchSort.DATE, vm.state.sort)
            assertEquals(listOf("genshin_impact"), vm.state.selectedTags)

            val firstReq = server.takeRequest(3, TimeUnit.SECONDS)
            drainMainLooperUntil { vm.state.uiState !is UiState.Loading }
            assertNotNull(firstReq)
            assertEquals("/videos", firstReq!!.requestUrl?.encodedPath)
            assertEquals("genshin_impact", firstReq.requestUrl?.queryParameter("tags"))
            assertEquals("date", firstReq.requestUrl?.queryParameter("sort"))

            // 2. 插入标签、保留前置关键词、设置日期范围均不自动发请求
            vm.insertTag("dance", retainedPrefix = "甘雨")
            assertEquals(listOf("genshin_impact", "dance"), vm.state.selectedTags)
            assertEquals("甘雨", vm.query)
            val fromDay = LocalDate.of(2026, 1, 1).toEpochDay()
            vm.updateDateRange(SearchDateRange(fromEpochDay = fromDay))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, server.requestCount)

            // 3. 点击搜索后走 /search 并拼装 CJK 引号关键词 + 独立标签块 + 日期筛选
            vm.submitSearch()
            val comboReq = server.takeRequest(3, TimeUnit.SECONDS)
            drainMainLooperUntil { vm.state.uiState !is UiState.Loading }
            assertNotNull(comboReq)
            assertEquals("/search", comboReq!!.requestUrl?.encodedPath)
            assertEquals("videos", comboReq.requestUrl?.queryParameter("type"))
            val sentQuery = comboReq.requestUrl?.queryParameter("query").orEmpty()
            assertTrue(sentQuery.startsWith("\"甘雨\" {tags:[genshin_impact]} {tags:[dance]} {date>="))

            // 4. 切换精确匹配开关持久化并立即按裸词刷新已有关键词搜索
            vm.toggleExactMatch()
            assertFalse(vm.state.exactMatch)
            assertFalse(exactStore.last())
            val looseReq = server.takeRequest(3, TimeUnit.SECONDS)
            drainMainLooperUntil { vm.state.uiState !is UiState.Loading }
            assertNotNull(looseReq)
            val looseQuery = looseReq!!.requestUrl?.queryParameter("query").orEmpty()
            assertTrue(looseQuery.startsWith("甘雨 {tags:[genshin_impact]} {tags:[dance]} {date>="))

            // 5. 切到图片模式并清掉关键词与日期，仅留纯标签后提交走 /images
            vm.updateQuery("")
            vm.updateDateRange(SearchDateRange.EMPTY)
            vm.removeLastTag()
            assertEquals(listOf("genshin_impact"), vm.state.selectedTags)
            vm.updateSearchType(SearchType.IMAGE)
            val imageTagReq = server.takeRequest(3, TimeUnit.SECONDS)
            drainMainLooperUntil { vm.state.uiState !is UiState.Loading }
            assertNotNull(imageTagReq)
            assertEquals("/images", imageTagReq!!.requestUrl?.encodedPath)
            assertEquals("genshin_impact", imageTagReq.requestUrl?.queryParameter("tags"))

            // 6. 切到用户模式清空不支持的标签芯片并重置为空态
            vm.updateSearchType(SearchType.USER)
            assertTrue(vm.state.selectedTags.isEmpty())
            assertEquals(UiState.Initial, vm.state.uiState)
            assertNull(vm.state.loadedSearchType)
        } finally {
            server.shutdown()
        }
    }
}
