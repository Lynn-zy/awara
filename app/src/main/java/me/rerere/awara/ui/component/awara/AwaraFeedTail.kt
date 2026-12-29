package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.FeedTail
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.style.Awara

private val FEED_TAIL_MIN_HEIGHT = 64.dp
private val FEED_TAIL_LOADER_SIZE = 24.dp

/**
 * 瀑布列表的末尾：加载中、加载失败、等待手动继续或已经到底。
 *
 * @param onLoadNext 点「重试」或「继续加载」时调用
 */
@Composable
fun AwaraFeedTail(tail: FeedTail, onLoadNext: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Awara.colors
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = FEED_TAIL_MIN_HEIGHT)
                .padding(horizontal = Awara.spacing.pageEdge, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (tail) {
            FeedTail.Ready,
            FeedTail.Loading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AwaraLoadingIndicator(
                        prominent = false,
                        modifier = Modifier.size(FEED_TAIL_LOADER_SIZE),
                    )
                    AwaraText(
                        text = stringResource(R.string.feed_tail_loading),
                        style = Awara.typography.footnote,
                        color = colors.labelSecondary,
                        maxLines = 1,
                    )
                }
            }
            is FeedTail.Failed -> {
                FeedTailActionPrompt(
                    message = tail.message.asString(),
                    actionLabel = stringResource(R.string.retry),
                    showRefreshIcon = true,
                    onAction = onLoadNext,
                )
            }
            FeedTail.Paused -> {
                FeedTailActionPrompt(
                    message = stringResource(R.string.feed_tail_paused),
                    actionLabel = stringResource(R.string.feed_tail_continue),
                    showRefreshIcon = false,
                    onAction = onLoadNext,
                )
            }
            FeedTail.End -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.weight(1f)
                                .height(Awara.spacing.hairline)
                                .background(colors.separator)
                    )
                    AwaraText(
                        text = stringResource(R.string.feed_tail_end),
                        style = Awara.typography.footnote,
                        color = colors.labelSecondary,
                        maxLines = 1,
                    )
                    Box(
                        modifier =
                            Modifier.weight(1f)
                                .height(Awara.spacing.hairline)
                                .background(colors.separator)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedTailActionPrompt(
    message: String,
    actionLabel: String,
    showRefreshIcon: Boolean,
    onAction: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AwaraText(
            text = message,
            style = Awara.typography.footnote.copy(textAlign = TextAlign.Center),
            color = Awara.colors.labelSecondary,
        )
        // 小号按钮自带上下各 8dp 透明触控补白，底部收窄外边距保持上下视觉留白对称
        AwaraButton(
            text = actionLabel,
            onClick = onAction,
            variant = AwaraButtonVariant.Secondary,
            size = AwaraButtonSize.Small,
            icon = if (showRefreshIcon) Awara.icons.refresh else null,
        )
    }
}

/**
 * 瀑布列表滑到接近末尾时自动加载下一页，还剩不到一屏就开始。
 *
 * 失败、暂停和到底时不自动加载，要用户在 [AwaraFeedTail] 上点一下。
 *
 * @param isNearEnd 列表现在是不是滑到了接近末尾，用列表状态的 `isNearEnd`
 */
@Composable
fun <T> LoadNextPageEffect(
    feed: PagedFeedState<T>,
    isNearEnd: () -> Boolean,
    onLoadNext: () -> Unit,
) {
    val currentFeed by rememberUpdatedState(feed)
    val loadNext by rememberUpdatedState(onLoadNext)
    val nearEnd by rememberUpdatedState(isNearEnd)
    LaunchedEffect(Unit) {
        fun wantsNextPage(): Boolean = currentFeed.loadsNextAutomatically && nearEnd()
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

internal fun LazyListState.isNearEnd(): Boolean =
    with(layoutInfo) {
        isNearListEnd(
            lastVisibleIndex = visibleItemsInfo.lastOrNull()?.index,
            visibleCount = visibleItemsInfo.size,
            totalCount = totalItemsCount,
        )
    }

internal fun LazyGridState.isNearEnd(): Boolean =
    with(layoutInfo) {
        isNearListEnd(
            lastVisibleIndex = visibleItemsInfo.lastOrNull()?.index,
            visibleCount = visibleItemsInfo.size,
            totalCount = totalItemsCount,
        )
    }

/** 瀑布流各列长短不一，最靠下的不一定是最后一条。 */
internal fun LazyStaggeredGridState.isNearEnd(): Boolean =
    with(layoutInfo) {
        isNearListEnd(
            lastVisibleIndex = visibleItemsInfo.maxOfOrNull { it.index },
            visibleCount = visibleItemsInfo.size,
            totalCount = totalItemsCount,
        )
    }

/** 最后一条可见内容后面剩下的条数不超过一屏。 */
internal fun isNearListEnd(lastVisibleIndex: Int?, visibleCount: Int, totalCount: Int): Boolean =
    lastVisibleIndex != null && totalCount - 1 - lastVisibleIndex <= visibleCount
