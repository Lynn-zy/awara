package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.Media
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.awara.AwaraPaginationBar
import me.rerere.awara.ui.component.awara.AwaraScrollToTopButton
import me.rerere.awara.ui.component.awara.FeedScroll
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.style.Awara

private val FLOATING_BAR_HEIGHT = 48.dp

object WorkFeedFloatingBarDefaults {
    /** 列表最后要为它留出的高度，上下各空一格。 */
    val clearance: Dp
        @Composable get() = FLOATING_BAR_HEIGHT + Awara.spacing.content * 2
}

/**
 * 作品列表右下角的悬浮控件，放在 `AwaraPage` 的 `floatingBar` 里。
 *
 * 分页模式不止一页时是页码条，其他情况是滚过一屏才出现的回顶按钮。换了排序、筛选等条件，新内容到之前不知道一共几页，
 * 两个都不放。
 *
 * @param scroll 这个列表滚到了哪里
 * @param onPageChange 翻到某一页并返回这次请求。目标页不存在时会弹出原因，其他失败由列表自己显示
 * @param onReturnToTop 点回顶
 */
@Composable
fun WorkFeedFloatingBar(
    feed: PagedFeedState<out Media>,
    scroll: FeedScroll,
    onPageChange: (Int) -> Deferred<RefreshResult>?,
    onReturnToTop: () -> Unit,
) {
    FeedFloatingBar(
        feed = feed,
        scroll = scroll,
        showsList = showsWorkList(feed),
        onPageChange = onPageChange,
        onReturnToTop = onReturnToTop,
        modifier = Modifier.padding(end = Awara.spacing.pageEdge, bottom = Awara.spacing.content),
    )
}

/**
 * [WorkFeedFloatingBar] 用的控件，不限于作品，位置由外面放。
 *
 * @param showsList 屏幕上是不是可以滚的列表，不是时没有顶可回
 */
@Composable
internal fun FeedFloatingBar(
    feed: PagedFeedState<*>,
    scroll: FeedScroll,
    showsList: Boolean,
    onPageChange: (Int) -> Deferred<RefreshResult>?,
    onReturnToTop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val message = LocalMessageProvider.current
    if (feed.mode == BrowseMode.Paged && feed.maxPage > 1) {
        val turnPage: (Int) -> Unit = { page ->
            val isProbe = feed.allowProbeBeyondMaxPage && page > feed.maxPage
            val request = onPageChange(page)
            if (isProbe && request != null) {
                scope.launch {
                    val result = request.await()
                    if (result is RefreshResult.Failure) message.error(content = result.message)
                }
            }
        }
        // 左右切换列表时换一条新的，上一个列表的转圈不能留在这个列表的页码上
        key(scroll) {
            AwaraPaginationBar(
                currentPage = feed.targetPage,
                totalPages = feed.maxPage,
                onPageChange = turnPage,
                onScrollToTop = onReturnToTop,
                modifier = modifier,
                isLoading = feed.isTurningPage,
                allowProbeBeyondMaxPage = feed.allowProbeBeyondMaxPage,
                loadedPage = feed.loadedPage ?: feed.page,
            )
        }
    } else {
        val isPastFirstScreen by remember(scroll) { derivedStateOf { scroll.isPastFirstScreen } }
        AwaraScrollToTopButton(
            visible = isPastFirstScreen && showsList,
            onClick = onReturnToTop,
            modifier = modifier,
        )
    }
}
