package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val TAG_SKELETON_WIDTHS = listOf(78.dp, 54.dp, 60.dp, 58.dp)

/**
 * 视频简介区整块骨架屏：依次对齐两行视频标题、播放数据、两行折叠简介、四个等宽操作按钮、
 * 作者卡片（含关注按钮占位）与一行标签。
 *
 * 与真实内容共享 [AwaraVideoIntroDefaults] 的全部间距、字阶行高与按钮尺寸，对读屏静默。
 *
 * @param showFollowButton 是否渲染作者卡片右侧的关注按钮占位（未登录时传 `false`）
 */
@Composable
fun AwaraVideoIntroSkeleton(
    modifier: Modifier = Modifier,
    showFollowButton: Boolean = true,
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    val colors = Awara.colors
    val shapes = Awara.shapes
    val isMaterial = Awara.style == AwaraStyle.Material3
    val actionShape = RoundedCornerShape(if (isMaterial) shapes.large else shapes.extraLarge)
    val followButtonWidth = rememberFollowButtonWidth()
    val followButtonHeight =
        if (isMaterial) FOLLOW_BUTTON_VISUAL_HEIGHT_M3 else FOLLOW_BUTTON_VISUAL_HEIGHT_APPLE
    val followButtonShape = CircleShape
    val tagShape = if (isMaterial) CircleShape else RoundedCornerShape(shapes.small)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clearAndSetSemantics {}
                .padding(
                    start = AwaraVideoIntroDefaults.HorizontalPadding,
                    end = AwaraVideoIntroDefaults.HorizontalPadding,
                    top = AwaraVideoIntroDefaults.TopPadding,
                    bottom = AwaraVideoIntroDefaults.TagFlowBottomSpacing,
                )
    ) {
        AwaraSkeletonTextLines(
            widthFractions = listOf(0.94f, 0.56f),
            style = AwaraVideoIntroDefaults.TitleStyle,
            pulseAlpha = pulseAlpha,
        )

        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.StatTopSpacing))
        AwaraSkeletonTextLine(
            widthFraction = 0.44f,
            style = AwaraVideoIntroDefaults.StatStyle,
            pulseAlpha = pulseAlpha,
        )

        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.DescriptionTopSpacing))
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = FOLD_TOGGLE_TOUCH_MIN_SIZE),
            contentAlignment = Alignment.TopStart,
        ) {
            AwaraSkeletonTextLines(
                widthFractions = listOf(0.96f, 0.68f),
                style = AwaraVideoIntroDefaults.DescriptionStyle,
                pulseAlpha = pulseAlpha,
            )
        }

        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.DescriptionToActionSpacing))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VIDEO_ACTION_ROW_SPACING),
        ) {
            repeat(4) {
                AwaraSkeleton(
                    modifier = Modifier.weight(1f).height(VIDEO_ACTION_BUTTON_MIN_HEIGHT),
                    shape = actionShape,
                    pulseAlpha = pulseAlpha,
                )
            }
        }

        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.ActionRowBottomSpacing))
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(shapes.extraLarge))
                    .background(colors.card)
                    .heightIn(min = AUTHOR_CARD_MIN_HEIGHT)
                    .padding(
                        horizontal = AUTHOR_CARD_HORIZONTAL_PADDING,
                        vertical = AUTHOR_CARD_VERTICAL_PADDING,
                    ),
            horizontalArrangement = Arrangement.spacedBy(AUTHOR_CARD_CONTENT_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AwaraSkeleton(
                modifier = Modifier.size(AUTHOR_CARD_AVATAR_SIZE),
                shape = CircleShape,
                pulseAlpha = pulseAlpha,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                AwaraSkeletonTextLine(
                    widthFraction = 0.44f,
                    style = AwaraVideoIntroDefaults.AuthorNameStyle,
                    pulseAlpha = pulseAlpha,
                )
                AwaraSkeletonTextLine(
                    widthFraction = 0.34f,
                    style = AwaraVideoIntroDefaults.AuthorStatsStyle,
                    pulseAlpha = pulseAlpha,
                )
            }
            if (showFollowButton) {
                Box(
                    modifier = Modifier.width(followButtonWidth).height(FOLLOW_BUTTON_TOUCH_HEIGHT),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraSkeleton(
                        modifier = Modifier.fillMaxWidth().height(followButtonHeight),
                        shape = followButtonShape,
                        pulseAlpha = pulseAlpha,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.AuthorToTagFlowSpacing))
        Row(
            modifier = Modifier.fillMaxWidth().height(TAG_CHIP_TOUCH_MIN_SIZE),
            horizontalArrangement = Arrangement.spacedBy(TAG_FLOW_HORIZONTAL_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TAG_SKELETON_WIDTHS.forEach { width ->
                AwaraSkeleton(
                    modifier = Modifier.width(width).height(TAG_CHIP_VISUAL_HEIGHT),
                    shape = tagShape,
                    pulseAlpha = pulseAlpha,
                )
            }
        }
    }
}
