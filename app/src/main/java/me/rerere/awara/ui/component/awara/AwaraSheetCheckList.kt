package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val CHECK_ROW_MIN_HEIGHT = 56.dp
private val MATERIAL_CHECK_SKELETON_BOX_SIZE = 20.dp
private val APPLE_CHECK_SKELETON_BOX_SIZE = 24.dp

/**
 * 底部抽屉内单条带复选框的列表项数据。
 *
 * @property key 稳定唯一键
 * @property title 主标题
 * @property subtitle 可选副标题
 * @property checked 当前是否勾选
 * @property enabled 是否允许切换勾选
 */
@Immutable
data class AwaraSheetCheckItem(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val checked: Boolean = false,
    val enabled: Boolean = true,
)

/**
 * 底部抽屉内可滚动的多选勾选列表（每行左侧复选框、中间标题与副标题）。
 *
 * 外框与 [AwaraSheetRows] 保持一致：Material 3 平铺 16dp 圆角行，Apple 放进 `cardNested`
 * 圆角卡片并在行间加细分隔线；通过 `LazyColumn` 支撑长列表懒加载，列表到顶后无缝交给抽屉下拉关闭。
 * 勾选切换自动触发开/关震动。
 *
 * @param items 勾选项列表
 * @param onToggle 点击某行切换勾选时回调对应 [AwaraSheetCheckItem.key]
 * @param listState 列表滚动状态
 * @param header 可选随列表一起滚动的顶部插槽（例如保存失败提示条），可承接下拉手势且矮屏下不挤压列表
 */
@Composable
fun AwaraSheetCheckList(
    items: List<AwaraSheetCheckItem>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    header: (@Composable () -> Unit)? = null,
) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val colors = Awara.colors
    val shapes = Awara.shapes
    val spacing = Awara.spacing

    val contentHorizontalPadding = if (isMaterial) 10.dp else spacing.pageEdge
    val headerInset = (spacing.pageEdge - contentHorizontalPadding).coerceAtLeast(0.dp)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(
                horizontal = contentHorizontalPadding,
                vertical = 2.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(if (isMaterial) 2.dp else 0.dp),
    ) {
        if (header != null) {
            item(key = "__sheet_check_list_header__") {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = headerInset)) {
                    header()
                }
            }
        }
        itemsIndexed(items = items, key = { _, item -> item.key }) { index, item ->
            val isFirst = index == 0
            val isLast = index == items.lastIndex
            if (isMaterial) {
                MaterialSheetCheckRow(
                    item = item,
                    onToggle = { onToggle(item.key) },
                )
            } else {
                val topRadius = if (isFirst) shapes.extraLarge else 0.dp
                val bottomRadius = if (isLast) shapes.extraLarge else 0.dp
                val cardShape =
                    RoundedCornerShape(
                        topStart = topRadius,
                        topEnd = topRadius,
                        bottomEnd = bottomRadius,
                        bottomStart = bottomRadius,
                    )
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.cardNested)
                ) {
                    AppleSheetCheckRow(
                        item = item,
                        onToggle = { onToggle(item.key) },
                    )
                    if (!isLast) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            thickness = spacing.hairline,
                            color = colors.separator,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 底部抽屉内勾选列表的骨架屏，高度与排版对齐 [AwaraSheetCheckList]。
 *
 * 自带垂直滚动修饰符，以便在 `AwaraBottomSheet(scrollable = false)` 内下拉关闭抽屉。
 *
 * @param itemCount 展示的骨架行数，默认 4 行
 */
@Composable
fun AwaraSheetCheckListSkeleton(
    modifier: Modifier = Modifier,
    itemCount: Int = 4,
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    val isMaterial = Awara.style == AwaraStyle.Material3
    Box(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        AwaraSheetRows(count = itemCount, modifier = Modifier.padding(vertical = 2.dp)) { index ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = CHECK_ROW_MIN_HEIGHT)
                        .padding(
                            horizontal = if (isMaterial) 14.dp else 16.dp,
                            vertical = 10.dp,
                        ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AwaraSkeleton(
                    modifier =
                        Modifier.size(
                            if (isMaterial) MATERIAL_CHECK_SKELETON_BOX_SIZE
                            else APPLE_CHECK_SKELETON_BOX_SIZE
                        ),
                    shape =
                        if (isMaterial) RoundedCornerShape(Awara.shapes.extraSmall)
                        else CircleShape,
                    pulseAlpha = pulseAlpha,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    AwaraSkeletonTextLine(
                        widthFraction = if (index % 2 == 0) 0.48f else 0.36f,
                        style = Awara.typography.body,
                        pulseAlpha = pulseAlpha,
                    )
                    AwaraSkeletonTextLine(
                        widthFraction = 0.26f,
                        style = Awara.typography.caption,
                        pulseAlpha = pulseAlpha,
                    )
                }
            }
        }
    }
}

@Composable
private fun MaterialSheetCheckRow(
    item: AwaraSheetCheckItem,
    onToggle: () -> Unit,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current

    SheetCheckRowContent(
        item = item,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = CHECK_ROW_MIN_HEIGHT)
                .clip(RoundedCornerShape(Awara.shapes.large))
                .toggleable(
                    value = item.checked,
                    enabled = item.enabled,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = colors.label),
                    onValueChange = { next ->
                        haptics.performToggle(next)
                        onToggle()
                    },
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun AppleSheetCheckRow(
    item: AwaraSheetCheckItem,
    onToggle: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current

    SheetCheckRowContent(
        item = item,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = CHECK_ROW_MIN_HEIGHT)
                .applePressOverlay(active = item.enabled && pressed)
                .toggleable(
                    value = item.checked,
                    enabled = item.enabled,
                    role = Role.Checkbox,
                    interactionSource = interactionSource,
                    indication = null,
                    onValueChange = { next ->
                        haptics.performToggle(next)
                        onToggle()
                    },
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun SheetCheckRowContent(
    item: AwaraSheetCheckItem,
    modifier: Modifier,
) {
    val colors = Awara.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraCheckbox(checked = item.checked, enabled = item.enabled)
        Column(
            modifier =
                Modifier.weight(1f).alpha(if (item.enabled) 1f else DISABLED_CONTENT_ALPHA),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AwaraText(
                text = item.title,
                style = Awara.typography.body.copy(fontWeight = FontWeight.Medium),
                color = colors.label,
                maxLines = 1,
            )
            if (!item.subtitle.isNullOrBlank()) {
                AwaraText(
                    text = item.subtitle,
                    style = Awara.typography.caption,
                    color = colors.labelSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
