package me.rerere.awara.ui.component.common.pullrefresh

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.Duration
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.rerere.awara.ui.component.common.MessageProvider
import me.rerere.awara.ui.component.player.wrapTestResourcesContext
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 验证 [SwipeRefresh] 的 `onRefreshSuccess` 在真实瀑布流与列表下拉手势中的回顶行为：
 * 1. 下拉刷新成功且头部插入单条或多条新条目时，不会沿旧首项 `key` 锚点下移，自动复位至首项；
 * 2. 下拉刷新失败或被忽略时保持原滚动位置不变。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class SwipeRefreshScrollToTopTest {

    @Test
    fun staggeredGridScrollsToTopWhenSwipeRefreshPrependsNewItems() {
        var items by mutableStateOf((1..20).map { "old_$it" })
        var refreshRound = 0
        lateinit var gridState: LazyStaggeredGridState

        runComposeHarness(
            content = {
                gridState = rememberLazyStaggeredGridState()
                SwipeRefresh(
                    state = rememberSwipeRefreshState(isRefreshing = false),
                    onRefresh = {
                        refreshRound++
                        items =
                            if (refreshRound == 1) {
                                listOf("new_1", "new_2", "new_3", "new_4") + items.take(16)
                            } else {
                                listOf("single_new") + items.take(19)
                            }
                        RefreshResult.Success
                    },
                    onRefreshSuccess = { gridState.scrollToItem(0) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyVerticalStaggeredGrid(
                        state = gridState,
                        columns = StaggeredGridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(items, key = { it }) {
                            Box(modifier = Modifier.fillMaxWidth().height(180.dp))
                        }
                    }
                }
            }
        ) { _, pumpUi, pullDown ->
            pumpUi()
            assertEquals(0, gridState.firstVisibleItemIndex)
            assertEquals("old_1", gridState.layoutInfo.visibleItemsInfo.first().key)

            pullDown()
            assertEquals(1, refreshRound)
            assertEquals("下拉刷新获取多条新内容后应回到第 0 项", 0, gridState.firstVisibleItemIndex)
            assertEquals(0, gridState.firstVisibleItemScrollOffset)
            assertEquals("new_1", gridState.layoutInfo.visibleItemsInfo.first().key)

            // 等待成功勾选 1 秒停留期结束，再次在顶部下拉且仅插入 1 条新内容
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1_200))
            pumpUi()
            pullDown()
            assertEquals(2, refreshRound)
            assertEquals("仅头部新增 1 条内容时也应回到第 0 项", 0, gridState.firstVisibleItemIndex)
            assertEquals(0, gridState.firstVisibleItemScrollOffset)
            assertEquals("single_new", gridState.layoutInfo.visibleItemsInfo.first().key)
        }
    }

    @Test
    fun lazyColumnScrollsToTopOnSuccessAndPreservesPositionOnFailureOrIgnored() {
        var items by mutableStateOf((1..20).map { "note_$it" })
        var pendingRefresh: CompletableDeferred<RefreshResult>? = null
        lateinit var listState: LazyListState

        runComposeHarness(
            content = {
                listState = rememberLazyListState()
                SwipeRefresh(
                    state = rememberSwipeRefreshState(isRefreshing = false),
                    onRefresh = {
                        val deferred = CompletableDeferred<RefreshResult>()
                        pendingRefresh = deferred
                        val result = deferred.await()
                        if (result == RefreshResult.Success) {
                            items = listOf("new_note_1", "new_note_2") + items.take(18)
                        }
                        result
                    },
                    onRefreshSuccess = { listState.scrollToItem(0) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(items, key = { it }) {
                            Box(modifier = Modifier.fillMaxWidth().height(140.dp))
                        }
                    }
                }
            }
        ) { scope, pumpUi, pullDown ->
            pumpUi()

            // 1. 刷新进行中滚动到第 6 项，返回失败后不得重置回顶部
            pullDown()
            scope.launch { listState.scrollToItem(6) }
            pumpUi()
            assertEquals(6, listState.firstVisibleItemIndex)
            pendingRefresh!!.complete(RefreshResult.Failure {})
            pumpUi()
            assertEquals("刷新失败不应改动当前滚动位置", 6, listState.firstVisibleItemIndex)

            // 2. 回到顶部再次下拉，期间滚到第 6 项并返回 Ignored，同样不得重置回顶部
            scope.launch { listState.scrollToItem(0) }
            pumpUi()
            pullDown()
            scope.launch { listState.scrollToItem(6) }
            pumpUi()
            pendingRefresh!!.complete(RefreshResult.Ignored)
            pumpUi()
            assertEquals("被忽略的刷新不应改动当前滚动位置", 6, listState.firstVisibleItemIndex)

            // 3. 回到顶部下拉刷新成功并在头部插入新条目，自动回到新首项
            scope.launch { listState.scrollToItem(0) }
            pumpUi()
            pullDown()
            pendingRefresh!!.complete(RefreshResult.Success)
            pumpUi()
            assertEquals("刷新成功后应自动回到第 0 项", 0, listState.firstVisibleItemIndex)
            assertEquals(0, listState.firstVisibleItemScrollOffset)
            assertEquals("new_note_1", listState.layoutInfo.visibleItemsInfo.first().key)
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun runComposeHarness(
        widthPx: Int = 1080,
        heightPx: Int = 1200,
        content: @Composable () -> Unit,
        block: (scope: CoroutineScope, pumpUi: () -> Unit, pullDown: () -> Unit) -> Unit,
    ) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + clock)
        val recomposer = Recomposer(scope.coroutineContext as CoroutineContext)
        val wrappedContext = wrapTestResourcesContext(activity)
        val composeView = ComposeView(activity)
        composeView.setParentCompositionContext(recomposer)
        composeView.setContent {
            CompositionLocalProvider(LocalContext provides wrappedContext) {
                MessageProvider { content() }
            }
        }
        activity.setContentView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        val recomposerJob = scope.launch { recomposer.runRecomposeAndApplyChanges() }

        val decorView = activity.window.decorView
        val widthSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        var frameTimeNanos = 1_000_000_000L

        fun pumpUi() {
            repeat(6) {
                Snapshot.sendApplyNotifications()
                frameTimeNanos += 16_666_667L
                clock.sendFrame(frameTimeNanos)
                shadowOf(Looper.getMainLooper()).idle()
                decorView.measure(widthSpec, heightSpec)
                decorView.layout(0, 0, widthPx, heightPx)
                (composeView.getChildAt(0) as? RootForTest)?.measureAndLayoutForTest()
            }
        }

        fun pullDown() {
            val downTime = SystemClock.uptimeMillis()
            val startX = widthPx * 0.5f
            val startY = 200f
            val endY = 820f
            val steps = 10
            val down =
                MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, startX, startY, 0)
                    .apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            decorView.dispatchTouchEvent(down)
            down.recycle()
            shadowOf(Looper.getMainLooper()).idle()

            for (step in 1..steps) {
                val y = startY + (endY - startY) * (step.toFloat() / steps)
                val move =
                    MotionEvent.obtain(
                            downTime,
                            downTime + step * 16L,
                            MotionEvent.ACTION_MOVE,
                            startX,
                            y,
                            0,
                        )
                        .apply { source = InputDevice.SOURCE_TOUCHSCREEN }
                decorView.dispatchTouchEvent(move)
                move.recycle()
                shadowOf(Looper.getMainLooper()).idle()
            }

            val up =
                MotionEvent.obtain(
                        downTime,
                        downTime + (steps + 1) * 16L,
                        MotionEvent.ACTION_UP,
                        startX,
                        endY,
                        0,
                    )
                    .apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            decorView.dispatchTouchEvent(up)
            up.recycle()
            pumpUi()
        }

        try {
            block(scope, ::pumpUi, ::pullDown)
        } finally {
            recomposer.cancel()
            recomposerJob.cancel()
            scope.cancel()
            runCatching { controller.pause().stop().destroy() }
        }
    }
}
