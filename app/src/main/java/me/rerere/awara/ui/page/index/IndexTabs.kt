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
import me.rerere.awara.ui.component.awara.WorkFeedScroll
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

/**
 * 当前在哪个一级页，以及每一页滚到了哪里。
 *
 * 放在所有一级页外面：切到别的页、打开新页面再返回、旋转屏幕、应用被回收后恢复，都不会丢。
 */
@Stable
internal class IndexTabsState(
    selected: MutableState<IndexTab>,
    val mediaPager: PagerState,
    val videos: GridFeedScroll,
    val images: MasonryFeedScroll,
    val discoverHeader: AwaraFeedHeaderState,
    val subscriptionVideos: GridFeedScroll,
    val subscriptionImages: MasonryFeedScroll,
    val libraryScroll: ScrollState,
    val meScroll: ScrollState,
) {
    var selected by selected

    /** 订阅页正显示着的列表。 */
    fun subscription(type: IndexVM.SubscriptionType): WorkFeedScroll =
        when (type) {
            IndexVM.SubscriptionType.VIDEO -> subscriptionVideos
            IndexVM.SubscriptionType.IMAGE -> subscriptionImages
        }

    /**
     * 当前页的列表滚回顶部，发现页的顶栏同时完整露出。
     *
     * @param spring 减少动态效果时直接到位
     * @param subscriptionType 订阅页正在看视频还是图片
     */
    suspend fun returnToTop(spring: AwaraSpring, subscriptionType: IndexVM.SubscriptionType) {
        when (selected) {
            IndexTab.Discover -> {
                discoverHeader.show()
                when (IndexMediaKind.entries[mediaPager.currentPage]) {
                    IndexMediaKind.VIDEO -> videos.returnToStart(spring)
                    IndexMediaKind.IMAGE -> images.returnToStart(spring)
                }
            }
            IndexTab.Subscription -> subscription(subscriptionType).returnToStart(spring)
            IndexTab.Library -> libraryScroll.animateScrollTo(0, spring.spec())
            IndexTab.Me -> meScroll.animateScrollTo(0, spring.spec())
        }
    }
}

@Composable
internal fun rememberIndexTabsState(): IndexTabsState {
    val selected = rememberSaveable { mutableStateOf(IndexTab.Discover) }
    val mediaPager = rememberPagerState { IndexMediaKind.entries.size }
    val videoGrid = rememberLazyGridState()
    val imageGrid = rememberLazyStaggeredGridState()
    val discoverHeader = rememberAwaraFeedHeaderState()
    val subscriptionVideoGrid = rememberLazyGridState()
    val subscriptionImageGrid = rememberLazyStaggeredGridState()
    val overscrolls = List(4) { rememberOverscrollEffect() }
    val libraryScroll = rememberScrollState()
    val meScroll = rememberScrollState()
    return remember {
        IndexTabsState(
            selected,
            mediaPager,
            GridFeedScroll(videoGrid, overscrolls[0]),
            MasonryFeedScroll(imageGrid, overscrolls[1]),
            discoverHeader,
            GridFeedScroll(subscriptionVideoGrid, overscrolls[2]),
            MasonryFeedScroll(subscriptionImageGrid, overscrolls[3]),
            libraryScroll,
            meScroll,
        )
    }
}
