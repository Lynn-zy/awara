package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.icon.AwaraIconSet

private val MATERIAL_BOTTOM_BAR_HEIGHT = 64.dp
private val MATERIAL_PILL_WIDTH = 56.dp
private val MATERIAL_PILL_HEIGHT = 32.dp
private val MATERIAL_ICON_SIZE = 24.dp
private val MATERIAL_ICON_LABEL_SPACE = 4.dp
private val BADGE_DOT_SIZE = 7.dp

/**
 * 底部导航的一项。
 *
 * @property label 显示的文字
 * @property icon 没选中时的图标，从当前风格的图标里取
 * @property selectedIcon 选中时的图标
 * @property hasBadge 是否显示未读小红点
 * @property enabled 是否可点
 */
@Immutable
data class AwaraBottomBarItem(
    val label: String,
    val icon: (AwaraIconSet) -> ImageVector,
    val selectedIcon: (AwaraIconSet) -> ImageVector,
    val hasBadge: Boolean = false,
    val enabled: Boolean = true,
)

/**
 * 底部导航。点一下切换，也可以按住选中的那一项拖过去。
 *
 * @param selectedIndex 当前选中项，由页面持有
 * @param onSelect 点击某一项，或者拖动松手后换了一项时调用；点已选中的项也会调用，回到顶部由页面处理，
 *   拖一圈放回原处不会调用
 */
@Composable
fun AwaraBottomBar(
    items: List<AwaraBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val slider =
        rememberThumbSlider(
            selectedIndex = selectedIndex,
            count = items.size,
            onSelect = onSelect,
            isEnabled = { items[it].enabled },
            elastic = true,
        )
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialBottomBar(items, slider, modifier)
        AwaraStyle.Apple -> AppleBottomBar(items, slider, modifier)
    }
}

@Composable
private fun MaterialBottomBar(
    items: List<AwaraBottomBarItem>,
    slider: ThumbSlider,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val reducedMotion = Awara.motion.reduced
    val unreadDescription = stringResource(R.string.unread_indicator)
    var pillTop by remember { mutableFloatStateOf(0f) }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.bar)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(MATERIAL_BOTTOM_BAR_HEIGHT)
                .padding(horizontal = 8.dp)
                .dragsSelection(slider, items.size)
                // 拖动时各项自己的胶囊都收起来，换成一颗跟着手指走的
                .drawBehind {
                    if (!slider.isFloating) return@drawBehind
                    val pill = Size(MATERIAL_PILL_WIDTH.toPx(), MATERIAL_PILL_HEIGHT.toPx())
                    val slotWidth = size.width / items.size
                    val left = slider.position * slotWidth + (slotWidth - pill.width) / 2
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    drawRoundRect(
                        color = colors.accentSoft,
                        topLeft = Offset(if (isRtl) size.width - left - pill.width else left, pillTop),
                        size = pill,
                        cornerRadius = CornerRadius(pill.height / 2),
                    )
                }
                .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == slider.shownIndex
            val interactionSource = remember { MutableInteractionSource() }
            val pillScale by
                animateFloatAsState(
                    targetValue = if (selected) 1f else if (reducedMotion) 1f else 0.35f,
                    animationSpec = Awara.motion.control.spec(0.001f),
                    label = "material_bottom_bar_pill_scale",
                )
            val pillAlpha by
                animateFloatAsState(
                    targetValue = if (selected) 1f else 0f,
                    animationSpec = Awara.motion.fade.spec(0.001f),
                    label = "material_bottom_bar_pill_alpha",
                )
            val iconTint by
                animateColorAsState(
                    targetValue = if (selected) colors.onAccentSoft else colors.labelSecondary,
                    animationSpec = Awara.motion.fade.spec(),
                    label = "material_bottom_bar_icon_tint",
                )
            val labelColor by
                animateColorAsState(
                    targetValue = if (selected) colors.accentMuted else colors.labelSecondary,
                    animationSpec = Awara.motion.fade.spec(),
                    label = "material_bottom_bar_label_color",
                )

            Column(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .alpha(if (item.enabled) 1f else DISABLED_CONTENT_ALPHA)
                        .selectable(
                            selected = selected,
                            enabled = item.enabled,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { slider.tap(index) },
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier =
                        Modifier.size(width = MATERIAL_PILL_WIDTH, height = MATERIAL_PILL_HEIGHT)
                            .onPlaced { pillTop = it.positionInParent().y },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier.matchParentSize()
                                .graphicsLayer {
                                    scaleX = pillScale
                                    alpha = if (slider.isFloating) 0f else pillAlpha
                                }
                                .clip(CircleShape)
                                .background(colors.accentSoft)
                    )
                    Box(
                        modifier =
                            Modifier.matchParentSize()
                                .clip(CircleShape)
                                .indication(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true, color = colors.onAccentSoft),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = (if (selected) item.selectedIcon else item.icon)(Awara.icons),
                            contentDescription = null,
                            modifier = Modifier.size(MATERIAL_ICON_SIZE),
                            tint = iconTint,
                        )
                    }
                    if (item.hasBadge) {
                        Box(
                            modifier =
                                Modifier.align(Alignment.TopEnd)
                                    .offset(x = (-10).dp, y = 2.dp)
                                    .size(BADGE_DOT_SIZE + 4.dp)
                                    .border(2.dp, colors.bar, CircleShape)
                                    .padding(2.dp)
                                    .background(colors.dangerFill, CircleShape)
                                    .semantics { contentDescription = unreadDescription }
                        )
                    }
                }
                Spacer(Modifier.height(MATERIAL_ICON_LABEL_SPACE))
                AwaraText(
                    text = item.label,
                    style =
                        Awara.typography.caption.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                    color = labelColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AppleBottomBar(
    items: List<AwaraBottomBarItem>,
    slider: ThumbSlider,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val unreadDescription = stringResource(R.string.unread_indicator)
    Row(
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 22.dp)
                .padding(bottom = 8.dp)
                .fillMaxWidth()
                .height(60.dp)
                .shadow(12.dp, CircleShape)
                .background(colors.bar, CircleShape)
                .padding(4.dp)
                .slidingThumb(
                    color = colors.fillTertiary,
                    count = items.size,
                    cornerRadius = 26.dp,
                    position = { slider.position },
                )
                .dragsSelection(slider, items.size)
                .selectableGroup()
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == slider.shownIndex
            val tint = if (selected) colors.accent else colors.label
            Column(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .alpha(if (item.enabled) 1f else DISABLED_CONTENT_ALPHA)
                        .selectable(
                            selected = selected,
                            enabled = item.enabled,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { slider.tap(index) },
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        imageVector = (if (selected) item.selectedIcon else item.icon)(Awara.icons),
                        contentDescription = null,
                        modifier = Modifier.size(23.dp),
                        colorFilter = ColorFilter.tint(tint),
                    )
                    if (item.hasBadge) {
                        Box(
                            modifier =
                                Modifier.align(Alignment.TopEnd)
                                    .offset(x = 5.dp, y = (-2).dp)
                                    .size(BADGE_DOT_SIZE)
                                    .background(colors.dangerFill, CircleShape)
                                    .semantics { contentDescription = unreadDescription }
                        )
                    }
                }
                AwaraText(
                    text = item.label,
                    style = Awara.typography.caption2,
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}
