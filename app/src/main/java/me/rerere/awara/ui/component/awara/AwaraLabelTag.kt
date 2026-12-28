package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraColors
import me.rerere.awara.ui.style.AwaraStyle

private val NAME_LINE_MIN_NAME_WIDTH = 44.dp
private val NAME_LINE_HORIZONTAL_GAP = 6.dp
private val NAME_LINE_BADGE_GAP = 4.dp
private val NAME_LINE_WRAP_VERTICAL_GAP = 4.dp

/** 用户名旁小标签与身份徽标的语义色调。 */
enum class AwaraLabelTagTone {
    /** 中性灰：受限账号、未知自定义角色、已拉黑、「我」。 */
    Neutral,

    /** 强调色：评论中的「作者」等标识。 */
    Accent,

    /** 管理员。 */
    Admin,

    /** 高级版主、版主、社区助理。 */
    Moderator,

    /** 会员。 */
    Premium,

    /** 封禁账号。 */
    Restricted,
}

/**
 * 纯展示用的小标签条目模型。
 *
 * @property label 已本地化的标签文字
 * @property tone 语义色调
 */
data class AwaraLabelBadge(
    val label: String,
    val tone: AwaraLabelTagTone,
)

private fun resolveTagColors(
    tone: AwaraLabelTagTone,
    colors: AwaraColors,
): Pair<Color, Color> =
    when (tone) {
        AwaraLabelTagTone.Neutral -> colors.fillSecondary to colors.labelSecondary
        AwaraLabelTagTone.Accent -> colors.accentSoft to colors.onAccentSoft
        AwaraLabelTagTone.Admin -> colors.roleAdminSoft to colors.onRoleAdminSoft
        AwaraLabelTagTone.Moderator -> colors.roleModeratorSoft to colors.onRoleModeratorSoft
        AwaraLabelTagTone.Premium -> colors.rolePremiumSoft to colors.onRolePremiumSoft
        AwaraLabelTagTone.Restricted -> colors.dangerSoft to colors.onDangerSoft
    }

/**
 * 用户名旁小标签（身份徽标、评论「作者」「我」、作者页「已拉黑」统一共用）。
 *
 * @param text 标签文案；为空时不渲染
 * @param tone 语义色调
 */
@Composable
fun AwaraLabelTag(
    text: String,
    modifier: Modifier = Modifier,
    tone: AwaraLabelTagTone = AwaraLabelTagTone.Neutral,
) {
    if (text.isEmpty()) return
    val isMaterial = Awara.style == AwaraStyle.Material3
    val (containerColor, contentColor) = resolveTagColors(tone, Awara.colors)
    val shape = if (isMaterial) CircleShape else RoundedCornerShape(Awara.shapes.extraSmall)
    // 原型标签在 11sp 档位收紧字重与微调字距（M3: 0.2sp，Apple 保持 caption2 默认字距）
    val textStyle =
        if (isMaterial) {
            Awara.typography.caption2.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
            )
        } else {
            Awara.typography.caption2.copy(fontWeight = FontWeight.Bold)
        }

    Box(
        modifier =
            modifier
                .clip(shape)
                .background(containerColor)
                .padding(
                    horizontal = if (isMaterial) 8.dp else 6.dp,
                    vertical = if (isMaterial) 1.dp else 2.dp,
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
 * 名字与徽标组合行：名字超长时优先省略名字，后方徽标始终完整显示。
 *
 * 在 360dp 窄屏配合英/日文多个较长徽标（如「Senior Moderator + Premium」）导致同一行无法同时
 * 留出可读名字宽度时，自动将徽标折至下一行流式排布，避免挤没名字或裁断徽标。
 *
 * @param name 用户展示名称
 * @param badges 展示在名字后的标签列表
 * @param nameStyle 名字字阶样式
 * @param nameColor 名字颜色
 * @param extraTag 可选追加标签槽位（如评论「作者」「我」或「已拉黑」）
 */
@Composable
fun AwaraUserNameLine(
    name: String,
    modifier: Modifier = Modifier,
    badges: List<AwaraLabelBadge> = emptyList(),
    nameStyle: TextStyle = Awara.typography.headline,
    nameColor: Color = Awara.colors.label,
    extraTag: (@Composable () -> Unit)? = null,
) {
    val visibleBadges = badges.filter { it.label.isNotEmpty() }
    if (visibleBadges.isEmpty() && extraTag == null) {
        AwaraText(
            text = name,
            style = nameStyle,
            color = nameColor,
            maxLines = 1,
            modifier = modifier,
        )
        return
    }

    Layout(
        modifier = modifier,
        content = {
            AwaraText(
                text = name,
                style = nameStyle,
                color = nameColor,
                maxLines = 1,
            )
            visibleBadges.forEach { badge ->
                AwaraLabelTag(text = badge.label, tone = badge.tone)
            }
            if (extraTag != null) {
                extraTag()
            }
        },
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val gapPx = NAME_LINE_HORIZONTAL_GAP.roundToPx()
        val badgeGapPx = NAME_LINE_BADGE_GAP.roundToPx()
        val wrapGapPx = NAME_LINE_WRAP_VERTICAL_GAP.roundToPx()
        val minNamePx = NAME_LINE_MIN_NAME_WIDTH.roundToPx()

        val nameMeasurable = measurables.first()
        val tagPlaceables = measurables.drop(1).map { it.measure(Constraints(maxWidth = maxWidth)) }
        val tagsTotalWidth =
            tagPlaceables.sumOf { it.width } +
                (tagPlaceables.size - 1).coerceAtLeast(0) * badgeGapPx

        val remainingForName =
            maxWidth - tagsTotalWidth - if (tagPlaceables.isNotEmpty()) gapPx else 0
        val fitsInline =
            tagPlaceables.isEmpty() ||
                maxWidth == Constraints.Infinity ||
                remainingForName >= minNamePx

        if (fitsInline) {
            val nameMaxWidth =
                if (maxWidth == Constraints.Infinity) Constraints.Infinity
                else remainingForName.coerceAtLeast(0)
            val namePlaceable = nameMeasurable.measure(Constraints(maxWidth = nameMaxWidth))
            val totalWidth =
                (namePlaceable.width +
                        (if (tagPlaceables.isNotEmpty()) gapPx + tagsTotalWidth else 0))
                    .coerceIn(constraints.minWidth, maxWidth)
            val totalHeight =
                maxOf(namePlaceable.height, tagPlaceables.maxOfOrNull { it.height } ?: 0)
                    .coerceIn(constraints.minHeight, constraints.maxHeight)

            layout(totalWidth, totalHeight) {
                namePlaceable.placeRelative(0, (totalHeight - namePlaceable.height) / 2)
                var x = namePlaceable.width + gapPx
                tagPlaceables.forEach { tag ->
                    tag.placeRelative(x, (totalHeight - tag.height) / 2)
                    x += tag.width + badgeGapPx
                }
            }
        } else {
            val namePlaceable = nameMeasurable.measure(Constraints(maxWidth = maxWidth))
            val tagRows = packWrappedRows(tagPlaceables, maxWidth, badgeGapPx)
            val rowHeights = tagRows.map { row -> row.maxOf { it.height } }
            val rowsWidth =
                tagRows.maxOfOrNull { row ->
                    row.sumOf { it.width } + (row.size - 1).coerceAtLeast(0) * badgeGapPx
                } ?: 0
            val totalWidth =
                maxOf(namePlaceable.width, rowsWidth).coerceIn(constraints.minWidth, maxWidth)
            val tagsBlockHeight =
                rowHeights.sum() + (rowHeights.size - 1).coerceAtLeast(0) * wrapGapPx
            val totalHeight =
                (namePlaceable.height + wrapGapPx + tagsBlockHeight)
                    .coerceIn(constraints.minHeight, constraints.maxHeight)

            layout(totalWidth, totalHeight) {
                namePlaceable.placeRelative(0, 0)
                var y = namePlaceable.height + wrapGapPx
                tagRows.forEachIndexed { rowIndex, row ->
                    val rowHeight = rowHeights[rowIndex]
                    var x = 0
                    row.forEach { tag ->
                        tag.placeRelative(x, y + (rowHeight - tag.height) / 2)
                        x += tag.width + badgeGapPx
                    }
                    y += rowHeight + wrapGapPx
                }
            }
        }
    }
}

private fun packWrappedRows(
    placeables: List<Placeable>,
    maxWidth: Int,
    gapPx: Int,
): List<List<Placeable>> {
    val rows = mutableListOf<MutableList<Placeable>>()
    var currentRow = mutableListOf<Placeable>()
    var currentWidth = 0
    for (item in placeables) {
        val needed = if (currentRow.isEmpty()) item.width else currentWidth + gapPx + item.width
        if (currentRow.isNotEmpty() && needed > maxWidth) {
            rows.add(currentRow)
            currentRow = mutableListOf(item)
            currentWidth = item.width
        } else {
            currentRow.add(item)
            currentWidth = needed
        }
    }
    if (currentRow.isNotEmpty()) rows.add(currentRow)
    return rows
}
