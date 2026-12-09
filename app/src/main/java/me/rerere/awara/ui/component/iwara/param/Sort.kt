package me.rerere.awara.ui.component.iwara.param

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * 计算排序菜单弹窗相对触发按钮的像素坐标。
 *
 * Material 3 默认 `DropdownMenuPositionProvider` 使用 48dp 的垂直安全边距，在底部 `PaginationBar`
 * 中会把向上弹出的菜单强行顶离按钮一大截；此处改为优先紧贴按钮上方 [gapPx]，上方空间不足时翻转到按钮下方。
 *
 * @param anchorBounds 触发按钮在窗口中的像素边界
 * @param windowSize 当前窗口像素尺寸
 * @param popupContentSize 菜单内容像素尺寸
 * @param gapPx 菜单与按钮之间的垂直间距（像素）
 * @param edgeMarginPx 菜单与屏幕四周边缘的最小安全距离（像素）
 * @return 弹窗左上角坐标
 */
internal fun calculateSortMenuPosition(
    anchorBounds: IntRect,
    windowSize: IntSize,
    popupContentSize: IntSize,
    gapPx: Int,
    edgeMarginPx: Int,
): IntOffset {
    val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
    val x = anchorBounds.left.coerceIn(edgeMarginPx, maxX)

    val aboveY = anchorBounds.top - popupContentSize.height - gapPx
    val belowY = anchorBounds.bottom + gapPx
    val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx).coerceAtLeast(edgeMarginPx)
    val y =
        when {
            aboveY >= edgeMarginPx -> aboveY
            belowY + popupContentSize.height <= windowSize.height - edgeMarginPx -> belowY
            else -> aboveY.coerceIn(edgeMarginPx, maxY)
        }
    return IntOffset(x, y)
}

@Composable
fun SortButton(
    modifier: Modifier = Modifier,
    sort: String?,
    onSortChange: (String) -> Unit,
    sortOptions: List<SortOption>,
) {
    var showPopup by remember { mutableStateOf(false) }
    val currentSort = sortOptions.fastFirstOrNull { it.name == sort } ?: sortOptions.first()
    val density = LocalDensity.current
    val positionProvider =
        remember(density) {
            val gapPx = with(density) { 6.dp.roundToPx() }
            val edgeMarginPx = with(density) { 8.dp.roundToPx() }
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                ): IntOffset =
                    calculateSortMenuPosition(
                        anchorBounds = anchorBounds,
                        windowSize = windowSize,
                        popupContentSize = popupContentSize,
                        gapPx = gapPx,
                        edgeMarginPx = edgeMarginPx,
                    )
            }
        }

    // 使用 Box 作为稳定锚点并隔离弹窗，避免展开时向外部 Row 插入子节点导致间距抖动
    Box(modifier = modifier) {
        FilledTonalButton(onClick = { showPopup = !showPopup }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (currentSort.icon != null) {
                    currentSort.icon.invoke()
                } else {
                    Icon(Icons.Outlined.Sort, "Sort")
                }
                currentSort.label.invoke()
            }
        }

        if (showPopup) {
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { showPopup = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                ) {
                    Column(
                        modifier =
                            Modifier.width(IntrinsicSize.Max)
                                .widthIn(min = 112.dp)
                                .padding(vertical = 6.dp),
                    ) {
                        sortOptions.fastForEach { option ->
                            DropdownMenuItem(
                                text = { option.label.invoke() },
                                onClick = {
                                    onSortChange(option.name)
                                    showPopup = false
                                },
                                leadingIcon =
                                    if (option.icon != null) {
                                        { option.icon.invoke() }
                                    } else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

class SortOption(
    val name: String,
    val label: @Composable () -> Unit,
    val icon: (@Composable () -> Unit)? = null,
)
