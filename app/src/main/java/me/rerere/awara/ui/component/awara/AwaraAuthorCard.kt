package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.util.formatCompactCount

internal val AUTHOR_CARD_MIN_HEIGHT = 64.dp
internal val AUTHOR_CARD_AVATAR_SIZE = 44.dp
internal val AUTHOR_CARD_HORIZONTAL_PADDING = 14.dp
internal val AUTHOR_CARD_VERTICAL_PADDING = 8.dp
internal val AUTHOR_CARD_CONTENT_GAP = 10.dp
private const val STATS_PLACEHOLDER_DASH = "—"

/**
 * 视频简介区作者卡片：展示 44dp 头像、名字与身份徽标、「N 粉丝　N 个作品」与关注按钮。
 *
 * - 名字超长时优先省略名字，后方身份徽标始终完整显示；
 * - [followerCount] 与 [worksCount] 均未到达时以单行等高骨架占位，单侧到达时缺失侧以 `—` 占位，
 *   数据加载完成后卡片高度与横向排布均不跳动；
 * - 未登录或作者为本人时将 [followState] 或 [onFollowClick] 传为 `null` 即隐藏关注按钮。
 *
 * @param name 作者昵称
 * @param avatarModel 作者头像数据
 * @param badges 展示在作者名旁的标签列表（Iwara 用户身份徽标由 `rememberUserRoleLabelBadges` 提供）
 * @param followerCount 粉丝数；`null` 表示仍在加载或不可用
 * @param worksCount 作品数；`null` 表示仍在加载或不可用
 * @param isStatsLoading 两个数字还没到，显示骨架；传 `false` 时缺的数字显示 `—`
 * @param followState 关注按钮状态；为 `null` 时不显示关注按钮
 * @param onFollowClick 点击关注按钮回调；为 `null` 时不显示关注按钮
 * @param onClick 点击卡片主体回调；为 `null` 时卡片不可点击
 * @param isOnSheet 放在抽屉里。抽屉的底色和卡片一样，这时换成亮一级的
 */
@Composable
fun AwaraAuthorCard(
    name: String,
    avatarModel: Any?,
    modifier: Modifier = Modifier,
    badges: List<AwaraLabelBadge> = emptyList(),
    followerCount: Int? = null,
    worksCount: Int? = null,
    isStatsLoading: Boolean = followerCount == null && worksCount == null,
    followState: AwaraFollowState? = null,
    onFollowClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    isOnSheet: Boolean = false,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val isMaterial = Awara.style == AwaraStyle.Material3
    val shape = RoundedCornerShape(shapes.extraLarge)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val clickableModifier =
        if (onClick != null) {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = if (isMaterial) ripple(bounded = true, color = colors.label) else null,
                role = Role.Button,
                onClick = onClick,
            )
        } else {
            Modifier
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    when {
                        !isOnSheet -> colors.card
                        isMaterial -> colors.elevated
                        else -> colors.cardNested
                    }
                )
                .applePressOverlay(active = !isMaterial && onClick != null && pressed)
                .then(clickableModifier)
                .heightIn(min = AUTHOR_CARD_MIN_HEIGHT)
                .padding(
                    horizontal = AUTHOR_CARD_HORIZONTAL_PADDING,
                    vertical = AUTHOR_CARD_VERTICAL_PADDING,
                ),
        horizontalArrangement = Arrangement.spacedBy(AUTHOR_CARD_CONTENT_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraAvatar(
            model = avatarModel,
            size = AUTHOR_CARD_AVATAR_SIZE,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AwaraUserNameLine(
                name = name,
                badges = badges,
                nameStyle = AwaraVideoIntroDefaults.AuthorNameStyle,
                nameColor = colors.label,
            )

            val statsStyle = AwaraVideoIntroDefaults.AuthorStatsStyle
            if (isStatsLoading) {
                AwaraSkeletonTextLine(
                    widthFraction = 0.58f,
                    style = statsStyle,
                )
            } else {
                val followersText =
                    followerCount?.let(::formatCompactCount) ?: STATS_PLACEHOLDER_DASH
                val worksText = worksCount?.let(::formatCompactCount) ?: STATS_PLACEHOLDER_DASH
                // 360dp 宽下英/日文关注按钮较宽，统计行空间偏紧时允许自动缩至最小字阶 caption2 保住作品数
                BasicText(
                    text =
                        joinFacts(
                            stringResource(R.string.video_author_followers, followersText),
                            stringResource(R.string.video_author_works, worksText),
                        ),
                    style = statsStyle.copy(color = colors.labelSecondary),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    autoSize =
                        TextAutoSize.StepBased(
                            minFontSize = Awara.typography.caption2.fontSize,
                            maxFontSize = statsStyle.fontSize,
                            stepSize = 0.5.sp,
                        ),
                )
            }
        }

        if (followState != null && onFollowClick != null) {
            AwaraFollowButton(
                state = followState,
                onClick = onFollowClick,
                quietColor = if (isOnSheet) colors.fill else colors.fillSecondary,
            )
        }
    }
}

/**
 * [AwaraAuthorCard] 还没到时的占位，大小一样。
 *
 * @param showFollowButton 是否给关注按钮占位
 * @param isOnSheet 放在抽屉里。这时不画卡片的底色，免得和占位块混在一起
 */
@Composable
internal fun AwaraAuthorCardSkeleton(
    modifier: Modifier = Modifier,
    showFollowButton: Boolean = true,
    isOnSheet: Boolean = false,
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Awara.shapes.extraLarge))
                .background(if (isOnSheet) Color.Transparent else Awara.colors.card)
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
                modifier =
                    Modifier.width(rememberFollowButtonWidth()).height(FOLLOW_BUTTON_TOUCH_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                AwaraSkeleton(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(
                                if (isMaterial) FOLLOW_BUTTON_VISUAL_HEIGHT_M3
                                else FOLLOW_BUTTON_VISUAL_HEIGHT_APPLE
                            ),
                    shape = CircleShape,
                    pulseAlpha = pulseAlpha,
                )
            }
        }
    }
}
