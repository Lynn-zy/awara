package me.rerere.awara.ui.style

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import me.rerere.awara.ui.component.awara.AwaraBottomBar
import me.rerere.awara.ui.component.awara.AwaraBottomBarItem
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraIndeterminateProgressBar
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraProgressBar
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSwitch
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.page.lab.ComponentGalleryPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 共享组件在两种风格下都要遵守的约定。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w400dp-h860dp-xhdpi")
class AwaraComponentsTest {
    @Test
    fun textWithoutColorFollowsItsContainer() = inBothStyles { style ->
        lateinit var colors: AwaraColors
        runCompose(
            content = {
                Styled(style) {
                    colors = Awara.colors
                    AwaraPage(topBar = { AwaraTopBar("顶栏标题") }) {
                        Column {
                            AwaraText("正文")
                            AwaraText("样式自带", style = Awara.typography.body.copy(color = Color.Red))
                            Button(
                                onClick = {},
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = colors.accentFill,
                                        contentColor = colors.onAccent,
                                    ),
                            ) {
                                AwaraText("按钮")
                                AwaraText("指定颜色", color = Color.Green)
                            }
                        }
                    }
                }
            }
        ) { screen ->
            fun colorOf(text: String) = screen.textLayout(text).layoutInput.style.color
            assertEquals("$style 顶栏标题", colors.label, colorOf("顶栏标题"))
            assertEquals("$style 正文", colors.label, colorOf("正文"))
            assertEquals("$style 样式自带", Color.Red, colorOf("样式自带"))
            assertEquals("$style 按钮", colors.onAccent, colorOf("按钮"))
            assertEquals("$style 指定颜色", Color.Green, colorOf("指定颜色"))
        }
    }

    @Test
    fun segmentedControlFitsItsTextUnlessToldToFill() = inBothStyles { style ->
        var compactWidth = 0
        var fullWidth = 0
        runCompose(
            content = {
                Styled(style) {
                    Column {
                        AwaraSegmentedControl(
                            options = listOf("瀑布", "分页显示"),
                            selectedIndex = 0,
                            onSelect = {},
                            modifier = Modifier.onSizeChanged { compactWidth = it.width },
                        )
                        AwaraSegmentedControl(
                            options = listOf("视频", "图片"),
                            selectedIndex = 0,
                            onSelect = {},
                            modifier =
                                Modifier.onSizeChanged { fullWidth = it.width }.fillMaxWidth(),
                        )
                    }
                }
            }
        ) { screen ->
            // 屏幕宽 800 px；两格各按 4 个字加左右边距算，不到 500 px
            assertTrue("$style 紧凑宽度是 $compactWidth px", compactWidth in 1..500)
            assertEquals("$style 占满一行", 800, fullWidth)
            for (text in listOf("瀑布", "分页显示")) {
                assertFalse("$style「$text」被截断", screen.textLayout(text).isLineEllipsized(0))
            }
        }
    }

    @Test
    fun interactiveControlsMeet48dpTouchTarget() = inBothStyles { style ->
        runCompose(
            content = {
                Styled(style) {
                    Column {
                        AwaraTopBar(
                            title = "标题",
                            onBack = {},
                            actions = {
                                AwaraIconButton(
                                    icon = Awara.icons.search,
                                    contentDescription = "顶栏搜索",
                                    onClick = {},
                                )
                            },
                        )
                        Row {
                            AwaraButton(
                                text = "小号",
                                onClick = {},
                                size = AwaraButtonSize.Small,
                            )
                            AwaraIconButton(
                                icon = Awara.icons.search,
                                contentDescription = "搜索按钮",
                                onClick = {},
                            )
                            AwaraFilterChip(label = "筛选", selected = true, onClick = {}, count = 2)
                            AwaraSwitch(checked = true, onCheckedChange = {})
                        }
                        AwaraSegmentedControl(
                            options = listOf("瀑布", "分页"),
                            selectedIndex = 0,
                            onSelect = {},
                            compact = true,
                        )
                        AwaraTabRow(
                            tabs = listOf("简介", "评论"),
                            selectedIndex = 0,
                            onSelect = {},
                        )
                        AwaraTextField(
                            value = "内容",
                            onValueChange = {},
                            showClearButton = true,
                        )
                        AwaraListGroup { item(title = "下载任务", onClick = {}) }
                        AwaraBottomBar(
                            items =
                                listOf(
                                    AwaraBottomBarItem("发现", { it.discover }, { it.discoverFilled }),
                                    AwaraBottomBarItem("我的", { it.profile }, { it.profileFilled }),
                                ),
                            selectedIndex = 0,
                            onSelect = {},
                        )
                    }
                }
            }
        ) { screen ->
            val minPx = (48f * screen.density()).toInt()
            val targets = screen.clickableNodes()
            assertTrue("$style 未检测到可点击控件", targets.size >= 8)
            val undersized =
                targets.mapNotNull { node ->
                    val bounds = node.boundsInRoot
                    val width = bounds.width.toInt()
                    val height = bounds.height.toInt()
                    if (width < minPx || height < minPx) {
                        val label =
                            node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                                ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                                ?: "unnamed"
                        "$style「$label」尺寸 ${width}x${height}px < ${minPx}px"
                    } else {
                        null
                    }
                }
            assertEquals(emptyList<String>(), undersized)
        }
    }

    @Test
    fun controlsHandleSelectionAndDisabledStates() = inBothStyles { style ->
        var buttonClicks = 0
        var disabledClicks = 0
        var chipSelected by mutableStateOf(false)
        var switchChecked by mutableStateOf(false)
        var selectedTab by mutableIntStateOf(0)
        var selectedBottom by mutableIntStateOf(0)
        var listClicks = 0

        runCompose(
            content = {
                Styled(style) {
                    Column {
                        AwaraButton(
                            text = "确认操作",
                            onClick = { buttonClicks++ },
                            variant = AwaraButtonVariant.Primary,
                        )
                        AwaraButton(
                            text = "禁用按钮",
                            onClick = { disabledClicks++ },
                            enabled = false,
                        )
                        AwaraFilterChip(
                            label = "筛选条件",
                            selected = chipSelected,
                            onClick = { chipSelected = !chipSelected },
                            count = 3,
                        )
                        AwaraSwitch(
                            checked = switchChecked,
                            onCheckedChange = { switchChecked = it },
                        )
                        AwaraTabRow(
                            tabs = listOf("作品简介", "用户评论"),
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it },
                        )
                        AwaraListGroup {
                            item(title = "可点行", onClick = { listClicks++ })
                            item(title = "禁用行", enabled = false, onClick = { disabledClicks++ })
                        }
                        AwaraBottomBar(
                            items =
                                listOf(
                                    AwaraBottomBarItem("发现", { it.discover }, { it.discoverFilled }),
                                    AwaraBottomBarItem(
                                        "订阅",
                                        { it.subscriptions },
                                        { it.subscriptionsFilled },
                                        enabled = false,
                                    ),
                                    AwaraBottomBarItem("库", { it.library }, { it.libraryFilled }),
                                ),
                            selectedIndex = selectedBottom,
                            onSelect = { selectedBottom = it },
                        )
                    }
                }
            }
        ) { screen ->
            screen.clickText("确认操作")
            screen.clickText("筛选条件")
            screen.clickableNodes()
                .first { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
                .config[SemanticsActions.OnClick]
                .action
                ?.invoke()
            screen.clickText("用户评论")
            screen.clickText("可点行")
            screen.clickText("库")
            screen.settle()

            assertEquals("$style 主按钮点击", 1, buttonClicks)
            assertTrue("$style 筛选条目未切换选中", chipSelected)
            assertTrue("$style 开关未切换选中", switchChecked)
            assertEquals("$style 标签页未切换", 1, selectedTab)
            assertEquals("$style 列表项点击", 1, listClicks)
            assertEquals("$style 底栏未切换", 2, selectedBottom)
            assertFalse("$style 中文标签截断", screen.textLayout("作品简介").isLineEllipsized(0))
            assertFalse("$style 中文标签截断", screen.textLayout("用户评论").isLineEllipsized(0))

            // 禁用控件节点应带有 Disabled 语义且不向可执行列表暴露有效点击
            for (disabledLabel in listOf("禁用按钮", "禁用行", "订阅")) {
                val node = requireNotNull(screen.findText(disabledLabel))
                assertTrue(
                    "$style「$disabledLabel」未标记禁用语义",
                    SemanticsProperties.Disabled in node.config,
                )
                assertFalse(
                    "$style「$disabledLabel」不应出现在可点击节点列表中",
                    screen.clickableNodes().any { it.id == node.id },
                )
            }
            assertEquals("$style 禁用控件触发了回调", 0, disabledClicks)
        }
    }

    @Test
    fun textFieldSupportsInputClearAndErrorState() = inBothStyles { style ->
        var text by mutableStateOf("初始模板")
        runCompose(
            content = {
                Styled(style) {
                    AwaraTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = "命名格式",
                        supportingText = "格式错误说明",
                        isError = true,
                        showClearButton = true,
                    )
                }
            }
        ) { screen ->
            assertNotNull("$style 缺少错误提示", screen.findText("格式错误说明"))
            screen.clickContentDescription("Clear input")
            screen.settle()
            assertEquals("$style 清除按钮未清空输入", "", text)

            screen.typeText("新标题")
            screen.settle()
            assertEquals("$style 文本输入失败", "新标题", text)
        }
    }

    @Test
    fun loadingAndProgressRenderInNormalAndReducedMotion() = inBothStyles { style ->
        for (reduced in listOf(false, true)) {
            runCompose(
                content = {
                    AwaraStyleProvider(
                        style = style,
                        darkTheme = false,
                        reducedMotion = reduced,
                    ) {
                        Column {
                            AwaraLoadingIndicator(prominent = true)
                            AwaraLoadingIndicator(prominent = false)
                            AwaraLoadingIndicator(prominent = true, progress = { 0.5f })
                            AwaraProgressBar(progress = { 0.6f }, prominent = true, paused = false)
                            AwaraProgressBar(progress = { 0.6f }, prominent = true, paused = true)
                            AwaraProgressBar(progress = { 0.4f }, prominent = false)
                            AwaraIndeterminateProgressBar(prominent = true)
                            AwaraIndeterminateProgressBar(prominent = false)
                        }
                    }
                }
            ) { screen ->
                val rangeInfos = screen.progressRangeInfos()
                assertTrue(
                    "$style reduced=$reduced 缺少确定进度语义（0.4f）",
                    rangeInfos.any { it == ProgressBarRangeInfo(0.4f, 0f..1f) },
                )
                assertTrue(
                    "$style reduced=$reduced 缺少不确定进度语义",
                    rangeInfos.any { it == ProgressBarRangeInfo.Indeterminate },
                )
            }
        }
    }

    @Test
    fun componentGallerySwitchesThemesCleanly() {
        runCompose(
            content = {
                AwaraStyleProvider(
                    style = AwaraStyle.Material3,
                    darkTheme = false,
                    reducedMotion = false,
                ) {
                    ComponentGalleryPage(
                        style = AwaraStyle.Material3,
                        onBack = {},
                        initialDarkTheme = false,
                        initialWallpaperColor = false,
                        initialReducedMotion = false,
                    )
                }
            }
        ) { screen ->
            assertNotNull(screen.findText("基础控件展示"))
            screen.clickText("深色")
            screen.clickText("壁纸取色")
            screen.clickText("减少动态效果")
            screen.settle()
            assertNotNull(screen.findText("基础控件展示"))
            assertNotNull(screen.findText("核心颜色角色"))
        }
    }

    @Composable
    private fun Styled(style: AwaraStyle, content: @Composable () -> Unit) {
        MaterialTheme {
            AwaraStyleProvider(style, darkTheme = false, reducedMotion = false, content = content)
        }
    }

    private fun inBothStyles(check: (AwaraStyle) -> Unit) = AwaraStyle.entries.forEach(check)
}
