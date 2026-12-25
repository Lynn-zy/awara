package me.rerere.awara.ui.page.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import me.rerere.awara.ui.component.awara.AwaraDialogMediaPreview
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraFullScreenSheet
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSnackbarDuration
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.ext.plus
import me.rerere.awara.ui.style.Awara

private val SortOptions = listOf("按日期", "按热度", "按观看", "按喜欢")
private val SampleYears = listOf("不限", "2026", "2025", "2024", "2023", "2022")
private val NamingPlaceholders = listOf("{title}", "{id}", "{quality}", "{author}", "{date}")

/**
 * 实验室浮层展示区：逐一打开确认弹窗、分段菜单、底部抽屉、全屏表单与 Snackbar，
 * 覆盖危险操作红字、小封面摘要、内部滚动、下拉关闭、嵌套返回与软键盘避让。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverlaysShowcase(
    env: GalleryPreviewEnv,
    listState: LazyListState,
    contentPadding: PaddingValues,
    snackbarState: AwaraSnackbarState,
    showMockPaginationBar: Boolean,
    onShowMockPaginationBarChange: (Boolean) -> Unit,
) {
    val icons = Awara.icons
    val sampleCover = remember { createSampleDialogCover() }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showStackedDialog by remember { mutableStateOf(false) }
    var showInputDialog by remember { mutableStateOf(false) }
    var showLongDialog by remember { mutableStateOf(false) }
    var jumpPageText by remember { mutableStateOf("12") }

    var showSortMenu by remember { mutableStateOf(false) }
    var selectedSortIndex by remember { mutableIntStateOf(0) }
    var showActionMenu by remember { mutableStateOf(false) }
    var showLongMenu by remember { mutableStateOf(false) }

    var showFilterSheet by remember { mutableStateOf(false) }
    var filterRating by remember { mutableIntStateOf(0) }
    var filterYear by remember { mutableIntStateOf(1) }
    var filterTagQuery by remember { mutableStateOf("") }
    var showSheetConfirmDialog by remember { mutableStateOf(false) }
    val sheetSnackbarState = rememberAwaraSnackbarState()

    var showFormSheet by remember { mutableStateOf(false) }
    var formTitle by remember { mutableStateOf("Iwara - {title} [{id}] [{quality}]") }
    var formPattern by remember { mutableStateOf("") }
    var formNote by remember { mutableStateOf("") }
    var formExtraField by remember { mutableStateOf("") }
    var showDiscardDialog by remember { mutableStateOf(false) }
    val formSnackbarState = rememberAwaraSnackbarState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding =
            contentPadding +
                PaddingValues(
                    horizontal = Awara.spacing.pageEdge,
                    vertical = Awara.spacing.content,
                ),
        verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
    ) {
        item { ThemePreviewPanel(env = env) }

        item {
            GallerySection("确认弹窗") {
                AwaraListGroup(footer = "支持问句标题、说明正文、作品小封面、内部滚动与软键盘避让；危险操作仅用红色文字") {
                    item(
                        title = "删除确认弹窗（带作品小封面）",
                        subtitle = "问句标题 + 后果说明 + 64×44 小封面 + 红字危险操作",
                        leadingIcon = icons.delete,
                        leadingTone = AwaraItemTone.Danger,
                        onClick = { showDeleteDialog = true },
                    )
                    item(
                        title = "三按钮纵向堆叠弹窗",
                        subtitle = "外链确认与多操作样式，按钮右对齐纵向排布",
                        leadingIcon = icons.openInNew,
                        leadingTone = AwaraItemTone.Accent,
                        onClick = { showStackedDialog = true },
                    )
                    item(
                        title = "带输入框的弹窗（跳页）",
                        subtitle = "软键盘弹出时在可用空间居中，输入框与底部按钮不被挡住",
                        leadingIcon = icons.edit,
                        leadingTone = AwaraItemTone.Highlight,
                        onClick = { showInputDialog = true },
                    )
                    item(
                        title = "超长内容弹窗",
                        subtitle = "标题与按钮固定，正文在弹窗内部滚动",
                        leadingIcon = icons.info,
                        leadingTone = AwaraItemTone.Neutral,
                        onClick = { showLongDialog = true },
                    )
                }
            }
        }

        item {
            GallerySection("下拉菜单") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box {
                        AwaraFilterChip(
                            label = SortOptions[selectedSortIndex],
                            selected = showSortMenu,
                            onClick = { showSortMenu = true },
                            trailingIcon = icons.arrowDown,
                            role = Role.Button,
                        )
                        AwaraDropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            title = "排序方式",
                        ) {
                            SortOptions.forEachIndexed { index, label ->
                                item(
                                    label = label,
                                    icon =
                                        when (index) {
                                            0 -> icons.clock
                                            1 -> icons.trending
                                            2 -> icons.visibility
                                            else -> icons.like
                                        },
                                    selected = selectedSortIndex == index,
                                    onClick = {
                                        selectedSortIndex = index
                                        snackbarState.show("已切换排序：$label")
                                    },
                                )
                            }
                        }
                    }

                    Box {
                        AwaraButton(
                            text = "更多操作菜单",
                            onClick = { showActionMenu = true },
                            variant = AwaraButtonVariant.Secondary,
                            icon = icons.more,
                        )
                        AwaraDropdownMenu(
                            expanded = showActionMenu,
                            onDismissRequest = { showActionMenu = false },
                        ) {
                            item(
                                label = "分享链接",
                                icon = icons.share,
                                onClick = { snackbarState.show("已复制作品链接", icon = icons.link) },
                            )
                            item(
                                label = "禁用项示例",
                                icon = icons.privateLock,
                                enabled = false,
                                onClick = {},
                            )
                            divider()
                            item(
                                label = "删除本地文件",
                                icon = icons.delete,
                                destructive = true,
                                onClick = { showDeleteDialog = true },
                            )
                        }
                    }

                    Box {
                        AwaraButton(
                            text = "超长可滚菜单",
                            onClick = { showLongMenu = true },
                            variant = AwaraButtonVariant.Subtle,
                        )
                        AwaraDropdownMenu(
                            expanded = showLongMenu,
                            onDismissRequest = { showLongMenu = false },
                            title = "选择倍速或分组",
                        ) {
                            repeat(18) { index ->
                                item(
                                    label = "菜单选项 ${index + 1}",
                                    selected = index == 2,
                                    onClick = { snackbarState.show("已选：菜单选项 ${index + 1}") },
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            GallerySection("底部抽屉与全屏表单") {
                AwaraListGroup(footer = "两者均支持跟手下拉关闭、位置与速度判关、超长内容内部滚动与软键盘避让；可在内部再开弹窗验证返回只关最上层") {
                    item(
                        title = "打开底部抽屉（筛选 + 搜索输入）",
                        subtitle = "支持顶栏/内容下拉关闭、键盘避让与嵌套弹窗",
                        leadingIcon = icons.filter,
                        leadingTone = AwaraItemTone.Accent,
                        onClick = { showFilterSheet = true },
                    )
                    item(
                        title = "打开全屏表单（命名格式与多字段）",
                        subtitle = "下拉时上沿变为 28dp 圆角并换容器底色，支持键盘避让",
                        leadingIcon = icons.edit,
                        leadingTone = AwaraItemTone.Highlight,
                        onClick = { showFormSheet = true },
                    )
                }
            }
        }

        item {
            GallerySection("Snackbar 提示条") {
                AwaraListGroup(footer = "显示在底部导航与悬浮页码条之上，最多带一个操作，支持向下拖动关闭") {
                    switchItem(
                        title = "显示模拟悬浮页码条",
                        subtitle = "开启后可在右下角核对 Snackbar 位于页码条和底栏上方",
                        checked = showMockPaginationBar,
                        onCheckedChange = onShowMockPaginationBarChange,
                    )
                    item(
                        title = "显示普通提示",
                        subtitle = "纯文字短暂提示（3.8 秒自动收起）",
                        leadingIcon = icons.info,
                        leadingTone = AwaraItemTone.Neutral,
                        onClick = { snackbarState.show("已保存当前浏览设置") },
                    )
                    item(
                        title = "显示带图标与单操作的提示",
                        subtitle = "带成功图标和「撤销」按钮（点操作后自动收起）",
                        leadingIcon = icons.checkCircle,
                        leadingTone = AwaraItemTone.Success,
                        onClick = {
                            snackbarState.show(
                                message = "已删除「千本桜 雪夜版」",
                                actionLabel = "撤销",
                                onAction = { snackbarState.show("已恢复该作品", icon = icons.checkCircle) },
                                icon = icons.checkCircleFilled,
                                duration = AwaraSnackbarDuration.Long,
                            )
                        },
                    )
                }
            }
        }
    }

    AwaraAlertDialog(
        visible = showDeleteDialog,
        onDismissRequest = { showDeleteDialog = false },
        title = "删除这个视频？",
        message = "本地文件与下载记录都会被移除，此操作无法撤销。",
        mediaPreview =
            AwaraDialogMediaPreview(
                title = "【MMD】ヒバナ · 4K 60fps 舞台灯光版",
                subtitle = "Source · 1.2 GB · KuroStudio_Official",
                coverModel = sampleCover,
            ),
        actions =
            listOf(
                AwaraDialogAction(
                    label = "取消",
                    role = AwaraDialogActionRole.Cancel,
                    onClick = { showDeleteDialog = false },
                ),
                AwaraDialogAction(
                    label = "删除",
                    role = AwaraDialogActionRole.Destructive,
                    onClick = {
                        showDeleteDialog = false
                        snackbarState.show("已删除示例视频")
                    },
                ),
            ),
    )

    AwaraAlertDialog(
        visible = showStackedDialog,
        onDismissRequest = { showStackedDialog = false },
        title = "即将打开外部链接",
        message = "即将离开 Awara 访问第三方网站，请先核实链接地址安全后再继续。\nhttps://example.com/awara-demo",
        stackedActions = true,
        actions =
            listOf(
                AwaraDialogAction(
                    label = "继续访问",
                    preferred = true,
                    onClick = {
                        showStackedDialog = false
                        snackbarState.show("示例模式不会跳转外部浏览器")
                    },
                ),
                AwaraDialogAction(
                    label = "复制链接",
                    onClick = {
                        showStackedDialog = false
                        snackbarState.show("链接已复制", icon = icons.link)
                    },
                ),
                AwaraDialogAction(
                    label = "取消",
                    role = AwaraDialogActionRole.Cancel,
                    onClick = { showStackedDialog = false },
                ),
            ),
    )

    AwaraAlertDialog(
        visible = showInputDialog,
        onDismissRequest = { showInputDialog = false },
        title = "跳转到指定页",
        message = "共 48 页，请输入 1 至 48 之间的页码。",
        actions =
            listOf(
                AwaraDialogAction(
                    label = "取消",
                    role = AwaraDialogActionRole.Cancel,
                    onClick = { showInputDialog = false },
                ),
                AwaraDialogAction(
                    label = "跳转",
                    preferred = true,
                    onClick = {
                        showInputDialog = false
                        snackbarState.show("已跳转至第 $jumpPageText 页")
                    },
                ),
            ),
    ) {
        AwaraTextField(
            value = jumpPageText,
            onValueChange = { jumpPageText = it },
            label = "目标页码",
            placeholder = "1–48",
            showClearButton = true,
        )
    }

    AwaraAlertDialog(
        visible = showLongDialog,
        onDismissRequest = { showLongDialog = false },
        title = "版本更新说明",
        message =
            List(18) { index ->
                "第 ${index + 1} 条更新记录：统一浮层动效、触控热区、深浅色与软键盘避让行为，确保长内容在弹窗内部顺滑滚动。"
            }.joinToString("\n\n"),
        actions =
            listOf(
                AwaraDialogAction(
                    label = "知道了",
                    preferred = true,
                    onClick = { showLongDialog = false },
                )
            ),
    )

    AwaraBottomSheet(
        visible = showFilterSheet,
        onDismissRequest = { showFilterSheet = false },
        title = "筛选",
        headerAction = {
            AwaraButton(
                text = "嵌套弹窗",
                onClick = { showSheetConfirmDialog = true },
                variant = AwaraButtonVariant.Text,
                size = AwaraButtonSize.Small,
            )
        },
        snackbarHost = { AwaraSnackbarHost(state = sheetSnackbarState) },
        footer = {
            AwaraButton(
                text = "清空",
                onClick = {
                    filterRating = 0
                    filterYear = 0
                    filterTagQuery = ""
                    sheetSnackbarState.show("已清空筛选条件", icon = icons.info)
                },
                variant = AwaraButtonVariant.Subtle,
                size = AwaraButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
            AwaraButton(
                text = "确认",
                onClick = {
                    showFilterSheet = false
                    snackbarState.show("已应用筛选条件", icon = icons.checkCircle)
                },
                variant = AwaraButtonVariant.Primary,
                size = AwaraButtonSize.Large,
                modifier = Modifier.weight(2f),
            )
        },
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Awara.spacing.pageEdge, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AwaraText("评级", style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
            AwaraSegmentedControl(
                options = listOf("全部", "全年龄", "成人"),
                selectedIndex = filterRating,
                onSelect = { filterRating = it },
                modifier = Modifier.fillMaxWidth(),
            )

            AwaraText("年份", style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SampleYears.forEachIndexed { index, year ->
                    AwaraFilterChip(
                        label = year,
                        selected = filterYear == index,
                        onClick = { filterYear = index },
                    )
                }
            }

            AwaraText("标签搜索", style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
            AwaraTextField(
                value = filterTagQuery,
                onValueChange = { filterTagQuery = it },
                placeholder = "搜索标签（支持中/日/英文）",
                leadingIcon = icons.search,
                showClearButton = true,
            )

            AwaraText("候选标签（超长可滚）", style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
            Column(modifier = Modifier.fillMaxWidth()) {
                repeat(12) { index ->
                    if (index > 0) {
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .height(Awara.spacing.hairline)
                                    .background(Awara.colors.separator)
                        )
                    }
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { filterTagQuery = "标签 ${index + 1}" }
                                .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AwaraText(
                            text = "示例标签 #${index + 1}",
                            style = Awara.typography.body,
                            color = Awara.colors.label,
                            maxLines = 1,
                        )
                        AwaraText(
                            text = "用于验证抽屉内部纵向滚动与到顶后无缝下拉关闭",
                            style = Awara.typography.footnote,
                            color = Awara.colors.labelSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        AwaraAlertDialog(
            visible = showSheetConfirmDialog,
            onDismissRequest = { showSheetConfirmDialog = false },
            title = "重置当前筛选？",
            message = "此时按系统返回只关闭这个弹窗，底下的筛选抽屉保持打开。",
            actions =
                listOf(
                    AwaraDialogAction(
                        label = "取消",
                        role = AwaraDialogActionRole.Cancel,
                        onClick = { showSheetConfirmDialog = false },
                    ),
                    AwaraDialogAction(
                        label = "重置",
                        role = AwaraDialogActionRole.Destructive,
                        onClick = {
                            filterRating = 0
                            filterYear = 0
                            filterTagQuery = ""
                            showSheetConfirmDialog = false
                        },
                    ),
                ),
        )
    }

    val isTemplateValid = formTitle.contains("{title}") && formTitle.contains("{id}")
    AwaraFullScreenSheet(
        visible = showFormSheet,
        onDismissRequest = { showFormSheet = false },
        title = "下载视频命名格式",
        confirmLabel = "保存",
        onConfirm = {
            showFormSheet = false
            snackbarState.show("下载命名格式已保存", icon = icons.checkCircle)
        },
        confirmEnabled = isTemplateValid,
        snackbarHost = { AwaraSnackbarHost(state = formSnackbarState) },
        footer = {
            AwaraButton(
                text = "恢复默认",
                onClick = {
                    formTitle = "Iwara - {title} [{id}] [{quality}]"
                    formSnackbarState.show("已恢复默认命名模板", icon = icons.info)
                },
                variant = AwaraButtonVariant.Subtle,
                size = AwaraButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
            AwaraButton(
                text = "测试放弃弹窗",
                onClick = { showDiscardDialog = true },
                variant = AwaraButtonVariant.Secondary,
                size = AwaraButtonSize.Large,
                modifier = Modifier.weight(1f),
            )
        },
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Awara.spacing.pageEdge, vertical = Awara.spacing.content),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AwaraTextField(
                value = formTitle,
                onValueChange = { formTitle = it },
                label = "命名模板",
                supportingText = "必含 {title} 与 {id}，占位符之间要有分隔符",
                isError = !isTemplateValid,
                showClearButton = true,
            )

            AwaraText("插入占位符", style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NamingPlaceholders.forEach { placeholder ->
                    AwaraFilterChip(
                        label = placeholder,
                        selected = formTitle.contains(placeholder),
                        onClick = { formTitle += " $placeholder" },
                    )
                }
            }

            AwaraTextField(
                value = formPattern,
                onValueChange = { formPattern = it },
                label = "匹配测试文件名",
                placeholder = "输入示例文件名以核对正则或模板",
                showClearButton = true,
            )

            AwaraTextField(
                value = formNote,
                onValueChange = { formNote = it },
                label = "补充备注",
                placeholder = "多行输入与键盘避让测试",
                singleLine = false,
                maxLines = 4,
            )

            AwaraListGroup(title = "说明段落（用于超长滚动测试）") {
                repeat(6) { index ->
                    item(
                        title = "命名规则提示 ${index + 1}",
                        subtitle = "向下滚动查看底部的额外输入框，聚焦时该行应自动滚入键盘上方可视区",
                    )
                }
            }

            AwaraTextField(
                value = formExtraField,
                onValueChange = { formExtraField = it },
                label = "底部输入框",
                placeholder = "点击此处验证软键盘弹出后始终可见",
                showClearButton = true,
            )
        }

        AwaraAlertDialog(
            visible = showDiscardDialog,
            onDismissRequest = { showDiscardDialog = false },
            title = "放弃未保存的修改？",
            message = "此时按系统返回只关闭当前确认弹窗，全屏表单不会跟着关闭。",
            actions =
                listOf(
                    AwaraDialogAction(
                        label = "继续编辑",
                        role = AwaraDialogActionRole.Cancel,
                        onClick = { showDiscardDialog = false },
                    ),
                    AwaraDialogAction(
                        label = "放弃",
                        role = AwaraDialogActionRole.Destructive,
                        onClick = {
                            showDiscardDialog = false
                            showFormSheet = false
                        },
                    ),
                ),
        )
    }
}

/** 展示页用于核对 Snackbar 避让关系的 44dp 模拟悬浮页码条。 */
@Composable
internal fun MockFloatingPaginationBar(
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    Row(
        modifier =
            modifier
                .padding(end = 16.dp, bottom = 12.dp)
                .height(44.dp)
                .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(colors.elevated)
                .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraIconButton(
            icon = Awara.icons.scrollToTop,
            contentDescription = "回到顶部",
            onClick = {},
        )
        Box(modifier = Modifier.width(1.dp).height(18.dp).background(colors.separator))
        AwaraText(
            text = "2 / 48",
            style = Awara.typography.subhead.copy(fontWeight = FontWeight.SemiBold),
            color = colors.label,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

private fun createSampleDialogCover(): Bitmap {
    val bitmap = Bitmap.createBitmap(160, 110, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                LinearGradient(
                    0f,
                    0f,
                    160f,
                    110f,
                    intArrayOf(0xFF1F3A68.toInt(), 0xFF6B3FA0.toInt(), 0xFFFF88B8.toInt()),
                    null,
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, 160f, 110f, paint)
    return bitmap
}
