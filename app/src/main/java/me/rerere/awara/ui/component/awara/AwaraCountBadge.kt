package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

private const val MAX_DISPLAY_BADGE_COUNT = 99
private val REGULAR_BADGE_HEIGHT = 22.dp
private val REGULAR_BADGE_HORIZONTAL_PADDING = 7.dp
private val COMPACT_BADGE_HEIGHT = 18.dp
private val COMPACT_BADGE_HORIZONTAL_PADDING = 5.dp

/**
 * 格式化红点数字角标显示文案；超过 99 时截断为 `99+`，非正数返回 `null`。
 *
 * @param count 原始未读或待处理数量
 * @return 可直接展示的徽标文案，无需显示时返回 `null`
 */
internal fun formatBadgeCount(count: Int): String? =
    when {
        count <= 0 -> null
        count > MAX_DISPLAY_BADGE_COUNT -> "${MAX_DISPLAY_BADGE_COUNT}+"
        else -> count.toString()
    }

/**
 * 语义未读/待处理数字胶囊徽标（如私信和通知行尾未读数、好友块右上角请求数）。
 *
 * 两种风格均使用 `dangerFill` 实心红底与 `onDanger` 文字，确保深浅主题下满足高对比度；
 * 当 [count] 非正数时不渲染任何内容。
 *
 * @param count 数量，大于 0 时显示，大于 99 显示 `99+`
 * @param compact `true` 用于卡片/按钮右上角紧凑角标，`false` 用于列表行尾标准未读徽标
 * @param accessibilityLabel 可选读屏说明；提供时替代纯数字朗读
 */
@Suppress("DEPRECATION")
@Composable
fun AwaraCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    accessibilityLabel: String? = null,
) {
    val label = formatBadgeCount(count) ?: return
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val height = if (compact) COMPACT_BADGE_HEIGHT else REGULAR_BADGE_HEIGHT
    val horizontalPadding =
        if (compact) COMPACT_BADGE_HORIZONTAL_PADDING else REGULAR_BADGE_HORIZONTAL_PADDING
    val baseStyle = if (compact) Awara.typography.caption2 else Awara.typography.caption
    val textStyle =
        baseStyle.copy(
            fontFamily = if (isMaterial) AwaraFonts.Brand else baseStyle.fontFamily,
            fontWeight = if (isMaterial) FontWeight.Bold else FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )

    val semanticsModifier =
        if (accessibilityLabel != null) {
            Modifier.clearAndSetSemantics { contentDescription = accessibilityLabel }
        } else {
            Modifier
        }

    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = height)
                .height(height)
                .clip(CircleShape)
                .background(colors.dangerFill)
                .padding(horizontal = horizontalPadding)
                .then(semanticsModifier),
        contentAlignment = Alignment.Center,
    ) {
        AwaraText(
            text = label,
            style = textStyle,
            color = colors.onDanger,
            maxLines = 1,
        )
    }
}
