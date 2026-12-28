package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraColors
import me.rerere.awara.ui.style.AwaraStyle

private val LIST_ITEM_MIN_HEIGHT = 56.dp
private val TRAILING_TEXT_MAX_WIDTH = 156.dp
private val MATERIAL_ICON_BADGE_SIZE = 34.dp
private val MATERIAL_ICON_SIZE = 18.dp
private val APPLE_ICON_BADGE_SIZE = 30.dp

/** 列表行首图标的语义色调，两种风格按各自视觉规范映射底色与图标色。 */
enum class AwaraItemTone {
    Accent,
    Highlight,
    Like,
    Success,
    Warning,
    Danger,
    Neutral,
}

/** 列表组项构造作用域。 */
interface AwaraListGroupScope {
    /**
     * 添加标准列表项。
     *
     * @param title 主标题
     * @param subtitle 可选副标题说明
     * @param leadingIcon 可选行首图标
     * @param leadingTone 行首图标色调
     * @param trailingText 可选行尾文本（如当前选中值；过长时限制宽度并省略以保证标题可见）
     * @param trailing 可选自定义行尾控件；带开关的行请使用 [switchItem] 以合并无障碍语义
     * @param selected 是否处于选中态
     * @param destructive 是否为危险操作（标题使用危险红）
     * @param enabled 是否可交互
     * @param onClick 点击回调；为 null 时不可点击
     */
    fun item(
        title: String,
        subtitle: String? = null,
        leadingIcon: ImageVector? = null,
        leadingTone: AwaraItemTone = AwaraItemTone.Accent,
        trailingText: String? = null,
        trailing: (@Composable () -> Unit)? = null,
        selected: Boolean = false,
        destructive: Boolean = false,
        enabled: Boolean = true,
        onClick: (() -> Unit)? = null,
    )

    /**
     * 添加带开关的列表项。整行合并为单一开关无障碍节点，点击整行即可切换状态。
     *
     * @param title 主标题
     * @param checked 当前开关状态
     * @param onCheckedChange 切换状态回调
     * @param subtitle 可选副标题说明
     * @param leadingIcon 可选行首图标
     * @param leadingTone 行首图标色调
     * @param enabled 是否可交互
     */
    fun switchItem(
        title: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        subtitle: String? = null,
        leadingIcon: ImageVector? = null,
        leadingTone: AwaraItemTone = AwaraItemTone.Accent,
        enabled: Boolean = true,
    )

    /** 添加自定义内容行（如内嵌上下排布的分段按钮项），自动继承分组圆角与间距。 */
    fun customItem(
        selected: Boolean = false,
        enabled: Boolean = true,
        onClick: (() -> Unit)? = null,
        content: @Composable () -> Unit,
    )
}

private sealed interface ListGroupEntry {
    val selected: Boolean
    val enabled: Boolean
    val onClick: (() -> Unit)?

    data class Standard(
        val title: String,
        val subtitle: String?,
        val leadingIcon: ImageVector?,
        val leadingTone: AwaraItemTone,
        val trailingText: String?,
        val trailing: (@Composable () -> Unit)?,
        override val selected: Boolean,
        val destructive: Boolean,
        override val enabled: Boolean,
        override val onClick: (() -> Unit)?,
    ) : ListGroupEntry

    data class SwitchItem(
        val title: String,
        val subtitle: String?,
        val leadingIcon: ImageVector?,
        val leadingTone: AwaraItemTone,
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
        override val enabled: Boolean,
    ) : ListGroupEntry {
        override val selected: Boolean = false
        override val onClick: (() -> Unit)? = null
    }

    data class Custom(
        override val selected: Boolean,
        override val enabled: Boolean,
        override val onClick: (() -> Unit)?,
        val content: @Composable () -> Unit,
    ) : ListGroupEntry
}

private class ListGroupBuilder : AwaraListGroupScope {
    val entries = mutableListOf<ListGroupEntry>()

    override fun item(
        title: String,
        subtitle: String?,
        leadingIcon: ImageVector?,
        leadingTone: AwaraItemTone,
        trailingText: String?,
        trailing: (@Composable () -> Unit)?,
        selected: Boolean,
        destructive: Boolean,
        enabled: Boolean,
        onClick: (() -> Unit)?,
    ) {
        entries +=
            ListGroupEntry.Standard(
                title = title,
                subtitle = subtitle,
                leadingIcon = leadingIcon,
                leadingTone = leadingTone,
                trailingText = trailingText,
                trailing = trailing,
                selected = selected,
                destructive = destructive,
                enabled = enabled,
                onClick = onClick,
            )
    }

    override fun switchItem(
        title: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        subtitle: String?,
        leadingIcon: ImageVector?,
        leadingTone: AwaraItemTone,
        enabled: Boolean,
    ) {
        entries +=
            ListGroupEntry.SwitchItem(
                title = title,
                subtitle = subtitle,
                leadingIcon = leadingIcon,
                leadingTone = leadingTone,
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
    }

    override fun customItem(
        selected: Boolean,
        enabled: Boolean,
        onClick: (() -> Unit)?,
        content: @Composable () -> Unit,
    ) {
        entries += ListGroupEntry.Custom(selected, enabled, onClick, content)
    }
}

/**
 * 分组列表容器。
 *
 * Material 3 画成无边框分段容器（外圆角 20dp、内圆角 4dp、项间 2dp 缝、无披露箭头）；
 * Apple 画成圆角卡片加细分隔线。
 *
 * @param title 可选分组标题
 * @param footer 可选分组底部的辅助说明
 */
@Composable
fun AwaraListGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    footer: String? = null,
    content: AwaraListGroupScope.() -> Unit,
) {
    val entries = ListGroupBuilder().apply(content).entries
    if (entries.isEmpty()) return
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialListGroup(modifier, title, footer, entries)
        AwaraStyle.Apple -> AppleListGroup(modifier, title, footer, entries)
    }
}

@Composable
private fun MaterialListGroup(
    modifier: Modifier,
    title: String?,
    footer: String?,
    entries: List<ListGroupEntry>,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val spacing = Awara.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            AwaraText(
                text = title,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                style = Awara.typography.subhead.copy(fontWeight = FontWeight.Bold),
                color = colors.labelSecondary,
                maxLines = 1,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(spacing.row)) {
            entries.forEachIndexed { index, entry ->
                val isFirst = index == 0
                val isLast = index == entries.lastIndex
                val topRadius = if (isFirst) shapes.extraLarge else shapes.extraSmall
                val bottomRadius = if (isLast) shapes.extraLarge else shapes.extraSmall
                val itemShape =
                    RoundedCornerShape(
                        topStart = topRadius,
                        topEnd = topRadius,
                        bottomEnd = bottomRadius,
                        bottomStart = bottomRadius,
                    )
                val backgroundColor by
                    animateColorAsState(
                        targetValue = if (entry.selected) colors.accentSoft else colors.card,
                        animationSpec = Awara.motion.fade.spec(),
                        label = "material_list_row_bg",
                    )
                ListGroupRowContent(
                    entry = entry,
                    shape = itemShape,
                    backgroundColor = backgroundColor,
                    contentColor = if (entry.selected) colors.onAccentSoft else colors.label,
                    secondaryColor =
                        if (entry.selected) colors.onAccentSoft else colors.labelSecondary,
                    useRipple = true,
                    showDisclosure = false,
                    badge = { icon, tone ->
                        val (badgeBg, badgeFg) = resolveMaterialTone(colors, tone)
                        Box(
                            modifier =
                                Modifier.size(MATERIAL_ICON_BADGE_SIZE)
                                    .clip(CircleShape)
                                    .background(badgeBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(MATERIAL_ICON_SIZE),
                                tint = badgeFg,
                            )
                        }
                    },
                )
            }
        }
        if (footer != null) {
            AwaraText(
                text = footer,
                modifier = Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp),
                style = Awara.typography.caption,
                color = colors.labelSecondary,
            )
        }
    }
}

@Composable
private fun AppleListGroup(
    modifier: Modifier,
    title: String?,
    footer: String?,
    entries: List<ListGroupEntry>,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val spacing = Awara.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            AwaraText(
                text = title,
                modifier = Modifier.padding(start = spacing.content, bottom = 6.dp),
                style = Awara.typography.footnote,
                color = colors.labelSecondary,
                maxLines = 1,
            )
        }
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(shapes.extraLarge))
                    .background(colors.card)
        ) {
            entries.forEachIndexed { index, entry ->
                ListGroupRowContent(
                    entry = entry,
                    shape = RoundedCornerShape(0.dp),
                    backgroundColor = if (entry.selected) colors.accentSoft else Color.Transparent,
                    contentColor = colors.label,
                    secondaryColor = colors.labelSecondary,
                    useRipple = false,
                    showDisclosure = true,
                    badge = { icon, tone ->
                        Box(
                            modifier =
                                Modifier.size(APPLE_ICON_BADGE_SIZE)
                                    .clip(RoundedCornerShape(shapes.small))
                                    .background(resolveAppleToneFill(colors, tone)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = colors.onAccent,
                            )
                        }
                    },
                )
                if (index < entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = spacing.pageEdge),
                        thickness = spacing.hairline,
                        color = colors.separator,
                    )
                }
            }
        }
        if (footer != null) {
            AwaraText(
                text = footer,
                modifier = Modifier.padding(start = spacing.content, top = 6.dp, end = spacing.content),
                style = Awara.typography.caption,
                color = colors.labelSecondary,
            )
        }
    }
}

@Composable
private fun ListGroupRowContent(
    entry: ListGroupEntry,
    shape: Shape,
    backgroundColor: Color,
    contentColor: Color,
    secondaryColor: Color,
    useRipple: Boolean,
    showDisclosure: Boolean,
    badge: @Composable (ImageVector, AwaraItemTone) -> Unit,
) {
    val colors = Awara.colors
    val spacing = Awara.spacing
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val clickAction = entry.onClick
    val rowIndication = if (useRipple) ripple(bounded = true, color = contentColor) else null
    val haptics = LocalHapticFeedback.current
    val rowModifier =
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(backgroundColor)
            .applePressOverlay(active = !useRipple && isPressed)
            .then(
                when (entry) {
                    is ListGroupEntry.SwitchItem ->
                        Modifier.toggleable(
                            value = entry.checked,
                            enabled = entry.enabled,
                            role = Role.Switch,
                            interactionSource = interactionSource,
                            indication = rowIndication,
                            onValueChange = { on ->
                                haptics.performToggle(on)
                                entry.onCheckedChange(on)
                            },
                        )
                    else ->
                        Modifier.alpha(if (entry.enabled) 1f else DISABLED_CONTENT_ALPHA)
                            .semantics {
                                if (entry.selected) selected = true
                                if (!entry.enabled && clickAction == null) disabled()
                            }
                            .then(
                                if (clickAction != null) {
                                    Modifier.clickable(
                                        interactionSource = interactionSource,
                                        indication = rowIndication,
                                        enabled = entry.enabled,
                                        role = Role.Button,
                                        onClick = clickAction,
                                    )
                                } else {
                                    Modifier
                                }
                            )
                }
            )
            .heightIn(min = LIST_ITEM_MIN_HEIGHT)
            .padding(horizontal = spacing.pageEdge, vertical = 10.dp)

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        when (entry) {
            is ListGroupEntry.Custom -> {
                Box(modifier = rowModifier, contentAlignment = Alignment.CenterStart) {
                    entry.content()
                }
            }
            is ListGroupEntry.SwitchItem -> {
                val contentAlpha = if (entry.enabled) 1f else DISABLED_CONTENT_ALPHA
                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.spacedBy(spacing.content),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (entry.leadingIcon != null) {
                        Box(modifier = Modifier.alpha(contentAlpha)) {
                            badge(entry.leadingIcon, entry.leadingTone)
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f).alpha(contentAlpha),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AwaraText(
                            text = entry.title,
                            style = Awara.typography.body.copy(fontWeight = FontWeight.Medium),
                            color = contentColor,
                            maxLines = 2,
                        )
                        if (entry.subtitle != null) {
                            AwaraText(
                                text = entry.subtitle,
                                style = Awara.typography.subhead,
                                color = secondaryColor,
                                maxLines = 2,
                            )
                        }
                    }
                    AwaraSwitch(
                        checked = entry.checked,
                        onCheckedChange = entry.onCheckedChange,
                        enabled = entry.enabled,
                        interactionSource = interactionSource,
                        tapsHandledByParent = true,
                    )
                }
            }
            is ListGroupEntry.Standard -> {
                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.spacedBy(spacing.content),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (entry.leadingIcon != null) {
                        badge(entry.leadingIcon, entry.leadingTone)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val titleColor = if (entry.destructive) colors.danger else contentColor
                        AwaraText(
                            text = entry.title,
                            style =
                                Awara.typography.body.copy(
                                    fontWeight =
                                        if (entry.selected) FontWeight.Bold else FontWeight.Medium
                                ),
                            color = titleColor,
                            maxLines = 2,
                        )
                        if (entry.subtitle != null) {
                            AwaraText(
                                text = entry.subtitle,
                                style = Awara.typography.subhead,
                                color = secondaryColor,
                                maxLines = 2,
                            )
                        }
                    }
                    if (entry.trailingText != null) {
                        AwaraText(
                            text = entry.trailingText,
                            // 限制行尾文字最大宽度并省略，避免长路径把标题挤没
                            modifier = Modifier.widthIn(max = TRAILING_TEXT_MAX_WIDTH),
                            style = Awara.typography.subhead,
                            color = secondaryColor,
                            maxLines = 1,
                        )
                    }
                    if (entry.trailing != null) {
                        entry.trailing.invoke()
                    } else if (showDisclosure && clickAction != null) {
                        Icon(
                            imageVector = Awara.icons.chevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colors.labelTertiary,
                        )
                    }
                }
            }
        }
    }
}

private fun resolveMaterialTone(colors: AwaraColors, tone: AwaraItemTone): Pair<Color, Color> =
    when (tone) {
        AwaraItemTone.Accent -> colors.accentContainer to colors.onAccentContainer
        AwaraItemTone.Highlight -> colors.highlightSoft to colors.onHighlightSoft
        AwaraItemTone.Like -> colors.likeSoft to colors.onLikeSoft
        // 原型的 Material 3 版在这里不用绿和橙，两种都是灰蓝
        AwaraItemTone.Success,
        AwaraItemTone.Warning -> colors.accentSoft to colors.onAccentSoft
        AwaraItemTone.Danger -> colors.dangerSoft to colors.onDangerSoft
        AwaraItemTone.Neutral -> colors.fillSecondary to colors.labelSecondary
    }

private fun resolveAppleToneFill(colors: AwaraColors, tone: AwaraItemTone): Color =
    when (tone) {
        AwaraItemTone.Accent -> colors.accentFill
        AwaraItemTone.Highlight -> colors.highlight
        AwaraItemTone.Like -> colors.like
        AwaraItemTone.Success -> colors.success
        AwaraItemTone.Warning -> colors.warning
        AwaraItemTone.Danger -> colors.dangerFill
        AwaraItemTone.Neutral -> colors.neutral
    }
