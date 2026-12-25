package me.rerere.awara.ui.page.index

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import me.rerere.awara.R
import me.rerere.awara.ui.page.index.pager.IndexMediaKind
import me.rerere.awara.ui.theme.icon.AwaraIconSet

/** 回顶时离得太远就先跳到这一项附近，不用把中间的内容全滚一遍 */
private const val RETURN_TO_TOP_FROM = 12

/**
 * 首页的一级页，按底部导航的顺序。
 *
 * @property needsAccount 没有账号时不显示
 */
internal enum class IndexTab(
    @StringRes val label: Int,
    val icon: (AwaraIconSet) -> ImageVector,
    val selectedIcon: (AwaraIconSet) -> ImageVector,
    val needsAccount: Boolean = false,
) {
    Discover(R.string.index_nav_discover, { it.discover }, { it.discoverFilled }),
    Subscription(
        R.string.index_nav_subscription,
        { it.subscriptions },
        { it.subscriptionsFilled },
        needsAccount = true,
    ),
    Library(R.string.index_nav_library, { it.library }, { it.libraryFilled }),
    Me(R.string.index_nav_me, { it.profile }, { it.profileFilled }),
}

/**
 * 当前在哪个一级页，以及每一页滚到了哪里。
 *
 * 放在所有一级页外面：切到别的页、打开新页面再返回、旋转屏幕、应用被回收后恢复，都不会丢。
 */
@Stable
internal class IndexTabsState(
    selected: MutableState<IndexTab>,
    val mediaPager: PagerState,
    val videoGrid: LazyStaggeredGridState,
    val imageGrid: LazyStaggeredGridState,
    val subscriptionGrid: LazyStaggeredGridState,
    val libraryScroll: ScrollState,
    val meScroll: ScrollState,
) {
    var selected by selected

    /** 当前页的列表回到顶部。 */
    suspend fun returnToTop(animated: Boolean) {
        when (selected) {
            IndexTab.Discover ->
                when (IndexMediaKind.entries[mediaPager.currentPage]) {
                    IndexMediaKind.VIDEO -> videoGrid.returnToTop(animated)
                    IndexMediaKind.IMAGE -> imageGrid.returnToTop(animated)
                }
            IndexTab.Subscription -> subscriptionGrid.returnToTop(animated)
            IndexTab.Library -> libraryScroll.returnToTop(animated)
            IndexTab.Me -> meScroll.returnToTop(animated)
        }
    }
}

@Composable
internal fun rememberIndexTabsState(): IndexTabsState {
    val selected = rememberSaveable { mutableStateOf(IndexTab.Discover) }
    val mediaPager = rememberPagerState { IndexMediaKind.entries.size }
    val videoGrid = rememberLazyStaggeredGridState()
    val imageGrid = rememberLazyStaggeredGridState()
    val subscriptionGrid = rememberLazyStaggeredGridState()
    val libraryScroll = rememberScrollState()
    val meScroll = rememberScrollState()
    return remember {
        IndexTabsState(
            selected,
            mediaPager,
            videoGrid,
            imageGrid,
            subscriptionGrid,
            libraryScroll,
            meScroll,
        )
    }
}

private suspend fun LazyStaggeredGridState.returnToTop(animated: Boolean) {
    // 列表还没显示时不用滚，否则会一直等到它出现
    if (layoutInfo.totalItemsCount == 0) return
    if (!animated) return scrollToItem(0)
    if (firstVisibleItemIndex > RETURN_TO_TOP_FROM) scrollToItem(RETURN_TO_TOP_FROM)
    animateScrollToItem(0)
}

private suspend fun ScrollState.returnToTop(animated: Boolean) {
    if (animated) animateScrollTo(0) else scrollTo(0)
}
