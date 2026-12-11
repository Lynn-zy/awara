package me.rerere.awara.ui.component.iwara

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import me.rerere.awara.R
import me.rerere.awara.data.entity.User

// 对应 Iwara 官网前端样式变量 --admin-color / --moderator-color / --premium-color
internal val IwaraAdminBadgeColor = Color(0xFFD98350)
internal val IwaraModeratorBadgeColor = Color(0xFF9889FF)
internal val IwaraPremiumBadgeColor = Color(0xFFFF62CD)

private val AdminContentDark = Color(0xFFF6C186)
private val AdminContentLight = Color(0xFF8F4918)
private val ModeratorContentDark = Color(0xFFC8BEFF)
private val ModeratorContentLight = Color(0xFF5342C6)
private val PremiumContentDark = Color(0xFFFF9CE0)
private val PremiumContentLight = Color(0xFFAD1D7F)

/** 全站统一的用户身份徽标语义类型；普通 `user` 角色不展示徽标。 */
internal enum class UserRoleBadgeKind {
    ADMIN,
    MODERATOR,
    LIMITED,
    RESTRICTED,
    PREMIUM,
    CUSTOM,
}

/**
 * 单个用户身份徽标模型。
 *
 * @property kind 徽标视觉语义类型
 * @property labelResId 本地化多语言字符串资源 ID；未知自定义角色时为 `null`
 * @property rawLabel 未知自定义角色回退展示原文
 */
internal data class UserRoleBadge(
    val kind: UserRoleBadgeKind,
    @param:StringRes val labelResId: Int? = null,
    val rawLabel: String? = null,
)

/**
 * 身份徽标容器、前景文字与可选描边配色。
 *
 * @property containerColor 胶囊底色
 * @property contentColor 徽标文字颜色
 * @property borderColor 可选 0.5dp 细描边颜色
 */
internal data class UserRoleBadgeColors(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color? = null,
)

/**
 * 解析用户应展示的身份徽标列表：普通 `user` 角色全站统一隐藏，已知特殊角色映射到四语言资源。
 *
 * @param user 目标用户实体
 * @return 待展示的身份徽标列表；普通非会员用户返回空列表
 */
internal fun resolveUserRoleBadges(user: User): List<UserRoleBadge> = buildList {
    val rawRole = user.role.trim()
    when (rawRole.lowercase(Locale.ROOT)) {
        "", "user" -> Unit
        "admin" -> add(UserRoleBadge(UserRoleBadgeKind.ADMIN, labelResId = R.string.user_role_admin))
        "moderator" ->
            add(UserRoleBadge(UserRoleBadgeKind.MODERATOR, labelResId = R.string.user_role_moderator))
        "officer" ->
            add(UserRoleBadge(UserRoleBadgeKind.MODERATOR, labelResId = R.string.user_role_officer))
        "janitor" ->
            add(UserRoleBadge(UserRoleBadgeKind.MODERATOR, labelResId = R.string.user_role_janitor))
        "limited" ->
            add(UserRoleBadge(UserRoleBadgeKind.LIMITED, labelResId = R.string.user_role_limited))
        "restricted" ->
            add(
                UserRoleBadge(
                    UserRoleBadgeKind.RESTRICTED,
                    labelResId = R.string.user_role_restricted,
                )
            )
        else -> add(UserRoleBadge(UserRoleBadgeKind.CUSTOM, rawLabel = rawRole))
    }
    if (user.premium) {
        add(UserRoleBadge(UserRoleBadgeKind.PREMIUM, labelResId = R.string.premium))
    }
}

/**
 * 根据 Iwara 官网角色色系与当前明暗主题解析徽标配色。
 *
 * @param kind 徽标视觉语义类型
 * @param isDarkTheme 当前界面是否处于深色主题
 * @param colorScheme 当前 Material3 配色方案，用于非官网定制角色的语义色
 * @return 适配当前明暗主题且保持可读对比度的徽标配色
 */
internal fun resolveUserRoleBadgeColors(
    kind: UserRoleBadgeKind,
    isDarkTheme: Boolean,
    colorScheme: ColorScheme,
): UserRoleBadgeColors =
    when (kind) {
        UserRoleBadgeKind.ADMIN ->
            UserRoleBadgeColors(
                containerColor = IwaraAdminBadgeColor.copy(alpha = if (isDarkTheme) 0.24f else 0.18f),
                contentColor = if (isDarkTheme) AdminContentDark else AdminContentLight,
                borderColor = IwaraAdminBadgeColor.copy(alpha = if (isDarkTheme) 0.55f else 0.45f),
            )
        UserRoleBadgeKind.MODERATOR ->
            UserRoleBadgeColors(
                containerColor =
                    IwaraModeratorBadgeColor.copy(alpha = if (isDarkTheme) 0.24f else 0.16f),
                contentColor = if (isDarkTheme) ModeratorContentDark else ModeratorContentLight,
                borderColor =
                    IwaraModeratorBadgeColor.copy(alpha = if (isDarkTheme) 0.55f else 0.45f),
            )
        UserRoleBadgeKind.PREMIUM ->
            UserRoleBadgeColors(
                containerColor =
                    IwaraPremiumBadgeColor.copy(alpha = if (isDarkTheme) 0.22f else 0.15f),
                contentColor = if (isDarkTheme) PremiumContentDark else PremiumContentLight,
                borderColor =
                    IwaraPremiumBadgeColor.copy(alpha = if (isDarkTheme) 0.52f else 0.42f),
            )
        UserRoleBadgeKind.LIMITED ->
            UserRoleBadgeColors(
                containerColor = colorScheme.surfaceVariant,
                contentColor = colorScheme.onSurfaceVariant,
                borderColor = colorScheme.outlineVariant,
            )
        UserRoleBadgeKind.RESTRICTED ->
            UserRoleBadgeColors(
                containerColor = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer,
            )
        UserRoleBadgeKind.CUSTOM ->
            UserRoleBadgeColors(
                containerColor = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
            )
    }

/**
 * 全站统一的用户身份与会员徽标条。
 *
 * 普通 `user` 角色默认隐藏且不发射任何占位节点；仅对管理员、版主/协管/社区助理、受限或限制账号、
 * 会员或未知自定义角色以轻量化多语言圆角小胶囊展示，配色与 Iwara 官网色系对齐。
 *
 * @param user 目标用户实体
 * @param modifier 外部布局修饰符
 */
@Composable
fun UserStatus(user: User, modifier: Modifier = Modifier) {
    val badges = remember(user.role, user.premium) { resolveUserRoleBadges(user) }
    if (badges.isEmpty()) return

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (badge in badges) {
            UserRoleBadgePill(badge = badge)
        }
    }
}

@Composable
private fun UserRoleBadgePill(badge: UserRoleBadge) {
    val label = badge.labelResId?.let { stringResource(it) } ?: badge.rawLabel.orEmpty()
    if (label.isEmpty()) return

    val colorScheme = MaterialTheme.colorScheme
    // 根据当前实际主题表面亮度判定明暗模式，兼容应用内手动切换主题
    val isDarkTheme = colorScheme.surface.luminance() < 0.5f
    val colors = resolveUserRoleBadgeColors(badge.kind, isDarkTheme, colorScheme)

    Surface(
        shape = CircleShape,
        color = colors.containerColor,
        contentColor = colors.contentColor,
        border = colors.borderColor?.let { BorderStroke(0.5.dp, it) },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}
