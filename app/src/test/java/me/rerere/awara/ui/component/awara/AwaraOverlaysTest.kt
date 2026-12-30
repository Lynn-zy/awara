package me.rerere.awara.ui.component.awara

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import java.io.File
import me.rerere.awara.ui.page.lab.ComponentGalleryPage
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.RecordingHaptics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraOverlaysTest {

    @Composable
    private fun Styled(
        darkTheme: Boolean = true,
        reducedMotion: Boolean = false,
        style: AwaraStyle = AwaraStyle.Material3,
        content: @Composable () -> Unit,
    ) {
        AwaraStyleProvider(
            style = style,
            darkTheme = darkTheme,
            reducedMotion = reducedMotion,
            content = content,
        )
    }

    @Test
    fun bottomSheetTracksFingerTitleTapSafeAndDismissesOrSnapsBack() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            var visible by mutableStateOf(true)
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        AwaraBottomSheet(
                            visible = visible,
                            onDismissRequest = { visible = false },
                            title = "筛选抽屉",
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                repeat(6) { index ->
                                    AwaraText("抽屉选项 $index", modifier = Modifier.height(56.dp))
                                }
                            }
                        }
                    }
                }
            ) { screen ->
                val titleBounds = requireNotNull(screen.findUnmergedText("筛选抽屉")).boundsInRoot
                val restTop = titleBounds.top

                // 轻点抽屉标题中部不应误触发关闭
                screen.tap(titleBounds.center.x, titleBounds.center.y)
                assertTrue("$style 点按标题中部不应误关抽屉", visible)

                // 1. 慢拖一小段后停住松手：应跟手移动并弹回原位，不关闭
                var midTop = restTop
                val shortDrag = screen.press(400f, restTop + 20f)
                shortDrag.moveTo(400f, restTop + 140f, steps = 8) {
                    midTop = requireNotNull(screen.findUnmergedText("筛选抽屉")).boundsInRoot.top
                }
                assertTrue("$style 拖动时抽屉应跟手向下移动（rest=$restTop, mid=$midTop）", midTop > restTop + 60f)
                shortDrag.hold(120)
                shortDrag.lift()
                screen.settle()
                assertTrue("$style 慢拖未过阈值应弹回保持打开", visible)
                val snappedTop = requireNotNull(screen.findUnmergedText("筛选抽屉")).boundsInRoot.top
                assertEquals("$style 弹回后应回到初始位置", restTop, snappedTop, 4f)

                // 2. 拖过一半后慢放：应按位置关闭
                val farDrag = screen.press(400f, restTop + 20f)
                farDrag.moveTo(400f, restTop + 620f, steps = 12)
                farDrag.hold(120)
                farDrag.lift()
                screen.settle()
                assertFalse("$style 拖过阈值后松手应关闭抽屉", visible)
                assertEquals("$style 关闭动画结束后应卸载抽屉窗口", 0, screen.activeDialogCount())
            }
        }
    }

    @Test
    fun bottomSheetTinyDistanceQuickFlickDismisses() {
        var visible by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = visible,
                        onDismissRequest = { visible = false },
                        title = "轻甩测试抽屉",
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            repeat(8) { index ->
                                AwaraText("项目 $index", modifier = Modifier.height(64.dp))
                            }
                        }
                    }
                }
            }
        ) { screen ->
            val restTop = requireNotNull(screen.findUnmergedText("轻甩测试抽屉")).boundsInRoot.top
            val flick = screen.press(400f, restTop + 20f)
            flick.moveTo(400f, restTop + 84f, steps = 2, stepMillis = 12)
            flick.lift(advanceMillis = 8)
            screen.settle()
            assertFalse("小距离快速轻甩应立即触发关闭", visible)
            assertEquals(0, screen.activeDialogCount())
        }
    }

    @Test
    fun fullScreenSheetTinyDistanceQuickFlickAndNestedScrollDismiss() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            var visible by mutableStateOf(true)
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        AwaraFullScreenSheet(
                            visible = visible,
                            onDismissRequest = { visible = false },
                            title = "下载命名格式",
                            confirmLabel = "保存",
                            onConfirm = {},
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                repeat(20) { index ->
                                    AwaraText("表单行 $index", modifier = Modifier.height(72.dp))
                                }
                            }
                        }
                    }
                }
            ) { screen ->
                val bodyNode = requireNotNull(screen.findUnmergedText("表单行 0"))
                val startY = bodyNode.boundsInRoot.center.y
                val flick = screen.press(400f, startY)
                flick.moveTo(400f, startY + 76f, steps = 2, stepMillis = 12)
                flick.lift(advanceMillis = 8)
                screen.settle()
                assertFalse("$style 全屏表单在列表顶部小距离快甩应关闭", visible)
                assertEquals(0, screen.activeDialogCount())
            }
        }
    }

    @Test
    fun scrollingBackToTopInsideLongFormDoesNotDismissSheet() {
        var visible by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled {
                    AwaraFullScreenSheet(
                        visible = visible,
                        onDismissRequest = { visible = false },
                        title = "长表单回顶测试",
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            repeat(24) { index ->
                                AwaraText("滚动条目 $index", modifier = Modifier.height(80.dp))
                            }
                        }
                    }
                }
            }
        ) { screen ->
            // 先往下滚动一段（离开顶部约 150px）
            val downScroll = screen.press(400f, 1100f)
            downScroll.moveTo(400f, 920f, steps = 6)
            downScroll.hold(100)
            downScroll.lift()
            screen.settle()

            // 再快速向下滑动超过回顶距离（300px），回顶溢出位移不应把表单甩关
            val backToTopFlick = screen.press(400f, 700f)
            backToTopFlick.moveTo(400f, 1020f, steps = 4, stepMillis = 12)
            backToTopFlick.lift(advanceMillis = 8)
            screen.settle()
            assertTrue("从非顶部快速滚回顶部时不应误关全屏表单", visible)
            assertEquals(1, screen.activeDialogCount())
        }
    }

    @Test
    fun bottomSheetDragPastHalfThenShortFlickUpCancelsDismiss() {
        var visible by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = visible,
                        onDismissRequest = { visible = false },
                        title = "反甩取消抽屉",
                    ) {
                        Box(Modifier.fillMaxWidth().height(420.dp)) {
                            AwaraText("内容")
                        }
                    }
                }
            }
        ) { screen ->
            val restTop = requireNotNull(screen.findUnmergedText("反甩取消抽屉")).boundsInRoot.top
            val sheetHeight = OverlayTestScreen.SCREEN_HEIGHT_PX - restTop
            val finger = screen.press(400f, restTop + 20f)
            // 先向下快速拖过 60%，再在 100ms 窗内短距向上反甩（松手时位移仍 > 45%）
            finger.moveTo(400f, restTop + sheetHeight * 0.65f, steps = 4, stepMillis = 14)
            finger.moveTo(400f, restTop + sheetHeight * 0.52f, steps = 2, stepMillis = 12)
            val topBeforeLift = requireNotNull(screen.findUnmergedText("反甩取消抽屉")).boundsInRoot.top
            assertTrue(
                "松手瞬间位移应仍超过 45% 以真正验证向上反甩速度取消关闭（offset=${topBeforeLift - restTop}, 45%=${sheetHeight * 0.45f}）",
                topBeforeLift - restTop > sheetHeight * 0.45f,
            )
            finger.lift(advanceMillis = 8)
            screen.settle()
            assertTrue("位移超半后快速往上甩应靠向上速度取消关闭并弹回", visible)
            val settledTop = requireNotNull(screen.findUnmergedText("反甩取消抽屉")).boundsInRoot.top
            assertEquals(restTop, settledTop, 4f)
        }
    }

    @Test
    fun bottomSheetFastDragBriefPauseAndTouchCancelDoNotDismiss() {
        var visible by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = visible,
                        onDismissRequest = { visible = false },
                        title = "停顿与取消测试",
                    ) {
                        Box(Modifier.fillMaxWidth().height(460.dp)) {
                            AwaraText("抽屉主体")
                        }
                    }
                }
            }
        ) { screen ->
            val restTop = requireNotNull(screen.findUnmergedText("停顿与取消测试")).boundsInRoot.top

            // 快速下滑约 160px（未过半），真实停顿 55~90ms（> 45ms 且 < 100ms）后松手应弹回而非误关
            val pauseDrag = screen.press(400f, restTop + 20f)
            pauseDrag.moveTo(400f, restTop + 180f, steps = 2, stepMillis = 12)
            val pauseStartMs = screen.uptimeMillis()
            pauseDrag.hold(55)
            val pauseElapsedMs = screen.uptimeMillis() - pauseStartMs
            assertTrue(
                "实际停顿时间应处于 46..95ms 区间以真正验证 45ms 门槛（actual=${pauseElapsedMs}ms）",
                pauseElapsedMs in 46L..95L,
            )
            pauseDrag.lift()
            screen.settle()
            assertTrue("快速下滑后短暂停稳再松手不应误关抽屉", visible)

            // 拖过一半后收到系统 ACTION_CANCEL 应弹回原位且不触发关闭
            val cancelDrag = screen.press(400f, restTop + 20f)
            cancelDrag.moveTo(400f, restTop + 620f, steps = 8)
            cancelDrag.cancel()
            screen.settle()
            assertTrue("拖动被系统 ACTION_CANCEL 打断时应弹回不关闭", visible)
            val settledTop = requireNotNull(screen.findUnmergedText("停顿与取消测试")).boundsInRoot.top
            assertEquals(restTop, settledTop, 4f)
        }
    }

    @Test
    fun bottomSheetAndFullScreenSheetMidOpenInterruptionDoesNotJump() {
        // 1. 底部抽屉中途打断与连续 5 次快速开关
        var sheetVisible by mutableStateOf(false)
        runOverlayCompose(
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = sheetVisible,
                        onDismissRequest = { sheetVisible = false },
                        title = "中途打断抽屉",
                    ) {
                        Box(Modifier.fillMaxWidth().height(400.dp)) { AwaraText("抽屉内容") }
                    }
                }
            }
        ) { screen ->
            sheetVisible = true
            screen.settle()
            val fullyOpenTop = requireNotNull(screen.findUnmergedText("中途打断抽屉")).boundsInRoot.top
            sheetVisible = false
            screen.settle()

            sheetVisible = true
            screen.frames(5)
            val midTop = requireNotNull(screen.findUnmergedText("中途打断抽屉")).boundsInRoot.top
            assertTrue("第 5 帧应处于上升中途", midTop > fullyOpenTop + 150f)

            screen.pressBack()
            assertFalse(sheetVisible)
            var minTopAfterBack = Float.MAX_VALUE
            repeat(8) {
                screen.frames(1)
                screen.findUnmergedText("中途打断抽屉")?.boundsInRoot?.top?.let { top ->
                    if (top < minTopAfterBack) minTopAfterBack = top
                }
            }
            assertTrue("抽屉中途关闭不应跳到完全展开位置", minTopAfterBack > fullyOpenTop + 100f)
            screen.settle()
            assertEquals(0, screen.activeDialogCount())

            repeat(5) { step ->
                sheetVisible = step % 2 == 0
                screen.frames(2)
            }
            screen.settle()
            assertTrue(sheetVisible)
            assertNotNull(screen.findText("中途打断抽屉"))
        }

        // 2. 全屏表单中途打断
        var formVisible by mutableStateOf(false)
        runOverlayCompose(
            content = {
                Styled {
                    AwaraFullScreenSheet(
                        visible = formVisible,
                        onDismissRequest = { formVisible = false },
                        title = "中途打断全屏表单",
                    ) {
                        Box(Modifier.fillMaxWidth().height(400.dp)) { AwaraText("表单内容") }
                    }
                }
            }
        ) { screen ->
            formVisible = true
            screen.settle()
            val fullyOpenTop = requireNotNull(screen.findUnmergedText("中途打断全屏表单")).boundsInRoot.top
            formVisible = false
            screen.settle()

            formVisible = true
            screen.frames(4)
            val midTop = requireNotNull(screen.findUnmergedText("中途打断全屏表单")).boundsInRoot.top
            assertTrue("全屏表单第 4 帧应处于上升中途", midTop > fullyOpenTop + 200f)

            screen.pressBack()
            assertFalse(formVisible)
            var minTopAfterBack = Float.MAX_VALUE
            repeat(8) {
                screen.frames(1)
                screen.findUnmergedText("中途打断全屏表单")?.boundsInRoot?.top?.let { top ->
                    if (top < minTopAfterBack) minTopAfterBack = top
                }
            }
            assertTrue("全屏表单中途关闭不应跳到完全展开位置", minTopAfterBack > fullyOpenTop + 100f)
            screen.settle()
            assertEquals(0, screen.activeDialogCount())
        }
    }

    @Test
    fun backPressClosesOnlyTopmostOverlayLayerAtATime() {
        var sheetVisible by mutableStateOf(true)
        var dialogVisible by mutableStateOf(true)
        var searchOpen by mutableStateOf(true)

        runOverlayCompose(
            content = {
                Styled {
                    rememberPageBack(
                        leave = {},
                        closeSearch = if (searchOpen) ({ searchOpen = false }) else null,
                    )
                    Box(Modifier.fillMaxSize()) { AwaraText("底层页面") }
                    AwaraBottomSheet(
                        visible = sheetVisible,
                        onDismissRequest = { sheetVisible = false },
                        title = "下层抽屉",
                    ) {
                        AwaraText("抽屉里的内容", modifier = Modifier.padding(16.dp))
                        AwaraAlertDialog(
                            visible = dialogVisible,
                            onDismissRequest = { dialogVisible = false },
                            title = "最上层弹窗",
                            actions = listOf(AwaraDialogAction("取消", { dialogVisible = false })),
                        )
                    }
                }
            }
        ) { screen ->
            assertEquals("初始应有抽屉与弹窗两层窗口", 2, screen.activeDialogCount())

            screen.pressBack()
            screen.settle()
            assertFalse("第 1 次返回应关闭最上层弹窗", dialogVisible)
            assertTrue("第 1 次返回后抽屉应保持打开", sheetVisible)
            assertTrue("第 1 次返回不应关闭底层页面内状态", searchOpen)
            assertEquals(1, screen.activeDialogCount())

            screen.pressBack()
            screen.settle()
            assertFalse("第 2 次返回应关闭底部抽屉", sheetVisible)
            assertTrue("第 2 次返回仍不应关闭底层页面内状态", searchOpen)
            assertEquals(0, screen.activeDialogCount())

            screen.pressBack()
            screen.settle()
            assertFalse("第 3 次返回应交由底层页面关闭搜索状态", searchOpen)
        }
    }

    @Test
    fun rapidDoubleBackWhileDialogExitingClosesUnderlyingSheet() {
        var sheetVisible by mutableStateOf(true)
        var dialogVisible by mutableStateOf(true)

        runOverlayCompose(
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = sheetVisible,
                        onDismissRequest = { sheetVisible = false },
                        title = "底层抽屉",
                    ) {
                        AwaraText("抽屉内容", modifier = Modifier.padding(16.dp))
                        AwaraAlertDialog(
                            visible = dialogVisible,
                            onDismissRequest = { dialogVisible = false },
                            title = "顶层弹窗",
                            actions = listOf(AwaraDialogAction("取消", { dialogVisible = false })),
                        )
                    }
                }
            }
        ) { screen ->
            // 第 1 次返回开始关闭顶层弹窗，仅过 1 帧（弹窗仍在退场动画期间）立刻再按一次返回
            screen.pressBack()
            screen.frames(1)
            assertFalse("第 1 次返回应立即将顶层弹窗置为关闭", dialogVisible)
            assertTrue("此时底层抽屉仍打开", sheetVisible)

            screen.pressBack()
            screen.settle()
            assertFalse("退场期间连按第 2 次返回不应被退场窗口吞掉，应直接关闭下层抽屉", sheetVisible)
            assertEquals(0, screen.activeDialogCount())
        }
    }

    @Test
    fun fullScreenSheetNestedDialogBackPreservesFormInput() {
        var formVisible by mutableStateOf(true)
        var discardDialogVisible by mutableStateOf(true)
        var draft by mutableStateOf("Iwara - {title} [{id}]")

        runOverlayCompose(
            content = {
                Styled {
                    AwaraFullScreenSheet(
                        visible = formVisible,
                        onDismissRequest = { formVisible = false },
                        title = "编辑命名格式",
                        confirmLabel = "保存",
                        onConfirm = {},
                    ) {
                        AwaraTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            label = "模板",
                            modifier = Modifier.padding(16.dp),
                        )
                        AwaraAlertDialog(
                            visible = discardDialogVisible,
                            onDismissRequest = { discardDialogVisible = false },
                            title = "放弃修改？",
                            actions = listOf(AwaraDialogAction("继续编辑", { discardDialogVisible = false })),
                        )
                    }
                }
            }
        ) { screen ->
            assertEquals(2, screen.activeDialogCount())
            screen.pressBack()
            screen.settle()
            assertFalse("第 1 次返回应只关放弃确认弹窗", discardDialogVisible)
            assertTrue("全屏表单应保持打开", formVisible)
            assertNotNull("已输入内容应保留", screen.findText("Iwara - {title} [{id}]"))

            screen.pressBack()
            screen.settle()
            assertFalse("第 2 次返回应关闭全屏表单", formVisible)
            assertEquals(0, screen.activeDialogCount())
        }
    }

    @Test
    fun alertDialogBlocksCardTapHonorsDismissFlagsAndCapsWideScreenWidth() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            var visible by mutableStateOf(true)
            var dismissOnOutside by mutableStateOf(true)
            var dismissOnBack by mutableStateOf(true)

            // 在宽屏（1600px = 800dp）下验证最大宽度上限与卡片内部点击不穿透
            runOverlayCompose(
                screenWidthPx = 1600,
                content = {
                    Styled(style = style) {
                        AwaraAlertDialog(
                            visible = visible,
                            onDismissRequest = { visible = false },
                            title = "宽屏弹窗标题",
                            message = "这里是弹窗正文区域，点击卡片内部不应穿透关闭。",
                            dismissOnClickOutside = dismissOnOutside,
                            dismissOnBackPress = dismissOnBack,
                            actions = listOf(AwaraDialogAction("确定", { visible = false })),
                        )
                    }
                },
            ) { screen ->
                val titleBounds = requireNotNull(screen.findUnmergedText("宽屏弹窗标题")).boundsInRoot
                val maxAllowedWidthPx = (if (style == AwaraStyle.Material3) 312f else 286f) * screen.density()
                assertTrue(
                    "$style 宽屏下弹窗宽度应受最大宽度上限约束（titleWidth=${titleBounds.width}, max=$maxAllowedWidthPx）",
                    titleBounds.width <= maxAllowedWidthPx + 2f,
                )

                // 点按标题与正文区域不应穿透到遮罩关闭弹窗
                screen.tap(titleBounds.center.x, titleBounds.center.y)
                assertTrue("$style 点按弹窗标题不应穿透关闭", visible)
                val msgBounds = requireNotNull(screen.findUnmergedText("这里是弹窗正文区域，点击卡片内部不应穿透关闭。")).boundsInRoot
                screen.tap(msgBounds.center.x, msgBounds.center.y)
                assertTrue("$style 点按弹窗正文不应穿透关闭", visible)

                // 关闭 dismissOnClickOutside 与 dismissOnBackPress 时均不能关闭
                dismissOnOutside = false
                dismissOnBack = false
                screen.settle()
                screen.tap(40f, 40f)
                assertTrue("$style dismissOnClickOutside=false 时点遮罩不应关闭", visible)
                screen.pressBack()
                screen.settle()
                assertTrue("$style dismissOnBackPress=false 时按返回不应关闭", visible)

                // 重新打开 dismissOnClickOutside 后点击遮罩应关闭
                dismissOnOutside = true
                screen.settle()
                screen.tap(40f, 40f)
                assertFalse("$style 点击遮罩应关闭弹窗", visible)
            }
        }
    }

    @Test
    fun nonScrollableBottomSheetBlocksSurfaceTapCapsWideWidthAndExposesDismissSemantics() {
        var visible by mutableStateOf(true)
        runOverlayCompose(
            screenWidthPx = 1600,
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = visible,
                        onDismissRequest = { visible = false },
                        title = "宽屏非滚动抽屉",
                        scrollable = false,
                    ) {
                        Box(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                            AwaraText("顶部标签", modifier = Modifier.padding(16.dp))
                        }
                    }
                }
            },
        ) { screen ->
            val titleBounds = requireNotNull(screen.findUnmergedText("宽屏非滚动抽屉")).boundsInRoot
            val maxAllowedWidthPx = 640f * screen.density()
            assertTrue(
                "宽屏下底部抽屉宽度不应超过 640dp（titleRight-left=${titleBounds.width}, max=$maxAllowedWidthPx）",
                titleBounds.width <= maxAllowedWidthPx + 2f,
            )

            // 点按非滚动抽屉下半部空白区域不应穿透遮罩误关
            screen.tap(800f, titleBounds.bottom + 240f)
            assertTrue("点按 scrollable=false 抽屉内部空白不应穿透关闭", visible)

            // 通过标准无障碍 Dismiss 动作可关闭抽屉
            val dismissNode =
                requireNotNull(
                    screen.allNodes().firstOrNull { SemanticsActions.Dismiss in it.config }
                ) { "抽屉应暴露标准 Dismiss 无障碍语义动作" }
            dismissNode.config[SemanticsActions.Dismiss].action?.invoke()
            screen.settle()
            assertFalse("触发无障碍 Dismiss 应关闭抽屉", visible)
        }
    }

    @Test
    fun alertDialogShowsQuestionMediaPreviewRedTextDestructiveAndScrollsLongContent() {
        var dangerColor = Color.Unspecified
        var confirmed by mutableStateOf(false)

        runOverlayCompose(
            content = {
                Styled(darkTheme = true) {
                    dangerColor = Awara.colors.danger
                    AwaraAlertDialog(
                        visible = true,
                        onDismissRequest = {},
                        title = "删除这个视频？",
                        message =
                            List(30) { index ->
                                "说明段落 ${index + 1}：本地文件与断点数据都会被彻底移除，无法恢复。"
                            }.joinToString("\n\n"),
                        mediaPreview =
                            AwaraDialogMediaPreview(
                                title = "示例作品标题",
                                subtitle = "Source\u20031.2 GB",
                            ),
                        actions =
                            listOf(
                                AwaraDialogAction(
                                    label = "取消",
                                    role = AwaraDialogActionRole.Cancel,
                                    onClick = {},
                                ),
                                AwaraDialogAction(
                                    label = "删除",
                                    role = AwaraDialogActionRole.Destructive,
                                    onClick = { confirmed = true },
                                ),
                            ),
                    )
                }
            }
        ) { screen ->
            assertNotNull("应展示问句标题", screen.findText("删除这个视频？"))
            assertNotNull("应展示作品小封面标题", screen.findText("示例作品标题"))
            assertNotNull("应展示作品小封面副标题", screen.findText("Source\u20031.2 GB"))

            val destructiveLayout = screen.textLayout("删除")
            assertEquals("危险操作文字应使用危险红", dangerColor, destructiveLayout.layoutInput.style.color)

            val deleteButton =
                screen.allNodes().first { node ->
                    SemanticsActions.OnClick in node.config &&
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "删除" } == true
                }
            val minTouchPx = 48f * screen.density()
            assertTrue("弹窗按钮触控高度不小于 48dp", deleteButton.boundsInRoot.height >= minTouchPx - 1f)
            assertTrue(
                "超长正文下操作按钮仍应固定在屏幕可视区内",
                deleteButton.boundsInRoot.bottom <= OverlayTestScreen.SCREEN_HEIGHT_PX,
            )

            // 确认操作按钮只有单一可点节点，不会导致读屏重复聚焦
            val clickableDeleteNodes =
                screen.allNodes().filter { node ->
                    SemanticsActions.OnClick in node.config &&
                        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "删除" } == true
                }
            assertEquals(1, clickableDeleteNodes.size)

            // 实际在弹窗正文区向上滚动，确认中间内容真正在内部滚动而标题/按钮保持固定
            val titleTopBefore = requireNotNull(screen.findUnmergedText("删除这个视频？")).positionInRoot.y
            val previewTopBefore = requireNotNull(screen.findUnmergedText("示例作品标题")).positionInRoot.y
            val scroll = screen.press(400f, 1100f)
            scroll.moveTo(400f, 500f, steps = 10)
            scroll.hold(100)
            scroll.lift()
            screen.settle()
            val titleTopAfter = requireNotNull(screen.findUnmergedText("删除这个视频？")).positionInRoot.y
            val previewTopAfter = requireNotNull(screen.findUnmergedText("示例作品标题")).positionInRoot.y
            assertEquals("滚动正文时标题应保持固定", titleTopBefore, titleTopAfter, 2f)
            assertTrue(
                "弹窗内部正文应随手势向上滚动（before=$previewTopBefore, after=$previewTopAfter）",
                previewTopAfter < previewTopBefore - 100f,
            )

            screen.clickText("删除")
            screen.settle()
            assertTrue(confirmed)
        }
    }

    @Test
    fun alertDialogWithInputStaysAboveKeyboard() {
        var pageInput by mutableStateOf("12")
        runOverlayCompose(
            content = {
                Styled {
                    AwaraAlertDialog(
                        visible = true,
                        onDismissRequest = {},
                        title = "跳转到指定页",
                        message = "请输入 1 至 48 之间的页码。",
                        actions =
                            listOf(
                                AwaraDialogAction("取消", {}),
                                AwaraDialogAction("跳转", {}, preferred = true),
                            ),
                    ) {
                        AwaraTextField(
                            value = pageInput,
                            onValueChange = { pageInput = it },
                            label = "目标页码",
                        )
                    }
                }
            }
        ) { screen ->
            val imeHeight = 600
            val imeTop = OverlayTestScreen.SCREEN_HEIGHT_PX - imeHeight
            screen.focusInput("目标页码")
            screen.showKeyboard(visible = true, heightPx = imeHeight)

            val confirmBounds = requireNotNull(screen.findText("跳转")).boundsInRoot
            val inputBounds = requireNotNull(screen.findUnmergedText("目标页码")).boundsInRoot
            assertTrue(
                "弹窗操作按钮应位于软键盘上方（bottom=${confirmBounds.bottom}, imeTop=$imeTop）",
                confirmBounds.bottom <= imeTop + 2f,
            )
            assertTrue(
                "弹窗输入框应位于操作按钮与软键盘上方（bottom=${inputBounds.bottom}, btnTop=${confirmBounds.top}）",
                inputBounds.bottom <= confirmBounds.top + 4f && inputBounds.top >= 0f,
            )
        }
    }

    @Test
    fun bottomSheetKeepsFocusedInputAndFooterAboveKeyboard() {
        var tagQuery by mutableStateOf("")
        runOverlayCompose(
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = true,
                        onDismissRequest = {},
                        title = "带输入的抽屉",
                        footer = {
                            AwaraButton(
                                text = "确认筛选",
                                onClick = {},
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            repeat(8) { index ->
                                AwaraText("前置条目 $index", modifier = Modifier.height(64.dp))
                            }
                            AwaraTextField(
                                value = tagQuery,
                                onValueChange = { tagQuery = it },
                                label = "标签关键字",
                                placeholder = "输入关键字",
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val imeHeight = 600
            val imeTop = OverlayTestScreen.SCREEN_HEIGHT_PX - imeHeight
            screen.focusInput()
            screen.showKeyboard(visible = true, heightPx = imeHeight)

            val footerButton = requireNotNull(screen.findText("确认筛选")).boundsInRoot
            assertTrue(
                "底部确认按钮应位于软键盘上方（buttonBottom=${footerButton.bottom}, imeTop=$imeTop）",
                footerButton.bottom <= imeTop + 2f,
            )
            val inputField = requireNotNull(screen.findUnmergedText("标签关键字")).boundsInRoot
            assertTrue(
                "聚焦输入行应位于底部按钮与软键盘上方（inputBottom=${inputField.bottom}, footerTop=${footerButton.top}）",
                inputField.bottom <= footerButton.top + 4f && inputField.top >= 0f,
            )
        }
    }

    @Test
    fun fullScreenFormKeepsFooterAndFocusedFieldAboveKeyboard() {
        var bottomInput by mutableStateOf("")
        runOverlayCompose(
            content = {
                Styled {
                    AwaraFullScreenSheet(
                        visible = true,
                        onDismissRequest = {},
                        title = "编辑表单",
                        confirmLabel = "保存",
                        onConfirm = {},
                        footer = {
                            AwaraButton(
                                text = "底部提交",
                                onClick = {},
                                modifier = Modifier.fillMaxWidth(),
                            )
                        },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AwaraTextField(
                                value = bottomInput,
                                onValueChange = { bottomInput = it },
                                label = "顶部字段",
                            )
                            Spacer(Modifier.height(900.dp))
                            AwaraTextField(
                                value = bottomInput,
                                onValueChange = { bottomInput = it },
                                label = "底部目标字段",
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val imeHeight = 600
            val imeTop = OverlayTestScreen.SCREEN_HEIGHT_PX - imeHeight
            val scrollDrag = screen.press(400f, 1200f)
            scrollDrag.moveTo(400f, 300f, steps = 10)
            scrollDrag.hold(120)
            scrollDrag.lift()
            screen.settle()

            screen.focusInput(matchingText = "底部目标字段")
            screen.showKeyboard(visible = true, heightPx = imeHeight)

            val footerButton = requireNotNull(screen.findText("底部提交")).boundsInRoot
            val fieldNode = requireNotNull(screen.findUnmergedText("底部目标字段")).boundsInRoot
            assertTrue(
                "全屏表单底部按钮不被软键盘遮挡（bottom=${footerButton.bottom}, imeTop=$imeTop）",
                footerButton.bottom <= imeTop + 2f,
            )
            assertTrue(
                "软键盘弹出后底部聚焦字段应自动保持在底部按钮与键盘上方可见（top=${fieldNode.top}, bottom=${fieldNode.bottom}, footerTop=${footerButton.top}）",
                fieldNode.bottom <= footerButton.top + 4f && fieldNode.top >= 0f,
            )
        }
    }

    @Test
    fun dropdownMenuFlipsAboveAnchorNearBottomEdgeAndSupportsBothStyles() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            var expanded by mutableStateOf(true)
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                                AwaraButton(text = "底部锚点", onClick = { expanded = true })
                                AwaraDropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false },
                                ) {
                                    item(label = "顶部选项", selected = true, onClick = {})
                                    item(label = "底部选项", onClick = {})
                                }
                            }
                        }
                    }
                }
            ) { screen ->
                assertNotNull("$style 应正常渲染底部锚定菜单", screen.findText("顶部选项"))
                assertNotNull("$style 应正常渲染菜单第二项", screen.findText("底部选项"))
                val anchorTop = requireNotNull(screen.findText("底部锚点")).boundsInRoot.top
                val popupY = requireNotNull(screen.topPopupWindowY())
                assertTrue(
                    "$style 底部边缘锚点应向上翻转展开（popupY=$popupY, anchorTop=$anchorTop）",
                    popupY < anchorTop,
                )
            }
        }
    }

    @Test
    fun dropdownMenuLongListStaysWithinViewportAndEmptyMenuNeverLeaksPopup() {
        var expanded by mutableStateOf(true)
        var includeItems by mutableStateOf(false)
        runOverlayCompose(
            content = {
                Styled {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        Box(modifier = Modifier.align(Alignment.TopStart)) {
                            AwaraButton(text = "长菜单触发", onClick = { expanded = true })
                            AwaraDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false },
                                title = "超长选项列表",
                            ) {
                                if (includeItems) {
                                    repeat(24) { index ->
                                        item(label = "长菜单项 ${index + 1}", onClick = {})
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { screen ->
            // 展开但为空时不应残留挂载状态，收起后补入选项也不能凭空闪出 Popup
            assertNull("空菜单不应挂载 Popup", screen.topPopupWindowBounds())
            expanded = false
            screen.settle()
            includeItems = true
            screen.settle()
            assertNull("关闭状态下补入选项不应挂载 Popup", screen.topPopupWindowBounds())

            // 打开 24 项超长菜单：高度与边界必须严格留在视口安全区内，且支持内部滚动
            expanded = true
            screen.settle()
            val bounds = requireNotNull(screen.topPopupWindowBounds()) { "长菜单应正常弹出" }
            val marginPx = (16f * screen.density()).toInt()
            assertTrue(
                "长菜单上沿应保留安全边距（top=${bounds.top}, margin=$marginPx）",
                bounds.top >= marginPx - 1,
            )
            assertTrue(
                "长菜单底沿不应溢出屏幕安全区（bottom=${bounds.bottom}, max=${OverlayTestScreen.SCREEN_HEIGHT_PX - marginPx}）",
                bounds.bottom <= OverlayTestScreen.SCREEN_HEIGHT_PX - marginPx + 1,
            )
            val firstTopBefore = requireNotNull(screen.findUnmergedText("长菜单项 1")).boundsInRoot.top
            val scroll = screen.press(bounds.width / 2f, bounds.height * 0.7f)
            scroll.moveTo(bounds.width / 2f, bounds.height * 0.2f, steps = 10)
            scroll.hold(100)
            scroll.lift()
            screen.settle()
            val firstTopAfter = requireNotNull(screen.findUnmergedText("长菜单项 1")).boundsInRoot.top
            assertTrue(
                "超长菜单应在内部纵向滚动（before=$firstTopBefore, after=$firstTopAfter）",
                firstTopAfter < firstTopBefore - 80f,
            )
        }
    }

    @Test
    fun dropdownMenuSelectsItemIgnoresDisabledAndClosesOnBack() {
        var expanded by mutableStateOf(true)
        var selectedCount by mutableIntStateOf(0)
        var disabledClicked by mutableStateOf(false)

        runOverlayCompose(
            content = {
                Styled {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        Box(modifier = Modifier.align(Alignment.TopStart)) {
                            AwaraButton(text = "展开菜单", onClick = { expanded = true })
                            AwaraDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false },
                                title = "排序",
                            ) {
                                item(
                                    label = "按日期",
                                    selected = true,
                                    onClick = { selectedCount++ },
                                )
                                item(
                                    label = "暂不可用",
                                    enabled = false,
                                    onClick = { disabledClicked = true },
                                )
                                divider()
                                item(label = "删除", destructive = true, onClick = {})
                            }
                        }
                    }
                }
            }
        ) { screen ->
            assertNotNull(screen.findText("按日期"))
            assertNotNull(screen.findText("暂不可用"))
            val selectedItem = requireNotNull(screen.findText("按日期"))
            assertEquals(true, selectedItem.config.getOrNull(SemanticsProperties.Selected))

            val disabledItem = requireNotNull(screen.findText("暂不可用"))
            assertTrue(SemanticsProperties.Disabled in disabledItem.config)
            assertFalse(disabledClicked)

            screen.pressBack()
            screen.settle()
            assertFalse("按返回应关闭下拉菜单", expanded)

            expanded = true
            screen.settle()
            screen.clickText("按日期")
            screen.settle()
            assertEquals(1, selectedCount)
            assertFalse("点击菜单项后应关闭菜单", expanded)
        }
    }

    /** 按住一项滑到另一项再松手，选中的是松手时手指下面的那一项。 */
    @Test
    fun slidingAcrossTheMenuSelectsWhereTheFingerLifts() {
        for (style in AwaraStyle.entries) {
            var expanded by mutableStateOf(true)
            val chosen = mutableListOf<String>()
            val haptics = RecordingHaptics()
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                            Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                                AwaraDropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false },
                                ) {
                                    item("日期", selected = true, onClick = { chosen += "日期" })
                                    item("暂不可用", enabled = false, onClick = { chosen += "暂不可用" })
                                    item("趋势", onClick = { chosen += "趋势" })
                                }
                            }
                        }
                    }
                }
            ) { screen ->
                fun center(label: String) =
                    requireNotNull(screen.findText(label)).boundsInRoot.center
                // 弹出窗口只收到自己范围里的坐标
                fun press(label: String) = center(label).let { screen.press(it.x, it.y) }
                fun colorBeside(label: String): Int {
                    val row = requireNotNull(screen.findText(label)).boundsInRoot
                    return screen
                        .captureTopWindow()
                        .getPixel((row.right - 40f).toInt(), row.center.y.toInt())
                }

                screen.settle()
                val resting = colorBeside("趋势")
                val outside = press("日期")
                outside.moveTo(center("趋势").x, center("趋势").y)
                outside.hold(100)
                assertTrue("$style 滑到的那一项有底色", colorBeside("趋势") != resting)
                outside.moveTo(center("趋势").x, center("趋势").y + 400f)
                outside.lift()
                screen.settle()
                assertEquals("$style 滑出菜单松手不选", emptyList<String>(), chosen)
                assertTrue("$style 菜单还开着", expanded)
                assertEquals("$style 底色褪掉", resting, colorBeside("趋势"))

                val onDisabled = press("日期")
                onDisabled.moveTo(center("暂不可用").x, center("暂不可用").y)
                onDisabled.lift()
                screen.settle()
                assertEquals("$style 不可用的滑上去也不选", emptyList<String>(), chosen)

                // 挪过触摸阈值，仍在同一项里
                val nudged = press("日期")
                nudged.moveTo(center("日期").x, center("日期").y + 44f)
                nudged.lift()
                screen.settle()
                assertEquals("$style 在同一项里挪了一下也选中", listOf("日期"), chosen)
                haptics.vibrations.clear()
                chosen.clear()
                expanded = true
                screen.settle()

                val finger = press("日期")
                finger.moveTo(center("趋势").x, center("趋势").y)
                finger.lift()
                screen.settle()
                assertEquals("$style 选中松手时的那一项", listOf("趋势"), chosen)
                assertEquals(
                    "$style 滑到另一项上震一下，松手不再震",
                    listOf(HapticFeedbackType.SegmentTick),
                    haptics.vibrations,
                )
                assertFalse("$style 选完就收起", expanded)
            }
        }
    }

    /** 取消勾选时底色直接褪掉，途中不能比抽屉的底色还暗。 */
    @Test
    fun deselectingAChoiceFadesStraightToTheSheet() {
        var selected by mutableStateOf(true)
        runOverlayCompose(
            content = {
                Styled(darkTheme = true) {
                    Box(Modifier.fillMaxSize().background(Awara.colors.elevated)) {
                        AwaraSheetChoiceList(
                            items =
                                listOf(AwaraSheetChoiceItem(key = "舞蹈", title = "舞蹈", selected = selected)),
                            onItemClick = {},
                        )
                    }
                }
            }
        ) { screen ->
            val row = requireNotNull(screen.findText("舞蹈")).boundsInRoot.center
            fun brightness() =
                screen.captureBitmap().getPixel(row.x.toInt(), row.y.toInt()).let {
                    AndroidColor.red(it) + AndroidColor.green(it) + AndroidColor.blue(it)
                }
            selected = false
            val fading = (0 until 40).map { screen.frames(1).let { brightness() } }
            assertTrue("底色有一段褪去的过程：$fading", fading.toSet().size > 4)
            assertTrue("褪到最后是最暗的：$fading", fading.min() >= fading.last() - 2)
        }
    }

    /** 长菜单上滑动是在滚动，不能顺手选中一项。 */
    @Test
    fun slidingOnALongMenuScrollsIt() {
        var expanded by mutableStateOf(true)
        val chosen = mutableListOf<Int>()
        runOverlayCompose(
            content = {
                Styled {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                        AwaraDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                        ) {
                            repeat(40) { item("第 $it 项", onClick = { chosen += it }) }
                        }
                    }
                }
            }
        ) { screen ->
            screen.settle()
            fun top(label: String) = requireNotNull(screen.findText(label)).positionInRoot.y
            val before = top("第 5 项")
            val start = requireNotNull(screen.findText("第 5 项")).boundsInRoot.center
            val finger = screen.press(start.x, start.y)
            finger.moveTo(start.x, start.y - 250f)
            finger.hold(200)
            finger.lift()
            screen.settle()
            assertTrue("列表往上滚", top("第 5 项") < before - 150f)
            assertEquals(emptyList<Int>(), chosen)
            assertTrue(expanded)
        }
    }

    @Test
    fun snackbarRendersAboveBottomBarPaginationBarImeAndExtraBar() {
        lateinit var snackbarState: AwaraSnackbarState
        var actionTriggered by mutableStateOf(false)

        runOverlayCompose(
            content = {
                Styled {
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
                        },
                        snackbarHost = {
                            AwaraSnackbarHost(state = snackbarState, extraBottomPadding = 56.dp)
                        },
                    ) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        ) { screen ->
            snackbarState.show(
                message = "已删除作品",
                actionLabel = "撤销",
                onAction = { actionTriggered = true },
                persistent = true,
            )
            screen.settle()

            val snackbarNode = requireNotNull(screen.findText("已删除作品"))
            val paginationNode = requireNotNull(screen.findContentDescription("第 2 页，共 48 页，点按跳页"))
            val bottomTabNode = requireNotNull(screen.findText("发现"))

            assertEquals(
                LiveRegionMode.Polite,
                snackbarNode.config.getOrNull(SemanticsProperties.LiveRegion),
            )
            assertTrue(SemanticsActions.Dismiss in snackbarNode.config)
            assertTrue(
                "Snackbar 应位于悬浮页码条之上",
                snackbarNode.boundsInRoot.bottom < paginationNode.boundsInRoot.top,
            )
            assertTrue(
                "悬浮页码条应位于底部导航之上",
                paginationNode.boundsInRoot.bottom < bottomTabNode.boundsInRoot.top,
            )

            // 弹出软键盘后 Snackbar 上移到键盘 + extraBottomPadding（如贴键盘输入栏）上方
            val imeHeight = 600
            val extraPx = 56f * screen.density()
            val expectedMaxBottom = OverlayTestScreen.SCREEN_HEIGHT_PX - imeHeight - extraPx
            screen.showKeyboard(visible = true, heightPx = imeHeight)
            val raisedBottom = requireNotNull(screen.findText("已删除作品")).boundsInRoot.bottom
            assertTrue(
                "软键盘弹出时 Snackbar 应保留 extraBottomPadding 避让（bottom=$raisedBottom, expectedMax=$expectedMaxBottom）",
                raisedBottom <= expectedMaxBottom + 2f,
            )
            screen.showKeyboard(visible = false)

            // 点击唯一操作按钮触发回调并收起
            screen.clickText("撤销")
            screen.settle()
            assertTrue(actionTriggered)
            assertNull(screen.findText("已删除作品"))
        }
    }

    @Test
    fun snackbarStaysAsLongAsItsContentNeedsInBothStyles() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            lateinit var snackbarState: AwaraSnackbarState
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        snackbarState = rememberAwaraSnackbarState()
                        AwaraPage(snackbarHost = { AwaraSnackbarHost(snackbarState) }) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            ) { screen ->
                fun assertStays(content: String, stayMillis: Long, show: AwaraSnackbarState.() -> Unit) {
                    val shownAt = screen.uptimeMillis()
                    snackbarState.show()
                    screen.settle()
                    // settle 本身也会走掉一段时间，从弹出那一刻算起
                    screen.advanceTime(shownAt + stayMillis - 100 - screen.uptimeMillis())
                    assertNotNull("$style $content 不到 $stayMillis 毫秒就收起了", snackbarState.current)
                    screen.advanceTime(200)
                    assertNull("$style $content 过了 $stayMillis 毫秒还没收起", snackbarState.current)
                    screen.settle()
                }

                val twoLines = "扫描完成，新增 12 个视频，另有 3 个文件的名字对不上命名格式，没有导入"
                assertStays("一行文字", 3_000) { show("链接已复制") }
                assertStays("两行文字", 3_800) { show(twoLines) }
                assertStays("一行带按钮", 4_400) { show("已删除", actionLabel = "撤销", onAction = {}) }
                assertStays("两行带按钮", 4_400) { show(twoLines, actionLabel = "查看", onAction = {}) }
                // 只给文字不给回调时按钮不显示，按没有按钮算
                assertStays("缺回调的按钮", 3_000) { show("链接已复制", actionLabel = "查看") }

                snackbarState.show("常驻提示", persistent = true)
                screen.settle()
                screen.advanceTime(10_000)
                assertNotNull("$style 常驻提示不应自动收起", snackbarState.current)
            }
        }
    }

    /** 保存一批图片时，进度在同一条提示里换。用户滑走以后，不会因为进度变了又冒出来 */
    @Test
    fun snackbarTextIsUpdatedInPlace() {
        lateinit var snackbar: AwaraSnackbarState
        runOverlayCompose(
            content = {
                Styled(style = AwaraStyle.Material3) {
                    snackbar = rememberAwaraSnackbarState()
                    AwaraPage(snackbarHost = { AwaraSnackbarHost(snackbar) }) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        ) { screen ->
            val id = snackbar.show("第 1 张", persistent = true)
            screen.settle()
            val place = requireNotNull(screen.findText("第 1 张")).boundsInRoot
            snackbar.update(id, "第 2 张")
            screen.frames(1)
            assertNull(screen.findText("第 1 张"))
            assertEquals("原地换，不重新弹", place, requireNotNull(screen.findText("第 2 张")).boundsInRoot)
            snackbar.dismiss()
            snackbar.update(id, "第 3 张")
            screen.settle()
            assertNull(screen.findText("第 3 张"))
            snackbar.show("已保存")
            snackbar.update(id, "第 4 张")
            screen.settle()
            assertNotNull(screen.findText("已保存"))
        }
    }

    @Test
    fun holdingSnackbarPausesTimerUntilReleasedInBothStyles() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            lateinit var snackbarState: AwaraSnackbarState
            var undoCount = 0
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        snackbarState = rememberAwaraSnackbarState()
                        AwaraPage(snackbarHost = { AwaraSnackbarHost(snackbarState) }) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            ) { screen ->
                snackbarState.show("链接已复制")
                screen.settle()
                val center = requireNotNull(screen.findText("链接已复制")).boundsInRoot.center
                val finger = screen.press(center.x, center.y)
                screen.advanceTime(3_500)
                assertNotNull("$style 原地按住时不应收起", snackbarState.current)
                finger.moveTo(center.x + 40f, center.y, steps = 3, stepMillis = 12)
                screen.advanceTime(3_500)
                assertNotNull("$style 按住横移时不应收起", snackbarState.current)

                val releasedAt = screen.uptimeMillis()
                finger.lift(advanceMillis = 8)
                screen.settle()
                screen.advanceTime(releasedAt + 2_900 - screen.uptimeMillis())
                assertNotNull("$style 松手后应重新计满 3 秒", snackbarState.current)
                screen.advanceTime(300)
                assertNull("$style 松手计满 3 秒后应收起", snackbarState.current)
                screen.settle()

                snackbarState.show("已删除", actionLabel = "撤销", onAction = { undoCount++ })
                screen.settle()
                val button = requireNotNull(screen.findText("撤销")).boundsInRoot.center
                val buttonFinger = screen.press(button.x, button.y)
                screen.advanceTime(5_000)
                assertNotNull("$style 按住按钮时不应收起", snackbarState.current)
                buttonFinger.lift(advanceMillis = 8)
                screen.settle()
                assertEquals("$style 按住按钮再松手应触发操作", 1, undoCount)
            }
        }
    }

    @Test
    fun snackbarSwipeDownAndReplaceWorkInBothStyles() {
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            lateinit var snackbarState: AwaraSnackbarState
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        snackbarState = rememberAwaraSnackbarState()
                        AwaraPage(snackbarHost = { AwaraSnackbarHost(snackbarState) }) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            ) { screen ->
                // 新提示替换旧提示并支持向下拖动关闭
                snackbarState.show("第一条提示", persistent = true)
                screen.settle()
                snackbarState.show("第二条提示", persistent = true)
                screen.settle()
                assertNull(screen.findText("第一条提示"))
                val snackBounds = requireNotNull(screen.findText("第二条提示")).boundsInRoot

                val swipe = screen.press(snackBounds.center.x, snackBounds.center.y)
                swipe.moveTo(snackBounds.center.x, snackBounds.center.y + 120f, steps = 3, stepMillis = 12)
                swipe.lift(advanceMillis = 8)
                screen.settle()
                assertNull("$style 向下滑动应关闭 Snackbar", snackbarState.current)
                assertNull(screen.findText("第二条提示"))
            }
        }
    }

    @Test
    fun reducedMotionKeepsBottomSheetPositionStableWhileFading() {
        var visible by mutableStateOf(false)
        runOverlayCompose(
            content = {
                Styled(reducedMotion = true) {
                    AwaraBottomSheet(
                        visible = visible,
                        onDismissRequest = { visible = false },
                        title = "减动效抽屉",
                    ) {
                        Box(Modifier.fillMaxWidth().height(320.dp))
                    }
                }
            }
        ) { screen ->
            visible = true
            screen.frames(2)
            val earlyTop = requireNotNull(screen.findUnmergedText("减动效抽屉")).boundsInRoot.top
            screen.settle()
            val settledTop = requireNotNull(screen.findUnmergedText("减动效抽屉")).boundsInRoot.top
            assertEquals("减少动态效果时应淡入淡出而非上下位移动画", settledTop, earlyTop, 2f)
        }
    }

    @Test
    fun overlayComponentsNeverOverrideNavigationEventDispatcherOwner() {
        val dir = File("src/main/java/me/rerere/awara/ui/component/awara")
        val kotlinFiles = dir.listFiles { file -> file.extension == "kt" }.orEmpty()
        assertTrue("应扫描到共享组件源码目录", kotlinFiles.isNotEmpty())
        val blockCommentRegex = Regex("/\\*[\\s\\S]*?\\*/")
        val lineCommentRegex = Regex("//.*")
        kotlinFiles.forEach { file ->
            val stripped =
                file.readText()
                    .replace(blockCommentRegex, "")
                    .replace(lineCommentRegex, "")
            assertFalse(
                "${file.name} 不应引用或自行提供 LocalNavigationEventDispatcherOwner",
                "LocalNavigationEventDispatcherOwner" in stripped,
            )
        }
    }

    @Test
    fun galleryOverlaysTabOpensOverlaysInLightAndDarkThemes() {
        listOf(false, true).forEach { dark ->
            runOverlayCompose(
                content = {
                    ComponentGalleryPage(
                        style = AwaraStyle.Material3,
                        onBack = {},
                        initialDarkTheme = dark,
                        initialReducedMotion = false,
                    )
                }
            ) { screen ->
                screen.clickText("浮层")
                screen.settle()
                assertNotNull("展示页浮层标签应展示确认弹窗入口", screen.findText("删除确认弹窗（带作品小封面）"))

                screen.clickText("删除确认弹窗（带作品小封面）")
                screen.settle()
                assertNotNull("点击后应打开删除确认弹窗", screen.findText("删除这个视频？"))
                screen.pressBack()
                screen.settle()
                assertNull("返回后弹窗应关闭", screen.findText("删除这个视频？"))
            }
        }
    }
}
