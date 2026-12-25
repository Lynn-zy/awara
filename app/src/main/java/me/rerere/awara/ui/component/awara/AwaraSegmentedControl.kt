package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val TOUCH_TARGET_HEIGHT = 48.dp
private val MATERIAL_REGULAR_SLOT_HEIGHT = 28.dp
private val MATERIAL_COMPACT_SLOT_HEIGHT = 26.dp
private val MATERIAL_TRACK_PADDING = 3.dp

/**
 * 分段按钮：几个选项里选一个，每格等宽。点一下切换，也可以按住选中的那一格拖过去。
 *
 * 默认宽度刚好放下文字，要占满一行时传 `Modifier.fillMaxWidth()`。
 *
 * @param options 各选项的文字
 * @param selectedIndex 当前选中项，由页面持有
 * @param onSelect 点击某一项，或者拖动松手后换了一项时调用
 * @param compact 工具行等紧凑位置设为 true
 * @param enabled 是否可点
 */
@Composable
fun AwaraSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val slider =
        rememberThumbSlider(selectedIndex.coerceIn(0, options.lastIndex), options.size, onSelect)
    SegmentedControl(options, slider, modifier, compact, enabled, draggable = enabled)
}

/** 选中项由 [slider] 决定的分段按钮，[draggable] 是能不能按住选中项拖动。 */
@Composable
internal fun SegmentedControl(
    options: List<String>,
    slider: SelectionSlider,
    modifier: Modifier,
    compact: Boolean,
    enabled: Boolean,
    draggable: Boolean,
) {
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialSegmentedControl(options, slider, modifier, compact, enabled, draggable)
        AwaraStyle.Apple ->
            AppleSegmentedControl(options, slider, modifier, compact, enabled, draggable)
    }
}

/** 底色不越过两端，弹簧冲过头的部分不画。 */
private fun SelectionSlider.positionWithin(count: Int): Float =
    position.coerceIn(0f, (count - 1).toFloat())

@Composable
private fun MaterialSegmentedControl(
    options: List<String>,
    slider: SelectionSlider,
    modifier: Modifier,
    compact: Boolean,
    enabled: Boolean,
    draggable: Boolean,
) {
    val colors = Awara.colors
    val slotHeight = if (compact) MATERIAL_COMPACT_SLOT_HEIGHT else MATERIAL_REGULAR_SLOT_HEIGHT
    val horizontalPadding = if (compact) 10.dp else 12.dp
    val textStyle = if (compact) Awara.typography.caption else Awara.typography.subhead
    val pillHeight = slotHeight + MATERIAL_TRACK_PADDING * 2

    Box(
        modifier =
            modifier
                .width(IntrinsicSize.Max)
                .heightIn(min = TOUCH_TARGET_HEIGHT)
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.matchParentSize()
                    .padding(vertical = (TOUCH_TARGET_HEIGHT - pillHeight) / 2)
                    .clip(CircleShape)
                    .background(colors.fillSecondary)
                    .padding(MATERIAL_TRACK_PADDING)
                    .slidingThumb(
                        color = colors.accentSoft,
                        count = options.size,
                        cornerRadius = slotHeight / 2,
                        position = { slider.positionWithin(options.size) },
                    )
        )
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(TOUCH_TARGET_HEIGHT)
                    .padding(horizontal = MATERIAL_TRACK_PADDING)
                    .then(if (draggable) Modifier.dragsSelection(slider, options.size) else Modifier)
                    .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, option ->
                val selected = index == slider.shownIndex
                val interactionSource = remember { MutableInteractionSource() }
                val textColor by
                    animateColorAsState(
                        targetValue = if (selected) colors.onAccentSoft else colors.labelSecondary,
                        animationSpec = Awara.motion.fade.spec(),
                        label = "material_segmented_text_color",
                    )
                Box(
                    modifier =
                        Modifier.weight(1f)
                            .widthIn(min = TOUCH_TARGET_HEIGHT)
                            .fillMaxHeight()
                            .selectable(
                                selected = selected,
                                enabled = enabled,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { slider.tap(index) },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(slotHeight)
                                .clip(CircleShape)
                                .indication(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true, color = colors.label),
                                )
                                .padding(horizontal = horizontalPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        AwaraText(
                            text = option,
                            // 防止在最小固有宽度测量时中文被截断
                            modifier = Modifier.width(IntrinsicSize.Max),
                            style =
                                textStyle.copy(
                                    fontWeight =
                                        if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                            color = textColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleSegmentedControl(
    options: List<String>,
    slider: SelectionSlider,
    modifier: Modifier,
    compact: Boolean,
    enabled: Boolean,
    draggable: Boolean,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    Box(
        modifier =
            modifier
                .width(IntrinsicSize.Max)
                .heightIn(min = TOUCH_TARGET_HEIGHT)
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.matchParentSize()
                    .padding(vertical = 8.dp)
                    .background(colors.fillTertiary, RoundedCornerShape(shapes.small))
                    .padding(2.dp)
                    .slidingThumb(
                        color = colors.lifted,
                        count = options.size,
                        cornerRadius = shapes.extraSmall,
                        position = { slider.positionWithin(options.size) },
                    )
        )
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(TOUCH_TARGET_HEIGHT)
                    .padding(horizontal = 2.dp)
                    .then(if (draggable) Modifier.dragsSelection(slider, options.size) else Modifier)
                    .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, option ->
                val selected = index == slider.shownIndex
                Box(
                    modifier =
                        Modifier.weight(1f)
                            .widthIn(min = TOUCH_TARGET_HEIGHT)
                            .fillMaxHeight()
                            .selectable(
                                selected = selected,
                                enabled = enabled,
                                interactionSource = null,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { slider.tap(index) },
                            )
                            .padding(horizontal = if (compact) 8.dp else 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraText(
                        text = option,
                        modifier = Modifier.width(IntrinsicSize.Max),
                        style =
                            (if (compact) Awara.typography.caption else Awara.typography.footnote)
                                .copy(
                                    fontWeight =
                                        if (selected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                        color = if (selected) colors.label else colors.labelSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
