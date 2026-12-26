package me.rerere.awara.ui.component.awara

import android.content.res.Configuration
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.util.Locale
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.page.lab.ComponentGalleryPage
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.RecordingHaptics
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 发现页共享控件（标题标签、工具行、页码条、跳页弹窗、回顶按钮）的行为、时序、动效与无障碍测试。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraDiscoverControlsTest {

    @Test
    fun titleTabsIndicatorFollowsExternalProgressAndShrinksFontSize() = inBothStyles { style ->
        var progress by mutableFloatStateOf(0f)
        var shrink by mutableFloatStateOf(0f)
        var clickedIndex by mutableIntStateOf(-1)
        var rowHeightPx by mutableIntStateOf(0)

        runCompose(
            content = {
                Styled(style) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AwaraTitleTabs(
                            tabs = listOf("视频", "图片"),
                            tabProgress = { progress },
                            onSelect = {
                                clickedIndex = it
                                progress = it.toFloat()
                            },
                            shrinkProgress = { shrink },
                            modifier = Modifier.onSizeChanged { rowHeightPx = it.height },
                        )
                    }
                }
            }
        ) { screen ->
            val expandedFontSize = screen.textLayout("视频").layoutInput.style.fontSize.value
            val expandedRowHeight = rowHeightPx

            if (style == AwaraStyle.Material3) {
                val indicatorAt0 = requireNotNull(screen.findTestTag(TITLE_TAB_INDICATOR_TEST_TAG))
                val leftAt0 = indicatorAt0.boundsInRoot.left
                val videoTextWidth = screen.textLayout("视频").size.width.toFloat()
                assertEquals(
                    "首帧指示条宽度即应对齐文字宽度而非先跳宽",
                    maxOf(videoTextWidth, 24f * screen.density()),
                    indicatorAt0.boundsInRoot.width,
                    2f,
                )

                progress = 0.5f
                screen.frames(2)
                val leftAtHalf =
                    requireNotNull(screen.findTestTag(TITLE_TAB_INDICATOR_TEST_TAG)).boundsInRoot.left
                progress = 1f
                screen.frames(2)
                val leftAt1 =
                    requireNotNull(screen.findTestTag(TITLE_TAB_INDICATOR_TEST_TAG)).boundsInRoot.left

                assertTrue(
                    "指示条应随进度从左向右连续移动：0=$leftAt0, 0.5=$leftAtHalf, 1=$leftAt1",
                    leftAt0 < leftAtHalf && leftAtHalf < leftAt1,
                )
                assertEquals(
                    "0.5 进度应落在两标签指示条中点",
                    (leftAt0 + leftAt1) / 2f,
                    leftAtHalf,
                    3f,
                )
                assertTrue(
                    "进度到 1 时应选中第二个标签",
                    screen.findText("图片")?.config?.getOrNull(SemanticsProperties.Selected) == true,
                )
            }

            shrink = 0.5f
            screen.frames(2)
            val midFontSize = screen.textLayout("视频").layoutInput.style.fontSize.value
            shrink = 1f
            screen.frames(2)
            val compactFontSize = screen.textLayout("视频").layoutInput.style.fontSize.value
            val compactRowHeight = rowHeightPx

            if (style == AwaraStyle.Material3) {
                val expectedHeightPx = (50f * screen.density()).toInt()
                assertEquals("Material 3 展开态标题字号应固定为 20sp", 20f, expandedFontSize, 0.1f)
                assertEquals("Material 3 收起态标题字号应保持 20sp 不收小", 20f, compactFontSize, 0.1f)
                assertEquals("Material 3 展开态标签行高应为 50dp", expectedHeightPx, expandedRowHeight)
                assertEquals("Material 3 收起态标签行高应保持 50dp 不收小", expectedHeightPx, compactRowHeight)
            } else {
                assertTrue(
                    "$style 字号应随收起进度连续变小：$expandedFontSize -> $midFontSize -> $compactFontSize",
                    expandedFontSize > midFontSize && midFontSize > compactFontSize,
                )
                assertTrue(
                    "$style 行高应收小且保持 >= 48dp：$expandedRowHeight -> $compactRowHeight",
                    expandedRowHeight > compactRowHeight &&
                        compactRowHeight >= (48f * screen.density()).toInt(),
                )
            }

            screen.clickText("视频")
            screen.frames(2)
            assertEquals("$style 点击第一个标签应回调索引 0", 0, clickedIndex)
        }
    }

    @Test
    fun titleTabGapFollowsThePrototypeWhileShrinking() = inBothStyles { style ->
        var shrink by mutableFloatStateOf(0f)
        runCompose(
            content = {
                Styled(style) {
                    AwaraFeedTopBar(
                        tabs = listOf("视频", "图片"),
                        tabProgress = { 0f },
                        onSelectTab = {},
                        shrinkProgress = { shrink },
                        windowInsets = WindowInsets(0),
                    )
                }
            }
        ) { screen ->
            fun assertGap(expected: Float) {
                screen.frames(2)
                val video = requireNotNull(screen.findUnmergedText("视频")).boundsInRoot
                val image = requireNotNull(screen.findUnmergedText("图片")).boundsInRoot
                val density = screen.density()
                assertEquals("$style 收起 $shrink 时文字间距", expected, (image.left - video.right) / density, 1f)
                assertEquals("$style 收起 $shrink 时文字离屏幕左边", 16f, video.left / density, 0.6f)
                val (first, second) = screen.clickableNodes().map { it.boundsInRoot }
                assertEquals("$style 两个标签之间没有点不到的空隙", first.right, second.left, 1f)
                assertTrue(
                    "$style 收起 $shrink 时触控区 ${first.width} 和 ${second.width} 不能小于 48dp",
                    minOf(first.width, second.width) >= 48f * density - 1f,
                )
            }

            assertGap(if (style == AwaraStyle.Material3) 22f else 16f)
            shrink = 1f
            assertGap(if (style == AwaraStyle.Material3) 22f else 10f)
        }
    }

    @Test
    fun materialFeedTopBarStillTransitionsBackgroundColorOnShrink() {
        var shrink by mutableFloatStateOf(0f)
        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    AwaraFeedTopBar(
                        tabs = listOf("视频", "图片"),
                        tabProgress = { 0f },
                        onSelectTab = {},
                        shrinkProgress = { shrink },
                        windowInsets = WindowInsets(0),
                    )
                }
            }
        ) { screen ->
            val sampleX = (360f * screen.density()).toInt()
            val sampleY = (25f * screen.density()).toInt()
            val atTopPixel = screen.renderToBitmap().getPixel(sampleX, sampleY)

            shrink = 1f
            screen.frames(2)
            val scrolledPixel = screen.renderToBitmap().getPixel(sampleX, sampleY)
            assertTrue("Material 3 标题不收小但顶栏底色仍应随滚动进度过渡", atTopPixel != scrolledPixel)
        }
    }

    @Test
    fun titleTabsPagerOverloadSyncsWithHorizontalPager() {
        var settledPage = 0
        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    val pager = rememberPagerState(initialPage = 0, pageCount = { 2 })
                    settledPage = pager.currentPage
                    Column(modifier = Modifier.fillMaxSize()) {
                        AwaraTitleTabs(tabs = listOf("视频", "图片"), pager = pager)
                        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                            AwaraText("页面 $page")
                        }
                    }
                }
            }
        ) { screen ->
            val leftBefore =
                requireNotNull(screen.findTestTag(TITLE_TAB_INDICATOR_TEST_TAG)).boundsInRoot.left
            screen.clickText("图片")
            screen.settle()
            val leftAfter =
                requireNotNull(screen.findTestTag(TITLE_TAB_INDICATOR_TEST_TAG)).boundsInRoot.left
            assertEquals("点击标签应驱动分页器切到第 1 页", 1, settledPage)
            assertTrue("指示条应随分页器切到第二个标签：$leftBefore -> $leftAfter", leftAfter > leftBefore)
        }
    }

    @Test
    fun toolRowCollapsesUnderTitleRowWithoutCoveringTabsAndDisablesWhenInvisible() {
        var collapse by mutableFloatStateOf(0f)
        var toolRowHeightPx by mutableIntStateOf(0)
        var sortClicks by mutableIntStateOf(0)
        var filterClicks by mutableIntStateOf(0)
        var mode by mutableStateOf(BrowseMode.Paged)

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    AwaraFeedTopBar(
                        tabs = listOf("视频", "图片"),
                        tabProgress = { 0f },
                        onSelectTab = {},
                        windowInsets = WindowInsets(0),
                        toolRow = {
                            AwaraFeedToolRow(
                                browseMode = mode,
                                onBrowseModeChange = { mode = it },
                                sortLabel = "日期",
                                sortSelected = false,
                                onSortClick = { sortClicks++ },
                                filterCount = 3,
                                onFilterClick = { filterClicks++ },
                                collapseProgress = { collapse },
                                modifier =
                                    Modifier.testTag("tool_row_host")
                                        .onSizeChanged { toolRowHeightPx = it.height },
                            )
                        },
                    )
                }
            }
        ) { screen ->
            val titleTabBottom = requireNotNull(screen.findText("视频")).boundsInRoot.bottom
            val sortNode = requireNotNull(screen.findContentDescription("排序：日期"))
            val filterNode = requireNotNull(screen.findContentDescription("筛选，已选 3 项"))
            val segBounds = requireNotNull(screen.findText("瀑布")).boundsInRoot
            val expandedHeight = toolRowHeightPx

            // 验证带自定义读屏名称的排序/筛选按钮不会同时合并内部 Text 导致 TalkBack 念两遍
            assertTrue(
                "排序按钮合并语义不应携带重复子文案：${sortNode.config.getOrNull(SemanticsProperties.Text)}",
                sortNode.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty(),
            )
            assertTrue(
                "筛选按钮合并语义不应携带重复子文案：${filterNode.config.getOrNull(SemanticsProperties.Text)}",
                filterNode.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty(),
            )
            assertTrue(
                "工具行应依次排列排序、筛选、瀑布|分页",
                sortNode.boundsInRoot.right <= filterNode.boundsInRoot.left + 1f &&
                    filterNode.boundsInRoot.right <= segBounds.left + 1f,
            )

            screen.clickContentDescription("排序：日期")
            screen.clickContentDescription("筛选，已选 3 项")
            screen.clickText("瀑布")
            screen.settle()
            assertEquals(1, sortClicks)
            assertEquals(1, filterClicks)
            assertEquals(BrowseMode.Waterfall, mode)

            collapse = 0.5f
            screen.frames(2)
            val halfHostBounds = requireNotNull(screen.findTestTag("tool_row_host")).boundsInRoot
            assertTrue(
                "半收起时工具行高度应明显缩小：$expandedHeight -> $toolRowHeightPx",
                toolRowHeightPx in 1 until expandedHeight,
            )
            assertTrue(
                "收起时工具行上沿必须留在标签行下方，不盖住标签：toolTop=${halfHostBounds.top}, tabBottom=$titleTabBottom",
                halfHostBounds.top >= titleTabBottom - 1f,
            )

            // 透明度已降为 0 的区间（如 0.8）不应残留可点或可读屏焦点
            collapse = 0.8f
            screen.frames(2)
            assertNull("全透明区间不应残留可点或无障碍焦点", screen.findContentDescription("排序：日期"))

            collapse = 1f
            screen.frames(2)
            assertEquals("完全收起时工具行高度应归零", 0, toolRowHeightPx)
            assertNull("完全收起后不应再保留可点击的工具行按钮", screen.findContentDescription("排序：日期"))
        }
    }

    @Test
    fun toolRowReducedMotionFadesWithoutUpwardShiftOrBottomClipping() {
        var collapse by mutableFloatStateOf(0f)
        var toolRowHeightPx by mutableIntStateOf(0)

        runCompose(
            content = {
                Styled(AwaraStyle.Material3, reducedMotion = true) {
                    Column(modifier = Modifier.fillMaxSize().background(Color.White)) {
                        AwaraFeedToolRow(
                            browseMode = BrowseMode.Paged,
                            onBrowseModeChange = {},
                            sortLabel = "日期",
                            onSortClick = {},
                            filterCount = 1,
                            onFilterClick = {},
                            collapseProgress = { collapse },
                            modifier = Modifier.onSizeChanged { toolRowHeightPx = it.height },
                        )
                    }
                }
            }
        ) { screen ->
            val initialNode = requireNotNull(screen.findContentDescription("排序：日期"))
            val initialTop = initialNode.positionInRoot.y
            val initialHeight = toolRowHeightPx
            val sampleX = initialNode.boundsInRoot.center.x.toInt()
            val sampleY = initialNode.boundsInRoot.center.y.toInt()
            val initialPixel = screen.renderToBitmap().getPixel(sampleX, sampleY)

            collapse = 0.5f
            screen.frames(2)
            val halfNode = requireNotNull(screen.findContentDescription("排序：日期"))
            assertEquals("减少动态效果时工具行只淡出，不向上平移", initialTop, halfNode.positionInRoot.y, 1f)
            assertEquals("减少动态效果淡出过程应保持完整高度，不裁切按钮下半截", initialHeight, toolRowHeightPx)
            val halfPixel = screen.renderToBitmap().getPixel(sampleX, sampleY)
            assertTrue("减少动态效果下应有真实的透明度淡出变化", initialPixel != halfPixel)

            collapse = 1f
            screen.frames(2)
            assertEquals("完全收起后高度归零", 0, toolRowHeightPx)
        }
    }

    @Test
    fun narrow360dpHeaderAndToolRowInEnglishAndJapaneseStayIntactAndScrollable() {
        data class LocaleCase(
            val locale: Locale,
            val tabs: List<String>,
            val sortLabel: String,
            val waterfallText: String,
            val pagedText: String,
        )

        val cases =
            listOf(
                LocaleCase(Locale.ENGLISH, listOf("Videos", "Images"), "Most Popular", "Waterfall", "Paged"),
                LocaleCase(Locale.JAPANESE, listOf("動画", "画像"), "人気順（再生数）", "連続", "ページ"),
            )

        for (case in cases) {
            runCompose(
                content = {
                    val baseContext = LocalContext.current
                    val localizedConfig =
                        Configuration(LocalConfiguration.current).apply { setLocale(case.locale) }
                    val localizedContext = baseContext.createConfigurationContext(localizedConfig)
                    CompositionLocalProvider(
                        LocalContext provides localizedContext,
                        LocalConfiguration provides localizedConfig,
                    ) {
                        Styled(AwaraStyle.Material3) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.width(360.dp)) {
                                    AwaraFeedTopBar(
                                        tabs = case.tabs,
                                        tabProgress = { 0f },
                                        onSelectTab = {},
                                        windowInsets = WindowInsets(0),
                                        actions = {
                                            AwaraIconButton(Awara.icons.search, "搜索", {})
                                            AwaraIconButton(Awara.icons.message, "私信", {})
                                            AwaraIconButton(Awara.icons.notifications, "通知", {})
                                        },
                                        toolRow = {
                                            AwaraFeedToolRow(
                                                browseMode = BrowseMode.Waterfall,
                                                onBrowseModeChange = {},
                                                sortLabel = case.sortLabel,
                                                sortSelected = true,
                                                onSortClick = {},
                                                filterCount = 4,
                                                onFilterClick = {},
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            ) { screen ->
                val maxWidthPx = 360f * screen.density()
                // 校验 360dp 宽下标题标签与右侧 3 个 48dp 图标均无截断且互不重叠
                case.tabs.forEach { tabLabel ->
                    assertFalse(
                        "${case.locale} 标题标签「$tabLabel」在 360dp 下不应被截断",
                        screen.textLayout(tabLabel).isLineEllipsized(0),
                    )
                }
                val lastTabRight = requireNotNull(screen.findText(case.tabs.last())).boundsInRoot.right
                val searchLeft = requireNotNull(screen.findContentDescription("搜索")).boundsInRoot.left
                assertTrue(
                    "${case.locale} 标题标签不应覆盖右侧操作图标：lastTabRight=$lastTabRight, searchLeft=$searchLeft",
                    lastTabRight <= searchLeft + 1f,
                )

                // 校验右侧「瀑布 | 分页」始终完整不截断且落在 360dp 内
                assertFalse(
                    "${case.locale} 右侧「${case.waterfallText}」不应被截断",
                    screen.textLayout(case.waterfallText).isLineEllipsized(0),
                )
                assertFalse(
                    "${case.locale} 右侧「${case.pagedText}」不应被截断",
                    screen.textLayout(case.pagedText).isLineEllipsized(0),
                )
                val pagedBounds = requireNotNull(screen.findUnmergedText(case.pagedText)).boundsInRoot
                assertTrue(
                    "${case.locale} 右侧分段按钮应完整落在 360dp 内：right=${pagedBounds.right}, max=$maxWidthPx",
                    pagedBounds.right <= maxWidthPx + 1f,
                )

                val scrollerNode = requireNotNull(screen.findTestTag(TOOL_ROW_CHIPS_SCROLLER_TEST_TAG))
                val scrollRange =
                    scrollerNode.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange)
                assertNotNull("${case.locale} 左侧工具区应可横向滚动", scrollRange)
                assertTrue(
                    "${case.locale} 360dp 窄屏长文案下左侧应存在横向滚动余量：max=${scrollRange?.maxValue?.invoke()}",
                    (scrollRange?.maxValue?.invoke() ?: 0f) > 0f,
                )

                scrollerNode.config[SemanticsActions.ScrollBy].action?.invoke(200f, 0f)
                screen.frames(3)
                assertTrue(
                    "${case.locale} 横向滚动后偏移量应大于 0",
                    (scrollRange?.value?.invoke() ?: 0f) > 0f,
                )
            }
        }
    }

    @Test
    fun paginationBarShowsScrollTopAndArrowsAndDisablesBoundaryArrows() = inBothStyles { style ->
        var currentPage by mutableIntStateOf(1)
        val requestedPages = mutableListOf<Int>()
        var scrollTopClicks by mutableIntStateOf(0)

        runCompose(
            content = {
                Styled(style) {
                    AwaraPaginationBar(
                        currentPage = currentPage,
                        totalPages = 12,
                        onPageChange = {
                            requestedPages += it
                            currentPage = it
                        },
                        onScrollToTop = { scrollTopClicks++ },
                    )
                }
            }
        ) { screen ->
            val prevAtFirst = requireNotNull(screen.findContentDescription("上一页"))
            val nextAtFirst = requireNotNull(screen.findContentDescription("下一页"))
            assertTrue("$style 第 1 页上一页箭头应禁用", SemanticsProperties.Disabled in prevAtFirst.config)
            assertFalse("$style 第 1 页下一页箭头应可用", SemanticsProperties.Disabled in nextAtFirst.config)

            screen.clickContentDescription("回到顶部")
            screen.clickContentDescription("下一页")
            screen.frames(2)
            assertEquals(1, scrollTopClicks)
            assertEquals(listOf(2), requestedPages)
            assertEquals(2, currentPage)

            currentPage = 12
            screen.frames(2)
            val prevAtLast = requireNotNull(screen.findContentDescription("上一页"))
            val nextAtLast = requireNotNull(screen.findContentDescription("下一页"))
            assertFalse("$style 末页上一页箭头应可用", SemanticsProperties.Disabled in prevAtLast.config)
            assertTrue("$style 末页下一页箭头应禁用", SemanticsProperties.Disabled in nextAtLast.config)

            screen.clickContentDescription("上一页")
            screen.frames(2)
            assertEquals(11, currentPage)
        }
    }

    @Test
    fun pageNumberAndButtonsStayPutWhileTurningPages() = inBothStyles { style ->
        var currentPage by mutableIntStateOf(9)
        var totalPages by mutableIntStateOf(48)
        var isLoading by mutableStateOf(false)
        var barWidthPx by mutableIntStateOf(0)
        runCompose(
            content = {
                Styled(style) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                        AwaraPaginationBar(
                            currentPage = currentPage,
                            totalPages = totalPages,
                            isLoading = isLoading,
                            onPageChange = {},
                            onScrollToTop = {},
                            modifier = Modifier.onSizeChanged { barWidthPx = it.width },
                        )
                    }
                }
            }
        ) { screen ->
            fun buttons() =
                listOf("回到顶部", "上一页", "下一页").map {
                    requireNotNull(screen.findContentDescription(it)).boundsInRoot.left
                }

            /** 页码第一笔画在哪几列 */
            fun numberColumns(description: String): IntRange {
                val area = requireNotNull(screen.findContentDescription(description)).boundsInRoot
                val bitmap = screen.renderToBitmap()
                val rows = (area.center.y - 8f * screen.density()).toInt()..area.center.y.toInt()
                val blank = bitmap.getPixel(area.left.toInt() + 1, rows.first)
                fun isInked(x: Int) = rows.any { bitmap.getPixel(x, it) != blank }
                val start = (area.left.toInt() + 1 until area.right.toInt()).first(::isInked)
                val end = (start until area.right.toInt()).first { !isInked(it) }
                return start until end
            }

            val idleButtons = buttons()
            val barWidth = barWidthPx / screen.density()
            assertTrue("$style 页码条应占 360dp 屏幕的一半，实际 $barWidth", barWidth in 175f..185f)
            val idleNumber = numberColumns("第 9 页，共 48 页，点按跳页")

            isLoading = true
            screen.frames(1)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(PAGINATION_SPINNER_DELAY_MS))
            repeat(20) {
                screen.frames(1)
                assertEquals(
                    "$style 转圈出现时页码不能动",
                    idleNumber,
                    numberColumns("正在加载第 9 页，共 48 页"),
                )
            }
            assertNotNull(screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
            assertEquals("$style 转圈时按钮不能动", idleButtons, buttons())

            isLoading = false
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(PAGINATION_SPINNER_MIN_DISPLAY_MS))
            screen.settle()
            currentPage = 10
            screen.frames(2)
            assertEquals("$style 翻到两位数时按钮不能动", idleButtons, buttons())

            // 首页的总页数是估算的，翻到第 9 页，加载完才知道后面还有第 10 页
            currentPage = 9
            totalPages = 9
            screen.frames(2)
            val beforeGrowing = buttons()
            totalPages = 10
            screen.frames(2)
            assertEquals("$style 总页数变成两位数时按钮不能动", beforeGrowing, buttons())
        }
    }

    @Test
    fun paginationBarDelaysSpinner300msHolds400msResetsOnRapidTurnAndKeepsStableWidth() {
        var currentPage by mutableIntStateOf(48)
        var isLoading by mutableStateOf(false)
        var barWidthPx by mutableIntStateOf(0)

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                        AwaraPaginationBar(
                            currentPage = currentPage,
                            totalPages = 120,
                            isLoading = isLoading,
                            onPageChange = { target ->
                                currentPage = target
                                isLoading = true
                            },
                            onScrollToTop = {},
                            modifier = Modifier.onSizeChanged { barWidthPx = it.width },
                        )
                    }
                }
            }
        ) { screen ->
            fun now(): Long = SystemClock.uptimeMillis()
            fun advanceTo(targetUptimeMs: Long) {
                val delta = (targetUptimeMs - now()).coerceAtLeast(0L)
                if (delta > 0L) {
                    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(delta))
                }
                screen.frames(1)
            }

            val idleWidth = barWidthPx

            // 1. 快网连点：t=0 翻第 49 页，t=200ms 再翻第 50 页应重置 300ms 延迟，t=420ms 完成全程不出转圈
            screen.clickContentDescription("下一页")
            screen.frames(2)
            val rapidStart = now()
            assertNotNull("翻页时应马上显示目标页 49", screen.findContentDescription("第 49 页，共 120 页，点按跳页"))
            advanceTo(rapidStart + 200L)
            screen.clickContentDescription("下一页")
            screen.frames(2)
            val secondClickAt = now()
            assertNotNull("连点应马上显示目标页 50", screen.findContentDescription("第 50 页，共 120 页，点按跳页"))
            advanceTo(rapidStart + 350L) // 距首次点击已 350ms，但距最新点击仅 ~150ms
            assertNull("最新请求未满 300ms 不应提前出转圈", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
            advanceTo(secondClickAt + 240L)
            isLoading = false
            screen.frames(2)
            advanceTo(secondClickAt + 380L)
            assertNull("快网加载完成后不应补出转圈", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))

            // 2. 慢网：300ms 后出转圈且胶囊宽度不变，加载完成后至少停留满 400ms
            screen.clickContentDescription("下一页")
            screen.frames(2)
            val slowStart = now()
            assertNotNull("应马上显示目标页 51", screen.findContentDescription("第 51 页，共 120 页，点按跳页"))
            advanceTo(slowStart + 260L)
            assertNull("260ms 时仍未到 300ms，不应出现转圈", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
            advanceTo(slowStart + 315L)
            val shownAt = slowStart + PAGINATION_SPINNER_DELAY_MS
            assertNotNull("超过 300ms 应出现转圈", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
            assertNotNull("出现转圈时读屏应播报加载目标页", screen.findContentDescription("正在加载第 51 页，共 120 页"))
            assertEquals("显示转圈时页码条宽度不应跳变", idleWidth, barWidthPx)

            advanceTo(shownAt + 120L)
            isLoading = false
            screen.frames(1)
            advanceTo(shownAt + 330L)
            assertNotNull(
                "转圈出现不足 400ms（${now() - shownAt}ms）时仍需保持显示",
                screen.findContentDescription("正在加载第 51 页，共 120 页"),
            )

            // 3. 停留期间连点翻到第 52 页，满 400ms 后无缝保持转圈，结束即消失
            screen.clickContentDescription("下一页")
            screen.frames(1)
            assertNotNull("停留期连点应立即显示第 52 页加载态", screen.findContentDescription("正在加载第 52 页，共 120 页"))
            advanceTo(shownAt + 430L)
            assertNotNull("新请求仍在加载时不应闪烁隐藏转圈", screen.findContentDescription("正在加载第 52 页，共 120 页"))

            isLoading = false
            screen.frames(1)
            screen.settle()
            assertNull("新请求结束且已超过最短停留期，转圈应立即消失", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
            assertEquals("转圈消失后宽度仍与常规态完全一致", idleWidth, barWidthPx)

            // 4. 独立验证：出转圈后立刻完成，满 400ms 自动隐藏
            screen.clickContentDescription("下一页")
            screen.frames(2)
            val autoStart = now()
            advanceTo(autoStart + 315L)
            val autoShownAt = autoStart + PAGINATION_SPINNER_DELAY_MS
            assertNotNull("第 53 页超过 300ms 应出转圈", screen.findContentDescription("正在加载第 53 页，共 120 页"))
            isLoading = false
            screen.frames(1)
            advanceTo(autoShownAt + 330L)
            assertNotNull("未满 400ms 时仍应停留", screen.findContentDescription("正在加载第 53 页，共 120 页"))
            advanceTo(autoShownAt + 430L)
            screen.settle()
            assertNull("满 400ms 后应自动隐藏转圈", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
        }
    }

    @Test
    fun jumpPageDialogUsesNumericKeyboardValidatesErrorsResetsOnReopenAndSubmitsOnEnter() {
        var currentPage by mutableIntStateOf(2)
        val jumpedTo = mutableListOf<Int>()
        val haptics = RecordingHaptics()

        runOverlayCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                        AwaraPaginationBar(
                            currentPage = currentPage,
                            totalPages = 48,
                            onPageChange = { target ->
                                jumpedTo += target
                                currentPage = target
                            },
                            onScrollToTop = {},
                        )
                    }
                }
            }
        ) { screen ->
            fun openJumpDialog() {
                val pageNode =
                    requireNotNull(
                        screen.allNodes().firstOrNull { node ->
                            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                                it.contains("点按跳页")
                            } == true
                        }
                    )
                pageNode.config[SemanticsActions.OnClick].action?.invoke()
                screen.settle()
            }

            fun typeInDialog(value: String) {
                val input = screen.allNodes().first { SemanticsActions.SetText in it.config }
                input.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(value))
                screen.frames(2)
            }

            openJumpDialog()
            assertNotNull("点页码应弹出跳页弹窗", screen.findText("跳转到指定页"))
            assertNotNull("弹窗应显示总页数提示", screen.findText("共 48 页"))

            // 实测弹窗输入框暴露给系统的 EditorInfo 为数字键盘
            val inputType = readFocusedDialogInputType(screen)
            assertEquals(
                "跳页输入框应请求数字键盘（TYPE_CLASS_NUMBER）",
                InputType.TYPE_CLASS_NUMBER,
                inputType and InputType.TYPE_MASK_CLASS,
            )

            // 孤立 KeyUp 回车不应误触空提交报错
            val dialogRoot = screen.windowRoots().last()
            dialogRoot.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            screen.frames(2)
            assertNull("孤立 KeyUp 回车不应误触报错", screen.findText("请输入页码"))

            // 空、非数字、小于 1、超总页数与超大整数均报对应原因且不关闭弹窗
            screen.clickText("跳转")
            screen.frames(4)
            assertNotNull("空输入应提示原因", screen.findText("请输入页码"))
            assertNotNull("报错后弹窗应保持打开", screen.findText("跳转到指定页"))

            typeInDialog("abc")
            screen.clickText("跳转")
            screen.frames(4)
            assertNotNull("非整数应提示原因", screen.findText("请输入有效的整数页码"))

            typeInDialog("0")
            screen.clickText("跳转")
            screen.frames(4)
            assertNotNull("小于 1 应提示原因", screen.findText("页码不能小于 1"))

            typeInDialog("99999999999")
            screen.clickText("跳转")
            screen.frames(4)
            assertNotNull("超大整数应提示超过总页数而非非整数", screen.findText("页码不能超过总页数（48）"))
            assertTrue("无效输入不应触发翻页回调", jumpedTo.isEmpty())
            assertEquals("四次页码不对各震一下", List(4) { HapticFeedbackType.Reject }, haptics.vibrations)

            // 取消关闭后再次打开，首帧即应清空上次残留输入与错误提示
            screen.clickText("取消")
            screen.settle()
            assertNull("取消后弹窗应关闭", screen.findText("跳转到指定页"))

            openJumpDialog()
            assertNull("重开弹窗首帧不应残留旧错误提示", screen.findText("页码不能超过总页数（48）"))
            val reopenedEditable =
                screen.allNodes().first { SemanticsActions.SetText in it.config }
                    .config.getOrNull(SemanticsProperties.EditableText)?.text
            assertEquals("重开弹窗首帧不应残留旧输入值", "", reopenedEditable)

            // 输入合法页码并通过软键盘回车确认
            typeInDialog("15")
            screen.performImeAction()
            assertEquals("软键盘回车应等价点击确认并跳转到第 15 页", listOf(15), jumpedTo)
            assertNull("确认跳转后弹窗应关闭", screen.findText("跳转到指定页"))

            // 物理键盘配对 KeyDown -> KeyUp 回车同样确认提交
            openJumpDialog()
            typeInDialog("23")
            val topRoot = screen.windowRoots().last()
            topRoot.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            topRoot.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            screen.settle()
            assertEquals("物理键盘配对回车应跳转到第 23 页", listOf(15, 23), jumpedTo)
            assertEquals("跳成功不震", 4, haptics.vibrations.size)
            assertNull("物理回车确认后弹窗应关闭", screen.findText("跳转到指定页"))
        }
    }

    @Test
    fun validateJumpPageInputCoversAllCasesAndProbeMode() {
        assertEquals(JumpPageValidationResult.Empty, validateJumpPageInput("   ", 1, 10))
        assertEquals(JumpPageValidationResult.NotANumber, validateJumpPageInput("12a", 1, 10))
        assertEquals(JumpPageValidationResult.NotANumber, validateJumpPageInput("1.5", 1, 10))
        assertEquals(JumpPageValidationResult.TooSmall, validateJumpPageInput("0", 1, 10))
        assertEquals(JumpPageValidationResult.TooSmall, validateJumpPageInput("-5", 1, 10))
        assertEquals(JumpPageValidationResult.TooSmall, validateJumpPageInput("-99999999999", 1, 10))
        assertEquals(JumpPageValidationResult.Valid(10), validateJumpPageInput("10", 1, 10))
        assertEquals(JumpPageValidationResult.TooLarge(10), validateJumpPageInput("11", 1, 10))
        assertEquals(
            JumpPageValidationResult.TooLarge(10),
            validateJumpPageInput("99999999999", 1, 10),
        )
        assertEquals(
            JumpPageValidationResult.Valid(20),
            validateJumpPageInput("20", currentPage = 2, totalPages = 3, allowProbeBeyondMaxPage = true),
        )
        assertEquals(
            JumpPageValidationResult.TooLarge(3),
            validateJumpPageInput("4", currentPage = 3, totalPages = 3, allowProbeBeyondMaxPage = true),
        )
    }

    @Test
    fun estimatedTotalPagesUsesAtLeastWordingInDialogAndAccessibility() {
        var currentPage by mutableIntStateOf(1)
        var loadedPage by mutableIntStateOf(1)
        var isLoading by mutableStateOf(false)
        var dialogVisible by mutableStateOf(true)

        runOverlayCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AwaraPaginationBar(
                            currentPage = currentPage,
                            totalPages = 2,
                            isLoading = isLoading,
                            allowProbeBeyondMaxPage = true,
                            loadedPage = loadedPage,
                            onPageChange = {},
                            onScrollToTop = {},
                        )
                        AwaraJumpPageDialog(
                            visible = dialogVisible,
                            currentPage = currentPage,
                            totalPages = 2,
                            allowProbeBeyondMaxPage = true,
                            onDismissRequest = { dialogVisible = false },
                            onJump = {},
                        )
                    }
                }
            }
        ) { screen ->
            // 仍有下一页（currentPage=1, totalPages=2, allowProbeBeyondMaxPage=true）：弹窗和读屏都用「至少 2 页」
            assertNotNull("估算总页数弹窗应提示至少 2 页", screen.findText("至少 2 页"))
            assertNull("估算总页数弹窗不应写共 2 页", screen.findText("共 2 页"))
            assertNotNull("估算总页数占位应为 1–2+", screen.findText("1–2+"))

            dialogVisible = false
            screen.settle()
            assertNotNull(
                "估算总页数页码按钮读屏应为至少 2 页",
                screen.findContentDescription("第 1 页，至少 2 页，点按跳页"),
            )
            assertNull(
                "估算总页数页码按钮读屏不应写共 2 页",
                screen.findContentDescription("第 1 页，共 2 页，点按跳页"),
            )

            // 加载态转圈出现后，读屏同样使用「至少 2 页」
            isLoading = true
            screen.frames(2)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350L))
            screen.frames(2)
            assertNotNull(
                "估算总页数加载中读屏应为至少 2 页",
                screen.findContentDescription("正在加载第 1 页，至少 2 页"),
            )

            // 已经到达真实末页（currentPage=2, totalPages=2）：不再估算，恢复「共 2 页」与「1–2」
            isLoading = false
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450L))
            currentPage = 2
            loadedPage = 2
            screen.settle()
            assertNotNull(
                "到达真实末页后读屏应恢复共 2 页",
                screen.findContentDescription("第 2 页，共 2 页，点按跳页"),
            )

            dialogVisible = true
            screen.settle()
            assertNotNull("到达真实末页后弹窗应恢复共 2 页", screen.findText("共 2 页"))
            assertNull("到达真实末页后弹窗不应再写至少 2 页", screen.findText("至少 2 页"))
            assertNotNull("到达真实末页后占位应恢复 1–2", screen.findText("1–2"))
        }
    }

    @Test
    fun snackbarDoesNotJumpWhenScrollToTopButtonAppearsOrDisappears() {
        lateinit var snackbarState: AwaraSnackbarState
        var topVisible by mutableStateOf(true)
        var showPaginationBar by mutableStateOf(false)

        runOverlayCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    snackbarState = rememberAwaraSnackbarState()
                    val items =
                        listOf(
                            AwaraBottomBarItem("发现", { it.discover }, { it.discoverFilled }),
                            AwaraBottomBarItem("库", { it.library }, { it.libraryFilled }),
                        )
                    AwaraPage(
                        bottomBar = {
                            AwaraBottomBar(items = items, selectedIndex = 0, onSelect = {})
                        },
                        floatingBar = {
                            if (showPaginationBar) {
                                AwaraPaginationBar(
                                    currentPage = 2,
                                    totalPages = 48,
                                    onPageChange = {},
                                    onScrollToTop = {},
                                    modifier =
                                        Modifier.padding(
                                            end = Awara.spacing.pageEdge,
                                            bottom = Awara.spacing.content,
                                        ),
                                )
                            } else {
                                AwaraScrollToTopButton(
                                    visible = topVisible,
                                    onClick = {},
                                    modifier =
                                        Modifier.padding(
                                            end = Awara.spacing.pageEdge,
                                            bottom = Awara.spacing.content,
                                        ),
                                )
                            }
                        },
                        snackbarHost = { AwaraSnackbarHost(snackbarState) },
                    ) {
                        // 内容区里的内联回顶按钮不得影响 floatingBar 中的页码条避让
                        Box(modifier = Modifier.fillMaxSize()) {
                            AwaraScrollToTopButton(visible = true, onClick = {})
                        }
                    }
                }
            }
        ) { screen ->
            snackbarState.show(
                message = "已回到顶部",
                persistent = true,
            )
            screen.settle()
            val initialBottom = requireNotNull(screen.findText("已回到顶部")).boundsInRoot.bottom

            topVisible = false
            repeat(6) {
                screen.frames(2)
                val midBottom = requireNotNull(screen.findText("已回到顶部")).boundsInRoot.bottom
                assertEquals("回顶按钮退场途中提示条不得跳位", initialBottom, midBottom, 1f)
            }
            screen.settle()
            val hiddenBottom = requireNotNull(screen.findText("已回到顶部")).boundsInRoot.bottom
            assertEquals("回顶按钮完全隐藏后提示条位置不得变化", initialBottom, hiddenBottom, 1f)

            topVisible = true
            repeat(6) {
                screen.frames(2)
                val midBottom = requireNotNull(screen.findText("已回到顶部")).boundsInRoot.bottom
                assertEquals("回顶按钮出现途中提示条不得跳位", initialBottom, midBottom, 1f)
            }
            screen.settle()
            val shownBottom = requireNotNull(screen.findText("已回到顶部")).boundsInRoot.bottom
            assertEquals("回顶按钮重新出现后提示条位置不得变化", initialBottom, shownBottom, 1f)

            // 切回悬浮页码条后，即便内容区有内联回顶按钮，提示条仍正常避让页码条
            showPaginationBar = true
            screen.settle()
            val aboveBarBottom = requireNotNull(screen.findText("已回到顶部")).boundsInRoot.bottom
            val barTop =
                requireNotNull(screen.findContentDescription("第 2 页，共 48 页，点按跳页"))
                    .boundsInRoot
                    .top
            assertTrue(
                "页码条显示时提示条仍应避让在其上方：snackBottom=$aboveBarBottom, barTop=$barTop",
                aboveBarBottom < barTop,
            )
        }
    }

    @Test
    fun scrollToTopButtonTransitionsSmoothlyAndReversesMidFlightWithoutJumping() {
        var visible by mutableStateOf(false)
        var clicks by mutableIntStateOf(0)

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    AwaraScrollToTopButton(
                        visible = visible,
                        onClick = { clicks++ },
                    )
                }
            }
        ) { screen ->
            val fullVisualPx = 44f * screen.density()
            assertNull("初始隐藏时不应渲染回顶按钮", screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG))

            visible = true
            screen.frames(3)
            val midEnterWidth =
                requireNotNull(screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG)).boundsInRoot.width
            assertTrue(
                "出现过渡应从 0.9 倍平滑放大而非瞬移：mid=$midEnterWidth, full=$fullVisualPx",
                midEnterWidth > fullVisualPx * 0.89f && midEnterWidth < fullVisualPx * 0.995f,
            )

            // 仍在打开中途立刻反转回隐藏：验证从当前中间状态反向，绝不先跳满宽再回落
            visible = false
            screen.frames(2)
            val afterReverseNode = screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG)
            if (afterReverseNode != null) {
                assertTrue(
                    "中途反转应从当前尺寸直接回落而非先跳满宽：after=${afterReverseNode.boundsInRoot.width}, mid=$midEnterWidth",
                    afterReverseNode.boundsInRoot.width <= midEnterWidth + 2f,
                )
            }
            assertNull("退场开始后应立即不再提供可点读屏入口", screen.findContentDescription("回到顶部"))

            screen.settle()
            assertNull("完全隐藏后应移出渲染树", screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG))

            visible = true
            screen.settle()
            val settledWidth =
                requireNotNull(screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG)).boundsInRoot.width
            assertEquals("稳态视觉尺寸应为 44dp", fullVisualPx, settledWidth, 1.5f)
            screen.clickContentDescription("回到顶部")
            assertEquals(1, clicks)
        }
    }

    @Test
    fun scrollToTopButtonReducedMotionFadesOnlyWithoutScaling() {
        var visible by mutableStateOf(false)

        runCompose(
            content = {
                Styled(AwaraStyle.Material3, reducedMotion = true) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
                        AwaraScrollToTopButton(
                            visible = visible,
                            onClick = {},
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }
        ) { screen ->
            val fullVisualPx = 44f * screen.density()
            visible = true
            screen.frames(2)
            val midNode = requireNotNull(screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG))
            assertEquals(
                "减少动态效果下过渡中段不应缩放，宽度恒等于 44dp",
                fullVisualPx,
                midNode.boundsInRoot.width,
                1f,
            )
            val midCenterPixel =
                screen.renderToBitmap().getPixel(
                    midNode.boundsInRoot.center.x.toInt(),
                    midNode.boundsInRoot.center.y.toInt(),
                )
            screen.settle()
            val settledCenterPixel =
                screen.renderToBitmap().getPixel(
                    midNode.boundsInRoot.center.x.toInt(),
                    midNode.boundsInRoot.center.y.toInt(),
                )
            assertTrue(
                "减少动态效果下应存在真实的透明度淡入过渡而非静帧跳变",
                midCenterPixel != settledCenterPixel,
            )

            // 减动效下淡出中段同样不缩放且平滑变淡
            visible = false
            screen.frames(2)
            val fadeOutNode = screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG)
            if (fadeOutNode != null) {
                assertEquals("减动效淡出中段同样不应缩放", fullVisualPx, fadeOutNode.boundsInRoot.width, 1f)
            }
            screen.settle()
            assertNull("减动效淡出结束后应移出渲染树", screen.findTestTag(SCROLL_TO_TOP_VISUAL_TEST_TAG))
        }
    }

    @Test
    fun discoverControlsHaveAccessibleNamesAndLargeEnoughTouchTargetsWithoutOverlap() = inBothStyles { style ->
        runCompose(
            content = {
                Styled(style) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AwaraFeedTopBar(
                            tabs = listOf("视频", "图片"),
                            tabProgress = { 0f },
                            onSelectTab = {},
                            windowInsets = WindowInsets(0),
                            actions = {
                                AwaraIconButton(
                                    icon = Awara.icons.search,
                                    contentDescription = "搜索",
                                    onClick = {},
                                )
                                AwaraIconButton(
                                    icon = Awara.icons.message,
                                    contentDescription = "私信",
                                    onClick = {},
                                )
                                AwaraIconButton(
                                    icon = Awara.icons.notifications,
                                    contentDescription = "通知",
                                    onClick = {},
                                )
                            },
                            toolRow = {
                                AwaraFeedToolRow(
                                    browseMode = BrowseMode.Paged,
                                    onBrowseModeChange = {},
                                    sortLabel = "日期",
                                    onSortClick = {},
                                    filterCount = 2,
                                    onFilterClick = {},
                                )
                            },
                        )
                        AwaraPaginationBar(
                            currentPage = 2,
                            totalPages = 48,
                            onPageChange = {},
                            onScrollToTop = {},
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        AwaraScrollToTopButton(
                            visible = true,
                            onClick = {},
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        ) { screen ->
            val minTouchPx = 48f * screen.density() - 1f
            val buttons = screen.clickableNodes()
            assertTrue("$style 应检测到全部可点击按钮（实际 ${buttons.size}）", buttons.size >= 14)
            val barScrollToTop = buttons.first { describeNode(it) == "回到顶部" }.id

            buttons.forEach { node ->
                val hasName =
                    !node.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() ||
                        !node.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty()
                assertTrue("$style 按钮缺少读屏名称：${node.config}", hasName)
                val rect = node.boundsInRoot
                // 页码条里的按钮挨在一起，宽度按原型是 38dp
                val minWidthPx =
                    if (describeNode(node) in listOf("上一页", "下一页") || node.id == barScrollToTop) {
                        38f * screen.density() - 1f
                    } else {
                        minTouchPx
                    }
                assertTrue(
                    "$style 按钮宽 ${rect.width}px 小于 $minWidthPx：${describeNode(node)}",
                    rect.width >= minWidthPx,
                )
                assertTrue(
                    "$style 按钮高 ${rect.height}px 小于 48dp（$minTouchPx）：${describeNode(node)}",
                    rect.height >= minTouchPx,
                )
            }

            // 任意两个按钮触控区不可互相覆盖（允许 1px 舍入误差）
            for (i in buttons.indices) {
                for (j in i + 1 until buttons.size) {
                    val a = buttons[i].boundsInRoot
                    val b = buttons[j].boundsInRoot
                    assertFalse(
                        "$style 相邻按钮触控区重叠：${describeNode(buttons[i])} $a vs ${describeNode(buttons[j])} $b",
                        rectsOverlapMeaningfully(a, b),
                    )
                }
            }
        }
    }

    @Test
    fun componentGalleryDiscoverTabRendersInLightDarkAndWallpaperThemes() {
        for (darkTheme in listOf(false, true)) {
            for (wallpaper in listOf(false, true)) {
                runCompose(
                    content = {
                        AwaraStyleProvider(
                            style = AwaraStyle.Material3,
                            darkTheme = darkTheme,
                            reducedMotion = false,
                            wallpaperColor = wallpaper,
                        ) {
                            ComponentGalleryPage(
                                style = AwaraStyle.Material3,
                                onBack = {},
                                initialDarkTheme = darkTheme,
                                initialWallpaperColor = wallpaper,
                            )
                        }
                    }
                ) { screen ->
                    screen.clickText("发现控件")
                    screen.settle()
                    assertNotNull(
                        "dark=$darkTheme, wp=$wallpaper 应展示标题标签分节",
                        screen.findText("标题标签与两段收起顶栏"),
                    )
                    assertNotNull(
                        "dark=$darkTheme, wp=$wallpaper 应展示右下角悬浮页码条",
                        screen.findContentDescription("第 2 页，共 48 页，点按跳页"),
                    )
                }
            }
        }
    }

    private fun readFocusedDialogInputType(screen: OverlayTestScreen): Int {
        val views = screen.windowRoots()
        val focused = views.asReversed().firstNotNullOfOrNull { it.findFocus() } ?: views.last()
        val info = EditorInfo()
        focused.onCreateInputConnection(info)
        if (info.inputType != 0) return info.inputType
        fun search(view: View): Int {
            val childInfo = EditorInfo()
            if (view.onCreateInputConnection(childInfo) != null && childInfo.inputType != 0) {
                return childInfo.inputType
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    val found = search(view.getChildAt(i))
                    if (found != 0) return found
                }
            }
            return 0
        }
        return search(views.last())
    }

    private fun rectsOverlapMeaningfully(a: Rect, b: Rect): Boolean {
        val overlapW = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val overlapH = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return overlapW > 1f && overlapH > 1f
    }

    private fun describeNode(node: SemanticsNode): String {
        val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
        val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        return text ?: desc ?: "unnamed"
    }

    private fun inBothStyles(block: (AwaraStyle) -> Unit) {
        for (style in AwaraStyle.entries) block(style)
    }

    @Composable
    private fun Styled(
        style: AwaraStyle,
        darkTheme: Boolean = false,
        reducedMotion: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        AwaraStyleProvider(
            style = style,
            darkTheme = darkTheme,
            reducedMotion = reducedMotion,
            content = content,
        )
    }
}
