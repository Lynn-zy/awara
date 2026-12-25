package me.rerere.awara.ui.component.awara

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
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.page.lab.ComponentGalleryPage
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 验证大标题滚动收拢顶栏与配套账号控件的曲线、防点击穿透、横屏 insets、语义互斥与双风格渲染。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraLargeTitleTopBarTest {
    @Test
    fun computeLargeTitleProgressNeverOverlapsTitlesAndRaisesBackdropBeforeCollapsedTitle() {
        val unmeasured = computeLargeTitleProgress(scrollOffsetPx = 50f, largeTitleHeightPx = 0f)
        assertEquals(0f, unmeasured.barAlpha, 0.001f)
        assertEquals(0f, unmeasured.collapsedTitleAlpha, 0.001f)
        assertEquals(1f, unmeasured.largeTitleAlpha, 0.001f)

        val negative = computeLargeTitleProgress(scrollOffsetPx = -20f, largeTitleHeightPx = 100f)
        assertEquals(0f, negative.barAlpha, 0.001f)
        assertEquals(0f, negative.collapsedTitleAlpha, 0.001f)
        assertEquals(1f, negative.largeTitleAlpha, 0.001f)

        // 全程采样：大标题与小标题绝不同时可见，且小标题开始淡入时顶栏底板已高不透明度遮严上卷内容
        for (scroll in 0..120) {
            val progress = computeLargeTitleProgress(scroll.toFloat(), 100f)
            assertFalseWithMessage(
                "scroll=$scroll 时大标题与小标题不应同时可见：$progress",
                progress.largeTitleAlpha > 0f && progress.collapsedTitleAlpha > 0f,
            )
            if (progress.collapsedTitleAlpha > 0f) {
                assertTrue(
                    "scroll=$scroll 时小标题出现但顶栏底板过淡（barAlpha=${progress.barAlpha}）",
                    progress.barAlpha >= 0.75f,
                )
            }
        }

        val mid = computeLargeTitleProgress(scrollOffsetPx = 58f, largeTitleHeightPx = 100f)
        assertEquals(1f, mid.barAlpha, 0.001f)
        assertEquals(0f, mid.largeTitleAlpha, 0.001f)
        assertTrue(mid.collapsedTitleAlpha in 0.15f..0.3f)

        val collapsed = computeLargeTitleProgress(scrollOffsetPx = 100f, largeTitleHeightPx = 100f)
        assertEquals(1f, collapsed.barAlpha, 0.001f)
        assertEquals(1f, collapsed.collapsedTitleAlpha, 0.001f)
        assertEquals(0f, collapsed.largeTitleAlpha, 0.001f)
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

                // 从收拢态顶栏向下拖动，应能把列表拉回顶部并重新展开大标题
                val scrollBeforePullBack = scroll.value
                val pullBack = screen.press(300f, 48f)
                pullBack.moveTo(300f, 620f, steps = 14)
                pullBack.hold(80)
                pullBack.lift()
                screen.settle()
                assertTrue(
                    "$style 从收拢顶栏往下拖动应带动列表回滚（before=$scrollBeforePullBack, after=${scroll.value}）",
                    scroll.value < scrollBeforePullBack,
                )
                assertEquals("$style 拉回顶部后应完全恢复展开", 0, scroll.value)
                assertNotNull(
                    "$style 拉回顶部后大标题重新接管语义",
                    screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading),
                )
            }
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
                                        AwaraStatTileItem("关注中", count = null, onClick = { clicked = "following" }),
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

    private fun assertFalseWithMessage(message: String, condition: Boolean) {
        assertTrue(message, !condition)
    }
}
