package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.FeedTail
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.style.Awara

/**
 * 瀑布列表的末尾：加载中、加载失败、等待手动继续或已经到底。
 *
 * @param onLoadNext 点「重试」或「继续加载」时调用
 */
@Composable
fun AwaraFeedTail(tail: FeedTail, onLoadNext: () -> Unit, modifier: Modifier = Modifier) {
    val (message, action) =
        when (tail) {
            FeedTail.Ready,
            FeedTail.Loading -> stringResource(R.string.feed_tail_loading) to null
            is FeedTail.Failed -> tail.message.asString() to stringResource(R.string.retry)
            FeedTail.Paused ->
                stringResource(R.string.feed_tail_paused) to
                    stringResource(R.string.feed_tail_continue)
            FeedTail.End -> stringResource(R.string.feed_tail_end) to null
        }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (action == null) Modifier
                    else
                        Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Button,
                            onClick = onLoadNext,
                        )
                )
                .heightIn(min = 64.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AwaraText(message, style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
        if (action != null) {
            AwaraText(action, style = Awara.typography.footnote, color = Awara.colors.accent)
        }
    }
}

/**
 * 瀑布列表滑到接近末尾时自动加载下一页，还剩不到一屏就开始。
 *
 * 失败、暂停和到底时不自动加载，要用户在 [AwaraFeedTail] 上点一下。
 */
@Composable
fun <T> LoadNextPageEffect(
    feed: PagedFeedState<T>,
    gridState: LazyGridState,
    onLoadNext: () -> Unit,
) {
    val currentFeed by rememberUpdatedState(feed)
    val loadNext by rememberUpdatedState(onLoadNext)
    LaunchedEffect(gridState) {
        fun wantsNextPage(): Boolean {
            val layout = gridState.layoutInfo
            return currentFeed.loadsNextAutomatically &&
                isNearListEnd(
                    lastVisibleIndex = layout.visibleItemsInfo.lastOrNull()?.index,
                    visibleCount = layout.visibleItemsInfo.size,
                    totalCount = layout.totalItemsCount,
                )
        }
        // 每接上一页 page 都会变，仍然接近末尾时能接着加载下一页
        snapshotFlow { (currentFeed.batch to currentFeed.page).takeIf { wantsNextPage() } }
            .collectLatest { page ->
                if (page == null) return@collectLatest
                // 新的一页刚到时布局还是旧的，等排完再判断，免得多加载一页
                withFrameNanos {}
                if (wantsNextPage()) loadNext()
            }
    }
}

/** 最后一条可见内容后面剩下的条数不超过一屏。 */
internal fun isNearListEnd(lastVisibleIndex: Int?, visibleCount: Int, totalCount: Int): Boolean =
    lastVisibleIndex != null && totalCount - 1 - lastVisibleIndex <= visibleCount
