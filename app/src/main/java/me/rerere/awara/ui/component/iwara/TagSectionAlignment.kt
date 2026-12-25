package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// 竖屏下完整容纳两行 48dp 已选芯片 + 2dp 行间距，矮视口按可视高度收紧至至少一行
private val PICKED_TAGS_MAX_HEIGHT_WITH_IME = 100.dp
private val PICKED_TAGS_SINGLE_ROW_HEIGHT = 48.dp
// 完整容纳一条含副标题的候选行，作为决定横屏是否让标题与已选区滚出顶部的阈值
private val TAG_CANDIDATE_MIN_VISIBLE_HEIGHT = 60.dp
private val TAG_CANDIDATE_FALLBACK_MAX_HEIGHT = 220.dp
private val COMPACT_VIEWPORT_HEIGHT_THRESHOLD = 220.dp
private val TAG_INPUT_BOTTOM_PADDING = 10.dp
private val TAG_INPUT_COMPACT_BOTTOM_PADDING = 6.dp
private val TAG_BLOCK_BOTTOM_PADDING = 12.dp
private val TAG_BLOCK_COMPACT_BOTTOM_PADDING = 4.dp

/**
 * 标签区各部分能占的高度。
 *
 * @property fitsWholeHeader 可视区能否同时放下标题、已选标签、搜索框和一条候选
 * @property pickedTagsMaxHeight 键盘弹出时已选标签的最高高度，超出后在自己的区域里滚动
 * @property inputBottomPadding 搜索框和候选之间的间距
 * @property blockBottomPadding 标签区末尾的留白
 * @property candidateMaxHeight 候选列表的最高高度，键盘收起时为 null，不限高
 */
@Immutable
internal data class TagSectionLayout(
    val fitsWholeHeader: Boolean,
    val pickedTagsMaxHeight: Dp,
    val inputBottomPadding: Dp,
    val blockBottomPadding: Dp,
    val candidateMaxHeight: Dp?,
)

/**
 * 软键盘弹出时，让筛选抽屉的标签区留在可视区里。
 *
 * 可视区放得下时以标题为准对齐；横屏等矮视口放不下时改以搜索框为准，标题和已选标签先滚出顶部。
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

    /** 标题、已选标签和搜索框合起来的高度。 */
    var headerHeightPx by mutableIntStateOf(0)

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
     * 按可视高度分配标签区各部分的高度。
     *
     * @param viewportHeight 抽屉内容的可视高度，不限高时为 [Dp.Infinity]
     * @param imeVisible 软键盘是否弹出，收起时候选列表不限高
     * @param density 用来把量到的像素换算成 dp
     * @return 各部分的高度和间距
     */
    fun layoutIn(viewportHeight: Dp, imeVisible: Boolean, density: Density): TagSectionLayout {
        val headerHeight = with(density) { headerHeightPx.toDp() }
        val searchBoxHeight = with(density) { searchBoxHeightPx.toDp() }
        val bounded = viewportHeight < Dp.Infinity
        val spaceBelowHeader = viewportHeight - headerHeight - TAG_BLOCK_BOTTOM_PADDING
        val fitsWholeHeader = !bounded || spaceBelowHeader >= TAG_CANDIDATE_MIN_VISIBLE_HEIGHT
        val blockBottomPadding =
            if (imeVisible && !fitsWholeHeader) TAG_BLOCK_COMPACT_BOTTOM_PADDING
            else TAG_BLOCK_BOTTOM_PADDING
        return TagSectionLayout(
            fitsWholeHeader = fitsWholeHeader,
            pickedTagsMaxHeight =
                minOf(
                    PICKED_TAGS_MAX_HEIGHT_WITH_IME,
                    (viewportHeight * 0.35f).coerceAtLeast(PICKED_TAGS_SINGLE_ROW_HEIGHT),
                ),
            // 只看可视高度，不看 fitsWholeHeader：搜索框的间距算在 headerHeight 里，会互相影响来回跳
            inputBottomPadding =
                if (imeVisible && viewportHeight < COMPACT_VIEWPORT_HEIGHT_THRESHOLD) {
                    TAG_INPUT_COMPACT_BOTTOM_PADDING
                } else {
                    TAG_INPUT_BOTTOM_PADDING
                },
            blockBottomPadding = blockBottomPadding,
            candidateMaxHeight =
                when {
                    !imeVisible -> null
                    !bounded -> TAG_CANDIDATE_FALLBACK_MAX_HEIGHT
                    fitsWholeHeader -> spaceBelowHeader
                    // 矮视口下以搜索框下方的剩余空间为上限，候选列表底部才不会被裁掉
                    else ->
                        (viewportHeight - searchBoxHeight - blockBottomPadding).coerceAtLeast(0.dp)
                },
        )
    }

    /**
     * 标签区高度、可视高度或焦点变化时滚动抽屉重新对齐；用户滑走期间不动。
     *
     * @param viewportHeight 抽屉内容的可视高度，不限高时不对齐
     * @param imeVisible 软键盘是否弹出，收起时不对齐
     * @param fitsWholeHeader 见 [TagSectionLayout.fitsWholeHeader]，决定以标题还是搜索框为准
     */
    @Composable
    fun AlignEffect(viewportHeight: Dp, imeVisible: Boolean, fitsWholeHeader: Boolean) {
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
