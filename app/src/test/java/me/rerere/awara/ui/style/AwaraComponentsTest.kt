package me.rerere.awara.ui.style

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraBottomBar
import me.rerere.awara.ui.component.awara.AwaraBottomBarItem
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraCompactChoiceChip
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraIndeterminateProgressBar
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraProgressBar
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSheetSectionTitle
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
    fun translucentAppleSpinnerKeepsItsWholeOutline() {
        var spinnerAlpha by mutableFloatStateOf(1f)
        runCompose(
            content = {
                AwaraStyleProvider(style = AwaraStyle.Apple, darkTheme = false, reducedMotion = false) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(20.dp)) {
                        AwaraLoadingIndicator(
                            prominent = false,
                            progress = { 1f },
                            modifier = Modifier.graphicsLayer { alpha = spinnerAlpha },
                        )
                    }
                }
            }
        ) { screen ->
            /** 比白底深了 [atLeast] 以上的像素 */
            fun inked(atLeast: Int): Set<Pair<Int, Int>> {
                screen.frames(1)
                val bitmap = screen.renderToBitmap(width = 160, height = 160)
                return (0 until 160 * 160)
                    .map { it % 160 to it / 160 }
                    .filterTo(mutableSetOf()) { (x, y) ->
                        255 - AndroidColor.red(bitmap.getPixel(x, y)) >= atLeast
                    }
            }

            val opaque = inked(atLeast = 16)
            assertTrue("应画出加载圈", opaque.isNotEmpty())
            // 下拉时圈是逐渐显现的，半透明时系统会按控件大小裁切
            spinnerAlpha = 0.9f
            assertEquals("半透明时圈的四边不能缺", emptySet<Any>(), opaque - inked(atLeast = 8))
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

    @Test
    fun listGroupLongTrailingTextPreservesTitleWidth() = inBothStyles { style ->
        val longPath = "/storage/emulated/0/Download/Awara/Iwara 视频/2026 年 12 月/下载"
        runCompose(
            content = {
                Styled(style) {
                    AwaraListGroup {
                        item(title = "下载文件夹", trailingText = longPath, onClick = {})
                        item(title = "历史保留", trailingText = "最近 90 天", onClick = {})
                    }
                }
            }
        ) { screen ->
            val titleLayout = screen.textLayout("下载文件夹")
            assertTrue("$style 标题宽度被挤没：${titleLayout.size.width}px", titleLayout.size.width > 0)
            assertFalse("$style 标题不应被省略", titleLayout.isLineEllipsized(0))
            assertTrue("$style 长路径行尾应被省略", screen.textLayout(longPath).isLineEllipsized(0))
            assertFalse("$style 短行尾不应被省略", screen.textLayout("最近 90 天").isLineEllipsized(0))
        }
    }

    /** 强调色只给能点的和选中的，分组名用了就像能点 */
    @Test
    fun groupTitlesDoNotLookTappable() = inBothStyles { style ->
        var secondary = Color.Unspecified
        runCompose(
            content = {
                Styled(style) {
                    secondary = Awara.colors.labelSecondary
                    Column {
                        AwaraListGroup(title = "播放进度") { item(title = "记住上次播放位置") }
                        AwaraSheetSectionTitle("年份")
                    }
                }
            },
            block = { screen ->
                listOf("播放进度", "年份").forEach { title ->
                    val color = screen.textLayout(title).layoutInput.style.color
                    assertEquals("$style：$title", secondary, color)
                }
            },
        )
    }

    @Test
    fun listGroupSwitchItemMergesIntoSingleSwitchControl() = inBothStyles { style ->
        var checked by mutableStateOf(false)
        var disabledToggled = false
        runCompose(
            content = {
                Styled(style) {
                    AwaraListGroup {
                        switchItem(
                            title = "减少动态效果",
                            subtitle = "关闭位移与形变动画",
                            checked = checked,
                            onCheckedChange = { checked = it },
                        )
                        switchItem(
                            title = "禁用开关项",
                            checked = true,
                            onCheckedChange = { disabledToggled = true },
                            enabled = false,
                        )
                    }
                }
            }
        ) { screen ->
            val activeNodes = screen.clickableNodes()
            assertEquals("$style 带开关的列表行应合并为单个可交互控件", 1, activeNodes.size)
            val switchNode = activeNodes.single()
            assertEquals("$style 语义角色应为 Switch", Role.Switch, switchNode.config.getOrNull(SemanticsProperties.Role))
            assertEquals(
                "$style 初始应为关闭态",
                ToggleableState.Off,
                switchNode.config.getOrNull(SemanticsProperties.ToggleableState),
            )

            screen.clickText("减少动态效果")
            screen.settle()
            assertTrue("$style 点击整行后应切换为开启", checked)
            assertEquals(
                "$style 切换后语义应为开启态",
                ToggleableState.On,
                requireNotNull(screen.findText("减少动态效果"))
                    .config
                    .getOrNull(SemanticsProperties.ToggleableState),
            )

            val disabledNode = requireNotNull(screen.findText("禁用开关项"))
            assertTrue("$style 禁用开关行应带 Disabled 语义", SemanticsProperties.Disabled in disabledNode.config)
            assertEquals(Role.Switch, disabledNode.config.getOrNull(SemanticsProperties.Role))
            assertFalse("$style 禁用开关不应触发回调", disabledToggled)
        }
    }

    @Test
    fun progressLoadingIndicatorStaysStaticUnderReducedMotion() = inBothStyles { style ->
        for (reduced in listOf(true, false)) {
            var progress by mutableFloatStateOf(0.1f)
            runCompose(
                content = {
                    AwaraStyleProvider(
                        style = style,
                        darkTheme = false,
                        reducedMotion = reduced,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                            AwaraLoadingIndicator(prominent = true, progress = { progress })
                        }
                    }
                }
            ) { screen ->
                val before = screen.renderToBitmap(width = 200, height = 200)
                progress = 0.5f
                screen.settle()
                val after = screen.renderToBitmap(width = 200, height = 200)

                var changedPixels = 0
                for (y in 0 until before.height) {
                    for (x in 0 until before.width) {
                        if (before.getPixel(x, y) != after.getPixel(x, y)) changedPixels++
                    }
                }
                if (reduced) {
                    assertEquals("$style 减少动态效果下进度变化不应引起图形变形或旋转", 0, changedPixels)
                } else {
                    assertTrue("$style 正常模式下进度变化应驱动加载图形变化", changedPixels > 0)
                }
            }
        }
    }

    @Test
    fun filterChipLongLabelKeepsBadgeVisibleAndRespectsRole() = inBothStyles { style ->
        val longLabel = "这是一段非常非常长的中文筛选标题"
        runCompose(
            content = {
                Styled(style) {
                    Column {
                        AwaraFilterChip(
                            label = longLabel,
                            selected = true,
                            onClick = {},
                            modifier = Modifier.width(180.dp),
                            count = 12,
                            trailingIcon = Awara.icons.close,
                            role = Role.Button,
                        )
                        AwaraFilterChip(
                            label = "全年龄",
                            selected = false,
                            onClick = {},
                        )
                    }
                }
            }
        ) { screen ->
            val badgeLayout = screen.textLayout("12")
            assertTrue("$style 数量徽标宽度被挤没：${badgeLayout.size.width}px", badgeLayout.size.width > 0)
            assertFalse("$style 数量徽标不应被省略", badgeLayout.isLineEllipsized(0))

            val actionChip = requireNotNull(screen.findText(longLabel))
            assertEquals("$style 动作型筛选芯片应为 Button", Role.Button, actionChip.config.getOrNull(SemanticsProperties.Role))
            assertEquals(
                "$style 动作型筛选芯片不应暴露复选框选中语义",
                null,
                actionChip.config.getOrNull(SemanticsProperties.ToggleableState),
            )

            val toggleChip = requireNotNull(screen.findText("全年龄"))
            assertEquals("$style 切换型筛选芯片应为 Checkbox", Role.Checkbox, toggleChip.config.getOrNull(SemanticsProperties.Role))
            assertEquals(
                ToggleableState.Off,
                toggleChip.config.getOrNull(SemanticsProperties.ToggleableState),
            )
        }
    }

    @Test
    fun disabledFilterChipDimsOnceWhileCompactChoiceChipDimsTextOnly() = inBothStyles { style ->
        lateinit var colors: AwaraColors
        runCompose(
            content = {
                Styled(style) {
                    colors = Awara.colors
                    Column(Modifier.background(colors.background)) {
                        Row {
                            AwaraFilterChip(label = "启用未选", selected = false, onClick = {})
                            AwaraFilterChip(label = "禁用未选", selected = false, onClick = {}, enabled = false)
                        }
                        Row {
                            AwaraFilterChip(label = "启用已选", selected = true, onClick = {})
                            AwaraFilterChip(label = "禁用已选", selected = true, onClick = {}, enabled = false)
                        }
                        Row {
                            AwaraCompactChoiceChip(
                                label = "11 月",
                                selected = false,
                                onClick = {},
                                modifier = Modifier.width(80.dp),
                            )
                            AwaraCompactChoiceChip(
                                label = "12 月",
                                selected = false,
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.width(80.dp),
                            )
                        }
                    }
                }
            }
        ) { screen ->
            fun colorOf(text: String) = screen.textLayout(text).layoutInput.style.color
            // 普通筛选芯片外层整体乘 0.38 透明度，内部文字色应保持正常态，避免被压暗两次
            val expectedUnselectedColor =
                if (style == AwaraStyle.Material3) colors.labelSecondary else colors.label
            assertEquals(
                "$style 禁用未选筛选芯片文字色不应再次减淡",
                expectedUnselectedColor,
                colorOf("禁用未选"),
            )
            assertEquals(
                "$style 禁用已选筛选芯片文字色不应再次减淡",
                colors.onAccentSoft,
                colorOf("禁用已选"),
            )

            // 紧凑选择胶囊不整体减淡，保持胶囊底色并仅弱化文字颜色
            val expectedCompactDisabledColor =
                if (style == AwaraStyle.Material3) colors.label.copy(alpha = 0.38f)
                else colors.labelTertiary
            assertEquals(
                "$style 紧凑选择胶囊禁用时应仅弱化文字颜色",
                expectedCompactDisabledColor,
                colorOf("12 月"),
            )

            // 实测渲染像素：普通禁用芯片既确实弱于启用态（外层 0.38 生效），又保持清晰对比度（未被压暗两次）
            val bitmap = screen.renderToBitmap(width = 600, height = 400)
            fun relativeLuminance(argb: Int): Double {
                fun channel(c: Int): Double {
                    val v = c / 255.0
                    return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
                }
                return 0.2126 * channel((argb shr 16) and 0xFF) +
                    0.7152 * channel((argb shr 8) and 0xFF) +
                    0.0722 * channel(argb and 0xFF)
            }
            fun minAndMaxLuminance(label: String): Pair<Double, Double> {
                val rect = requireNotNull(screen.findText(label)).boundsInRoot
                var minLum = 1.0
                var maxLum = 0.0
                val left = rect.left.toInt().coerceIn(0, bitmap.width - 1)
                val right = rect.right.toInt().coerceIn(left + 1, bitmap.width)
                val top = rect.top.toInt().coerceIn(0, bitmap.height - 1)
                val bottom = rect.bottom.toInt().coerceIn(top + 1, bitmap.height)
                for (y in top until bottom) {
                    for (x in left until right) {
                        val lum = relativeLuminance(bitmap.getPixel(x, y))
                        if (lum < minLum) minLum = lum
                        if (lum > maxLum) maxLum = lum
                    }
                }
                return minLum to maxLum
            }
            fun contrast(minLum: Double, maxLum: Double): Double = (maxLum + 0.05) / (minLum + 0.05)

            for ((enabledLabel, disabledLabel) in listOf("启用未选" to "禁用未选", "启用已选" to "禁用已选")) {
                val (enabledMin, enabledMax) = minAndMaxLuminance(enabledLabel)
                val (disabledMin, disabledMax) = minAndMaxLuminance(disabledLabel)
                val disabledContrast = contrast(disabledMin, disabledMax)
                assertTrue(
                    "$style 「$disabledLabel」渲染应弱于启用态（enabledMin=$enabledMin, disabledMin=$disabledMin）",
                    disabledMin > enabledMin + 0.08,
                )
                assertTrue(
                    "$style 「$disabledLabel」渲染对比度过低，疑似被双重压暗（contrast=$disabledContrast）",
                    disabledContrast >= 1.65 && contrast(enabledMin, enabledMax) > disabledContrast,
                )
            }
        }
    }

    @Test
    fun filterChipInsideHorizontallyScrollableContainersKeepsLabelVisible() = inBothStyles { style ->
        runCompose(
            content = {
                Styled(style) {
                    Column {
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            AwaraFilterChip(
                                label = "筛选条件",
                                selected = true,
                                onClick = {},
                                leadingIcon = Awara.icons.filter,
                                count = 3,
                                trailingIcon = Awara.icons.arrowDown,
                                role = Role.Button,
                            )
                        }
                        LazyRow {
                            item {
                                AwaraFilterChip(
                                    label = "按日期排序",
                                    selected = false,
                                    onClick = {},
                                    count = 5,
                                    trailingIcon = Awara.icons.arrowDown,
                                    role = Role.Button,
                                )
                            }
                        }
                    }
                }
            }
        ) { screen ->
            for (text in listOf("筛选条件", "3", "按日期排序", "5")) {
                val layout = screen.textLayout(text)
                assertTrue("$style 横向滚动容器内「$text」宽度为 0", layout.size.width > 0)
                assertFalse("$style 横向滚动容器内「$text」不应被省略", layout.isLineEllipsized(0))
            }
        }
    }

    @Test
    fun bottomBarUnreadBadgeExposesAccessibilityDescription() = inBothStyles { style ->
        runCompose(
            content = {
                Styled(style) {
                    AwaraBottomBar(
                        items =
                            listOf(
                                AwaraBottomBarItem("发现", { it.discover }, { it.discoverFilled }),
                                AwaraBottomBarItem(
                                    "我的",
                                    { it.profile },
                                    { it.profileFilled },
                                    hasBadge = true,
                                ),
                            ),
                        selectedIndex = 0,
                        onSelect = {},
                    )
                }
            }
        ) { screen ->
            val unreadText = screen.activity.getString(R.string.unread_indicator)
            val profileNode = requireNotNull(screen.findText("我的"))
            val discoverNode = requireNotNull(screen.findText("发现"))
            assertTrue(
                "$style 带未读红点的底栏项缺少无障碍描述",
                profileNode.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(unreadText) == true,
            )
            assertFalse(
                "$style 无未读红点的底栏项不应包含未读描述",
                discoverNode.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(unreadText) == true,
            )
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
