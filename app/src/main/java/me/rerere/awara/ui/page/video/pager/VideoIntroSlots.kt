package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.awara.R
import me.rerere.awara.ui.component.common.Button
import me.rerere.awara.ui.component.common.ButtonType
import me.rerere.awara.ui.component.common.Tag
import me.rerere.awara.ui.component.common.TagType

/**
 * 量竖屏播放器下面要留多高用的：两行标题的卡片、作者卡和一行标签，排法和 [VideoOverviewPage] 里一样。
 *
 * 用固定的内容量，留出的高度就不随标题行数和加载状态变。
 */
@Composable
internal fun VideoIntroProbe() {
    Column(
        modifier = Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        VideoOverviewTitleCardSlot(
            title = "标题\n标题",
            titleMaxLines = 2,
            showExpandToggle = true,
            metadataContent = { Text(text = "2026-01-01 00:00", maxLines = 1) },
            actionsContent = {
                IconButton(onClick = {}) {
                    Icon(Icons.Outlined.Download, contentDescription = null)
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(onClick = {}, type = ButtonType.Default) {
                    Text(text = stringResource(R.string.like), maxLines = 1)
                }
            },
        )
        VideoOverviewAuthorCardSlot(
            displayName = "Author",
            nameMaxLines = 1,
            avatar = { avatarModifier -> Box(modifier = avatarModifier) },
            badge = { Tag(type = TagType.Info) { Text(text = "user", maxLines = 1) } },
            action = {
                Button(onClick = {}, type = ButtonType.Default) {
                    Text(text = stringResource(R.string.follow), maxLines = 1)
                }
            },
        )
        VideoOverviewTagChipSlot(text = "Tag", maxLines = 1)
    }
}

/**
 * 视频详情概览页标题卡片的共享布局槽位。
 * 同时用于 [VideoOverviewPage] 真实渲染与 [VideoIntroProbe] 量高度，
 * 保证标题字号/行高、折叠切换图标、元数据区与底部操作栏严格同构。
 */
@Composable
internal fun VideoOverviewTitleCardSlot(
    title: String,
    cardModifier: Modifier = Modifier,
    titleMaxLines: Int = Int.MAX_VALUE,
    showExpandToggle: Boolean = false,
    expanded: Boolean = false,
    onToggleExpand: () -> Unit = {},
    expandToggleContentDescription: String? = null,
    expandedBody: (@Composable () -> Unit)? = null,
    metadataContent: @Composable () -> Unit,
    actionsContent: @Composable RowScope.() -> Unit,
) {
    Card(modifier = cardModifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(8.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 视频标题由16sp微调至18sp并配比合理行高
                    Text(
                        text = title,
                        style =
                            MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                            ),
                        maxLines = titleMaxLines,
                        modifier = Modifier.weight(1f),
                    )
                    if (showExpandToggle) {
                        IconButton(onClick = onToggleExpand) {
                            Icon(
                                imageVector =
                                    if (expanded) Icons.Outlined.KeyboardArrowUp
                                    else Icons.Outlined.KeyboardArrowDown,
                                contentDescription = expandToggleContentDescription,
                            )
                        }
                    }
                }

                if (expanded && expandedBody != null) {
                    expandedBody()
                }
            }

            ProvideTextStyle(MaterialTheme.typography.labelSmall) { metadataContent() }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = actionsContent,
            )
        }
    }
}

/**
 * 视频详情概览页作者卡片的共享布局槽位。
 * 统一头像容器比例、作者名排布、身份标签间距与右侧操作按钮骨架，供真实页面与高度基准测量复用。
 */
@Composable
internal fun VideoOverviewAuthorCardSlot(
    displayName: String,
    modifier: Modifier = Modifier,
    nameMaxLines: Int = Int.MAX_VALUE,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    avatar: @Composable (Modifier) -> Unit,
    badge: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val cardContent: @Composable ColumnScope.() -> Unit = {
        Row(modifier = Modifier.padding(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier =
                        Modifier.defaultMinSize(minHeight = 40.dp).height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    avatar(Modifier.fillMaxHeight().aspectRatio(1f))
                    Column {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = nameMaxLines,
                        )
                        if (badge != null) {
                            Row(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                badge()
                            }
                        }
                    }
                }
            }
            action?.invoke()
        }
    }
    if (onClick != null) {
        Card(
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            onClick = onClick,
            content = cardContent,
        )
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            content = cardContent,
        )
    }
}

/**
 * 视频详情概览页标签芯片的共享样式槽位，保证标签外边距、圆角与字号排版同构。
 *
 * 传入 [onClick] 或 [onLongClick] 时自动启用点按与长按交互；默认参数保持纯展示以复用在尺寸测算路径。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VideoOverviewTagChipSlot(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val interactiveModifier =
        if (onClick != null || onLongClick != null) {
            Modifier.combinedClickable(
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
            )
        } else {
            Modifier
        }
    Surface(
        modifier = modifier,
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.small,
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelMedium) {
            Text(
                text = text,
                maxLines = maxLines,
                modifier = interactiveModifier.padding(vertical = 4.dp, horizontal = 8.dp),
            )
        }
    }
}
