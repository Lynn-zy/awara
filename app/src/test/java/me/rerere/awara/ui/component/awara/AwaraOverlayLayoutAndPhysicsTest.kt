package me.rerere.awara.ui.component.awara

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
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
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
class AwaraOverlayLayoutAndPhysicsTest {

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
    fun snackbarDragTracksFingerOneToOneAndHoldsStillWhenFingerStops() {
        lateinit var snackbarState: AwaraSnackbarState
        runOverlayCompose(
            content = {
                Styled {
                    snackbarState = rememberAwaraSnackbarState()
                    AwaraPage(snackbarHost = { AwaraSnackbarHost(snackbarState) }) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        ) { screen ->
            snackbarState.show("跟手拖动校验", duration = AwaraSnackbarDuration.Indefinite)
            screen.settle()
            val startBounds = requireNotNull(screen.findText("跟手拖动校验")).boundsInRoot
            val restTop = startBounds.top

            // 每次往下移动 6px 共 10 步（总位移 60px = 30dp < 40dp 关闭门槛）
            val finger = screen.press(startBounds.center.x, startBounds.center.y)
            val offsets = mutableListOf<Float>()
            finger.moveTo(startBounds.center.x, startBounds.center.y + 60f, steps = 10, stepMillis = 16) {
                offsets += requireNotNull(screen.findText("跟手拖动校验")).boundsInRoot.top - restTop
            }
            val movedSteps = offsets.filter { it > 0.5f }
            assertTrue("过了触摸阈值后应出现连续跟手位移（offsets=$offsets）", movedSteps.size >= 4)
            for (i in 1 until movedSteps.size) {
                val stepDelta = movedSteps[i] - movedSteps[i - 1]
                assertEquals(
                    "每步向下移动 6px 时提示条应 1:1 跟手前进 6px（offsets=$offsets）",
                    6f,
                    stepDelta,
                    1.5f,
                )
            }
            val stoppedOffset = offsets.last()
            assertTrue(
                "手指总位移 60px（扣掉 touchSlop 后）提示条实际位移不应超过手指移动距离（stopped=$stoppedOffset）",
                stoppedOffset in 20f..60f,
            )

            // 停住不动并水平微抖 1px，提示条位置必须保持不动，不得继续下滑
            finger.jitterX(deltaX = 1f, count = 6)
            val afterHoldOffset = requireNotNull(screen.findText("跟手拖动校验")).boundsInRoot.top - restTop
            assertEquals("手指停住微抖时提示条应保持静止", stoppedOffset, afterHoldOffset, 1.5f)

            finger.lift()
            screen.settle()
            assertNotNull("仅拖动 30dp 未过 40dp 门槛，停稳松手后应弹回不关闭", snackbarState.current)
            assertEquals(
                restTop,
                requireNotNull(screen.findText("跟手拖动校验")).boundsInRoot.top,
                2f,
            )
        }
    }

    @Test
    fun snackbarReplacementAnimatesOldOutAndNewInEvenWithSameText() {
        lateinit var snackbarState: AwaraSnackbarState
        runOverlayCompose(
            content = {
                Styled {
                    snackbarState = rememberAwaraSnackbarState()
                    AwaraPage(snackbarHost = { AwaraSnackbarHost(snackbarState) }) {
                        Box(Modifier.fillMaxSize())
                    }
                }
            }
        ) { screen ->
            snackbarState.show("链接已复制", duration = AwaraSnackbarDuration.Indefinite)
            screen.settle()
            val restTop = requireNotNull(screen.findText("链接已复制")).boundsInRoot.top

            // 连续再次弹出同文案提示：旧提示向下滑走、新提示从底部升起，中间帧可见两个槽位各自运动
            snackbarState.show("链接已复制", duration = AwaraSnackbarDuration.Indefinite)
            screen.frames(1)
            val firstFrameNodes = screen.findAllText("链接已复制").map { it.positionInRoot.y }
            assertEquals("替换初期应同时存在退场旧条与入场新条（tops=$firstFrameNodes）", 2, firstFrameNodes.size)
            val initialOldTop = firstFrameNodes[0]
            val initialNewTop = firstFrameNodes[1]
            assertTrue(
                "新提示应从底部高于 restTop 的位置开始升起（newTop=$initialNewTop, rest=$restTop）",
                initialNewTop > restTop + 30f,
            )

            screen.frames(4)
            val midFrameNodes = screen.findAllText("链接已复制").map { it.positionInRoot.y }
            assertTrue("第 5 帧应仍处于过渡期（tops=$midFrameNodes）", midFrameNodes.size == 2)
            val movedOldTop = midFrameNodes[0]
            val movedNewTop = midFrameNodes[1]
            assertTrue(
                "旧提示应向下收走（before=$initialOldTop, mid=$movedOldTop）",
                movedOldTop > initialOldTop + 10f,
            )
            assertTrue(
                "新提示应从底部向上升起（before=$initialNewTop, mid=$movedNewTop）",
                movedNewTop < initialNewTop - 10f,
            )

            screen.settle()
            val settledNodes = screen.findAllText("链接已复制")
            assertEquals("动画结束后旧条应移除，仅保留新提示", 1, settledNodes.size)
            assertEquals(restTop, settledNodes.single().positionInRoot.y, 2f)
        }
    }

    @Test
    fun snackbarRespectsAccessibilityRecommendedTimeout() {
        lateinit var snackbarState: AwaraSnackbarState
        val extendedAccessibility =
            object : AccessibilityManager {
                override fun calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis: Long,
                    containsIcons: Boolean,
                    containsText: Boolean,
                    containsControls: Boolean,
                ): Long = 10_000L
            }

        runOverlayCompose(
            content = {
                CompositionLocalProvider(LocalAccessibilityManager provides extendedAccessibility) {
                    Styled {
                        snackbarState = rememberAwaraSnackbarState()
                        AwaraPage(snackbarHost = { AwaraSnackbarHost(snackbarState) }) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        ) { screen ->
            snackbarState.show("无障碍延长提示", duration = AwaraSnackbarDuration.Short)
            screen.settle()
            screen.advanceTime(4_500L)
            assertNotNull("无障碍推荐时长 10 秒时，4.5 秒后提示条应仍在显示", snackbarState.current)

            screen.advanceTime(6_000L)
            screen.settle()
            assertNull("超过无障碍推荐时长 10 秒后提示条应自动收起", snackbarState.current)
        }
    }

    @Test
    fun landscapeKeyboardKeepsFocusedInputVisibleWithoutLosingFocusInAllThreeOverlays() {
        val landscapeWidthPx = 1720
        val landscapeHeightPx = 800
        val imeHeightPx = 500 // 250dp，剩余可视高度仅 150dp（300px）
        val imeTopPx = landscapeHeightPx - imeHeightPx

        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            // 1. 确认弹窗：竖屏聚焦 -> 切横屏弹键盘 -> 输入框保持焦点且完整可见 -> 首选禁用时完成键不响应、启用后触发 -> 收键盘按钮恢复
            var dialogInput by mutableStateOf("12")
            var dialogConfirmEnabled by mutableStateOf(false)
            var dialogConfirmedCount by mutableIntStateOf(0)
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        AwaraAlertDialog(
                            visible = true,
                            onDismissRequest = {},
                            title = "跳转到指定页",
                            message = "共 48 页，请输入 1 至 48 之间的页码。",
                            actions =
                                listOf(
                                    AwaraDialogAction("取消", role = AwaraDialogActionRole.Cancel, onClick = {}),
                                    AwaraDialogAction(
                                        label = "跳转",
                                        enabled = dialogConfirmEnabled,
                                        preferred = true,
                                        onClick = { dialogConfirmedCount++ },
                                    ),
                                ),
                        ) {
                            AwaraTextField(
                                value = dialogInput,
                                onValueChange = { dialogInput = it },
                                label = "目标页码",
                            )
                        }
                    }
                }
            ) { screen ->
                val minInputHeightPx = 44f * screen.density()
                screen.focusInput()
                assertNotNull("$style 竖屏初始应已聚焦输入框", screen.findFocusedInput())

                screen.resize(landscapeWidthPx, landscapeHeightPx)
                screen.showKeyboard(visible = true, heightPx = imeHeightPx)

                val focused =
                    requireNotNull(screen.findFocusedInput()) { "$style 切横屏弹键盘时弹窗输入框不能重建丢失焦点" }
                assertTrue(
                    "$style 横屏键盘下弹窗输入框应完整可见（bounds=${focused.boundsInRoot}, imeTop=$imeTopPx）",
                    focused.boundsInRoot.height >= minInputHeightPx &&
                        focused.boundsInRoot.top >= 0f &&
                        focused.boundsInRoot.bottom <= imeTopPx + 2f,
                )

                screen.performImeAction()
                assertEquals("$style 首选按钮禁用时按键盘完成键不应触发提交", 0, dialogConfirmedCount)

                dialogConfirmEnabled = true
                screen.settle()
                assertNotNull("$style 首选按钮切换为可用时输入框应保持焦点", screen.findFocusedInput())
                screen.performImeAction()
                assertEquals("$style 首选按钮启用后按键盘完成键应直接触发弹窗首选按钮", 1, dialogConfirmedCount)

                screen.showKeyboard(visible = false)
                assertNotNull("$style 键盘收起后弹窗标题应恢复显示", screen.findText("跳转到指定页"))
                assertNotNull("$style 键盘收起后弹窗确认按钮应恢复显示", screen.findText("跳转"))
            }

            // 2. 底部抽屉：聚焦中段输入框 -> 切横屏弹键盘 -> 输入框保持焦点并滚入可视区 -> 收键盘头尾恢复
            var sheetQuery by mutableStateOf("MMD")
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        AwaraBottomSheet(
                            visible = true,
                            onDismissRequest = {},
                            title = "筛选",
                            footer = {
                                AwaraButton(text = "确认", onClick = {}, modifier = Modifier.fillMaxWidth())
                            },
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Spacer(Modifier.height(140.dp))
                                AwaraTextField(
                                    value = sheetQuery,
                                    onValueChange = { sheetQuery = it },
                                    label = "标签搜索",
                                )
                                Spacer(Modifier.height(200.dp))
                            }
                        }
                    }
                }
            ) { screen ->
                val minInputHeightPx = 44f * screen.density()
                screen.focusInput()
                screen.resize(landscapeWidthPx, landscapeHeightPx)
                screen.showKeyboard(visible = true, heightPx = imeHeightPx)

                val focused =
                    requireNotNull(screen.findFocusedInput()) { "$style 切横屏弹键盘时底部抽屉输入框不能丢失焦点" }
                assertTrue(
                    "$style 横屏键盘下底部抽屉输入框应完整可见（bounds=${focused.boundsInRoot}, imeTop=$imeTopPx）",
                    focused.boundsInRoot.height >= minInputHeightPx &&
                        focused.boundsInRoot.top >= 0f &&
                        focused.boundsInRoot.bottom <= imeTopPx + 2f,
                )

                screen.showKeyboard(visible = false)
                assertNotNull("$style 键盘收起后抽屉标题应恢复显示", screen.findText("筛选"))
                assertNotNull("$style 键盘收起后抽屉底部按钮应恢复显示", screen.findText("确认"))
            }

            // 3. 全屏表单：聚焦输入框 -> 切横屏弹键盘 -> 输入框保持焦点并可见 -> 收键盘顶栏底栏恢复
            var formTemplate by mutableStateOf("Iwara - {title} [{id}]")
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        AwaraFullScreenSheet(
                            visible = true,
                            onDismissRequest = {},
                            title = "下载命名格式",
                            confirmLabel = "保存",
                            onConfirm = {},
                            footer = {
                                AwaraButton(text = "恢复默认", onClick = {}, modifier = Modifier.fillMaxWidth())
                            },
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Spacer(Modifier.height(120.dp))
                                AwaraTextField(
                                    value = formTemplate,
                                    onValueChange = { formTemplate = it },
                                    label = "命名模板",
                                )
                                Spacer(Modifier.height(200.dp))
                            }
                        }
                    }
                }
            ) { screen ->
                val minInputHeightPx = 44f * screen.density()
                screen.focusInput()
                screen.resize(landscapeWidthPx, landscapeHeightPx)
                screen.showKeyboard(visible = true, heightPx = imeHeightPx)

                val focused =
                    requireNotNull(screen.findFocusedInput()) { "$style 切横屏弹键盘时全屏表单输入框不能丢失焦点" }
                assertTrue(
                    "$style 横屏键盘下全屏表单输入框应完整可见（bounds=${focused.boundsInRoot}, imeTop=$imeTopPx）",
                    focused.boundsInRoot.height >= minInputHeightPx &&
                        focused.boundsInRoot.top >= 0f &&
                        focused.boundsInRoot.bottom <= imeTopPx + 2f,
                )

                screen.showKeyboard(visible = false)
                assertNotNull("$style 键盘收起后全屏表单标题应恢复显示", screen.findText("下载命名格式"))
                assertNotNull("$style 键盘收起后全屏表单底栏应恢复显示", screen.findText("恢复默认"))
            }
        }
    }

    @Test
    fun landscapeStackedThreeActionDialogWithoutKeyboardKeepsAllButtonsVisible() {
        // 模拟 360dp 宽手机横屏（扣除系统栏后可视高度约 312dp），全程没有软键盘弹出
        val landscapeWidthPx = 1600
        val landscapeHeightPx = 624 // 312dp @ xhdpi (density = 2)
        listOf(AwaraStyle.Material3, AwaraStyle.Apple).forEach { style ->
            val clicked = mutableListOf<String>()
            runOverlayCompose(
                screenWidthPx = landscapeWidthPx,
                screenHeightPx = landscapeHeightPx,
                content = {
                    Styled(style = style) {
                        AwaraAlertDialog(
                            visible = true,
                            onDismissRequest = {},
                            title = "即将打开外部链接",
                            message = "即将离开 Awara 访问第三方网站，请先核实链接地址安全后再继续。\nhttps://example.com/awara-demo",
                            stackedActions = true,
                            dismissOnBackPress = false,
                            dismissOnClickOutside = false,
                            actions =
                                listOf(
                                    AwaraDialogAction("继续访问", { clicked += "继续访问" }, preferred = true),
                                    AwaraDialogAction("复制链接", { clicked += "复制链接" }),
                                    AwaraDialogAction(
                                        label = "取消",
                                        role = AwaraDialogActionRole.Cancel,
                                        onClick = { clicked += "取消" },
                                    ),
                                ),
                        )
                    }
                },
            ) { screen ->
                assertNotNull("$style 无键盘横屏时标题应可见", screen.findText("即将打开外部链接"))
                listOf("继续访问", "复制链接", "取消").forEach { label ->
                    val button = requireNotNull(screen.findText(label)) {
                        "$style 无键盘横屏时三按钮弹窗不能藏掉「$label」"
                    }
                    assertTrue(
                        "$style 「$label」应在可视窗口内且有有效高度（bounds=${button.boundsInRoot}）",
                        button.boundsInRoot.height >= 40f * screen.density() &&
                            button.boundsInRoot.top >= 0f &&
                            button.boundsInRoot.bottom <= landscapeHeightPx + 2f,
                    )
                }
                screen.clickText("取消")
                screen.settle()
                assertEquals("$style 三个按钮在横屏无键盘下应正常可点", listOf("取消"), clicked)
            }
        }
    }

    @Test
    fun dropdownMenuSizesToContentWithinPrototypeMinAndMaxBoundsInBothStyles() {
        listOf(AwaraStyle.Material3 to (224f to 296f), AwaraStyle.Apple to (232f to 300f)).forEach {
            (style, expectedRange) ->
            val (minDp, maxDp) = expectedRange
            // 1. 短菜单项应贴近原型最小宽度（224dp / 232dp），不能被撑到最大宽度
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        Box(Modifier.fillMaxSize().padding(24.dp)) {
                            Box {
                                AwaraButton("触发", onClick = {})
                                AwaraDropdownMenu(expanded = true, onDismissRequest = {}) {
                                    item(label = "复制", onClick = {})
                                    item(label = "删除", destructive = true, onClick = {})
                                }
                            }
                        }
                    }
                }
            ) { screen ->
                val bounds = requireNotNull(screen.topPopupWindowBounds())
                val widthDp = bounds.width / screen.density()
                assertEquals(
                    "$style 仅含短菜单项时宽度应为原型最小宽度 ${minDp}dp（实际 ${widthDp}dp）",
                    minDp,
                    widthDp,
                    2f,
                )
            }

            // 2. 超长菜单项不得突破原型最大宽度（296dp / 300dp）
            runOverlayCompose(
                content = {
                    Styled(style = style) {
                        Box(Modifier.fillMaxSize().padding(24.dp)) {
                            Box {
                                AwaraButton("触发", onClick = {})
                                AwaraDropdownMenu(expanded = true, onDismissRequest = {}) {
                                    item(
                                        label = "这是一条非常非常长且包含大量说明文字的下拉菜单选项名称",
                                        onClick = {},
                                    )
                                }
                            }
                        }
                    }
                }
            ) { screen ->
                val bounds = requireNotNull(screen.topPopupWindowBounds())
                val widthDp = bounds.width / screen.density()
                assertTrue(
                    "$style 超长菜单项宽度不应超过 ${maxDp}dp（实际 ${widthDp}dp）",
                    widthDp <= maxDp + 2f && widthDp > minDp + 10f,
                )
            }
        }
    }

    @Test
    fun alertDialogMatchesPrototype312dpWidthOn411dpPhone() {
        runOverlayCompose(
            screenWidthPx = 822, // 411dp @ xhdpi (density = 2)
            content = {
                Styled(style = AwaraStyle.Material3) {
                    AwaraAlertDialog(
                        visible = true,
                        onDismissRequest = {},
                        title = "删除这个视频？",
                        message = "本地文件会被移除。",
                        actions = listOf(AwaraDialogAction("取消", {})),
                    )
                }
            },
        ) { screen ->
            val titleBounds = requireNotNull(screen.findUnmergedText("删除这个视频？")).boundsInRoot
            // 标题左右各 24dp 内边距，加上 48dp 即弹窗卡片实测宽度
            val cardWidthDp = titleBounds.width / screen.density() + 48f
            assertEquals("411dp 手机上 M3 弹窗宽度应与原型 312dp 一致", 312f, cardWidthDp, 2f)
        }
    }

    @Test
    fun sheetAndFullScreenSheetSnackbarHostRendersAboveOverlayWindow() {
        lateinit var sheetSnackbar: AwaraSnackbarState
        runOverlayCompose(
            content = {
                Styled {
                    sheetSnackbar = rememberAwaraSnackbarState()
                    AwaraBottomSheet(
                        visible = true,
                        onDismissRequest = {},
                        title = "保存到播单",
                        snackbarHost = { AwaraSnackbarHost(sheetSnackbar) },
                    ) {
                        Box(Modifier.fillMaxWidth().height(260.dp)) {
                            AwaraText("播单列表")
                        }
                    }
                }
            }
        ) { screen ->
            sheetSnackbar.show("已创建新播单", duration = AwaraSnackbarDuration.Indefinite)
            screen.settle()
            val snack = requireNotNull(screen.findText("已创建新播单")) { "抽屉内提示条应显示在抽屉窗口顶层" }
            assertTrue("抽屉内提示条应在可视屏幕内", snack.boundsInRoot.bottom <= screen.screenHeightPx)
        }

        lateinit var formSnackbar: AwaraSnackbarState
        runOverlayCompose(
            content = {
                Styled {
                    formSnackbar = rememberAwaraSnackbarState()
                    AwaraFullScreenSheet(
                        visible = true,
                        onDismissRequest = {},
                        title = "全屏表单",
                        snackbarHost = { AwaraSnackbarHost(formSnackbar) },
                    ) {
                        Box(Modifier.fillMaxWidth().height(260.dp)) {
                            AwaraText("表单正文")
                        }
                    }
                }
            }
        ) { screen ->
            formSnackbar.show("模板已重置", duration = AwaraSnackbarDuration.Indefinite)
            screen.settle()
            assertNotNull("全屏表单内提示条应显示在表单窗口顶层", screen.findText("模板已重置"))
        }
    }

    @Test
    fun draggingSheetAndPressingBackOnlyInvokesDismissRequestOnce() {
        var visible by mutableStateOf(true)
        var dismissCount by mutableIntStateOf(0)

        runOverlayCompose(
            content = {
                Styled {
                    AwaraBottomSheet(
                        visible = visible,
                        onDismissRequest = {
                            dismissCount++
                            visible = false
                        },
                        title = "并发关闭抽屉",
                    ) {
                        Box(Modifier.fillMaxWidth().height(420.dp)) { AwaraText("抽屉正文") }
                    }
                }
            }
        ) { screen ->
            val restTop = requireNotNull(screen.findUnmergedText("并发关闭抽屉")).boundsInRoot.top
            val finger = screen.press(400f, restTop + 20f)
            finger.moveTo(400f, restTop + 120f, steps = 4)

            // 拖动中途按下系统返回（触发一次 onDismissRequest 并置 visible = false），随后继续拖过阈值松手
            screen.pressBack()
            screen.frames(1)
            finger.moveTo(400f, restTop + 620f, steps = 6)
            finger.lift()
            screen.settle()

            assertEquals("拖动途中按返回再松手过阈值，onDismissRequest 只能被调用一次", 1, dismissCount)
            assertFalse(visible)
        }
    }

    @Test
    fun linearVelocityTrackerEnforces45msPauseCutoffPrecisely() {
        // 停顿 30ms（< 45ms）：应保留明显向下速度
        val shortPause = LinearVelocityTracker()
        shortPause.add(0L, 0f)
        shortPause.add(16L, 40f)
        shortPause.add(32L, 80f)
        shortPause.add(62L, 80f)
        val shortPauseVelocity = shortPause.calculateVelocity(62L)
        assertTrue(
            "停顿 30ms（小于 45ms 门槛）应保留向下速度（v=$shortPauseVelocity）",
            shortPauseVelocity > 800f,
        )

        // 停顿 55ms（> 45ms 且 < 100ms）：速度必须归零，防止阈值退化为 100ms 时漏测
        val overCutoff = LinearVelocityTracker()
        overCutoff.add(0L, 0f)
        overCutoff.add(16L, 40f)
        overCutoff.add(32L, 80f)
        overCutoff.add(87L, 80f)
        assertEquals(
            "停顿 55ms（超过 45ms 门槛）速度应归零",
            0f,
            abs(overCutoff.calculateVelocity(87L)),
            0.001f,
        )
    }
}
