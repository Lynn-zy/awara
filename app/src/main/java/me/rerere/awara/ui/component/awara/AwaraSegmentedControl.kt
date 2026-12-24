package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/**
 * 分段按钮：几个选项里选一个，每格等宽。
 *
 * 默认宽度刚好放下文字，要占满一行时传 `Modifier.fillMaxWidth()`。
 *
 * @param options 各选项的文字
 * @param selectedIndex 当前选中项，由页面持有
 * @param onSelect 点击某一项时调用
 */
@Composable
fun AwaraSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialSegmentedControl(options, selectedIndex, onSelect, modifier)
        AwaraStyle.Apple -> AppleSegmentedControl(options, selectedIndex, onSelect, modifier)
    }
}

@Composable
private fun MaterialSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            SegmentedButton(
                selected = selected,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                colors =
                    SegmentedButtonDefaults.colors(
                        activeContainerColor = colors.accentSoft,
                        activeBorderColor = colors.separator,
                        inactiveContainerColor = colors.fillSecondary,
                        inactiveBorderColor = colors.separator,
                    ),
                icon = {},
            ) {
                AwaraText(
                    text = option,
                    // 外层按最小宽度排版，中文的最小宽度只有一个字，不加会被截断
                    modifier = Modifier.width(IntrinsicSize.Max),
                    style = Awara.typography.subhead,
                    color = if (selected) colors.onAccentSoft else colors.labelSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val position by
        animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = Awara.motion.control.spec(0.001f),
            label = "segmented_control_position",
        )
    Row(
        modifier =
            modifier
                .width(IntrinsicSize.Max)
                .height(48.dp)
                .padding(vertical = 8.dp)
                .background(colors.fillTertiary, RoundedCornerShape(shapes.small))
                .padding(2.dp)
                .slidingThumb(
                    color = colors.lifted,
                    count = options.size,
                    cornerRadius = shapes.extraSmall,
                    position = { position },
                )
                .selectableGroup()
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            interactionSource = null,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(index) },
                        )
                        .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                AwaraText(
                    text = option,
                    style = Awara.typography.footnote,
                    color = if (selected) colors.label else colors.labelSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
