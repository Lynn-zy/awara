package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val PROFILE_ROW_MIN_HEIGHT = 84.dp
private val PROFILE_AVATAR_SIZE = 56.dp
private val PROFILE_LOADING_INDICATOR_SIZE = 24.dp
private val PROFILE_ROW_CONTENT_GAP = 16.dp
private val PROFILE_ROW_VERTICAL_PADDING = 14.dp

/** 资料行副标题的语义着色。 */
enum class AwaraProfileSubtitleTone {
    /** 常规次要说明（如 `@用户名 · 查看我的主页`、`点击登录`）。 */
    Secondary,

    /** 暂未恢复等可重试提醒。 */
    Warning,

    /** 会话过期等需要重新登录的危险提醒。 */
    Danger,
}

/**
 * 账号资料卡片行，用于「我的」页顶部展示头像、昵称与当前账号会话状态。
 *
 * Material 3 采用无边框圆角卡片配水波纹反馈且无披露箭头；Apple 采用分组圆角卡片，
 * 按下立即叠加按压底色并在松手时淡出，可点击且非加载态时展示右向披露箭头。
 * 长昵称与长用户名最多占两行后省略，避免挤压头像。
 *
 * @param title 主标题（已登录时为昵称，其余状态为会话状态文案）
 * @param avatarModel 可选用户头像数据源；为空时走 [avatarDisplayName] 首字或中性图标占位
 * @param avatarDisplayName 可选用户显示名；传 `null` 时展示中性用户图标占位
 * @param subtitle 可选副标题提示
 * @param subtitleTone 副标题语义色调
 * @param loading 是否处于恢复中等加载态；为 `true` 时行尾展示轻量加载指示器
 * @param onClick 点击回调；为 `null` 时整行不可点击（如恢复中状态）
 */
@Composable
fun AwaraProfileRow(
    title: String,
    avatarModel: Any?,
    avatarDisplayName: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleTone: AwaraProfileSubtitleTone = AwaraProfileSubtitleTone.Secondary,
    loading: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val spacing = Awara.spacing
    val isMaterial = Awara.style == AwaraStyle.Material3
    val shape = RoundedCornerShape(shapes.extraLarge)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val subtitleColor: Color =
        when (subtitleTone) {
            AwaraProfileSubtitleTone.Secondary -> colors.labelSecondary
            AwaraProfileSubtitleTone.Warning -> colors.warning
            AwaraProfileSubtitleTone.Danger -> colors.danger
        }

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
                .background(colors.card)
                .applePressOverlay(active = !isMaterial && onClick != null && pressed)
                .then(clickableModifier)
                .heightIn(min = PROFILE_ROW_MIN_HEIGHT)
                .padding(horizontal = spacing.pageEdge, vertical = PROFILE_ROW_VERTICAL_PADDING),
        horizontalArrangement = Arrangement.spacedBy(PROFILE_ROW_CONTENT_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraAvatar(
            model = avatarModel,
            displayName = avatarDisplayName,
            size = PROFILE_AVATAR_SIZE,
            useFilledPlaceholderIcon = true,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AwaraText(
                text = title,
                style = Awara.typography.title3,
                color = colors.label,
                maxLines = 2,
            )
            if (subtitle != null) {
                AwaraText(
                    text = subtitle,
                    style = Awara.typography.subhead,
                    color = subtitleColor,
                    maxLines = 2,
                )
            }
        }
        if (loading) {
            AwaraLoadingIndicator(
                modifier = Modifier.size(PROFILE_LOADING_INDICATOR_SIZE),
                prominent = false,
            )
        } else if (!isMaterial && onClick != null) {
            Icon(
                imageVector = Awara.icons.chevronRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.labelTertiary,
            )
        }
    }
}
