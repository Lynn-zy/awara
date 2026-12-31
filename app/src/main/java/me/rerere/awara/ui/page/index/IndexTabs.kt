package me.rerere.awara.ui.page.index

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberOverscrollEffect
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
import me.rerere.awara.ui.component.awara.AwaraFeedHeaderState
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.MasonryFeedScroll
import me.rerere.awara.ui.component.awara.rememberAwaraFeedHeaderState
import me.rerere.awara.ui.page.index.pager.IndexMediaKind
import me.rerere.awara.ui.style.AwaraSpring
import me.rerere.awara.ui.theme.icon.AwaraIconSet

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

/** 发现页或订阅页在看视频还是图片，两个列表各滚到了哪里，顶栏收到了哪里。 */
@Stable
internal class IndexFeedsState(
    val pager: PagerState,
    val header: AwaraFeedHeaderState,
    val videos: GridFeedScroll,
    val images: MasonryFeedScroll,
) {
    /** 正在看的列表滚回顶部，顶栏同时完整露出。 */
    suspend fun returnToTop(spring: AwaraSpring) {
        header.show()
        when (IndexMediaKind.entries[pager.currentPage]) {
            IndexMediaKind.VIDEO -> videos.returnToStart(spring)
            IndexMediaKind.IMAGE -> images.returnToStart(spring)
        }
    }

    /** 回到刚打开时的样子：看视频，两个列表都在开头。 */
    fun startOver() {
        pager.requestScrollToPage(0)
        header.show()
        videos.requestStart()
        images.requestStart()
    }
}

/**
 * 当前在哪个一级页，以及每一页滚到了哪里。
 *
 * 放在所有一级页外面：切到别的页、打开新页面再返回、旋转屏幕、应用被回收后恢复，都不会丢。
 */
@Stable
internal class IndexTabsState(
    selected: MutableState<IndexTab>,
    val discover: IndexFeedsState,
    val subscription: IndexFeedsState,
    val libraryScroll: ScrollState,
    val meScroll: ScrollState,
) {
    var selected by selected

    /**
     * 当前页的列表滚回顶部。
     *
     * @param spring 减少动态效果时直接到位
     */
    suspend fun returnToTop(spring: AwaraSpring) {
        when (selected) {
            IndexTab.Discover -> discover.returnToTop(spring)
            IndexTab.Subscription -> subscription.returnToTop(spring)
            IndexTab.Library -> libraryScroll.animateScrollTo(0, spring.spec())
            IndexTab.Me -> meScroll.animateScrollTo(0, spring.spec())
        }
    }
}

@Composable
internal fun rememberIndexTabsState(): IndexTabsState {
    val selected = rememberSaveable { mutableStateOf(IndexTab.Discover) }
    val discover = rememberIndexFeedsState()
    val subscription = rememberIndexFeedsState()
    val libraryScroll = rememberScrollState()
    val meScroll = rememberScrollState()
    return remember { IndexTabsState(selected, discover, subscription, libraryScroll, meScroll) }
}

@Composable
private fun rememberIndexFeedsState(): IndexFeedsState {
    val pager = rememberPagerState { IndexMediaKind.entries.size }
    val header = rememberAwaraFeedHeaderState()
    val videoGrid = rememberLazyGridState()
    val videoOverscroll = rememberOverscrollEffect()
    val imageGrid = rememberLazyStaggeredGridState()
    val imageOverscroll = rememberOverscrollEffect()
    return remember {
        IndexFeedsState(
            pager = pager,
            header = header,
            videos = GridFeedScroll(videoGrid, videoOverscroll),
            images = MasonryFeedScroll(imageGrid, imageOverscroll),
        )
    }
}
