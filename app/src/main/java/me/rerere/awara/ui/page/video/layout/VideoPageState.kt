package me.rerere.awara.ui.page.video.layout

import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlin.math.abs
import me.rerere.awara.ui.component.awara.position
import me.rerere.awara.ui.component.iwara.comment.CommentScrollState
import me.rerere.awara.ui.component.iwara.comment.rememberCommentScrollState

internal const val VIDEO_INTRO_TAB = 0
internal const val VIDEO_TAB_COUNT = 2

/**
 * 详情页选中的标签、两边的滚动位置和播放器收起的程度。
 *
 * 手机横过来或进全屏时会换成平板的布局，这些放在两种布局外面，换来换去都不丢。
 */
@Stable
internal class VideoPageState(
    val pager: PagerState,
    val intro: LazyStaggeredGridState,
    val comments: CommentScrollState,
    val collapse: VideoPlayerCollapseState,
) {
    /** 现在由哪一页决定播放器收起多少。手机上是停下的那一页，宽屏时左边一直是简介 */
    private var leadingTab by mutableIntStateOf(pager.currentPage)

    fun isMoving(tab: Int): Boolean =
        if (tab == VIDEO_INTRO_TAB) intro.isScrollInProgress else comments.isMoving

    private fun isAtStart(tab: Int): Boolean =
        if (tab == VIDEO_INTRO_TAB) {
            intro.firstVisibleItemIndex == 0 && intro.firstVisibleItemScrollOffset == 0
        } else {
            comments.isAtStart
        }

    /** 当前这一页的内容往下滚过时，播放器收到底，不把内容往下推。 */
    fun collapseUnlessAtStart() {
        if (!isAtStart(leadingTab)) collapse.collapse()
    }

    /**
     * 两个标签共用收起的程度，只有翻去的那一页已经往下滚过时，播放器才跟着翻页进度收到底。
     *
     * @return 跟着收了多少，0 到 1
     */
    fun turnCollapse(): Float {
        val away = pager.position - leadingTab
        if (away == 0f) return 0f
        val target = leadingTab + if (away > 0f) 1 else -1
        return if (isAtStart(target)) 0f else abs(away).coerceAtMost(1f)
    }

    /** 改由 [tab] 决定播放器收起多少。 */
    fun follow(tab: Int) {
        leadingTab = tab
        collapseUnlessAtStart()
    }
}

@Composable
internal fun rememberVideoPageState(): VideoPageState {
    val pager = rememberPagerState { VIDEO_TAB_COUNT }
    val intro = rememberLazyStaggeredGridState()
    val comments = rememberCommentScrollState()
    val collapse =
        rememberSaveable(saver = VideoPlayerCollapseState.Saver) { VideoPlayerCollapseState() }
    return remember(pager, intro, comments, collapse) {
        VideoPageState(pager, intro, comments, collapse)
    }
}

/** 有左右翻页的布局用：翻页停稳后，由停下的那一页决定播放器收起多少。从别的布局换过来时也算一次。 */
@Composable
internal fun VideoPageState.FollowSettledTab() {
    LaunchedEffect(this) { snapshotFlow { pager.settledPage }.collect(::follow) }
}
