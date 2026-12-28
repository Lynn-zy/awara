package me.rerere.awara.ui.component.iwara

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.component.awara.AwaraLabelBadge
import me.rerere.awara.ui.component.awara.AwaraLabelTag
import me.rerere.awara.ui.component.awara.AwaraLabelTagTone

/**
 * 单个 Iwara 用户身份或账号状态徽标规格。
 *
 * @property tone 对应设计系统的标签语义色调
 * @property labelResId 本地化文案资源 ID；未知自定义角色时为 `null`
 * @property rawLabel 未知自定义角色回退展示原文
 */
data class UserRoleBadgeSpec(
    val tone: AwaraLabelTagTone,
    @param:StringRes val labelResId: Int? = null,
    val rawLabel: String? = null,
)

/**
 * 解析 Iwara 用户应展示的身份与账号状态徽标规格列表。
 *
 * 规则：
 * - `role` 为空或 `user` 不显示；
 * - `limited`（受限）仅在 [showLimited] 为 `true`（作者主页）时显示，列表、评论与作者卡片隐藏；
 * - `officer` 映射为「高级版主」，`restricted` 映射为「封禁」；
 * - 未知角色按中性灰原样显示；
 * - [premium] 为 `true` 时额外附加「会员」徽标。
 *
 * @param role 接口返回的角色字段
 * @param premium 是否为会员
 * @param showLimited 是否展示「受限」状态徽标
 */
fun resolveUserRoleBadges(
    role: String?,
    premium: Boolean,
    showLimited: Boolean = false,
): List<UserRoleBadgeSpec> = buildList {
    val rawRole = role?.trim().orEmpty()
    val normalizedRole = rawRole.lowercase(Locale.ROOT)
    if (normalizedRole.isNotEmpty() && normalizedRole != "user") {
        when (normalizedRole) {
            "admin" ->
                add(UserRoleBadgeSpec(AwaraLabelTagTone.Admin, labelResId = R.string.user_role_admin))
            "officer" ->
                add(UserRoleBadgeSpec(AwaraLabelTagTone.Moderator, labelResId = R.string.user_role_officer))
            "moderator" ->
                add(UserRoleBadgeSpec(AwaraLabelTagTone.Moderator, labelResId = R.string.user_role_moderator))
            "janitor" ->
                add(UserRoleBadgeSpec(AwaraLabelTagTone.Moderator, labelResId = R.string.user_role_janitor))
            "limited" ->
                if (showLimited) {
                    add(UserRoleBadgeSpec(AwaraLabelTagTone.Neutral, labelResId = R.string.user_role_limited))
                }
            "restricted" ->
                add(UserRoleBadgeSpec(AwaraLabelTagTone.Restricted, labelResId = R.string.user_role_restricted))
            else ->
                add(UserRoleBadgeSpec(AwaraLabelTagTone.Neutral, rawLabel = rawRole))
        }
    }
    if (premium) {
        add(UserRoleBadgeSpec(AwaraLabelTagTone.Premium, labelResId = R.string.premium))
    }
}

/** 根据 [User] 实体解析身份与账号状态徽标规格列表。 */
fun resolveUserRoleBadges(
    user: User,
    showLimited: Boolean = false,
): List<UserRoleBadgeSpec> =
    resolveUserRoleBadges(role = user.role, premium = user.premium, showLimited = showLimited)

/**
 * 在 Composable 中将 Iwara 角色与会员标志转换为可直接传给 [me.rerere.awara.ui.component.awara.AwaraAuthorCard]
 * 或 [me.rerere.awara.ui.component.awara.AwaraUserNameLine] 的本地化标签列表。
 *
 * @param role 接口返回的角色字段
 * @param premium 是否为会员
 * @param showLimited 是否展示「受限」徽标，仅作者主页传 `true`
 */
@Composable
fun rememberUserRoleLabelBadges(
    role: String?,
    premium: Boolean,
    showLimited: Boolean = false,
): List<AwaraLabelBadge> {
    val specs =
        remember(role, premium, showLimited) {
            resolveUserRoleBadges(role = role, premium = premium, showLimited = showLimited)
        }
    return specs.mapNotNull { spec ->
        val label = spec.labelResId?.let { stringResource(it) } ?: spec.rawLabel.orEmpty()
        if (label.isEmpty()) null else AwaraLabelBadge(label = label, tone = spec.tone)
    }
}

/** 基于 [User] 实体生成本地化标签列表的重载。 */
@Composable
fun rememberUserRoleLabelBadges(
    user: User,
    showLimited: Boolean = false,
): List<AwaraLabelBadge> =
    rememberUserRoleLabelBadges(role = user.role, premium = user.premium, showLimited = showLimited)

/**
 * 全站统一的用户身份与账号状态徽标行；无特殊身份时直接返回不占布局空间。
 *
 * @param role 用户角色字段
 * @param premium 是否为会员
 * @param showLimited 是否展示「受限」徽标，仅作者主页传 `true`
 */
@Composable
fun AwaraUserRoleBadges(
    role: String?,
    premium: Boolean,
    modifier: Modifier = Modifier,
    showLimited: Boolean = false,
) {
    val badges = rememberUserRoleLabelBadges(role = role, premium = premium, showLimited = showLimited)
    if (badges.isEmpty()) return

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badges.forEach { badge ->
            AwaraLabelTag(text = badge.label, tone = badge.tone)
        }
    }
}

/** 基于 [User] 实体的身份与账号状态徽标行重载。 */
@Composable
fun AwaraUserRoleBadges(
    user: User,
    modifier: Modifier = Modifier,
    showLimited: Boolean = false,
) {
    AwaraUserRoleBadges(
        role = user.role,
        premium = user.premium,
        modifier = modifier,
        showLimited = showLimited,
    )
}
