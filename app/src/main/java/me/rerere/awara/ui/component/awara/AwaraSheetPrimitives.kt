package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Indication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

private val MATERIAL_CHOICE_ROW_MIN_HEIGHT = 52.dp
private val APPLE_CHOICE_ROW_MIN_HEIGHT = 50.dp

/**
 * 底部抽屉内单条可勾选项数据。
 *
 * @property key 稳定唯一键（用于标识点击目标）
 * @property title 主标题
 * @property subtitle 可选副标题
 * @property selected 当前是否选中
 * @property enabled 能不能选
 * @property trailingText 写在行尾的说明，例如「已下载」。有它时不显示勾
 */
@Immutable
data class AwaraSheetChoiceItem(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    val trailingText: String? = null,
)

/**
 * 底部抽屉内的分区标题。
 *
 * Material 3 采用 `subhead` 加粗（与分组列表标题一致），Apple 采用 `footnote`；都用次级标签色，强调色留给能点的和选中的。
 *
 * @param text 分区标题文案
 * @param modifier 外部布局修饰符
 */
@Composable
fun AwaraSheetSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val style =
        when (Awara.style) {
            AwaraStyle.Material3 -> Awara.typography.subhead.copy(fontWeight = FontWeight.Bold)
            AwaraStyle.Apple -> Awara.typography.footnote
        }
    AwaraText(
        text = text,
        style = style,
        color = Awara.colors.labelSecondary,
        maxLines = 1,
        modifier = modifier,
    )
}

/**
 * 抽屉标题旁展示的圆角数字胶囊（例如点赞列表总数），使用等宽数字排版避免数字变化抖动。
 *
 * @param text 已格式化的数量文字
 */
@Composable
fun AwaraCountPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val containerColor = if (isMaterial) colors.accentSoft else colors.fillTertiary
    val contentColor = if (isMaterial) colors.onAccentSoft else colors.labelSecondary
    val textStyle =
        if (isMaterial) {
            Awara.typography.caption.copy(
                fontFamily = AwaraFonts.Brand,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            )
        } else {
            Awara.typography.footnote.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            )
        }

    Box(
        modifier =
            modifier
                .clip(CircleShape)
                .background(containerColor)
                .padding(
                    horizontal = if (isMaterial) 10.dp else 9.dp,
                    vertical = if (isMaterial) 2.dp else 1.dp,
                ),
        contentAlignment = Alignment.Center,
    ) {
        AwaraText(
            text = text,
            style = textStyle,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/**
 * 底部抽屉内的勾选列表，默认多选。
 *
 * Material 3 采用通透平铺 `.sheet-list`（16dp 圆角、选中态柔和强调色底与加粗文字）；
 * Apple 采用抽屉内嵌套圆角卡片（`cardNested` 底色、细分隔线与右侧强调色勾号）。
 *
 * @param items 可勾选项列表
 * @param onItemClick 点击某项时回调对应 [AwaraSheetChoiceItem.key]
 * @param modifier 外部布局修饰符
 * @param singleChoice 只能选一项，读屏按单选播报
 */
@Composable
fun AwaraSheetChoiceList(
    items: List<AwaraSheetChoiceItem>,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleChoice: Boolean = false,
) {
    if (items.isEmpty()) return
    AwaraSheetRows(
        count = items.size,
        modifier = if (singleChoice) modifier.selectableGroup() else modifier,
    ) { index ->
        val item = items[index]
        val onClick = { onItemClick(item.key) }
        when (Awara.style) {
            AwaraStyle.Material3 -> MaterialSheetChoiceRow(item, singleChoice, onClick)
            AwaraStyle.Apple -> AppleSheetChoiceRow(item, singleChoice, onClick)
        }
    }
}

/**
 * 抽屉里一组行的外框：Material 3 平铺，Apple 放进圆角卡片、行之间加分隔线。
 *
 * @param count 有几行
 * @param row 画第几行，从 0 开始
 */
@Composable
internal fun AwaraSheetRows(
    count: Int,
    modifier: Modifier = Modifier,
    row: @Composable (index: Int) -> Unit,
) {
    when (Awara.style) {
        AwaraStyle.Material3 ->
            Column(
                modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(count) { row(it) }
            }
        AwaraStyle.Apple ->
            Column(
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = Awara.spacing.pageEdge)
                    .clip(RoundedCornerShape(Awara.shapes.extraLarge))
                    .background(Awara.colors.cardNested)
            ) {
                repeat(count) { index ->
                    row(index)
                    if (index < count - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            thickness = Awara.spacing.hairline,
                            color = Awara.colors.separator,
                        )
                    }
                }
            }
    }
}

@Composable
private fun MaterialSheetChoiceRow(
    item: AwaraSheetChoiceItem,
    singleChoice: Boolean,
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
                .choice(
                    item = item,
                    singleChoice = singleChoice,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = titleColor),
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun AppleSheetChoiceRow(
    item: AwaraSheetChoiceItem,
    singleChoice: Boolean,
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
                .choice(
                    item = item,
                    singleChoice = singleChoice,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

private fun Modifier.choice(
    item: AwaraSheetChoiceItem,
    singleChoice: Boolean,
    interactionSource: MutableInteractionSource,
    indication: Indication?,
    onClick: () -> Unit,
): Modifier =
    if (singleChoice) {
        selectable(
            selected = item.selected,
            interactionSource = interactionSource,
            indication = indication,
            enabled = item.enabled,
            role = Role.RadioButton,
            onClick = onClick,
        )
    } else {
        toggleable(
            value = item.selected,
            interactionSource = interactionSource,
            indication = indication,
            enabled = item.enabled,
            role = Role.Checkbox,
            onValueChange = { onClick() },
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
            modifier =
                Modifier.weight(1f).alpha(if (item.enabled) 1f else DISABLED_CONTENT_ALPHA),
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
        if (item.trailingText != null) {
            AwaraText(
                text = item.trailingText,
                style = Awara.typography.footnote,
                color = Awara.colors.labelSecondary,
                maxLines = 1,
            )
        } else if (item.selected) {
            Icon(
                imageVector = Awara.icons.check,
                contentDescription = null,
                modifier = Modifier.size(checkIconSize),
                tint = checkTint,
            )
        }
    }
}
