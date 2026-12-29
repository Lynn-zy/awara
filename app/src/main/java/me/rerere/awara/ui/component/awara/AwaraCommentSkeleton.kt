package me.rerere.awara.ui.component.awara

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara

private val SKELETON_ACTION_PILL_HEIGHT = 12.dp
private val SKELETON_ACTION_PILL_WIDTH = 44.dp

/**
 * 单条评论骨架占位，与 [AwaraCommentItem] 共享 [AwaraCommentDefaults] 全部边距、头像尺寸、
 * 头部高度、正文字阶与操作行高度，加载完成后直接替换不跳高。
 *
 * @param bodyLineWidthFractions 骨架正文各行的宽度比例列表（如两行 `listOf(0.94f, 0.60f)`）
 * @param nameWidthFraction 顶部作者名占位宽度比例
 * @param showTopDivider 是否在顶部绘制组间分隔线
 * @param showActionRowPlaceholder 是否保留底部操作行占位（与带「回复」操作行的真实评论等高）
 * @param pulseAlpha 可选共享呼吸透明度状态
 */
@Composable
fun AwaraCommentItemSkeleton(
    modifier: Modifier = Modifier,
    bodyLineWidthFractions: List<Float> = listOf(0.94f, 0.60f),
    nameWidthFraction: Float = 0.34f,
    showTopDivider: Boolean = false,
    showActionRowPlaceholder: Boolean = true,
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    Column(modifier = modifier.fillMaxWidth().clearAndSetSemantics {}) {
        if (showTopDivider) {
            AwaraCommentDivider()
        }
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = AwaraCommentDefaults.ThreadHorizontalPadding,
                        end = AwaraCommentDefaults.ThreadHorizontalPadding,
                        top = AwaraCommentDefaults.ThreadTopPadding,
                        bottom = AwaraCommentDefaults.ThreadBottomPadding,
                    ),
            horizontalArrangement = Arrangement.spacedBy(AwaraCommentDefaults.AvatarToBodyGap),
            verticalAlignment = Alignment.Top,
        ) {
            AwaraSkeleton(
                modifier = Modifier.size(AwaraCommentDefaults.TopLevelAvatarSize),
                shape = CircleShape,
                pulseAlpha = pulseAlpha,
            )

            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth().heightIn(min = AwaraCommentDefaults.HeaderMinHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    AwaraSkeletonTextLine(
                        widthFraction = nameWidthFraction,
                        style = AwaraCommentDefaults.AuthorNameStyle,
                        pulseAlpha = pulseAlpha,
                    )
                }

                Spacer(modifier = Modifier.height(AwaraCommentDefaults.BodyTopSpacing))
                AwaraSkeletonTextLines(
                    widthFractions = bodyLineWidthFractions,
                    style = AwaraCommentDefaults.BodyStyle,
                    pulseAlpha = pulseAlpha,
                )

                if (showActionRowPlaceholder) {
                    Spacer(modifier = Modifier.height(AwaraCommentDefaults.ActionRowTopSpacing))
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(AwaraCommentDefaults.ActionRowVisualHeight),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        AwaraSkeleton(
                            modifier =
                                Modifier.size(
                                    width = SKELETON_ACTION_PILL_WIDTH,
                                    height = SKELETON_ACTION_PILL_HEIGHT,
                                ),
                            shape = RoundedCornerShape(Awara.shapes.extraSmall),
                            pulseAlpha = pulseAlpha,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 评论列表整块骨架屏：默认 5 条，奇偶行错落 2 行 / 1 行正文，组间带统一分隔线。
 *
 * @param itemCount 展示的骨架评论条数，默认 5 条
 */
@Composable
fun AwaraCommentListSkeleton(
    modifier: Modifier = Modifier,
    itemCount: Int = 5,
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    Column(modifier = modifier.fillMaxWidth().clearAndSetSemantics {}) {
        repeat(itemCount) { index ->
            val bodyLines = if (index % 2 == 0) listOf(0.94f, 0.60f) else listOf(0.88f)
            val nameWidth = if (index % 2 == 0) 0.36f else 0.28f
            AwaraCommentItemSkeleton(
                bodyLineWidthFractions = bodyLines,
                nameWidthFraction = nameWidth,
                showTopDivider = index > 0,
                pulseAlpha = pulseAlpha,
            )
        }
    }
}
