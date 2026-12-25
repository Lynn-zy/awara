package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.FeedTail
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 列表区域的手势和自动加载。屏幕 800 × 1720 px（400 × 860 dp），上面 100 dp 是固定的工具行。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class FeedInteractionTest {
    private val messages = MessageHolder()
    private lateinit var gridState: LazyGridState
    private var refreshCount = 0
    private var refreshResult = CompletableDeferred<RefreshResult>(RefreshResult.Success)
    private var refreshEnabled by mutableStateOf(true)
    private var showsList by mutableStateOf(true)

    @Composable
    private fun RefreshableList() = Themed {
        gridState = rememberLazyGridState()
        AwaraPullToRefresh(
            onRefresh = {
                refreshCount++
                refreshResult.await()
            },
            listState = gridState,
            modifier = Modifier.fillMaxSize(),
            enabled = refreshEnabled,
            header = { Box(Modifier.fillMaxWidth().height(100.dp)) { AwaraText("工具行") } },
        ) {
            if (showsList) Rows(count = 60)
            else {
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    AwaraText("加载失败")
                }
            }
        }
    }

    @Composable
    private fun Rows(count: Int) {
        LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize(), gridState) {
            items(count) { AwaraText("第 $it 行", Modifier.height(80.dp)) }
        }
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        MaterialTheme {
            CompositionLocalProvider(LocalMessageProvider provides messages) {
                AwaraStyleProvider(
                    style = AwaraStyle.Material3,
                    darkTheme = false,
                    reducedMotion = false,
                    content = content,
                )
            }
        }
    }

    @Test
    fun pullingFromListOrHeaderRefreshes() =
        runCompose(content = { RefreshableList() }) { screen ->
            screen.dragVertically(fromY = 600f, toY = 1300f)
            assertEquals("从列表上往下拉", 1, refreshCount)
            screen.dragVertically(fromY = 100f, toY = 800f)
            assertEquals("从工具行上往下拉", 2, refreshCount)
            screen.dragVertically(fromY = 600f, toY = 650f)
            assertEquals("没拉够不刷新", 2, refreshCount)
        }

    @Test
    fun draggingHeaderScrollsTheListBeforeRefreshing() =
        runCompose(content = { RefreshableList() }) { screen ->
            screen.dragVertically(fromY = 190f, toY = 20f)
            val scrolled = gridState.firstVisibleItemScrollOffset
            assertTrue("在工具行上往上拖，列表要跟着滚，实际 $scrolled px", scrolled > 50)

            gridState.requestScrollToItem(30)
            screen.settle()
            screen.dragVertically(fromY = 20f, toY = 700f)
            assertTrue(gridState.firstVisibleItemIndex in 20..29)
            assertEquals("列表没到顶时只滚动", 0, refreshCount)
        }

    /** 第一次加载就失败，列表从来没有显示过。 */
    @Test
    fun failedListCanBePulledFromBothPlaces() {
        showsList = false
        runCompose(content = { RefreshableList() }) { screen ->
            screen.dragVertically(fromY = 100f, toY = 800f)
            assertEquals("从工具行上往下拉", 1, refreshCount)
            screen.dragVertically(fromY = 600f, toY = 1300f)
            assertEquals("从失败提示上往下拉", 2, refreshCount)
        }
    }

    @Test
    fun disabledOrRunningRefreshIgnoresPulls() =
        runCompose(content = { RefreshableList() }) { screen ->
            refreshEnabled = false
            screen.settle()
            screen.dragVertically(fromY = 600f, toY = 1300f)
            assertEquals("第一批内容没到时不能刷", 0, refreshCount)

            refreshEnabled = true
            refreshResult = CompletableDeferred()
            screen.settle()
            screen.dragVertically(fromY = 600f, toY = 1300f)
            screen.dragVertically(fromY = 600f, toY = 1300f)
            assertEquals("正在刷新时不重复", 1, refreshCount)
        }

    @Test
    fun failedRefreshShowsReasonAndCanRefreshAgain() =
        runCompose(content = { RefreshableList() }) { screen ->
            refreshResult = CompletableDeferred(RefreshResult.Failure { AwaraText("断网") })
            screen.dragVertically(fromY = 600f, toY = 1300f)
            assertEquals(1, messages.messages.size)

            // 请求被新的操作取代时不弹提示，也不影响下一次刷新
            refreshResult = CompletableDeferred<RefreshResult>().apply { cancel() }
            screen.dragVertically(fromY = 600f, toY = 1300f)
            refreshResult = CompletableDeferred(RefreshResult.Success)
            screen.dragVertically(fromY = 600f, toY = 1300f)
            assertEquals(3, refreshCount)
            assertEquals(1, messages.messages.size)
        }

    @Test
    fun nextPageLoadsOncePerPageNearTheEnd() {
        var feed by mutableStateOf(waterfallFeed(count = 40, page = 1))
        var loadCount = 0
        runCompose(
            content = {
                Themed {
                    gridState = rememberLazyGridState()
                    LoadNextPageEffect(feed, gridState::isNearEnd, onLoadNext = { loadCount++ })
                    Rows(count = feed.items.size)
                }
            }
        ) { screen ->
            assertEquals("离末尾还远", 0, loadCount)
            gridState.requestScrollToItem(24)
            screen.settle()
            assertEquals("还剩不到一屏就开始加载", 1, loadCount)

            // 新的一页到了，离末尾又变远
            feed = waterfallFeed(count = 80, page = 2)
            screen.settle()
            assertEquals("新的一页刚到时不能又加载一页", 1, loadCount)

            // 接上的一页全被过滤，仍然在末尾，要接着加载
            gridState.requestScrollToItem(70)
            screen.settle()
            feed = waterfallFeed(count = 80, page = 3)
            screen.settle()
            assertEquals(3, loadCount)
        }
    }

    @Test
    fun nextPageWaitsForUserWhenFailedPausedOrEnded() {
        var feed by mutableStateOf(waterfallFeed(count = 3, page = 1).copy(tail = FeedTail.End))
        var loadCount = 0
        runCompose(
            content = {
                Themed {
                    gridState = rememberLazyGridState()
                    LoadNextPageEffect(feed, gridState::isNearEnd, onLoadNext = { loadCount++ })
                    Rows(count = feed.items.size)
                }
            }
        ) { screen ->
            for (tail in listOf(FeedTail.Failed(UiText.Dynamic("断网")), FeedTail.Paused)) {
                feed = feed.copy(tail = tail)
                screen.settle()
            }
            feed = feed.copy(tail = FeedTail.Ready, mode = BrowseMode.Paged)
            screen.settle()
            assertEquals(0, loadCount)

            // 刷新期间不加载；刷新失败后还是同一页，也要能接着加载
            feed = feed.copy(mode = BrowseMode.Waterfall, uiState = UiState.Loading)
            screen.settle()
            assertEquals(0, loadCount)
            feed = feed.copy(uiState = UiState.Success)
            screen.settle()
            assertEquals(1, loadCount)
        }
    }

    @Test
    fun tailTellsStateAndOffersRetry() {
        var tail by mutableStateOf<FeedTail>(FeedTail.Loading)
        var clicks = 0
        runCompose(content = { Themed { AwaraFeedTail(tail, onLoadNext = { clicks++ }) } }) { screen
            ->
            assertNotNull(screen.findText("正在加载…"))
            tail = FeedTail.Failed(UiText.Dynamic("断网"))
            screen.settle()
            assertNotNull(screen.findText("断网"))
            screen.clickText("重试")
            tail = FeedTail.Paused
            screen.settle()
            assertNotNull(screen.findText("连续几页都没有可显示的内容"))
            screen.clickText("继续加载")
            tail = FeedTail.End
            screen.settle()
            assertNotNull(screen.findText("已经到底了"))
            assertEquals(2, clicks)
        }
    }

    private fun waterfallFeed(count: Int, page: Int) =
        PagedFeedState(
            items = List(count) { it },
            page = page,
            limit = 40,
            total = 400,
            loadedPage = page,
            uiState = UiState.Success,
            mode = BrowseMode.Waterfall,
        )
}
