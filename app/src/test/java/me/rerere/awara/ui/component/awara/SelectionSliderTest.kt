package me.rerere.awara.ui.component.awara

import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 按住选中项拖动切换。屏幕 800 × 1720 px，四格时每格 200 px。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class SelectionSliderTest {
    private var selected by mutableIntStateOf(0)
    private val chosen = mutableListOf<Int>()
    private var pageAccepts = true
    private lateinit var slider: SelectionSlider
    private lateinit var pager: PagerState
    private lateinit var albums: LazyListState
    private var refreshCount = 0
    private var indicatorColor = Color.Unspecified

    /** 移动超过这么多像素才算拖动，1:1 跟手从那时算起 */
    private val ComposeTestScreen.slop
        get() = ViewConfiguration.get(activity).scaledTouchSlop

    private fun choose(index: Int) {
        chosen += index
        if (pageAccepts) selected = index
    }

    @Composable
    private fun Themed(style: AwaraStyle, content: @Composable () -> Unit) {
        MaterialTheme {
            CompositionLocalProvider(LocalMessageProvider provides MessageHolder()) {
                AwaraStyleProvider(style, darkTheme = false, reducedMotion = false, content = content)
            }
        }
    }

    /** 四格的光秃秃的滑块，用来量位置 */
    private fun onSlots(
        elastic: Boolean = false,
        isEnabled: (Int) -> Boolean = { true },
        block: (ComposeTestScreen) -> Unit,
    ) =
        runCompose(
            content = {
                Themed(AwaraStyle.Material3) {
                    slider = rememberThumbSlider(selected, 4, ::choose, isEnabled, elastic)
                    Box(Modifier.fillMaxWidth().height(100.dp).dragsSelection(slider, 4))
                }
            },
            block = block,
        )

    @Test
    fun thumbFollowsTheFingerAndLandsOnTheNearestSlot() = onSlots { screen ->
        val finger = screen.press(100f, 100f)
        finger.moveTo(400f, 100f) // 走了 300 px
        assertEquals((300f - screen.slop) / 200, slider.position, 0.01f)
        assertEquals("经过时先显示成最近的一格", 1, slider.shownIndex)
        assertEquals("松手前不通知页面", emptyList<Int>(), chosen)

        finger.hold(200)
        finger.lift()
        screen.settle()
        assertEquals(listOf(1), chosen)
        assertEquals(1f, slider.position, 0.01f)
    }

    @Test
    fun flickingCarriesPastTheFinger() = onSlots { screen ->
        val finger = screen.press(100f, 100f)
        finger.moveTo(190f, 100f, steps = 4) // 没过半格，但松手时还在快速移动
        finger.lift()
        screen.settle()
        assertTrue("带着速度松手要继续往前，实际 $chosen", chosen.single() >= 1)
    }

    @Test
    fun onlyTheSelectedSlotStartsADrag() = onSlots { screen ->
        val finger = screen.press(300f, 100f)
        finger.moveTo(700f, 100f)
        assertEquals(0f, slider.position, 0f)
        finger.lift()
        screen.settle()
        assertEquals(emptyList<Int>(), chosen)
    }

    @Test
    fun returningToTheSameSlotIsNotATap() = onSlots { screen ->
        val finger = screen.press(100f, 100f)
        finger.moveTo(500f, 100f)
        finger.moveTo(110f, 100f)
        finger.hold(200)
        finger.lift()
        screen.settle()
        assertEquals("放回原处不算再点一次", emptyList<Int>(), chosen)
        assertEquals(0f, slider.position, 0.01f)
    }

    @Test
    fun interruptedDragReturns() {
        onSlots { screen ->
            val finger = screen.press(100f, 100f)
            finger.moveTo(500f, 100f)
            finger.cancel()
            screen.settle()
            assertEquals("被系统打断不算选中", emptyList<Int>(), chosen)
            assertEquals(0f, slider.position, 0.01f)
        }
        runCompose(content = { PagedFeed() }) { screen ->
            val finger = screen.press(200f, 60f)
            finger.moveTo(560f, 60f)
            finger.cancel()
            screen.settle()
            assertEquals("分页器也回到原来的页", 0, pager.currentPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0.001f)
        }
    }

    @Test
    fun scrollableTabsScrollInsteadOfDragging() {
        val tabs = List(12) { "很长的标签 $it" }
        for (style in AwaraStyle.entries) {
            runCompose(
                content = {
                    Themed(style) { AwaraTabRow(tabs, selected, ::choose, scrollable = true) }
                }
            ) { screen ->
                fun left() = checkNotNull(screen.findText(tabs[1])).positionInRoot.x
                val before = left()
                val bounds = checkNotNull(screen.findText(tabs[0])).boundsInRoot
                val finger = screen.press(bounds.center.x, bounds.center.y)
                finger.moveTo(bounds.center.x - 300f, bounds.center.y)
                finger.hold(200)
                finger.lift()
                screen.settle()
                assertTrue("$style 从选中的标签上横滑要滚动", left() < before - 50f)
                assertEquals("$style 不切换", emptyList<Int>(), chosen)
            }
        }
    }

    @Test
    fun thumbReturnsWhenThePageRefuses() = onSlots { screen ->
        pageAccepts = false
        val finger = screen.press(100f, 100f)
        finger.moveTo(500f, 100f)
        finger.hold(200)
        finger.lift()
        screen.settle()
        assertEquals(listOf(2), chosen)
        assertEquals("页面没有接受，回到原处", 0f, slider.position, 0.01f)
    }

    @Test
    fun disabledSlotIsSkipped() = onSlots(isEnabled = { it != 2 }) { screen ->
        val finger = screen.press(100f, 100f)
        finger.moveTo(580f, 100f) // 离第 2 格最近，偏向第 3 格一侧
        finger.hold(200)
        finger.lift()
        screen.settle()
        assertEquals(listOf(3), chosen)
    }

    @Test
    fun draggingPastTheEndStopsOrStretches() {
        onSlots { screen ->
            screen.press(100f, 100f).moveTo(-600f, 100f)
            assertEquals("到头为止", 0f, slider.position, 0f)
        }
        onSlots(elastic = true) { screen ->
            val finger = screen.press(100f, 100f)
            finger.moveTo(-300f, 100f)
            assertTrue("底栏拉出去一点，实际 ${slider.position}", slider.position in -1.2f..-0.3f)
            finger.lift()
            screen.settle()
            assertEquals(0f, slider.position, 0.01f)
        }
    }

    /** 真实控件在两种风格下都接上了拖动。 */
    @Test
    fun controlsCanBeDraggedInBothStyles() {
        for (style in AwaraStyle.entries) {
            selected = 0
            chosen.clear()
            runCompose(
                content = {
                    Themed(style) {
                        Column {
                            AwaraSegmentedControl(
                                options = listOf("一", "二", "三", "四"),
                                selectedIndex = selected,
                                onSelect = ::choose,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AwaraTabRow(listOf("甲", "乙", "丙", "丁"), selected, ::choose)
                            AwaraBottomBar(
                                items =
                                    listOf("发现", "订阅", "库", "我的").map { label ->
                                        AwaraBottomBarItem(label, { it.discover }, { it.discover })
                                    },
                                selectedIndex = selected,
                                onSelect = ::choose,
                            )
                        }
                    }
                }
            ) { screen ->
                for ((name, label) in listOf("分段按钮" to "一", "标签栏" to "甲", "底栏" to "发现")) {
                    val bounds = checkNotNull(screen.findText(label)).boundsInRoot
                    val finger = screen.press(bounds.center.x, bounds.center.y)
                    finger.moveTo(bounds.center.x + 400f, bounds.center.y)
                    finger.hold(200)
                    finger.lift()
                    screen.settle()
                    assertEquals("$style 的$name", listOf(2), chosen)
                    selected = 0
                    chosen.clear()
                    screen.settle()
                }
            }
        }
    }

    @Composable
    private fun PagedFeed() =
        Themed(AwaraStyle.Material3) {
            indicatorColor = Awara.colors.accent
            pager = rememberPagerState { 2 }
            albums = rememberLazyListState()
            val list = rememberLazyGridState()
            AwaraPullToRefresh(
                onRefresh = {
                    refreshCount++
                    RefreshResult.Success
                },
                listState = list,
                modifier = Modifier.fillMaxSize(),
                header = { AwaraTabRow(listOf("视频", "图片"), pager) },
            ) {
                HorizontalPager(pager, Modifier.fillMaxSize()) {
                    LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize(), list) {
                        item {
                            LazyRow(state = albums) {
                                items(6) { AwaraText("专辑 $it", Modifier.width(150.dp).height(100.dp)) }
                            }
                        }
                        items(40) { AwaraText("第 $it 行", Modifier.height(80.dp)) }
                    }
                }
            }
        }

    @Test
    fun draggingTheSelectedTabMovesThePagesWithTheFinger() =
        runCompose(content = { PagedFeed() }) { screen ->
            // 两个标签各占 400 px，标签走半格，页面也走半页
            val finger = screen.press(200f, 60f)
            finger.moveTo(400f + screen.slop, 60f)
            assertEquals(0.5f, pager.currentPage + pager.currentPageOffsetFraction, 0.02f)
            finger.moveTo(500f, 60f)
            finger.hold(200)
            finger.lift()
            screen.settle()
            assertEquals(1, pager.currentPage)
            assertEquals("停稳时没有残余偏移", 0f, pager.currentPageOffsetFraction, 0.001f)

            screen.clickText("视频")
            screen.settle()
            assertEquals("点标签翻页", 0, pager.currentPage)
        }

    @Test
    fun pagesStayUnderTheFingerAfterDraggingPastTheEnd() =
        runCompose(content = { PagedFeed() }) { screen ->
            val finger = screen.press(300f, 60f)
            finger.moveTo(20f, 60f) // 已经在第一页，再往左拖不动
            assertEquals(0f, pager.currentPage + pager.currentPageOffsetFraction, 0.001f)
            finger.moveTo(300f - screen.slop, 60f)
            assertEquals(
                "手指回到原处，页面也在原处",
                0f,
                pager.currentPage + pager.currentPageOffsetFraction,
                0.01f,
            )
            finger.hold(200)
            finger.lift()
            screen.settle()
            assertEquals(0, pager.currentPage)
        }

    /** 标签栏底边这一行里强调色像素的中点，就是指示条的位置 */
    private fun ComposeTestScreen.indicatorCenter(): Float {
        val row = renderToBitmap()
        val accent = indicatorColor.toArgb()
        val painted = (0 until 800).filter { row.getPixel(it, 48 * 2 - 3) == accent }
        check(painted.isNotEmpty()) { "这一行里找不到指示条" }
        return (painted.first() + painted.last()) / 2f
    }

    @Test
    fun indicatorSitsUnderTheLabelAndFollowsThePages() =
        runCompose(content = { PagedFeed() }) { screen ->
            fun center(tab: String) = checkNotNull(screen.findText(tab)).boundsInRoot.center.x
            assertEquals(center("视频"), screen.indicatorCenter(), 2f)

            val finger = screen.press(600f, 1000f)
            finger.moveTo(200f - screen.slop, 1000f)
            assertEquals("内容滑到一半，指示条也在一半", 400f, screen.indicatorCenter(), 6f)
            finger.moveTo(100f, 1000f)
            finger.lift()
            screen.settle()
            assertEquals(center("图片"), screen.indicatorCenter(), 2f)
        }

    @Test
    fun indicatorSitsUnderTheLabelInAScrollableRow() {
        val tabs = listOf("全部", "可导入", "已存在", "未匹配作者", "无")
        runCompose(
            content = {
                Themed(AwaraStyle.Material3) {
                    indicatorColor = Awara.colors.accent
                    Column(Modifier.fillMaxSize()) {
                        AwaraTabRow(tabs, selected, ::choose, scrollable = true)
                    }
                }
            }
        ) { screen ->
            for (index in tabs.indices) {
                selected = index
                screen.settle()
                val label = checkNotNull(screen.findText(tabs[index])).boundsInRoot
                assertTrue("选中的标签要滚到看得见的地方：$label", label.right <= 800f)
                assertEquals("「${tabs[index]}」", label.center.x, screen.indicatorCenter(), 2f)
            }
        }
    }

    @Test
    fun pullingDownFromTheSelectedTabRefreshes() =
        runCompose(content = { PagedFeed() }) { screen ->
            val finger = screen.press(200f, 60f)
            finger.moveTo(210f, 800f, steps = 20)
            finger.hold(100)
            finger.lift()
            screen.settle()
            assertEquals(1, refreshCount)
            assertEquals(0, pager.currentPage)
        }

    @Test
    fun wobblingWhileDraggingTheTabDoesNotScrollTheList() =
        runCompose(content = { PagedFeed() }) { screen ->
            val finger = screen.press(200f, 60f)
            finger.moveTo(260f, 60f)
            finger.moveTo(260f, 700f, steps = 20) // 已经在横着拖了，再往下走也不算下拉
            finger.hold(100)
            finger.lift()
            screen.settle()
            assertEquals(0, refreshCount)
            assertEquals(0, pager.currentPage)
        }

    @Test
    fun innerRowScrollsBeforeThePagerTurns() =
        runCompose(content = { PagedFeed() }) { screen ->
            fun swipeAlbumsLeft() {
                val finger = screen.press(750f, 200f)
                finger.moveTo(150f, 200f)
                finger.hold(100)
                finger.lift()
                screen.settle()
            }
            swipeAlbumsLeft()
            assertTrue(albums.firstVisibleItemIndex > 0)
            assertEquals("里面的一排还能滚时不翻页", 0, pager.currentPage)

            repeat(4) { swipeAlbumsLeft() }
            assertEquals("滚到头以后才轮到翻页", 1, pager.currentPage)
        }
}
