package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.RecordingHaptics
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 验证横排作品货架的展示、点击，以及置于 [AwaraPager] 内时先滚货架、滚到头再拖才翻页的嵌套滚动行为。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraWorkShelfTest {

    private val sampleItems =
        (1..8).map { index ->
            AwaraWorkShelfItem(
                id = "work-$index",
                title = "作者作品 #$index · 光影重制版",
                coverModel = null,
                duration = "0$index:20",
            )
        }

    private class PhoneViewConfiguration(platform: ViewConfiguration) :
        ViewConfiguration by platform {
        override val touchSlop = 16f
    }

    private lateinit var pager: PagerState
    private lateinit var shelfState: LazyListState
    private lateinit var haptics: RecordingHaptics

    @Composable
    private fun ShelfInsidePager(
        onItemClick: (AwaraWorkShelfItem) -> Unit = {},
        onViewAllClick: () -> Unit = {},
        items: List<AwaraWorkShelfItem> = sampleItems,
        isListMoving: () -> Boolean = { false },
        wrapInVerticalList: Boolean = false,
    ) {
        MaterialTheme {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                pager = rememberPagerState(pageCount = { 2 })
                shelfState = rememberLazyListState()
                haptics = remember { RecordingHaptics() }
                val platform = LocalViewConfiguration.current
                val phone = remember { PhoneViewConfiguration(platform) }
                CompositionLocalProvider(
                    LocalViewConfiguration provides phone,
                    LocalHapticFeedback provides haptics,
                ) {
                    AwaraPager(
                        state = pager,
                        isListMoving = isListMoving,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        if (page == 0) {
                            if (wrapInVerticalList) {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    item {
                                        Box(
                                            modifier =
                                                Modifier.fillMaxWidth()
                                                    .height(140.dp)
                                                    .testTag("non_shelf_area")
                                        ) {
                                            AwaraText("简介文字区")
                                        }
                                    }
                                    item {
                                        AwaraWorkShelf(
                                            title = "作者的其他视频",
                                            items = items,
                                            onItemClick = onItemClick,
                                            onActionClick = onViewAllClick,
                                            listState = shelfState,
                                            modifier = Modifier.fillMaxWidth().testTag("work_shelf"),
                                        )
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    AwaraWorkShelf(
                                        title = "作者的其他视频",
                                        items = items,
                                        onItemClick = onItemClick,
                                        onActionClick = onViewAllClick,
                                        listState = shelfState,
                                        modifier = Modifier.fillMaxWidth().testTag("work_shelf"),
                                    )
                                }
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AwaraText("评论页")
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun shelfRendersCoverDurationTitleAndTriggersHeaderAndCardClicks() {
        val clickedIds = mutableListOf<String>()
        var viewAllClicks = 0

        runCompose(
            content = {
                ShelfInsidePager(
                    onItemClick = { clickedIds += it.id },
                    onViewAllClick = { viewAllClicks++ },
                )
            }
        ) { screen ->
            val headerNode = requireNotNull(screen.findText("作者的其他视频"))
            assertTrue(
                "货架头部可点高度应 >= 48dp",
                headerNode.boundsInRoot.height >= 48f * screen.density() - 1f,
            )
            assertTrue(screen.findText("01:20") != null)
            assertTrue(screen.findText("作者作品 #1 · 光影重制版") != null)

            screen.clickText("作者的其他视频")
            assertEquals(1, viewAllClicks)

            screen.clickText("作者作品 #1 · 光影重制版")
            assertEquals(listOf("work-1"), clickedIds)
        }
    }

    @Test
    fun draggingShelfScrollsShelfFirstThenTurnsPageOnceAtEnd() {
        runCompose(content = { ShelfInsidePager() }) { screen ->
            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val dragY = shelfBounds.bottom - 40f

            // 1. 货架未滚到头时向左慢拖：货架滚动、分页器不翻页
            assertTrue("初始货架应还能往后滚", shelfState.canScrollForward)
            val finger1 = screen.press(700f, dragY)
            finger1.moveTo(300f, dragY, steps = 12)
            finger1.hold(64)
            finger1.lift()
            screen.settle()

            assertTrue(
                "货架应当先发生滚动",
                shelfState.firstVisibleItemIndex > 0 || shelfState.firstVisibleItemScrollOffset > 0,
            )
            assertEquals("货架还没滚到头时不能翻页", 0, pager.currentPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0f)

            // 2. 把货架滚到最右端，确认惯性撞边也不会顺手翻页
            var attempts = 0
            while (shelfState.canScrollForward && attempts++ < 8) {
                val fling = screen.press(720f, dragY)
                fling.moveTo(180f, dragY, steps = 4)
                fling.liftAt(80f, dragY)
                screen.settle()
            }
            assertFalse("货架应已滚到最右端", shelfState.canScrollForward)
            assertEquals("货架甩到尽头时不能误翻页", 0, pager.currentPage)
            assertEquals(emptyList<HapticFeedbackType>(), haptics.vibrations)

            // 3. 货架已到最右端，再从货架上向左拖：转交给分页器翻到下一页并触发换格震动
            val turnFinger = screen.press(700f, dragY)
            turnFinger.moveTo(220f, dragY, steps = 10)
            turnFinger.liftAt(140f, dragY)
            screen.settle()

            assertEquals("货架到头后继续向左拖应翻到第 1 页", 1, pager.currentPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0f)
            assertEquals(listOf(HapticFeedbackType.SegmentTick), haptics.vibrations)
        }
    }

    @Test
    fun draggingPastShelfEndThenPullingBackReturnsToStartPageAndScrollsShelfBack() {
        runCompose(content = { ShelfInsidePager() }) { screen ->
            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val dragY = shelfBounds.bottom - 40f

            // 先滚到货架最右端
            var attempts = 0
            while (shelfState.canScrollForward && attempts++ < 8) {
                val fling = screen.press(720f, dragY)
                fling.moveTo(160f, dragY, steps = 4)
                fling.liftAt(80f, dragY)
                screen.settle()
            }
            assertFalse(shelfState.canScrollForward)
            val endIndex = shelfState.firstVisibleItemIndex
            val endOffset = shelfState.firstVisibleItemScrollOffset

            // 在最右端先向左拖出分页器，不松手直接向右拉回原页并继续把货架往回滚
            val finger = screen.press(550f, dragY)
            finger.moveTo(300f, dragY, steps = 8)
            assertTrue("分页器已被拉出偏移", pager.currentPageOffsetFraction > 0.05f)
            finger.moveTo(740f, dragY, steps = 14)
            finger.hold(64)
            finger.lift()
            screen.settle()

            assertEquals("反悔拉回后应停在第 0 页", 0, pager.currentPage)
            assertEquals("停稳后对齐整数页", 0f, pager.currentPageOffsetFraction, 0f)
            assertTrue(
                "拉回第 0 页后剩余手势应交还货架往回滚",
                shelfState.firstVisibleItemIndex < endIndex ||
                    shelfState.firstVisibleItemScrollOffset < endOffset,
            )
        }
    }

    @Test
    fun shortShelfThatCannotScrollPassesSwipeDirectlyToPager() {
        runCompose(content = { ShelfInsidePager(items = sampleItems.take(1)) }) { screen ->
            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val dragY = shelfBounds.bottom - 40f
            assertFalse("单作品货架不需要滚动", shelfState.canScrollForward)

            val finger = screen.press(700f, dragY)
            finger.moveTo(220f, dragY, steps = 8)
            finger.liftAt(140f, dragY)
            screen.settle()

            assertEquals("放得下的货架横拖应直接翻到下一页", 1, pager.currentPage)
        }
    }

    @Test
    fun draggingShelfWhileOuterListIsMovingStillScrollsShelfFirstWhileNonShelfTurnsPage() {
        runCompose(
            content = {
                ShelfInsidePager(
                    isListMoving = { true },
                    wrapInVerticalList = true,
                )
            }
        ) { screen ->
            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val shelfDragY = shelfBounds.bottom - 40f

            // 外层垂直列表仍在惯性减速期间，手指落在货架上横拖，依然先滚货架不误翻页
            val finger = screen.press(700f, shelfDragY)
            finger.moveTo(280f, shelfDragY, steps = 10)
            finger.hold(64)
            finger.lift()
            screen.settle()

            assertTrue(
                "外层列表滚动期间落指货架仍应优先滚动货架",
                shelfState.firstVisibleItemIndex > 0 || shelfState.firstVisibleItemScrollOffset > 0,
            )
            assertEquals("货架未到头时分页器不应抢走手势翻页", 0, pager.currentPage)

            // 落在货架以外的普通区域且外层列表仍在滚动时，横拖仍直接翻页（保持既有体验不回退）
            val nonShelfBounds = requireNotNull(screen.findTestTag("non_shelf_area")).boundsInRoot
            val nonShelfY = nonShelfBounds.center.y
            val turnFinger = screen.press(700f, nonShelfY)
            turnFinger.moveTo(200f, nonShelfY, steps = 8)
            turnFinger.liftAt(120f, nonShelfY)
            screen.settle()

            assertEquals("货架外普通区域横拖应直接翻到下一页", 1, pager.currentPage)
        }
    }
}
