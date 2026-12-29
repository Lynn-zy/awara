package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import me.rerere.awara.ui.style.AwaraSpring

/** 回顶时离得太远就先跳到这一项附近，不用把中间的内容全滚一遍。 */
private const val RETURN_TO_START_FROM = 12

/** 剩下的距离不到原来的千分之一就算到了。 */
private const val RETURN_THRESHOLD = 0.001f

/** 列表滚到了哪里。视频用网格、图片用瀑布流、评论用普通列表，页面用同一种方式读位置和回顶。 */
@Stable
sealed class FeedScroll(val list: ScrollableState, val overscroll: OverscrollEffect?) {
    /** 列表还在滑，或者滑到头以后拉伸还没弹回来。这时手指一碰，整个手势都会被它拿走。 */
    val isMoving: Boolean
        get() = list.isScrollInProgress || overscroll?.isInProgress == true

    /**
     * 列表离开头滚过了多少像素，还没排出内容时为空。
     *
     * 开头那一项还在屏幕上时是准确值，滚出去之后按看得见的内容估算。
     */
    abstract val distanceFromStart: Float?

    /** 屏幕上有哪几项，用它们的 key 表示。列表换成空状态或加载失败以后，还是换之前的那几项。 */
    abstract val visibleKeys: List<Any>

    /** 去掉上下留白后一屏有多高，像素。 */
    protected abstract val screenHeight: Int

    protected abstract val firstVisibleIndex: Int

    protected abstract suspend fun jumpTo(index: Int)

    /** 立即回到开头，列表不在屏幕上时下次显示就在开头。 */
    abstract fun requestStart()

    /** 是否滚过了一屏。 */
    val isPastFirstScreen: Boolean
        get() = distanceFromStart.let { it != null && it > screenHeight }

    /** 用 [spring] 滚回开头，手指一按下就停在当时的位置。 */
    suspend fun returnToStart(spring: AwaraSpring) {
        // 列表还没显示时不用滚，否则会一直等到它出现
        if (distanceFromStart == null) return
        if (spring.instant) return jumpTo(0)
        if (firstVisibleIndex > RETURN_TO_START_FROM) jumpTo(RETURN_TO_START_FROM)
        scrollToStart(spring.spec(RETURN_THRESHOLD))
    }

    /** 估算的距离越往回滚越准，所以每一帧都按当时量到的距离换算，不会走过头也不会突然跳。 */
    private suspend fun scrollToStart(spec: AnimationSpec<Float>) =
        list.scroll {
            var remaining = 1f
            AnimationState(initialValue = remaining).animateTo(0f, spec) {
                val distance = distanceFromStart ?: 0f
                val next = value.coerceAtLeast(0f)
                scrollBy(distance * (next / remaining) - distance)
                remaining = next
                if (next == 0f) cancelAnimation()
            }
        }
}

/** 作品列表的位置，只有视频和图片两种排法。 */
sealed class WorkFeedScroll(list: ScrollableState, overscroll: OverscrollEffect?) :
    FeedScroll(list, overscroll)

/** 视频列表的位置。 */
class GridFeedScroll(val grid: LazyGridState, overscroll: OverscrollEffect?) :
    WorkFeedScroll(grid, overscroll) {
    override val distanceFromStart: Float?
        get() {
            val items = grid.layoutInfo.visibleItemsInfo
            val first = items.firstOrNull() ?: return null
            if (first.index == 0) return -first.offset.y.toFloat()
            val last = items.last()
            val height = last.offset.y + last.size.height - first.offset.y
            val rowHeight = height.toFloat() / (last.row - first.row + 1)
            return first.row * rowHeight - first.offset.y
        }

    override val visibleKeys: List<Any>
        get() = grid.layoutInfo.visibleItemsInfo.map { it.key }

    override val screenHeight: Int
        get() =
            with(grid.layoutInfo) {
                viewportSize.height - beforeContentPadding - afterContentPadding
            }

    override val firstVisibleIndex: Int
        get() = grid.firstVisibleItemIndex

    override suspend fun jumpTo(index: Int) = grid.scrollToItem(index)

    override fun requestStart() = grid.requestScrollToItem(0)
}

/** 图片瀑布流的位置。 */
class MasonryFeedScroll(val grid: LazyStaggeredGridState, overscroll: OverscrollEffect?) :
    WorkFeedScroll(grid, overscroll) {
    override val distanceFromStart: Float?
        get() {
            val items = grid.layoutInfo.visibleItemsInfo
            if (items.isEmpty()) return null
            items.firstOrNull { it.index == 0 }?.let { return -it.offset.y.toFloat() }
            val top = items.minOf { it.offset.y }
            val height = items.maxOf { it.offset.y + it.size.height } - top
            return items.minOf { it.index } * height.toFloat() / items.size - top
        }

    override val visibleKeys: List<Any>
        get() = grid.layoutInfo.visibleItemsInfo.map { it.key }

    override val screenHeight: Int
        get() =
            with(grid.layoutInfo) {
                viewportSize.height - beforeContentPadding - afterContentPadding
            }

    override val firstVisibleIndex: Int
        get() = grid.firstVisibleItemIndex

    override suspend fun jumpTo(index: Int) = grid.scrollToItem(index)

    override fun requestStart() = grid.requestScrollToItem(0)
}

/** 放在整个页面里，布局换了、翻到别的标签时位置都还在。 */
@Composable
internal fun rememberRowFeedScroll(): RowFeedScroll {
    val rows = rememberLazyListState()
    val overscroll = rememberOverscrollEffect()
    return remember(rows, overscroll) { RowFeedScroll(rows, overscroll) }
}

/** 评论这类一行一条的列表的位置。 */
class RowFeedScroll(val rows: LazyListState, overscroll: OverscrollEffect?) :
    FeedScroll(rows, overscroll) {
    val isAtStart: Boolean
        get() = rows.firstVisibleItemIndex == 0 && rows.firstVisibleItemScrollOffset == 0

    override val distanceFromStart: Float?
        get() {
            val items = rows.layoutInfo.visibleItemsInfo
            val first = items.firstOrNull() ?: return null
            if (first.index == 0) return -first.offset.toFloat()
            val last = items.last()
            val height = last.offset + last.size - first.offset
            return first.index * (height.toFloat() / items.size) - first.offset
        }

    override val visibleKeys: List<Any>
        get() = rows.layoutInfo.visibleItemsInfo.map { it.key }

    override val screenHeight: Int
        get() =
            with(rows.layoutInfo) {
                viewportSize.height - beforeContentPadding - afterContentPadding
            }

    override val firstVisibleIndex: Int
        get() = rows.firstVisibleItemIndex

    override suspend fun jumpTo(index: Int) = rows.scrollToItem(index)

    override fun requestStart() = rows.requestScrollToItem(0)
}
