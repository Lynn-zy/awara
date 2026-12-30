package me.rerere.awara.ui.component.awara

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val USER_ROW_MIN_HEIGHT = 62.dp
private val USER_ROW_AVATAR_SIZE = 44.dp
private val USER_ROW_HORIZONTAL_PADDING = 16.dp
private val USER_ROW_VERTICAL_PADDING = 10.dp
private val MATERIAL_USER_ROW_GAP = 14.dp
private val APPLE_USER_ROW_GAP = 12.dp

/**
 * 通用平铺用户列表行（点赞列表、关注/粉丝、好友与用户搜索共用）。
 *
 * 左侧为 44dp 圆形头像，中间为名字（含身份徽标，名字过长时省略并保住徽标）与次要说明（如 `@username`），
 * 右侧可放置关注按钮等操作控件；点按右侧控件不会触发整行点击。
 *
 * @param name 展示名称
 * @param avatarModel 头像数据源，为空时由 [AwaraAvatar] 显示网站默认头像
 * @param badges 展示在名字后的标签列表
 * @param subtitle 可选第二行说明（如 `@username` 或 `@username · 我`）
 * @param trailing 可选右侧操作控件（如 [AwaraFollowButton]）
 * @param onClick 点击整行回调；为 null 时不可点击
 */
@Composable
fun AwaraUserRow(
    name: String,
    avatarModel: Any?,
    modifier: Modifier = Modifier,
    badges: List<AwaraLabelBadge> = emptyList(),
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val contentGap = if (isMaterial) MATERIAL_USER_ROW_GAP else APPLE_USER_ROW_GAP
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
                .heightIn(min = USER_ROW_MIN_HEIGHT)
                .applePressOverlay(active = !isMaterial && onClick != null && pressed)
                .then(clickableModifier)
                .padding(horizontal = USER_ROW_HORIZONTAL_PADDING, vertical = USER_ROW_VERTICAL_PADDING),
        horizontalArrangement = Arrangement.spacedBy(contentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraAvatar(model = avatarModel, size = USER_ROW_AVATAR_SIZE)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AwaraUserNameLine(
                name = name,
                badges = badges,
                nameStyle = Awara.typography.body.copy(fontWeight = FontWeight.Medium),
                nameColor = colors.label,
            )
            if (!subtitle.isNullOrBlank()) {
                AwaraText(
                    text = subtitle,
                    style = Awara.typography.footnote,
                    color = colors.labelSecondary,
                    maxLines = 1,
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * [AwaraUserRow] 之间的缩进细分隔线，从头像右侧正文列起点开始。
 */
@Composable
fun AwaraUserRowDivider(modifier: Modifier = Modifier) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val gap = if (isMaterial) MATERIAL_USER_ROW_GAP else APPLE_USER_ROW_GAP
    HorizontalDivider(
        modifier =
            modifier.padding(
                start = USER_ROW_HORIZONTAL_PADDING + USER_ROW_AVATAR_SIZE + gap,
                end = if (isMaterial) USER_ROW_HORIZONTAL_PADDING else 0.dp,
            ),
        thickness = Awara.spacing.hairline,
        color = Awara.colors.separator,
    )
}

/**
 * 用户列表骨架屏，尺寸与行高对齐 [AwaraUserRow] 与 [AwaraFollowButton]。
 *
 * @param itemCount 展示的骨架行数，默认 6 行
 * @param scrollable 是否自带垂直滚动（嵌入 `AwaraBottomSheet(scrollable = false)` 时保持为 true 以支持下拉关闭）
 */
@Composable
fun AwaraUserListSkeleton(
    modifier: Modifier = Modifier,
    itemCount: Int = 6,
    scrollable: Boolean = true,
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    val isMaterial = Awara.style == AwaraStyle.Material3
    val contentGap = if (isMaterial) MATERIAL_USER_ROW_GAP else APPLE_USER_ROW_GAP
    val buttonWidth = rememberFollowButtonWidth()
    val buttonHeight =
        if (isMaterial) FOLLOW_BUTTON_VISUAL_HEIGHT_M3 else FOLLOW_BUTTON_VISUAL_HEIGHT_APPLE

    val containerModifier =
        if (scrollable) modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        else modifier.fillMaxWidth()

    Box(modifier = containerModifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            repeat(itemCount) { index ->
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = USER_ROW_MIN_HEIGHT)
                            .padding(
                                horizontal = USER_ROW_HORIZONTAL_PADDING,
                                vertical = USER_ROW_VERTICAL_PADDING,
                            ),
                    horizontalArrangement = Arrangement.spacedBy(contentGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AwaraSkeleton(
                        modifier = Modifier.size(USER_ROW_AVATAR_SIZE),
                        shape = CircleShape,
                        pulseAlpha = pulseAlpha,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AwaraSkeletonTextLine(
                            widthFraction = if (index % 2 == 0) 0.50f else 0.38f,
                            style = Awara.typography.body,
                            pulseAlpha = pulseAlpha,
                        )
                        AwaraSkeletonTextLine(
                            widthFraction = 0.30f,
                            style = Awara.typography.footnote,
                            pulseAlpha = pulseAlpha,
                        )
                    }
                    AwaraSkeleton(
                        modifier = Modifier.width(buttonWidth).height(buttonHeight),
                        shape = CircleShape,
                        pulseAlpha = pulseAlpha,
                    )
                }
                if (index < itemCount - 1) {
                    AwaraUserRowDivider()
                }
            }
        }
    }
}
