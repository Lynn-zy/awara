package me.rerere.awara.ui.component.iwara

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.data.lastseen.LastSeenStore
import me.rerere.awara.ui.component.awara.AwaraLastSeenDivider
import me.rerere.awara.ui.component.awara.FeedScroll
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.hooks.rememberListedWorks
import me.rerere.awara.util.formatDayAndTime
import org.koin.compose.koinInject

/**
 * 作品列表里「上次看到这里」的分隔线，同时把屏幕上显示过的作品记下来，供下次浏览使用。
 *
 * @param list 记在哪个列表名下。现在的排序和筛选分不出新旧时传空，不显示也不记
 * @param conditions 现在的筛选条件
 * @param isShown 用户现在看的是不是这个列表，不包括左右滑动时露出来的另一个
 * @return 传给 [VideoFeed] 或 [ImageFeed]；分界不在这一页时为空
 */
@Composable
fun rememberLastSeenInsertion(
    list: LastSeenList?,
    feed: PagedFeedState<out Media>,
    scroll: FeedScroll,
    conditions: Any,
    isShown: () -> Boolean,
    store: LastSeenStore = koinInject(),
): FeedInsertion? {
    if (list == null) return null
    MarkSeenEffect(list, feed, scroll, isShown, store)

    val visit by store.visit.collectAsState()
    // 换了条件、新内容还没到时，列表里是旧条件的作品
    val loadedPage = feed.loadedPage ?: return null
    val page = if (feed.mode == BrowseMode.Waterfall) 1 else loadedPage
    val newestWorkAt =
        rememberListedWorks(feed.items) { it.user?.id }.maxOfOrNull(Media::createdAt)
    return remember(list, store, visit, feed.items, newestWorkAt, page, conditions, scroll) {
        newestWorkAt?.let { store.onWorksLoaded(list, it) }
        val firstSeen = store.boundary(list, feed.items, page, conditions, Media::createdAt)
        val lastSeen = store.divider(list)
        if (firstSeen == null || lastSeen == null) return@remember null
        FeedInsertion(firstSeen.id) {
            AwaraLastSeenDivider(
                time = formatDayAndTime(lastSeen.seenAt),
                inRows =
                    scroll is GridFeedScroll && rememberVideoListLayout() == VideoListLayout.Rows,
            )
        }
    }
}

/** 只记真正显示在屏幕上的作品，加载到了但没有看的不算。 */
@Composable
private fun MarkSeenEffect(
    list: LastSeenList,
    feed: PagedFeedState<out Media>,
    scroll: FeedScroll,
    isShown: () -> Boolean,
    store: LastSeenStore,
) {
    val publishedAt = remember(feed.items) { feed.items.associate { it.id to it.createdAt } }
    val currentPublishedAt by rememberUpdatedState(publishedAt)
    val showsWorks by rememberUpdatedState(showsWorkList(feed))
    val currentIsShown by rememberUpdatedState(isShown)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(list, scroll, store, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            trackSeen(
                newestOnScreen =
                    snapshotFlow {
                        if (showsWorks && currentIsShown()) {
                            scroll.visibleKeys.mapNotNull(currentPublishedAt::get).maxOrNull()
                        } else {
                            null
                        }
                    },
                save = { store.markSeen(list, it) },
            )
        }
    }
}

/**
 * 看到更新的作品时马上保存；列表不再显示时再保存一次，上次浏览的时间取最后看着它的那一刻。
 *
 * @param newestOnScreen 屏幕上最新一部作品的发布时间，列表没有显示时为空
 */
private suspend fun trackSeen(newestOnScreen: Flow<Instant?>, save: (Instant) -> Unit) {
    var newestSeen: Instant? = null
    try {
        newestOnScreen.collect { newest ->
            val before = newestSeen
            if (newest == null) {
                before?.let(save)
                newestSeen = null
            } else if (before == null || newest > before) {
                save(newest)
                newestSeen = newest
            }
        }
    } finally {
        newestSeen?.let(save)
    }
}
