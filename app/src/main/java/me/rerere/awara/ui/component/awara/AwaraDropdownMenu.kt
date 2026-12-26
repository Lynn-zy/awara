package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val MATERIAL_MENU_MIN_WIDTH = 224.dp
private val MATERIAL_MENU_MAX_WIDTH = 296.dp
private val MATERIAL_MENU_CONTAINER_PADDING = 6.dp
private val MENU_ITEM_MIN_HEIGHT = 48.dp
private val MATERIAL_MENU_ICON_SIZE = 20.dp
private val APPLE_MENU_MIN_WIDTH = 232.dp
private val APPLE_MENU_MAX_WIDTH = 300.dp
private val MENU_ANCHOR_GAP = 6.dp
private val MENU_EDGE_MARGIN = 10.dp
private val MENU_VERTICAL_MARGIN = 16.dp
private val MENU_MIN_FALLBACK_MAX_HEIGHT = 160.dp
private val MENU_DEFAULT_MAX_HEIGHT = 480.dp
private const val MENU_ENTER_SCALE_START = 0.84f

/** 下拉菜单项构造作用域。 */
interface AwaraMenuScope {
    /**
     * 添加一个菜单项。点击可用菜单项时会先收起菜单再触发 [onClick]。
     *
     * @param label 菜单文案
     * @param onClick 点击回调
     * @param icon 可选语义图标，从 [Awara.icons] 取
     * @param selected 是否为当前选中项（用于排序、倍速等单选菜单）
     * @param destructive 是否为危险操作（使用危险红文字与图标）
     * @param enabled 是否可用；不可用项保持可见并置灰
     */
    fun item(
        label: String,
        onClick: () -> Unit,
        icon: ImageVector? = null,
        selected: Boolean = false,
        destructive: Boolean = false,
        enabled: Boolean = true,
    )

    /** 添加菜单分组分隔线。 */
    fun divider()
}

private sealed interface MenuEntry {
    data class Item(
        val label: String,
        val onClick: () -> Unit,
        val icon: ImageVector?,
        val selected: Boolean,
        val destructive: Boolean,
        val enabled: Boolean,
    ) : MenuEntry

    data object Divider : MenuEntry
}

private class MenuBuilder : AwaraMenuScope {
    val entries = mutableListOf<MenuEntry>()

    override fun item(
        label: String,
        onClick: () -> Unit,
        icon: ImageVector?,
        selected: Boolean,
        destructive: Boolean,
        enabled: Boolean,
    ) {
        entries += MenuEntry.Item(label, onClick, icon, selected, destructive, enabled)
    }

    override fun divider() {
        entries += MenuEntry.Divider
    }
}

/**
 * 锚点下拉菜单：自动对齐触发按钮并从触发点方向缩放展开；内容超高时在菜单内部滚动。
 *
 * 将其放置在触发按钮所在的 `Box` 内即可自动锚定。Material 3 采用 Expressive 垂直分段菜单
 * （16dp 外圆角、选中项 `accentSoft` 独立圆角高亮 + 勾号）。
 *
 * @param expanded 是否展开，由调用方持有
 * @param onDismissRequest 点击外部、按返回键或选中某一项时调用
 * @param title 可选顶部小标题（如「排序与分组」）
 * @param content 通过 [AwaraMenuScope] 声明菜单项与分隔线
 */
@Composable
fun AwaraDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: AwaraMenuScope.() -> Unit,
) {
    val entries = MenuBuilder().apply(content).entries
    val effectiveExpanded = expanded && entries.isNotEmpty()
    var isRendered by remember { mutableStateOf(effectiveExpanded) }
    if (effectiveExpanded) isRendered = true
    if (entries.isEmpty()) isRendered = false
    if (!isRendered) return

    val progress = remember { Animatable(0f, OVERLAY_PROGRESS_THRESHOLD) }
    val scrollState = rememberScrollState()
    val haptics = LocalHapticFeedback.current
    val onSlideStep = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    val motion = Awara.motion
    val reduced = motion.reduced
    val openSpec =
        remember(motion.popup, motion.fade, reduced) {
            if (reduced) motion.fade.spec(OVERLAY_PROGRESS_THRESHOLD)
            else motion.popup.spec(OVERLAY_PROGRESS_THRESHOLD)
        }
    val closeSpec =
        remember(motion.popupOut, motion.fade, reduced) {
            if (reduced) motion.fade.spec(OVERLAY_PROGRESS_THRESHOLD)
            else motion.popupOut.spec(OVERLAY_PROGRESS_THRESHOLD)
        }

    LaunchedEffect(effectiveExpanded, openSpec, closeSpec) {
        progress.animateTo(
            targetValue = if (effectiveExpanded) 1f else 0f,
            animationSpec = if (effectiveExpanded) openSpec else closeSpec,
        )
        if (!effectiveExpanded) isRendered = false
    }

    val originHolder = remember { TransformOriginHolder() }
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val containerHeightDp = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val topSafeMargin = statusTop + MENU_VERTICAL_MARGIN
    val bottomSafeMargin = navBottom + MENU_VERTICAL_MARGIN
    val maxMenuHeight =
        if (containerHeightDp > 0.dp) {
            (containerHeightDp - topSafeMargin - bottomSafeMargin)
                .coerceAtLeast(MENU_MIN_FALLBACK_MAX_HEIGHT)
        } else {
            MENU_DEFAULT_MAX_HEIGHT
        }

    val topSafePx = with(density) { topSafeMargin.roundToPx() }
    val bottomSafePx = with(density) { bottomSafeMargin.roundToPx() }
    val positionProvider =
        remember(density, topSafePx, bottomSafePx, originHolder) {
            AnchorMenuPositionProvider(
                density = density,
                topSafePx = topSafePx,
                bottomSafePx = bottomSafePx,
            ) { origin ->
                originHolder.origin = origin
            }
        }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = { if (effectiveExpanded) onDismissRequest() },
        properties =
            PopupProperties(
                focusable = effectiveExpanded,
                dismissOnBackPress = effectiveExpanded,
                dismissOnClickOutside = effectiveExpanded,
            ),
    ) {
        val isMaterial = Awara.style == AwaraStyle.Material3
        val animatedModifier =
            modifier
                .heightIn(max = maxMenuHeight)
                .ignoreOverlayTouches(!effectiveExpanded)
                .then(
                    if (!title.isNullOrBlank()) Modifier.semantics { paneTitle = title }
                    else Modifier
                )
                .overlayCard(
                    shape =
                        RoundedCornerShape(
                            if (isMaterial) Awara.shapes.large else Awara.shapes.popup
                        ),
                    elevation = if (isMaterial) 4.dp else 8.dp,
                    opacity = {
                        val speed = if (reduced) 1f else 1.4f
                        (progress.value * speed).coerceIn(0f, 1f)
                    },
                ) {
                    val scale =
                        if (reduced) 1f
                        else MENU_ENTER_SCALE_START + (1f - MENU_ENTER_SCALE_START) * progress.value
                    transformOrigin = originHolder.origin
                    scaleX = scale
                    scaleY = scale
                }

        val hasSelection = entries.any { it is MenuEntry.Item && it.selected }
        val handleItemSelect: (MenuEntry.Item) -> Unit = { entry ->
            if (effectiveExpanded) {
                onDismissRequest()
                entry.onClick()
            }
        }
        when (Awara.style) {
            AwaraStyle.Material3 ->
                MaterialDropdownMenuCard(
                    title = title,
                    entries = entries,
                    hasSelection = hasSelection,
                    scrollState = scrollState,
                    onSlideStep = onSlideStep,
                    onItemSelect = handleItemSelect,
                    modifier = animatedModifier,
                )
            AwaraStyle.Apple ->
                AppleDropdownMenuCard(
                    title = title,
                    entries = entries,
                    hasSelection = hasSelection,
                    scrollState = scrollState,
                    onSlideStep = onSlideStep,
                    onItemSelect = handleItemSelect,
                    modifier = animatedModifier,
                )
        }
    }
}

@Composable
private fun MaterialDropdownMenuCard(
    title: String?,
    entries: List<MenuEntry>,
    hasSelection: Boolean,
    scrollState: ScrollState,
    onSlideStep: () -> Unit,
    onItemSelect: (MenuEntry.Item) -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val slide = remember { MenuSlideState() }

    Column(
        modifier =
            modifier
                .widthIn(min = MATERIAL_MENU_MIN_WIDTH, max = MATERIAL_MENU_MAX_WIDTH)
                .width(IntrinsicSize.Max)
                .background(colors.floating)
                .verticalScroll(scrollState)
                .padding(MATERIAL_MENU_CONTAINER_PADDING)
                .slidesOverItems(slide, scrollState, entries, onSlideStep, onItemSelect),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (!title.isNullOrBlank()) {
            AwaraText(
                text = title,
                style = Awara.typography.caption.copy(fontWeight = FontWeight.Bold),
                color = colors.labelSecondary,
                maxLines = 1,
                modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 6.dp),
            )
        }

        entries.forEachIndexed { index, entry ->
            when (entry) {
                MenuEntry.Divider ->
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        thickness = Awara.spacing.hairline,
                        color = colors.separator,
                    )
                is MenuEntry.Item ->
                    MaterialMenuItemRow(
                        item = entry,
                        showCheckSlot = hasSelection,
                        isPressed = slide.pressedIndex == index,
                        onSelect = { onItemSelect(entry) },
                        modifier = Modifier.menuSlideItem(slide, index, entry.enabled),
                    )
            }
        }
    }
}

@Composable
private fun MaterialMenuItemRow(
    item: MenuEntry.Item,
    showCheckSlot: Boolean,
    isPressed: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val concentricRadius = (Awara.shapes.large - MATERIAL_MENU_CONTAINER_PADDING).coerceAtLeast(0.dp)
    val itemShape =
        RoundedCornerShape(if (item.selected) Awara.shapes.medium else concentricRadius)
    val backgroundColor = if (item.selected) colors.accentSoft else Color.Transparent
    val contentColor =
        when {
            !item.enabled -> colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
            item.destructive -> colors.danger
            item.selected -> colors.onAccentSoft
            else -> colors.label
        }
    val iconColor =
        when {
            !item.enabled -> colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
            item.destructive -> colors.danger
            item.selected -> colors.onAccentSoft
            else -> colors.labelSecondary
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = MENU_ITEM_MIN_HEIGHT)
                .clip(itemShape)
                .background(backgroundColor)
                .background(if (isPressed) colors.pressed else Color.Transparent)
                .semantics { if (item.selected) selected = true }
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = contentColor),
                    enabled = item.enabled,
                    role = Role.Button,
                    onClick = onSelect,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                modifier = Modifier.size(MATERIAL_MENU_ICON_SIZE),
                tint = iconColor,
            )
        }
        AwaraText(
            text = item.label,
            style =
                Awara.typography.subhead.copy(
                    fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium
                ),
            color = contentColor,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        if (showCheckSlot) {
            Box(
                modifier = Modifier.size(MATERIAL_MENU_ICON_SIZE),
                contentAlignment = Alignment.Center,
            ) {
                if (item.selected) {
                    Icon(
                        imageVector = Awara.icons.check,
                        contentDescription = null,
                        modifier = Modifier.size(MATERIAL_MENU_ICON_SIZE),
                        tint = iconColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleDropdownMenuCard(
    title: String?,
    entries: List<MenuEntry>,
    hasSelection: Boolean,
    scrollState: ScrollState,
    onSlideStep: () -> Unit,
    onItemSelect: (MenuEntry.Item) -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val slide = remember { MenuSlideState() }

    Column(
        modifier =
            modifier
                .widthIn(min = APPLE_MENU_MIN_WIDTH, max = APPLE_MENU_MAX_WIDTH)
                .width(IntrinsicSize.Max)
                .background(colors.floating)
                .verticalScroll(scrollState)
                .padding(vertical = 6.dp)
                .slidesOverItems(slide, scrollState, entries, onSlideStep, onItemSelect),
    ) {
        if (!title.isNullOrBlank()) {
            AwaraText(
                text = title,
                style = Awara.typography.footnote,
                color = colors.labelSecondary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        entries.forEachIndexed { index, entry ->
            when (entry) {
                MenuEntry.Divider ->
                    Spacer(
                        modifier =
                            Modifier.fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .height(7.dp)
                                .background(colors.fillQuaternary)
                    )
                is MenuEntry.Item -> {
                    val interactionSource = remember { MutableInteractionSource() }
                    val contentColor =
                        when {
                            !entry.enabled -> colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
                            entry.destructive -> colors.danger
                            else -> colors.label
                        }
                    Row(
                        modifier =
                            Modifier.menuSlideItem(slide, index, entry.enabled)
                                .fillMaxWidth()
                                .heightIn(min = MENU_ITEM_MIN_HEIGHT)
                                .background(
                                    if (slide.pressedIndex == index) colors.pressed
                                    else Color.Transparent
                                )
                                .semantics { if (entry.selected) selected = true }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    enabled = entry.enabled,
                                    role = Role.Button,
                                    onClick = { onItemSelect(entry) },
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (hasSelection) {
                            Box(modifier = Modifier.width(16.dp), contentAlignment = Alignment.Center) {
                                if (entry.selected) {
                                    Icon(
                                        imageVector = Awara.icons.check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = contentColor,
                                    )
                                }
                            }
                        }
                        AwaraText(
                            text = entry.label,
                            style = Awara.typography.body,
                            color = contentColor,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                        if (entry.icon != null) {
                            Icon(
                                imageVector = entry.icon,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                                tint = contentColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 菜单能一眼看全时，按住滑到哪一项就选哪一项；长到要滚动时让给滚动。 */
@Composable
private fun Modifier.slidesOverItems(
    slide: MenuSlideState,
    scrollState: ScrollState,
    entries: List<MenuEntry>,
    onStep: () -> Unit,
    onItemSelect: (MenuEntry.Item) -> Unit,
): Modifier =
    slidesToSelect(slide, isScrollable = { scrollState.maxValue > 0 }, onStep = onStep) { index ->
        (entries[index] as? MenuEntry.Item)?.let(onItemSelect)
    }

private class TransformOriginHolder {
    var origin: TransformOrigin = TransformOrigin(0.5f, 0f)
}

/**
 * 依据锚点在屏幕中的位置自动决定向左/右、向下/上展开，并回传对应的缩放锚点 [TransformOrigin]。
 */
private class AnchorMenuPositionProvider(
    private val density: Density,
    private val topSafePx: Int,
    private val bottomSafePx: Int,
    private val onOriginCalculated: (TransformOrigin) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val gapPx = with(density) { MENU_ANCHOR_GAP.roundToPx() }
        val edgePx = with(density) { MENU_EDGE_MARGIN.roundToPx() }

        val anchorCenterX = (anchorBounds.left + anchorBounds.right) / 2
        val alignEnd = anchorCenterX > windowSize.width / 2
        val rawX = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val maxX = (windowSize.width - popupContentSize.width - edgePx).coerceAtLeast(edgePx)
        val x = rawX.coerceIn(edgePx, maxX)

        val spaceBelow = windowSize.height - anchorBounds.bottom - gapPx - bottomSafePx
        val placeBelow = spaceBelow >= popupContentSize.height || anchorBounds.bottom <= windowSize.height / 2
        val rawY =
            if (placeBelow) anchorBounds.bottom + gapPx
            else anchorBounds.top - gapPx - popupContentSize.height
        val maxY = (windowSize.height - popupContentSize.height - bottomSafePx).coerceAtLeast(topSafePx)
        val y = rawY.coerceIn(topSafePx, maxY)

        val originX =
            if (popupContentSize.width > 0) {
                ((anchorCenterX - x).toFloat() / popupContentSize.width).coerceIn(0f, 1f)
            } else {
                if (alignEnd) 1f else 0f
            }
        val originY = if (placeBelow) 0f else 1f
        onOriginCalculated(TransformOrigin(originX, originY))
        return IntOffset(x, y)
    }
}
