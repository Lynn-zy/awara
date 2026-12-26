package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

/**
 * 软键盘弹出时，让筛选抽屉的标签区留在可视区里。
 *
 * 可视区放得下时以标题为准对齐；横屏等矮视口放不下时改以搜索框为准，标题和已选标签先滚出顶部。
 * 这里只管抽屉滚到哪，候选区多高由 [TagSectionStack] 定。
 * 用户自己往上滑走以后暂停对齐，直到再次操作标签区（[resume]），或者键盘重新弹出、抽屉重新打开。
 *
 * @param scrollState 抽屉内容的滚动状态
 */
@Stable
internal class TagSectionAlignment(private val scrollState: ScrollState) {
    private var isSearchFocused by mutableStateOf(false)
    private var userScrolledAway by mutableStateOf(false)
    private var sectionTopPx by mutableIntStateOf(0)
    private var sectionHeightPx by mutableIntStateOf(0)
    private var searchBoxTopPx by mutableIntStateOf(0)
    private var searchBoxHeightPx by mutableIntStateOf(0)

    /**
     * 挂在外层 verticalScroll 之外，观察用户主动向上滚离标签区（含候选列表到顶冒泡上来的嵌套滚动）。
     *
     * 限定 UserInput 且外层滚向顶部，避免 bringIntoView 或残留惯性误锁自动对齐。
     * 键盘收起时也会记下，不影响使用：键盘弹出时 [rememberTagSectionAlignment] 会恢复对齐。
     */
    val userScrollDetector =
        object : NestedScrollConnection {
            private var scrollBefore = 0

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                scrollBefore = scrollState.value
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && scrollState.value < scrollBefore) {
                    userScrolledAway = true
                }
                return Offset.Zero
            }
        }

    /** 用户又开始操作标签区，恢复对齐。 */
    fun resume() {
        userScrolledAway = false
    }

    fun onSearchFocusChanged(focused: Boolean) {
        if (focused && !isSearchFocused) resume()
        isSearchFocused = focused
    }

    fun onSectionPlaced(coordinates: LayoutCoordinates) {
        sectionTopPx = coordinates.positionInParent().y.roundToInt()
        sectionHeightPx = coordinates.size.height
    }

    fun onSearchBoxPlaced(coordinates: LayoutCoordinates) {
        searchBoxTopPx = coordinates.positionInParent().y.roundToInt()
        searchBoxHeightPx = coordinates.size.height
    }

    /**
     * 标签区高度、可视高度或焦点变化时滚动抽屉重新对齐；用户滑走期间不动。
     *
     * @param viewportHeight 抽屉内容的可视高度，不限高时不对齐
     * @param imeVisible 软键盘是否弹出，收起时不对齐
     */
    @Composable
    fun AlignEffect(viewportHeight: Dp, imeVisible: Boolean) {
        val fitsWholeHeader =
            with(LocalDensity.current) {
                fitsWholeHeader(viewportHeight, (searchBoxTopPx + searchBoxHeightPx).toDp())
            }
        val viewportHeightPx =
            if (viewportHeight < Dp.Infinity) {
                with(LocalDensity.current) { viewportHeight.roundToPx() }
            } else {
                0
            }
        // 不把 sectionTopPx 放入 key：展开月份会让标签区下移，不能因此把用户拽回来
        LaunchedEffect(
            imeVisible,
            isSearchFocused,
            userScrolledAway,
            fitsWholeHeader,
            searchBoxTopPx,
            sectionHeightPx,
            viewportHeightPx,
        ) {
            if (!imeVisible || !isSearchFocused || userScrolledAway || viewportHeightPx <= 0) {
                return@LaunchedEffect
            }
            val maxAnchor = if (fitsWholeHeader) sectionTopPx else sectionTopPx + searchBoxTopPx
            val desiredScroll =
                (sectionTopPx + sectionHeightPx - viewportHeightPx).coerceIn(0, maxAnchor)
            if (scrollState.value < desiredScroll) {
                scrollState.scrollTo(desiredScroll)
            } else if (scrollState.value > maxAnchor) {
                scrollState.scrollTo(maxAnchor)
            }
        }
    }
}

/**
 * 记住标签区的对齐状态，抽屉重新打开或键盘显隐时恢复自动对齐。
 *
 * @param scrollState 抽屉内容的滚动状态
 * @param openSession 抽屉第几次打开
 * @param imeVisible 软键盘是否弹出
 */
@Composable
internal fun rememberTagSectionAlignment(
    scrollState: ScrollState,
    openSession: Int,
    imeVisible: Boolean,
): TagSectionAlignment {
    val alignment = remember(scrollState) { TagSectionAlignment(scrollState) }
    LaunchedEffect(openSession, imeVisible) { alignment.resume() }
    return alignment
}
