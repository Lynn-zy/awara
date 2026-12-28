package me.rerere.awara.ui.component.awara

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/**
 * 视频简介区排版与骨架屏共用的单一尺寸与字阶真源。
 *
 * 视频简介页（#75）、[AwaraAuthorCard] 与 [AwaraVideoIntroSkeleton] 均单向引用这里的间距与文字样式，
 * 确保骨架替换为真实内容后各区块位置与高度一致、竖屏半屏播放器预留高度不跳动。
 */
object AwaraVideoIntroDefaults {
    val HorizontalPadding: Dp = 16.dp
    val TopPadding: Dp = 14.dp
    val StatTopSpacing: Dp = 6.dp
    val DescriptionTopSpacing: Dp = 10.dp
    val ActionRowTopSpacing: Dp = 16.dp
    val ActionRowBottomSpacing: Dp = 18.dp
    val AuthorCardBottomSpacing: Dp = 16.dp
    val TagRowBottomPadding: Dp = 20.dp

    /**
     * [AwaraFoldableText] 与 [AwaraVideoActionRow] 之间的布局间距：
     * 折叠态两行简介为承接 48dp 触控热区在底部自带 8dp 透明补白，扣除后视觉间距恰为 [ActionRowTopSpacing]（16dp）。
     */
    val DescriptionToActionSpacing: Dp = ActionRowTopSpacing - 8.dp

    /**
     * [AwaraAuthorCard] 与 [AwaraTagFlow] 之间的布局间距：
     * 标签芯片自带上下各 8dp 透明触控补白，因此布局间距取 `AuthorCardBottomSpacing - 8dp` 令视觉间距恰为 16dp。
     */
    val AuthorToTagFlowSpacing: Dp = AuthorCardBottomSpacing - 8.dp

    /** [AwaraTagFlow] 底部额外留白：扣除芯片底部自带 8dp 透明触控补白后视觉底部留白恰为 20dp。 */
    val TagFlowBottomSpacing: Dp = TagRowBottomPadding - 8.dp

    /**
     * 视频标题样式：Material 3 在 `Awara.typography.title3`（18sp）基础上加粗至 Bold (700) 并收紧字距至
     * `-0.015em`（对齐原型 `.intro-title`）；Apple 保持 `Awara.typography.title3` 原取值。
     */
    val TitleStyle: TextStyle
        @Composable
        get() =
            if (Awara.style == AwaraStyle.Material3) {
                Awara.typography.title3.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.015).em,
                )
            } else {
                Awara.typography.title3
            }

    /** 播放次数、时间与点赞人数统计行字阶。 */
    val StatStyle: TextStyle
        @Composable
        get() = Awara.typography.footnote.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE)

    /** 简介正文字阶。 */
    val DescriptionStyle: TextStyle
        @Composable get() = Awara.typography.subhead

    /** 作者卡片名字字阶。 */
    val AuthorNameStyle: TextStyle
        @Composable get() = Awara.typography.headline

    /** 作者卡片粉丝数与作品数统计行字阶。 */
    val AuthorStatsStyle: TextStyle
        @Composable
        get() = Awara.typography.footnote.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE)
}
