package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

internal val TAG_CHIP_TOUCH_MIN_SIZE = 48.dp
internal val TAG_CHIP_VISUAL_HEIGHT = 32.dp
internal val TAG_FLOW_HORIZONTAL_GAP = 8.dp
// 48dp 触控框内居中 32dp 视觉胶囊（上下各 8dp 透明热区），折行负间距 8dp 令两行视觉间距恰为 8dp
private val TAG_FLOW_VERTICAL_GAP = (-8).dp

/**
 * 标签条目展示模型。
 *
 * @property id 原始标签 ID（用于跳转搜索与唯一标识）
 * @property label 当前语言/模式下展示给用户的文案
 */
data class AwaraTagItem(
    val id: String,
    val label: String,
)

@Composable
private fun TagCapsuleFrame(
    interactionSource: MutableInteractionSource,
    rippleColor: Color,
    outerModifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val shape = if (isMaterial) CircleShape else RoundedCornerShape(Awara.shapes.small)
    val containerColor = if (isMaterial) colors.fillSecondary else colors.fillTertiary
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier =
            outerModifier.defaultMinSize(
                minWidth = TAG_CHIP_TOUCH_MIN_SIZE,
                minHeight = TAG_CHIP_TOUCH_MIN_SIZE,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.height(TAG_CHIP_VISUAL_HEIGHT)
                    .awaraPressScale(pressed, Awara.press.controlScale)
                    .clip(shape)
                    .background(containerColor)
                    .then(
                        if (isMaterial) {
                            Modifier.indication(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true, color = rippleColor),
                            )
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = if (isMaterial) 14.dp else 12.dp),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

/**
 * 作品标签胶囊条目：视觉高 32dp，触控命中区不小于 48dp。
 *
 * 短按直接搜索此标签，传入 [onLongClick] 时支持长按查看标签信息（由 `combinedClickable` 自带长按震动）。
 *
 * @param label 标签文案
 * @param onClick 短按回调
 * @param onLongClick 可选长按回调
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AwaraTagChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = Awara.colors
    val contentColor = if (Awara.style == AwaraStyle.Material3) colors.labelSecondary else colors.label
    val textStyle = Awara.typography.caption.copy(fontWeight = FontWeight.Medium)
    val longPressActionLabel = stringResource(R.string.video_tag_long_press_action)
    val interactionSource = remember { MutableInteractionSource() }

    TagCapsuleFrame(
        interactionSource = interactionSource,
        rippleColor = contentColor,
        outerModifier =
            modifier.combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = if (onLongClick != null) longPressActionLabel else null,
            ),
    ) {
        AwaraText(
            text = label,
            style = textStyle,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/**
 * 标签「译 / 原」显示模式切换胶囊。
 *
 * 当前激活项以强调色加粗高亮，另一项与斜杠保持次要文字色；触控命中区不小于 48dp，
 * 读屏合并为单个按钮并清晰播报当前模式。
 *
 * @param showOriginal `false` 表示当前显示译名，`true` 表示当前显示原始标签
 * @param onToggle 点击切换回调
 */
@Composable
fun AwaraTagTranslationToggle(
    showOriginal: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val activeColor =
        if (Awara.style == AwaraStyle.Material3) colors.accent else colors.onAccentSoft
    val translatedShort = stringResource(R.string.video_tag_translated_short)
    val originalShort = stringResource(R.string.video_tag_original_short)
    val modeLabel = stringResource(R.string.video_tag_mode_a11y)
    val modeStateDesc =
        stringResource(
            if (showOriginal) R.string.video_tag_mode_original_state
            else R.string.video_tag_mode_translated_state
        )

    val interactionSource = remember { MutableInteractionSource() }
    val normalStyle = Awara.typography.caption.copy(fontWeight = FontWeight.Medium)
    val activeStyle = Awara.typography.caption.copy(fontWeight = FontWeight.Bold)

    TagCapsuleFrame(
        interactionSource = interactionSource,
        rippleColor = activeColor,
        outerModifier =
            modifier
                .semantics(mergeDescendants = true) {
                    contentDescription = modeLabel
                    stateDescription = modeStateDesc
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onToggle,
                ),
    ) {
        Row(
            modifier = Modifier.clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            AwaraText(
                text = translatedShort,
                style = if (!showOriginal) activeStyle else normalStyle,
                color = if (!showOriginal) activeColor else colors.labelSecondary,
                maxLines = 1,
            )
            AwaraText(
                text = "/",
                style = normalStyle,
                color = colors.labelSecondary,
                maxLines = 1,
            )
            AwaraText(
                text = originalShort,
                style = if (showOriginal) activeStyle else normalStyle,
                color = if (showOriginal) activeColor else colors.labelSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * 作品标签折行流式区：依次排列所有标签并在末尾附带可选的「译 / 原」切换胶囊。
 *
 * @param tags 标签列表；为空时不渲染
 * @param showOriginal 是否处于显示原始标签模式
 * @param showTranslationToggle 是否展示末尾「译 / 原」切换胶囊（当存在有效译名时为 `true`）
 * @param onToggleOriginal 切换译名 / 原始标签回调
 * @param onTagClick 点按标签回调
 * @param onTagLongClick 可选长按标签回调
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AwaraTagFlow(
    tags: List<AwaraTagItem>,
    showOriginal: Boolean,
    showTranslationToggle: Boolean,
    onToggleOriginal: () -> Unit,
    onTagClick: (AwaraTagItem) -> Unit,
    modifier: Modifier = Modifier,
    onTagLongClick: ((AwaraTagItem) -> Unit)? = null,
) {
    if (tags.isEmpty()) return

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TAG_FLOW_HORIZONTAL_GAP),
        verticalArrangement = Arrangement.spacedBy(TAG_FLOW_VERTICAL_GAP),
    ) {
        tags.forEach { tag ->
            AwaraTagChip(
                label = tag.label,
                onClick = { onTagClick(tag) },
                onLongClick = onTagLongClick?.let { handler -> { handler(tag) } },
            )
        }
        if (showTranslationToggle) {
            AwaraTagTranslationToggle(
                showOriginal = showOriginal,
                onToggle = onToggleOriginal,
            )
        }
    }
}
