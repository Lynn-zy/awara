package me.rerere.awara.ui.component.awara

import androidx.core.graphics.Insets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.rerere.awara.ui.page.lab.ComponentGalleryPage
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// 汉字笔画在基线上方和下方大约占字号的多少
private const val HAN_ASCENT = 0.86f
private const val HAN_DESCENT = 0.1f

/** 验证大标题滚动收拢顶栏与配套账号控件的曲线、防点击穿透、横屏 insets、语义互斥与双风格渲染。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraLargeTitleTopBarTest {
    @Test
    fun computeLargeTitleProgressAlwaysKeepsOneReadableTitleAtEveryStop() {
        val unmeasured = computeLargeTitleProgress(scrollOffsetPx = 50f, largeTitleHeightPx = 0f)
        assertEquals(0f, unmeasured.barAlpha, 0.001f)
        assertEquals(0f, unmeasured.collapsedTitleAlpha, 0.001f)

        val negative = computeLargeTitleProgress(scrollOffsetPx = -20f, largeTitleHeightPx = 100f)
        assertEquals(0f, negative.barAlpha, 0.001f)
        assertEquals(0f, negative.collapsedTitleAlpha, 0.001f)

        // 展开区（例如 360×800dp 滚到底约 32.5%）大标题不发灰、顶栏不遮挡
        val shallowStop = computeLargeTitleProgress(scrollOffsetPx = 33f, largeTitleHeightPx = 100f)
        assertEquals(0f, shallowStop.barAlpha, 0.001f)
        assertEquals(0f, shallowStop.collapsedTitleAlpha, 0.001f)

        // 滚到底可能停在任何位置，每个位置上大标题（会淡出，也会被底色盖住）和小标题至少有一个看得清
        for (scroll in 0..120) {
            val progress = computeLargeTitleProgress(scroll.toFloat(), 100f)
            val largeTitleAlpha = (1f - progress.collapsedTitleAlpha) * (1f - progress.barAlpha)
            val readableAlpha = maxOf(largeTitleAlpha, progress.collapsedTitleAlpha)
            assertTrue(
                "scroll=$scroll 时两个标题都不够清晰（bar=${progress.barAlpha}, collapsed=${progress.collapsedTitleAlpha}, max=$readableAlpha）",
                readableAlpha >= 0.5f,
            )
            // 顶栏开始显现底色（开启触摸拦截）时小标题必须已过 0.5 接管读屏语义，消除无障碍盲区
            if (progress.barAlpha > 0f) {
                assertTrue(
                    "scroll=$scroll 底色已升起但小标题未过 0.5 交棒读屏：$progress",
                    progress.collapsedTitleAlpha >= 0.5f,
                )
            }
        }

        // 对应 360×780dp 滚到底停在 ~62% 处：底色已完全不透明遮严残缺大标题，小标题 100% 清晰
        val shortPageBottom = computeLargeTitleProgress(scrollOffsetPx = 62f, largeTitleHeightPx = 100f)
        assertEquals(1f, shortPageBottom.barAlpha, 0.001f)
        assertEquals(1f, shortPageBottom.collapsedTitleAlpha, 0.001f)

        val collapsed = computeLargeTitleProgress(scrollOffsetPx = 100f, largeTitleHeightPx = 100f)
        assertEquals(1f, collapsed.barAlpha, 0.001f)
        assertEquals(1f, collapsed.collapsedTitleAlpha, 0.001f)
    }

    /** 交接途中两个标题都看得见，上下不能叠在一起。 */
    @Test
    fun titlesDoNotOverlapWhileHandingOver() {
        for (style in AwaraStyle.entries) {
            lateinit var scroll: androidx.compose.foundation.ScrollState
            runOverlayCompose(
                screenWidthPx = 720,
                screenHeightPx = 900,
                content = {
                    AwaraStyleProvider(style = style, darkTheme = false, reducedMotion = false) {
                        scroll = rememberScrollState()
                        AwaraLargeTitlePage(
                            title = "我的",
                            scroll = scroll,
                            scrollOffsetPx = { scroll.value.toFloat() },
                        ) { bottomInset, largeTitle ->
                            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = bottomInset)) {
                                largeTitle()
                                repeat(12) { index -> AwaraListGroup { item("条目 $index") {} } }
                            }
                        }
                    }
                },
            ) { screen ->
                fun scrollTo(offset: Int) {
                    scroll.dispatchRawDelta((offset - scroll.value).toFloat())
                    screen.frames(1)
                }
                /** 汉字笔画相对文字框顶部的上下沿。框里还有留白，不能直接比框；只有正在朗读的标题量得到。 */
                fun strokesIn(tag: String): ClosedFloatingPointRange<Float> {
                    val layouts = mutableListOf<TextLayoutResult>()
                    requireNotNull(screen.findTag(tag)).config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                    val layout = layouts.single()
                    val size = layout.layoutInput.style.fontSize.value * screen.density()
                    return layout.firstBaseline - size * HAN_ASCENT..layout.firstBaseline + size * HAN_DESCENT
                }
                fun topOf(tag: String) = requireNotNull(screen.findTag(tag)).positionInRoot.y

                val titleHeight =
                    requireNotNull(screen.findTag(LARGE_TITLE_MEASURE_CONTAINER_TEST_TAG)).boundsInRoot.height
                val largeStrokes = strokesIn(LARGE_TITLE_HEADER_TEST_TAG)
                scrollTo(titleHeight.toInt())
                val smallStrokes = strokesIn(LARGE_TITLE_COLLAPSED_TEST_TAG)

                var handoverStops = 0
                for (offset in 0..titleHeight.toInt()) {
                    scrollTo(offset)
                    val progress = computeLargeTitleProgress(offset.toFloat(), titleHeight)
                    val fainter = minOf(1f - progress.collapsedTitleAlpha, progress.collapsedTitleAlpha)
                    if (fainter < 0.2f) continue
                    handoverStops++
                    val overlap =
                        (topOf(LARGE_TITLE_HEADER_TEST_TAG) + largeStrokes.endInclusive) -
                            (topOf(LARGE_TITLE_COLLAPSED_TEST_TAG) + smallStrokes.start)
                    // 笔画高度是按字号估的，留 2dp 误差
                    assertTrue(
                        "$style 滚到 $offset 时两个标题叠了 ${overlap / screen.density()}dp：$progress",
                        overlap <= 2f * screen.density(),
                    )
                }
                assertTrue("$style 没有经过交接区", handoverStops > 0)
            }
        }
    }

    @Test
    fun largeTitleCollapsesBlocksTapsBehindBarAndAllowsDraggingBackInBothStyles() {
        for (style in listOf(AwaraStyle.Material3, AwaraStyle.Apple)) {
            lateinit var scroll: androidx.compose.foundation.ScrollState
            lateinit var titleState: AwaraLargeTitleState
            var clickedBehindCount = 0
            var topBarActionCount = 0

            runOverlayCompose(
                screenWidthPx = 800,
                screenHeightPx = 900,
                content = {
                    AwaraStyleProvider(style = style, darkTheme = false, reducedMotion = false) {
                        scroll = rememberScrollState()
                        titleState = rememberAwaraLargeTitleState()
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll)) {
                                AwaraLargeTitle(
                                    title = "库",
                                    scrollOffsetPx = { scroll.value.toFloat() },
                                    state = titleState,
                                )
                                Column(
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .padding(horizontal = Awara.spacing.pageEdge),
                                    verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
                                ) {
                                    repeat(12) { idx ->
                                        AwaraListGroup {
                                            item("条目 $idx") { clickedBehindCount++ }
                                        }
                                    }
                                }
                            }
                            AwaraLargeTitleTopBar(
                                title = "库",
                                scrollOffsetPx = { scroll.value.toFloat() },
                                state = titleState,
                                scrollState = scroll,
                                windowInsets = WindowInsets(0),
                                actions = {
                                    AwaraIconButton(
                                        icon = Awara.icons.search,
                                        contentDescription = "搜索",
                                        onClick = { topBarActionCount++ },
                                    )
                                },
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                    }
                },
            ) { screen ->
                assertTrue("$style 应测出非零大标题高度", titleState.measuredHeightPx > 80)
                assertEquals("$style 静止态只应暴露一个标题语义节点", 1, screen.findAllText("库").size)
                assertNotNull(
                    screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading)
                )
                assertNull(
                    screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading)
                )

                // 展开态从顶栏所在区域（y = 85px，处于 100px 顶栏内）起手拖动，验证手势穿透
                val openDrag = screen.press(300f, 85f)
                openDrag.moveTo(300f, -40f, steps = 10)
                openDrag.hold(60)
                openDrag.lift()
                screen.settle()
                assertTrue(
                    "$style 展开态从顶栏拖动应带动列表滚动，实际 scroll=${scroll.value}",
                    scroll.value > 50,
                )

                // 继续上卷至完全收拢，条目 0/1 位于实心顶栏背后
                val collapseDrag = screen.press(400f, 650f)
                collapseDrag.moveTo(400f, 200f, steps = 12)
                collapseDrag.hold(80)
                collapseDrag.lift()
                screen.settle()
                assertTrue(
                    "$style 滚过阈值后 scroll=${scroll.value}",
                    scroll.value > titleState.measuredHeightPx,
                )
                assertEquals("$style 收拢态仍只应暴露一个标题语义节点", 1, screen.findAllText("库").size)
                assertNull(
                    screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading)
                )
                assertNotNull(
                    screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading)
                )

                // 关键防穿透校验：点按实心顶栏标题与空白区域，绝不能误触背后被盖住的列表项
                val clicksBefore = clickedBehindCount
                screen.tap(160f, 48f)
                screen.tap(420f, 48f)
                assertEquals(
                    "$style 收拢态点击实心顶栏不应穿透触发背后条目",
                    clicksBefore,
                    clickedBehindCount,
                )

                // 顶栏右侧按钮在收拢态下仍正常响应点击
                val searchBounds = requireNotNull(screen.findContentDescription("搜索")).boundsInRoot
                screen.tap(searchBounds.center.x, searchBounds.center.y)
                assertEquals("$style 收拢态顶栏右侧操作按钮应正常响应", 1, topBarActionCount)

                // 从收拢态顶栏向下拉到 0 后，手指不松开直接往上推，列表必须持续跟手不断手势
                val continuousDrag = screen.press(300f, 48f)
                continuousDrag.moveTo(300f, 680f, steps = 16)
                continuousDrag.hold(60)
                assertEquals("$style 拖到顶时应先回到 0", 0, scroll.value)
                continuousDrag.moveTo(300f, 360f, steps = 12)
                continuousDrag.hold(60)
                val scrollAfterReversePush = scroll.value
                assertTrue(
                    "$style 从收拢顶栏拉到 0 后不松手再上推，列表应继续跟手滚动，实际 scroll=$scrollAfterReversePush",
                    scrollAfterReversePush > 150,
                )
                // 不松手再拉回 0 后抬起，验证松手后顶栏卸载拦截并恢复展开态
                continuousDrag.moveTo(300f, 700f, steps = 14)
                continuousDrag.hold(60)
                continuousDrag.lift()
                screen.settle()
                assertEquals("$style 拉回顶部并松手后应完全恢复展开", 0, scroll.value)
                assertNotNull(
                    "$style 拉回顶部后大标题重新接管语义",
                    screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading),
                )

                // 松手停在顶部后，验证顶栏拦截已彻底卸载，再次从顶栏区域起手拖动可透传给下层列表
                val afterReleaseDrag = screen.press(300f, 85f)
                afterReleaseDrag.moveTo(300f, -40f, steps = 10)
                afterReleaseDrag.hold(60)
                afterReleaseDrag.lift()
                screen.settle()
                assertTrue(
                    "$style 拉回 0 松手后顶栏应卸载拦截并恢复手势透传，实际 scroll=${scroll.value}",
                    scroll.value > 50,
                )
            }
        }
    }

    @Test
    fun defaultWindowInsetsAlignCollapsedTitleAndActionsWithDisplayCutout() {
        val cutoutPx = 136
        val screenWidthPx = 1600
        for (style in listOf(AwaraStyle.Material3, AwaraStyle.Apple)) {
            for (cutoutOnLeft in listOf(true, false)) {
                lateinit var scroll: androidx.compose.foundation.ScrollState
                runOverlayCompose(
                    screenWidthPx = screenWidthPx,
                    screenHeightPx = 720,
                    content = {
                        AwaraStyleProvider(style = style, darkTheme = false, reducedMotion = false) {
                            scroll = rememberScrollState()
                            AwaraLargeTitlePage(
                                title = "我的",
                                scroll = scroll,
                                scrollOffsetPx = { scroll.value.toFloat() },
                                actions = {
                                    AwaraIconButton(
                                        icon = Awara.icons.settings,
                                        contentDescription = "设置",
                                        onClick = {},
                                    )
                                },
                            ) { bottomInset, largeTitle ->
                                Column(
                                    modifier =
                                        Modifier.fillMaxSize()
                                            .verticalScroll(scroll)
                                            .padding(bottom = bottomInset),
                                ) {
                                    largeTitle()
                                    repeat(12) { idx ->
                                        AwaraListGroup { item("条目 $idx") {} }
                                    }
                                }
                            }
                        }
                    },
                ) { screen ->
                    val cutout =
                        if (cutoutOnLeft) Insets.of(cutoutPx, 0, 0, 0)
                        else Insets.of(0, 0, cutoutPx, 0)
                    screen.setSystemInsets(
                        systemBars = Insets.of(0, 48, 0, 0),
                        displayCutout = cutout,
                    )
                    val largeTitleLeft =
                        requireNotNull(screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)).boundsInRoot.left

                    // 滚至收拢态检查默认 windowInsets 下的顶栏小标题和右侧操作区是否避开刘海
                    val drag = screen.press(screenWidthPx / 2f, 580f)
                    drag.moveTo(screenWidthPx / 2f, 180f, steps = 12)
                    drag.hold(60)
                    drag.lift()
                    screen.settle()

                    val collapsedBounds =
                        requireNotNull(screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)).boundsInRoot
                    val actionBounds =
                        requireNotNull(screen.findContentDescription("设置")).boundsInRoot
                    val expectedEdgeGapPx = 4f * screen.density()

                    if (cutoutOnLeft) {
                        assertTrue(
                            "$style 左刘海时小标题应避开刘海（left=${collapsedBounds.left}, cutout=$cutoutPx）",
                            collapsedBounds.left >= cutoutPx,
                        )
                        if (style == AwaraStyle.Material3) {
                            assertTrue(
                                "M3 左刘海时小标题应与大标题左沿对齐（差约 4dp=${expectedEdgeGapPx}px，实际 large=$largeTitleLeft, collapsed=${collapsedBounds.left}）",
                                abs((largeTitleLeft - collapsedBounds.left) - expectedEdgeGapPx) <= 2f,
                            )
                        }
                    } else {
                        assertTrue(
                            "$style 右刘海时小标题不应伸入刘海（right=${collapsedBounds.right}, max=${screenWidthPx - cutoutPx}）",
                            collapsedBounds.right <= screenWidthPx - cutoutPx,
                        )
                        assertTrue(
                            "$style 右刘海时右侧按钮应避开刘海（right=${actionBounds.right}, max=${screenWidthPx - cutoutPx}）",
                            actionBounds.right <= screenWidthPx - cutoutPx,
                        )
                        if (style == AwaraStyle.Material3) {
                            assertTrue(
                                "M3 右刘海时小标题应与大标题左沿对齐（实际 large=$largeTitleLeft, collapsed=${collapsedBounds.left}）",
                                abs((largeTitleLeft - collapsedBounds.left) - expectedEdgeGapPx) <= 2f,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun appleProfileRowAndStatTilesHighlightImmediatelyWhenPressed() {
        var profileClicked = 0
        var statClicked = 0
        runOverlayCompose(
            screenWidthPx = 720,
            screenHeightPx = 600,
            content = {
                AwaraStyleProvider(style = AwaraStyle.Apple, darkTheme = false, reducedMotion = false) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AwaraProfileRow(
                            title = "雪乃",
                            avatarModel = null,
                            avatarDisplayName = "雪乃",
                            subtitle = "@yukino",
                            onClick = { profileClicked++ },
                        )
                        AwaraProfileRow(
                            title = "正在恢复登录…",
                            avatarModel = null,
                            avatarDisplayName = null,
                            loading = true,
                            onClick = null,
                        )
                        AwaraStatTiles(
                            items =
                                listOf(
                                    AwaraStatTileItem("关注", count = 12, onClick = { statClicked++ }),
                                    AwaraStatTileItem("粉丝", count = 34, onClick = {}),
                                )
                        )
                    }
                }
            },
        ) { screen ->
            val profileBounds = requireNotNull(screen.findText("雪乃")).boundsInRoot
            val sampleProfileX = (profileBounds.right - 24f).toInt()
            val sampleProfileY = (profileBounds.top + 8f).toInt()
            val idleProfileColor = screen.captureBitmap().getPixel(sampleProfileX, sampleProfileY)

            val profileFinger = screen.press(profileBounds.center.x, profileBounds.center.y)
            screen.frames(2)
            val pressedProfileColor = screen.captureBitmap().getPixel(sampleProfileX, sampleProfileY)
            assertNotEquals(
                "Apple 资料行按下时应立即叠按压底色",
                idleProfileColor,
                pressedProfileColor,
            )
            profileFinger.lift()
            screen.settle()
            assertEquals(1, profileClicked)
            assertEquals(
                "Apple 资料行松手后底色应恢复",
                idleProfileColor,
                screen.captureBitmap().getPixel(sampleProfileX, sampleProfileY),
            )

            // 不可点击资料行按下时不应误叠加按压底色
            val disabledBounds = requireNotNull(screen.findText("正在恢复登录…")).boundsInRoot
            val sampleDisabledX = (disabledBounds.left + 8f).toInt()
            val sampleDisabledY = (disabledBounds.top + 8f).toInt()
            val idleDisabledColor = screen.captureBitmap().getPixel(sampleDisabledX, sampleDisabledY)
            val disabledFinger = screen.press(disabledBounds.center.x, disabledBounds.center.y)
            screen.frames(2)
            assertEquals(
                "Apple 不可点击资料行按下不应变色",
                idleDisabledColor,
                screen.captureBitmap().getPixel(sampleDisabledX, sampleDisabledY),
            )
            disabledFinger.lift()
            screen.settle()

            val statBounds = requireNotNull(screen.findText("关注")).boundsInRoot
            val siblingBounds = requireNotNull(screen.findText("粉丝")).boundsInRoot
            val sampleStatX = (statBounds.left + 8f).toInt()
            val sampleStatY = (statBounds.top + 8f).toInt()
            val sampleSiblingX = (siblingBounds.left + 8f).toInt()
            val sampleSiblingY = (siblingBounds.top + 8f).toInt()
            val idleStatColor = screen.captureBitmap().getPixel(sampleStatX, sampleStatY)
            val idleSiblingColor = screen.captureBitmap().getPixel(sampleSiblingX, sampleSiblingY)

            val statFinger = screen.press(statBounds.center.x, statBounds.center.y)
            screen.frames(2)
            val pressedBitmap = screen.captureBitmap()
            assertNotEquals(
                "Apple 数字块按下时应立即叠按压底色",
                idleStatColor,
                pressedBitmap.getPixel(sampleStatX, sampleStatY),
            )
            assertEquals(
                "Apple 按下单个数字块时不应波及相邻数字块",
                idleSiblingColor,
                pressedBitmap.getPixel(sampleSiblingX, sampleSiblingY),
            )
            statFinger.lift()
            screen.settle()
            assertEquals(1, statClicked)
            assertEquals(
                "Apple 数字块松手后底色应恢复",
                idleStatColor,
                screen.captureBitmap().getPixel(sampleStatX, sampleStatY),
            )
        }
    }

    @Test
    fun horizontalWindowInsetsShiftCollapsedTitleAndActions() {
        val horizontalInsetPx = 96
        val screenWidthPx = 1200
        for (style in listOf(AwaraStyle.Material3, AwaraStyle.Apple)) {
            runOverlayCompose(
                screenWidthPx = screenWidthPx,
                screenHeightPx = 600,
                content = {
                    AwaraStyleProvider(style = style, darkTheme = false, reducedMotion = false) {
                        val titleState = rememberAwaraLargeTitleState()
                        AwaraLargeTitleTopBar(
                            title = "我的",
                            scrollOffsetPx = { 400f },
                            state = titleState,
                            windowInsets =
                                WindowInsets(
                                    left = horizontalInsetPx,
                                    top = 0,
                                    right = horizontalInsetPx,
                                    bottom = 0,
                                ),
                            actions = {
                                AwaraIconButton(
                                    icon = Awara.icons.settings,
                                    contentDescription = "设置",
                                    onClick = {},
                                )
                            },
                        )
                    }
                },
            ) { screen ->
                val titleBounds =
                    requireNotNull(screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)).boundsInRoot
                val actionBounds =
                    requireNotNull(screen.findContentDescription("设置")).boundsInRoot
                assertTrue(
                    "$style 标题左边界应避让横向安全区（left=${titleBounds.left}）",
                    titleBounds.left >= horizontalInsetPx,
                )
                assertTrue(
                    "$style 右侧操作按钮应避让横向安全区（right=${actionBounds.right}）",
                    actionBounds.right <= screenWidthPx - horizontalInsetPx,
                )
            }
        }
    }

    @Test
    fun countBadgeAndStatTilesHandleEmptyZeroAndOverflowCounts() {
        assertNull(formatBadgeCount(-1))
        assertNull(formatBadgeCount(0))
        assertEquals("7", formatBadgeCount(7))
        assertEquals("99", formatBadgeCount(99))
        assertEquals("99+", formatBadgeCount(100))

        for (style in listOf(AwaraStyle.Material3, AwaraStyle.Apple)) {
            var clicked = ""
            runOverlayCompose(
                content = {
                    AwaraStyleProvider(style = style, darkTheme = true, reducedMotion = false) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AwaraStatTiles(
                                items =
                                    listOf(
                                        AwaraStatTileItem("关注", count = null, onClick = { clicked = "following" }),
                                        AwaraStatTileItem("粉丝", count = 0, onClick = { clicked = "follower" }),
                                        AwaraStatTileItem(
                                            label = "好友",
                                            count = 8,
                                            badgeCount = 120,
                                            badgeAccessibilityLabel = "120 条待处理好友请求",
                                            onClick = { clicked = "friends" },
                                        ),
                                    )
                            )
                            AwaraProfileRow(
                                title = "正在恢复登录…",
                                avatarModel = null,
                                avatarDisplayName = null,
                                loading = true,
                                onClick = null,
                            )
                        }
                    }
                },
            ) { screen ->
                assertNull("$style 未加载计数不应把破折号读进合并语义", screen.findText("—"))
                assertNotNull("$style 明确返回的 0 应正常显示", screen.findText("0"))
                assertNotNull(
                    "$style 好友请求数超过 99 时应通过语义暴露完整数字",
                    screen.findContentDescription("120 条待处理好友请求"),
                )
                assertNotNull("$style 好友请求数超过 99 时视觉文本应渲染为 99+", screen.findUnmergedText("99+"))
                val recoveringNode = requireNotNull(screen.findText("正在恢复登录…"))
                assertTrue(
                    "$style 恢复中资料行不可点击",
                    SemanticsActions.OnClick !in recoveringNode.config,
                )

                screen.clickText("好友")
                screen.settle()
                assertEquals("friends", clicked)
            }
        }
    }

    @Test
    fun componentGalleryExposesLargeTitleTopBarShowcase() {
        runOverlayCompose(
            content = {
                ComponentGalleryPage(
                    style = AwaraStyle.Material3,
                    onBack = {},
                    initialDarkTheme = false,
                    initialReducedMotion = false,
                )
            },
        ) { screen ->
            repeat(3) {
                if (screen.findText("大标题顶栏与账号控件") != null) return@repeat
                val finger = screen.press(400f, 1300f)
                finger.moveTo(400f, 350f, steps = 10)
                finger.hold(60)
                finger.lift()
                screen.settle()
            }
            assertNotNull("组件展示页应能看到大标题顶栏分节", screen.findText("大标题顶栏与账号控件"))
            assertNotNull("大标题顶栏预览应提供收拢快捷验证按钮", screen.findText("收成小标题"))
        }
    }
}
