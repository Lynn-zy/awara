package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val MATERIAL_CHOICE_ROW_MIN_HEIGHT = 52.dp
private val APPLE_CHOICE_ROW_MIN_HEIGHT = 50.dp

/**
 * 底部抽屉内单条可勾选项数据。
 *
 * @property key 稳定唯一键（用于标识点击目标）
 * @property title 主标题
 * @property subtitle 可选副标题
 * @property selected 当前是否选中
 */
@Immutable
data class AwaraSheetChoiceItem(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val selected: Boolean = false,
)

/**
 * 底部抽屉内的分区标题。
 *
 * Material 3 采用 `subhead` 加粗强调色（与分组列表标题一致），Apple 采用 `footnote` 次级标签色。
 *
 * @param text 分区标题文案
 * @param modifier 外部布局修饰符
 */
@Composable
fun AwaraSheetSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val style =
        when (Awara.style) {
            AwaraStyle.Material3 -> Awara.typography.subhead.copy(fontWeight = FontWeight.Bold)
            AwaraStyle.Apple -> Awara.typography.footnote
        }
    val color =
        when (Awara.style) {
            AwaraStyle.Material3 -> colors.accent
            AwaraStyle.Apple -> colors.labelSecondary
        }
    AwaraText(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        modifier = modifier,
    )
}

/**
 * 底部抽屉内的多选勾选列表。
 *
 * Material 3 采用通透平铺 `.sheet-list`（16dp 圆角、选中态柔和强调色底与加粗文字）；
 * Apple 采用抽屉内嵌套圆角卡片（`cardNested` 底色、细分隔线与右侧强调色勾号）。
 *
 * @param items 可勾选项列表
 * @param onItemClick 点击某项时回调对应 [AwaraSheetChoiceItem.key]
 * @param modifier 外部布局修饰符
 */
@Composable
fun AwaraSheetChoiceList(
    items: List<AwaraSheetChoiceItem>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialSheetChoiceList(items, onItemClick, modifier)
        AwaraStyle.Apple -> AppleSheetChoiceList(items, onItemClick, modifier)
    }
}

@Composable
private fun MaterialSheetChoiceList(
    items: List<AwaraSheetChoiceItem>,
    onItemClick: (String) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEach { item ->
            MaterialSheetChoiceRow(item = item, onClick = { onItemClick(item.key) })
        }
    }
}

@Composable
private fun AppleSheetChoiceList(
    items: List<AwaraSheetChoiceItem>,
    onItemClick: (String) -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Awara.spacing.pageEdge)
                .clip(RoundedCornerShape(Awara.shapes.extraLarge))
                .background(colors.cardNested)
    ) {
        items.forEachIndexed { index, item ->
            AppleSheetChoiceRow(item = item, onClick = { onItemClick(item.key) })
            if (index < items.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = Awara.spacing.hairline,
                    color = colors.separator,
                )
            }
        }
    }
}

@Composable
private fun MaterialSheetChoiceRow(
    item: AwaraSheetChoiceItem,
    onClick: () -> Unit,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val backgroundColor by
        animateColorAsState(
            targetValue = if (item.selected) colors.accentSoft else colors.accentSoft.faded(),
            animationSpec = Awara.motion.fade.spec(),
            label = "material_sheet_choice_bg",
        )
    val titleColor = if (item.selected) colors.onAccentSoft else colors.label
    val subtitleColor = if (item.selected) colors.onAccentSoft else colors.labelSecondary

    SheetChoiceRowLayout(
        item = item,
        titleStyle =
            Awara.typography.body.copy(
                fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Normal
            ),
        titleColor = titleColor,
        subtitleColor = subtitleColor,
        checkIconSize = 20.dp,
        checkTint = titleColor,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = MATERIAL_CHOICE_ROW_MIN_HEIGHT)
                .clip(RoundedCornerShape(Awara.shapes.large))
                .background(backgroundColor)
                .toggleable(
                    value = item.selected,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = titleColor),
                    onValueChange = { onClick() },
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun AppleSheetChoiceRow(
    item: AwaraSheetChoiceItem,
    onClick: () -> Unit,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    SheetChoiceRowLayout(
        item = item,
        titleStyle = Awara.typography.body,
        titleColor = colors.label,
        subtitleColor = colors.labelSecondary,
        checkIconSize = 18.dp,
        checkTint = colors.accent,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = APPLE_CHOICE_ROW_MIN_HEIGHT)
                .background(if (pressed) colors.fillTertiary else Color.Transparent)
                .toggleable(
                    value = item.selected,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = null,
                    onValueChange = { onClick() },
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun SheetChoiceRowLayout(
    item: AwaraSheetChoiceItem,
    titleStyle: androidx.compose.ui.text.TextStyle,
    titleColor: Color,
    subtitleColor: Color,
    checkIconSize: androidx.compose.ui.unit.Dp,
    checkTint: Color,
    modifier: Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AwaraText(
                text = item.title,
                style = titleStyle,
                color = titleColor,
                maxLines = 1,
            )
            if (item.subtitle != null) {
                AwaraText(
                    text = item.subtitle,
                    style = Awara.typography.caption,
                    color = subtitleColor,
                    maxLines = 1,
                )
            }
        }
        if (item.selected) {
            Icon(
                imageVector = Awara.icons.check,
                contentDescription = null,
                modifier = Modifier.size(checkIconSize),
                tint = checkTint,
            )
        }
    }
}
