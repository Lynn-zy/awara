package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.Tag

/**
 * 可删除的紧凑标签芯片，统一用于搜索栏与视频/图片筛选抽屉中的已选标签展示。
 *
 * 使用普通 [Surface] 避免 clickable Surface 触发 48dp 最小触控高度把单行输入栏撑高。
 *
 * @param label 已本地化的标签展示文本（组件内部会自动前置 `#` 符号）
 * @param onRemove 点击右侧关闭按钮时的移除回调
 * @param modifier 外部传入的布局修饰符
 */
@Composable
fun RemovableTagChip(
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "#$label",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier =
                    Modifier.size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.search_remove_tag_chip),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * 统一的标签联想候选条目：展示标签图标、本地化主标题、NSFW 徽章、原始标签 ID 副标题及右侧勾选/添加状态。
 *
 * @param tag 候选标签实体
 * @param selected 当前标签是否已被选中
 * @param localizedName 按当前界面语言解析出的展示名称
 * @param onClick 点击条目回调
 * @param highlightSelected 为 true 时对已选条目附加柔和底色并高亮勾号（适用于筛选抽屉的多选切换）
 * @param selectedContentDescription 已选状态下尾部图标的无障碍描述
 * @param unselectedContentDescription 未选状态下尾部图标的无障碍描述
 */
@Composable
fun TagSuggestionRow(
    tag: Tag,
    selected: Boolean,
    localizedName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlightSelected: Boolean = false,
    selectedContentDescription: String = stringResource(R.string.search_tag_already_added),
    unselectedContentDescription: String = stringResource(R.string.search_tag_insert_action),
) {
    val showRawId = !localizedName.equals(tag.id, ignoreCase = true)
    val rowBackground =
        if (selected && highlightSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            Color.Transparent
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(rowBackground)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Tag,
            contentDescription = null,
            tint =
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = localizedName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tag.sensitive) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Text(
                            text = "NSFW",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            if (showRawId) {
                Text(
                    text = tag.id,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Icon(
            imageVector = if (selected) Icons.Outlined.Check else Icons.Outlined.Add,
            contentDescription = if (selected) selectedContentDescription else unselectedContentDescription,
            tint =
                when {
                    selected && highlightSelected -> MaterialTheme.colorScheme.primary
                    selected -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.primary
                },
            modifier = Modifier.size(18.dp),
        )
    }
}
