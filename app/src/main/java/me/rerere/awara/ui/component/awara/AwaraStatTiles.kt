package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private const val STAT_COUNT_PLACEHOLDER = "—"
private val STAT_TILE_VERTICAL_PADDING = 15.dp
private val STAT_TILE_HORIZONTAL_PADDING = 6.dp
private val STAT_BADGE_GAP = 2.dp
private val STAT_BADGE_RISE = 7.dp
private val APPLE_DIVIDER_VERTICAL_PADDING = 14.dp

/**
 * 水平分段数字统计块中的一项（如关注、粉丝、好友）。
 *
 * @property label 底部说明标签
 * @property count 实得数字；尚未加载或加载失败时传 `null`，界面以占位横线呈现而不显示成 `0`
 * @property badgeCount 可选右上角待处理红标数字（如待处理好友请求数），大于 0 时显示
 * @property badgeAccessibilityLabel 可选红标读屏文案，与标签及数字合并朗读
 * @property onClick 点击该统计块时回调
 */
@Immutable
data class AwaraStatTileItem(
    val label: String,
    val count: Int?,
    val badgeCount: Int = 0,
    val badgeAccessibilityLabel: String? = null,
    val onClick: () -> Unit,
)

/**
 * 水平等宽数字统计块容器（用于「我的」页关注、粉丝、好友三格）。
 *
 * Material 3 画成 2dp 微缝隔开的独立分段圆角块（两端外角 `extraLarge`，内角 `extraSmall`），
 * Apple 画成整块圆角卡片配细竖分隔线。未加载到或加载失败的计数保持同字阶占位横线，数据返回后原地更新不跳高。
 *
 * @param items 统计项列表，等宽均分整行
 */
@Composable
fun AwaraStatTiles(
    items: List<AwaraStatTileItem>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialStatTiles(items, modifier)
        AwaraStyle.Apple -> AppleStatTiles(items, modifier)
    }
}

@Composable
private fun MaterialStatTiles(
    items: List<AwaraStatTileItem>,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val spacing = Awara.spacing

    Row(
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(spacing.row),
    ) {
        items.forEachIndexed { index, item ->
            val isFirst = index == 0
            val isLast = index == items.lastIndex
            val startRadius = if (isFirst) shapes.extraLarge else shapes.extraSmall
            val endRadius = if (isLast) shapes.extraLarge else shapes.extraSmall
            val tileShape =
                RoundedCornerShape(
                    topStart = startRadius,
                    bottomStart = startRadius,
                    topEnd = endRadius,
                    bottomEnd = endRadius,
                )
            StatTileCell(
                item = item,
                shape = tileShape,
                backgroundColor = colors.card,
                numberStyle = Awara.typography.barTitle,
                useRipple = true,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun AppleStatTiles(
    items: List<AwaraStatTileItem>,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val spacing = Awara.spacing

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
                .clip(RoundedCornerShape(shapes.extraLarge))
                .background(colors.card),
    ) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                VerticalDivider(
                    modifier =
                        Modifier.fillMaxHeight()
                            .padding(vertical = APPLE_DIVIDER_VERTICAL_PADDING),
                    thickness = spacing.hairline,
                    color = colors.separator,
                )
            }
            StatTileCell(
                item = item,
                shape = RectangleShape,
                backgroundColor = Color.Transparent,
                numberStyle = Awara.typography.title2,
                useRipple = false,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun StatTileCell(
    item: AwaraStatTileItem,
    shape: Shape,
    backgroundColor: Color,
    numberStyle: TextStyle,
    useRipple: Boolean,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val countText = item.count?.toString() ?: STAT_COUNT_PLACEHOLDER
    val countColor = if (item.count != null) colors.label else colors.labelTertiary

    Box(
        modifier =
            modifier
                .clip(shape)
                .background(backgroundColor)
                .applePressOverlay(active = !useRipple && pressed)
                .clickable(
                    interactionSource = interactionSource,
                    indication = if (useRipple) ripple(bounded = true, color = colors.label) else null,
                    role = Role.Button,
                    onClick = item.onClick,
                ),
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(
                        horizontal = STAT_TILE_HORIZONTAL_PADDING,
                        vertical = STAT_TILE_VERTICAL_PADDING,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box {
                AwaraText(
                    text = countText,
                    style =
                        numberStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    color = countColor,
                    maxLines = 1,
                    modifier =
                        if (item.count == null) Modifier.clearAndSetSemantics {} else Modifier,
                )
                if (item.badgeCount > 0) {
                    AwaraCountBadge(
                        count = item.badgeCount,
                        compact = true,
                        accessibilityLabel = item.badgeAccessibilityLabel,
                        modifier = Modifier.align(Alignment.TopEnd).besideNumber(),
                    )
                }
            }
            AwaraText(
                text = item.label,
                style = Awara.typography.footnote.copy(textAlign = TextAlign.Center),
                color = colors.labelSecondary,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 角标挂在数字右上角外面，不占地方，数字因此始终居中。 */
private fun Modifier.besideNumber(): Modifier = layout { measurable, constraints ->
    val badge = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    layout(0, 0) { badge.placeRelative(STAT_BADGE_GAP.roundToPx(), -STAT_BADGE_RISE.roundToPx()) }
}
