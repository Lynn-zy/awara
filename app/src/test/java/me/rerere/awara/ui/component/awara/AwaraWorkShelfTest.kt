package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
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
    private lateinit var jumpToPage: (Int) -> Unit

    @Composable
    private fun ShelfInsidePager(
        onItemClick: (AwaraWorkShelfItem) -> Unit = {},
        onViewAllClick: () -> Unit = {},
        items: List<AwaraWorkShelfItem> = sampleItems,
        isListMoving: () -> Boolean = { false },
        wrapInVerticalList: Boolean = false,
        pageCount: Int = 2,
        initialPage: Int = 0,
        shelfOnAllPages: Boolean = false,
        onShelfHeightChanged: (Int) -> Unit = {},
    ) {
        MaterialTheme {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                pager = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })
                shelfState = rememberLazyListState()
                haptics = remember { RecordingHaptics() }
                val scope = rememberCoroutineScope()
                jumpToPage = { target -> scope.launch { pager.animateScrollToPage(target) } }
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
                                            modifier =
                                                Modifier.fillMaxWidth()
                                                    .testTag("work_shelf")
                                                    .onSizeChanged { onShelfHeightChanged(it.height) },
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
                                        modifier =
                                            Modifier.fillMaxWidth()
                                                .testTag("work_shelf")
                                                .onSizeChanged { onShelfHeightChanged(it.height) },
                                    )
                                }
                            }
                        } else if (shelfOnAllPages) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                AwaraWorkShelf(
                                    title = "第 $page 页货架",
                                    items = items,
                                    onItemClick = onItemClick,
                                    onActionClick = onViewAllClick,
                                    modifier = Modifier.fillMaxWidth().testTag("work_shelf_page_$page"),
                                )
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AwaraText("第 $page 页")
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

    /** 把货架甩出去，手指离开时还在滑 */
    private fun ComposeTestScreen.flingShelf(y: Float) {
        val finger = press(700f, y)
        finger.moveTo(500f, y, steps = 4)
        finger.liftAt(440f, y)
        frames(3)
    }

    private fun shelfPosition() =
        shelfState.firstVisibleItemIndex * 10_000 + shelfState.firstVisibleItemScrollOffset

    /** 货架还在滑的时候竖着滑，页面第一下就要跟手 */
    @Test
    fun swipingUpOnAMovingShelfScrollsThePageAtOnce() {
        lateinit var page: ScrollState
        runCompose(
            content = {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                        page = rememberScrollState()
                        shelfState = rememberLazyListState()
                        Column(Modifier.fillMaxSize().verticalScroll(page)) {
                            AwaraWorkShelfRow(sampleItems, onItemClick = {}, state = shelfState)
                            Box(Modifier.height(2000.dp))
                        }
                    }
                }
            }
        ) { screen ->
            screen.flingShelf(y = 150f)
            val before = shelfPosition()
            screen.frames(2)
            assertTrue("货架要还在滑", shelfPosition() > before)

            val finger = screen.press(400f, 200f)
            val held = shelfPosition()
            finger.moveTo(400f, 60f, steps = 8)
            assertTrue("页面要跟着手指：${page.value}", page.value > 80)
            finger.lift()
            assertEquals("手指按下以后货架停住", held, shelfPosition())
        }
    }

    /** 按住滑行中的货架是要停住它，不是要打开手指下面的作品 */
    @Test
    fun tappingAMovingShelfStopsItInsteadOfOpeningAWork() {
        val opened = mutableListOf<String>()
        runCompose(content = { ShelfInsidePager(onItemClick = { opened += it.id }) }) { screen ->
            val shelf = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            screen.flingShelf(y = shelf.bottom - 40f)
            screen.tap(400f, shelf.bottom - 40f)
            val stopped = shelfPosition()
            screen.settle()
            assertEquals("停住就不再动", stopped, shelfPosition())
            assertEquals(emptyList<String>(), opened)

            screen.tap(400f, shelf.bottom - 40f)
            screen.settle()
            assertEquals("停稳以后照常能打开", 1, opened.size)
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

    @Test
    fun swipingLeftOnShelfShortlyAfterReturningToIntroInterruptsSettleAndTurnsToComments() {
        runCompose(content = { ShelfInsidePager(items = sampleItems.take(2), initialPage = 1) }) {
            screen ->
            // 从「评论」(第 1 页) 滑回「简介」(第 0 页)
            val backFinger = screen.press(150f, 300f)
            backFinger.moveTo(520f, 300f, steps = 4)
            backFinger.liftAt(620f, 300f)
            // 约 0.13s 后（8 帧 @ 16ms），页面尚未完全停稳在整数页 0
            screen.frames(8)
            assertTrue(
                "滑回简介后约 0.13s 仍处于未停稳收尾阶段（pos=${pager.position}, inProgress=${pager.isScrollInProgress}）",
                pager.currentPageOffsetFraction != 0f || pager.isScrollInProgress,
            )

            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val shelfDragY = shelfBounds.bottom - 40f
            val leftFinger = screen.press(680f, shelfDragY)
            leftFinger.moveTo(260f, shelfDragY, steps = 8)
            leftFinger.liftAt(160f, shelfDragY)
            screen.settle()

            assertEquals("落指货架立即往左滑应打断旧弹簧并停在评论页", 1, pager.currentPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0f)
        }
    }

    @Test
    fun catchingMovingPagerOnShelfMidTurnPullsBackToIntroAndRespectsSinglePageStep() {
        runCompose(
            content = {
                ShelfInsidePager(
                    items = sampleItems.take(2),
                    pageCount = 3,
                    shelfOnAllPages = true,
                )
            }
        ) { screen ->
            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val shelfDragY = shelfBounds.bottom - 40f

            // 1. 从货架上往左甩出，走到约 0.40 页尚未停稳时立刻按在货架上往回拉，应跟手退回第 0 页
            val flingOut = screen.press(700f, shelfDragY)
            flingOut.moveTo(420f, shelfDragY, steps = 4)
            flingOut.liftAt(340f, shelfDragY)
            var frames = 0
            while (pager.position < 0.35f && frames++ < 10) screen.frames(1)
            assertTrue(
                "翻走途中页面应尚未停稳（pos=${pager.position}）",
                pager.position in 0.25f..0.75f && pager.isScrollInProgress,
            )

            // 留在屏幕内的货架区域往右拉回（校验按点确实落在第 0 页货架上）
            val currentShelf0 = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val pullStartX = (currentShelf0.right - 80f).coerceAtLeast(currentShelf0.left + 20f)
            assertTrue("回拉起点应命中第 0 页货架", pullStartX in currentShelf0.left..currentShelf0.right)
            val pullBack = screen.press(pullStartX, shelfDragY)
            pullBack.moveTo(pullStartX + 380f, shelfDragY, steps = 8)
            pullBack.liftAt(pullStartX + 460f, shelfDragY)
            screen.settle()

            assertEquals("翻走途中在货架上往回拉应跟手退回第 0 页", 0, pager.currentPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0f)

            // 2. 参考 PagerFlingTest.grabbingAMovingPagerCountsFromWhereItWasCaught：
            // 在货架上甩过半屏（currentPage 切到 1 但未停稳）立刻落在第 1 页货架上再往左甩，落到第 2 页
            val firstSwipe = screen.press(700f, shelfDragY)
            firstSwipe.moveTo(360f, shelfDragY, steps = 4)
            firstSwipe.liftAt(260f, shelfDragY)
            var step = 0
            while (pager.currentPage < 1 && step++ < 15) screen.frames(1)
            assertEquals("第一下应已过半屏进入第 1 页", 1, pager.currentPage)
            assertTrue("第一下此时仍未停稳", pager.currentPageOffsetFraction != 0f)

            val page1ShelfBounds = requireNotNull(screen.findTestTag("work_shelf_page_1")).boundsInRoot
            val secondStartX = (page1ShelfBounds.right - 80f).coerceAtMost(720f)
            assertTrue(
                "第二下按点必须命中第 1 页货架（x=$secondStartX, bounds=$page1ShelfBounds）",
                secondStartX in page1ShelfBounds.left..page1ShelfBounds.right,
            )
            val secondSwipe = screen.press(secondStartX, shelfDragY)
            secondSwipe.moveTo(secondStartX - 340f, shelfDragY, steps = 4)
            secondSwipe.liftAt(secondStartX - 440f, shelfDragY)
            screen.settle()
            assertEquals("未停稳时在货架上再甩应从接手页继续翻到第 2 页", 2, pager.currentPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0f)
        }
    }

    @Test
    fun catchingTabJumpAndScrollableShelfMidSettleInterruptsPagerInsteadOfScrollingShelf() {
        runCompose(content = { ShelfInsidePager(items = sampleItems, pageCount = 3) }) { screen ->
            // 1. 通过切标签（animateScrollToPage）从第 0 页跳往第 2 页途中，在可滚长货架上往回拉，立即打断并退回第 0 页
            jumpToPage(2)
            var step = 0
            while (pager.position < 0.25f && step++ < 15) screen.frames(1)
            assertTrue("切标签途中分页器应正在移动（pos=${pager.position}）", pager.position > 0.1f && pager.isScrollInProgress)

            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val dragY = shelfBounds.bottom - 40f
            val pullStartX = (shelfBounds.right - 80f).coerceAtLeast(shelfBounds.left + 20f)
            val interrupt = screen.press(pullStartX, dragY)
            interrupt.moveTo(pullStartX + 360f, dragY, steps = 6)
            interrupt.liftAt(pullStartX + 440f, dragY)
            screen.settle()
            assertEquals("切标签途中落指货架往回拉应打断跳转退回第 0 页", 0, pager.currentPage)
            assertEquals(0f, pager.currentPageOffsetFraction, 0f)

            // 2. 先到第 1 页再滑回第 0 页，未停稳时在可滚长货架（canScrollForward == true）上直接左滑，应打断翻页而非滚走货架
            pager.requestScrollToPage(1)
            screen.settle()
            val swipeBack = screen.press(150f, 300f)
            swipeBack.moveTo(520f, 300f, steps = 4)
            swipeBack.liftAt(620f, 300f)
            screen.frames(8)
            assertTrue("滑回第 0 页后约 0.13s 尚未停稳", pager.currentPageOffsetFraction != 0f || pager.isScrollInProgress)
            assertTrue("长货架本身可继续往后滚", shelfState.canScrollForward)
            val shelfOffsetBefore = shelfState.firstVisibleItemScrollOffset

            val leftOnScrollableShelf = screen.press(680f, dragY)
            leftOnScrollableShelf.moveTo(260f, dragY, steps = 8)
            leftOnScrollableShelf.liftAt(160f, dragY)
            screen.settle()
            assertEquals("未停稳时落指可滚货架左滑应直接翻回第 1 页", 1, pager.currentPage)
            assertEquals("未停稳接手期间不应把位移误交给货架滚动", shelfOffsetBefore, shelfState.firstVisibleItemScrollOffset)
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w400dp-h860dp-xhdpi")
    fun shelfHeightRemainsConstantInEnglishLocaleWithMixedChineseTwoLineTitles() {
        val mixedLocaleItems =
            listOf(
                AwaraWorkShelfItem(id = "en-1", title = "Short One", coverModel = null, duration = "01:00"),
                AwaraWorkShelfItem(id = "en-2", title = "Short Two", coverModel = null, duration = "01:10"),
                AwaraWorkShelfItem(id = "en-3", title = "Short Three", coverModel = null, duration = "01:20"),
                AwaraWorkShelfItem(
                    id = "zh-4",
                    title = "这是一条一定会折成两行的中文超长标题用来验证英文界面下高度也不跳",
                    coverModel = null,
                    duration = "04:55",
                ),
            )
        var latestHeightPx = 0

        runCompose(
            content = {
                ShelfInsidePager(
                    items = mixedLocaleItems,
                    onShelfHeightChanged = { latestHeightPx = it },
                )
            }
        ) { screen ->
            val initialHeightPx = latestHeightPx
            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val dragY = shelfBounds.bottom - 40f

            val forward = screen.press(720f, dragY)
            forward.moveTo(120f, dragY, steps = 10)
            forward.hold(64)
            forward.lift()
            screen.settle()
            assertTrue(
                "应已滚出中文两行标题卡片",
                shelfState.layoutInfo.visibleItemsInfo.any { it.key == "zh-4" },
            )
            assertEquals("英文界面从单行英文卡滑到两行中文卡高度不得跳动", initialHeightPx, latestHeightPx)
        }
    }

    @Test
    fun shelfHeightRemainsConstantWhenScrollingBetweenOneLineAndTwoLineTitles() {
        val mixedItems =
            listOf(
                AwaraWorkShelfItem(id = "short-1", title = "短标题一", coverModel = null, duration = "01:00"),
                AwaraWorkShelfItem(id = "short-2", title = "短标题二", coverModel = null, duration = "01:10"),
                AwaraWorkShelfItem(id = "short-3", title = "短标题三", coverModel = null, duration = "01:20"),
                AwaraWorkShelfItem(
                    id = "long-4",
                    title = "这是一条一定会折成两行的超长作品标题用来验证货架高度绝不跳动",
                    coverModel = null,
                    duration = "04:55",
                ),
                AwaraWorkShelfItem(
                    id = "long-5",
                    title = "另一条必然占满两行高度的测试长标题，确认回滑也不会缩小",
                    coverModel = null,
                    duration = "05:12",
                ),
            )
        var latestHeightPx = 0

        runCompose(
            content = {
                ShelfInsidePager(
                    items = mixedItems,
                    onShelfHeightChanged = { latestHeightPx = it },
                )
            }
        ) { screen ->
            val initialHeightPx = latestHeightPx
            assertTrue("初始货架高度应 > 0", initialHeightPx > 0)
            val shelfBounds = requireNotNull(screen.findTestTag("work_shelf")).boundsInRoot
            val dragY = shelfBounds.bottom - 40f

            // 滚到后面的两行长标题卡片，再滚回开头的单行短标题卡片，高度必须全程保持不变
            val forward = screen.press(720f, dragY)
            forward.moveTo(120f, dragY, steps = 10)
            forward.hold(64)
            forward.lift()
            screen.settle()
            assertTrue(
                "应已滚到长标题卡片区域（index=${shelfState.firstVisibleItemIndex}, offset=${shelfState.firstVisibleItemScrollOffset}, visible=${shelfState.layoutInfo.visibleItemsInfo.map { it.key }}, pager=${pager.position}, bounds=$shelfBounds）",
                shelfState.layoutInfo.visibleItemsInfo.any { it.key == "long-4" },
            )
            assertEquals("滑到两行长标题时货架高度不能变高", initialHeightPx, latestHeightPx)

            val backward = screen.press(120f, dragY)
            backward.moveTo(720f, dragY, steps = 10)
            backward.hold(64)
            backward.lift()
            screen.settle()
            assertEquals("滑回单行短标题时货架高度不能缩小", initialHeightPx, latestHeightPx)
        }
    }
}
