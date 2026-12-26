package me.rerere.awara.ui.page.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.component.awara.AwaraBottomBar
import me.rerere.awara.ui.component.awara.AwaraBottomBarItem
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.ext.plus
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraColors
import me.rerere.awara.ui.style.AwaraStyle

private const val LIST_ITEM_COUNT = 40

private val BottomBarItems =
    listOf(
        AwaraBottomBarItem("发现", { it.discover }, { it.discoverFilled }),
        AwaraBottomBarItem("订阅", { it.subscriptions }, { it.subscriptionsFilled }),
        AwaraBottomBarItem("库", { it.library }, { it.libraryFilled }),
        AwaraBottomBarItem("我的", { it.profile }, { it.profileFilled }),
    )

/**
 * 风格框架实验页：切换界面风格，检查状态有没有丢。
 *
 * 滚动位置、输入内容和选中的标签都由这个页面持有，切换后应当原样保留。
 *
 * @param style 当前风格
 * @param onStyleChange 选了另一种风格
 * @param depth 这是第几层，从 1 开始；用来看切换后导航栈还在不在
 * @param onPush 再打开一层
 * @param onBack 返回上一层
 */
@Composable
fun StyleLabPage(
    style: AwaraStyle,
    onStyleChange: (AwaraStyle) -> Unit,
    depth: Int,
    onPush: () -> Unit,
    onBack: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    AwaraPage(
        topBar = {
            AwaraTopBar(
                title = "风格框架 · 第 $depth 层",
                onBack = onBack,
                actions = { AwaraIconButton(Awara.icons.add, "再打开一层", onPush) },
            )
        },
        bottomBar = { AwaraBottomBar(BottomBarItems, selectedTab, { selectedTab = it }) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = innerPadding + pagePadding(),
            verticalArrangement = Arrangement.spacedBy(Awara.spacing.content),
        ) {
            item {
                AwaraSegmentedControl(
                    options = AwaraStyle.entries.map { it.name },
                    selectedIndex = style.ordinal,
                    onSelect = { onStyleChange(AwaraStyle.entries[it]) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item { LabTextField(input, { input = it }) }
            item { AwaraText("当前标签：${BottomBarItems[selectedTab].label}") }
            item { ColorSwatches(Awara.colors) }
            item { TypographySamples() }
            items(LIST_ITEM_COUNT) { index -> LabRow("第 ${index + 1} 行", onPush) }
        }
    }
}

@Composable
private fun pagePadding() =
    PaddingValues(
        horizontal = Awara.spacing.pageEdge,
        vertical = Awara.spacing.content,
    )

@Composable
private fun LabTextField(value: String, onValueChange: (String) -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier =
            Modifier.fillMaxWidth()
                .background(Awara.colors.fillTertiary, RoundedCornerShape(Awara.shapes.medium))
                .padding(Awara.spacing.content),
        textStyle = Awara.typography.body.copy(color = Awara.colors.label),
        cursorBrush = SolidColor(Awara.colors.accent),
        decorationBox = { field ->
            if (value.isEmpty()) {
                AwaraText("输入一些文字再切换风格", color = Awara.colors.labelTertiary)
            }
            field()
        },
    )
}

@Composable
private fun LabRow(text: String, onClick: () -> Unit) {
    AwaraText(
        text = text,
        modifier =
            Modifier.fillMaxWidth()
                .background(Awara.colors.card, RoundedCornerShape(Awara.shapes.extraLarge))
                .clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(16.dp),
        style = Awara.typography.headline,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatches(colors: AwaraColors) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        colors.named().forEach { (name, color) ->
            Column(Modifier.size(width = 80.dp, height = 64.dp)) {
                Box(
                    Modifier.fillMaxWidth()
                        .weight(1f)
                        .background(color, RoundedCornerShape(Awara.shapes.small))
                )
                AwaraText(name, style = Awara.typography.caption2, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TypographySamples() {
    val type = Awara.typography
    Column {
        listOf(
                "largeTitle" to type.largeTitle,
                "title1" to type.title1,
                "title2" to type.title2,
                "title3" to type.title3,
                "barTitle" to type.barTitle,
                "headline" to type.headline,
                "body" to type.body,
                "callout" to type.callout,
                "subhead" to type.subhead,
                "footnote" to type.footnote,
                "caption" to type.caption,
                "caption2" to type.caption2,
            )
            .forEach { (name, style) -> AwaraText("$name 标题 Title 123", style = style) }
    }
}

private fun AwaraColors.named(): List<Pair<String, Color>> =
    listOf(
        "background" to background,
        "backgroundPlain" to backgroundPlain,
        "card" to card,
        "cardNested" to cardNested,
        "elevated" to elevated,
        "floating" to floating,
        "lifted" to lifted,
        "bar" to bar,
        "label" to label,
        "labelSecondary" to labelSecondary,
        "labelTertiary" to labelTertiary,
        "labelQuaternary" to labelQuaternary,
        "separator" to separator,
        "outline" to outline,
        "fill" to fill,
        "fillSecondary" to fillSecondary,
        "fillTertiary" to fillTertiary,
        "fillQuaternary" to fillQuaternary,
        "pressed" to pressed,
        "accent" to accent,
        "accentMuted" to accentMuted,
        "accentSoft" to accentSoft,
        "onAccentSoft" to onAccentSoft,
        "accentContainer" to accentContainer,
        "onAccentContainer" to onAccentContainer,
        "accentFill" to accentFill,
        "onAccent" to onAccent,
        "mediaAccent" to mediaAccent,
        "danger" to danger,
        "dangerSoft" to dangerSoft,
        "onDangerSoft" to onDangerSoft,
        "dangerFill" to dangerFill,
        "onDanger" to onDanger,
        "warning" to warning,
        "warningSoft" to warningSoft,
        "onWarningSoft" to onWarningSoft,
        "success" to success,
        "successSoft" to successSoft,
        "onSuccessSoft" to onSuccessSoft,
        "highlight" to highlight,
        "highlightSoft" to highlightSoft,
        "onHighlightSoft" to onHighlightSoft,
        "like" to like,
        "likeSoft" to likeSoft,
        "onLikeSoft" to onLikeSoft,
        "teal" to teal,
        "neutral" to neutral,
        "snackbar" to snackbar,
        "onSnackbar" to onSnackbar,
        "snackbarAccent" to snackbarAccent,
        "scrim" to scrim,
    )
