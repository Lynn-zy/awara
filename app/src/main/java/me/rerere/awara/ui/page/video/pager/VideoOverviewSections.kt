package me.rerere.awara.ui.page.video.pager

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import me.rerere.awara.R
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.entity.User
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.common.Button
import me.rerere.awara.ui.component.common.ButtonType
import me.rerere.awara.ui.component.common.WorkModeCoverBox
import me.rerere.awara.ui.component.iwara.Avatar
import me.rerere.awara.ui.component.iwara.UserStatus
import me.rerere.awara.ui.component.player.videoQualityDisplayName
import me.rerere.awara.ui.page.video.LocalOfflineStatus
import me.rerere.awara.ui.page.video.layout.VideoOverviewAuthorCardSlot
import me.rerere.awara.ui.page.video.layout.VideoOverviewTagChipSlot
import me.rerere.awara.util.shareLink
import me.rerere.awara.util.toLocalDateTimeString
import me.rerere.awara.util.writeToClipboard
import org.koin.compose.koinInject

/** 渲染本地视频徽标；传入非空清晰度时附加具体档位说明。 */
@Composable
internal fun LocalVideoBadge(quality: String = "") {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Outlined.DownloadDone,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text =
                    if (quality.isBlank()) {
                        stringResource(R.string.video_local_playback)
                    } else {
                        stringResource(
                            R.string.video_local_playback_quality,
                            videoQualityDisplayName(quality),
                        )
                    },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/**
 * 基于共享作者槽位渲染视频详情作者卡片，保持头像点击跳主页、角色标签与关注状态按钮交互。
 */
@Composable
internal fun VideoOverviewAuthorCard(
    user: User?,
    onClickSub: (() -> Unit)?,
    followLoading: Boolean = false,
) {
    if (user == null) return
    val router = LocalRouterProvider.current
    val profileId = user.profileIdentifier
    val onProfileClick: () -> Unit = { profileId?.let { router.navigate("user/$it") } }
    val displayName =
        user.name?.takeIf { it.isNotBlank() }
            ?: user.username?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.video_author_unavailable)
    VideoOverviewAuthorCardSlot(
        displayName = displayName,
        enabled = profileId != null,
        onClick = onProfileClick,
        avatar = { avatarModifier ->
            Avatar(modifier = avatarModifier, user = user, onClick = onProfileClick)
        },
        badge = { UserStatus(user = user) },
        action =
            onClickSub?.let {
                {
                    Button(
                        onClick = it,
                        type = if (user.following) ButtonType.Outlined else ButtonType.Default,
                        loading = followLoading,
                    ) {
                        Text(
                            if (user.following) stringResource(R.string.unfollow)
                            else stringResource(R.string.follow)
                        )
                    }
                }
            },
    )
}

/** 作者已注销或元数据缺失时的占位卡片。 */
@Composable
internal fun VideoAuthorUnavailableCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Outlined.PersonOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.video_author_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 横向滑动隔离连接单例：在嵌套子横向列表消费完自身滚动后，拦截全部剩余横向位移与横向惯性余速，
 * 避免向外层分页容器（如简介/评论 `HorizontalPager`）冒泡；纵向分量保持透传，不影响列表上下滚动。
 */
internal val HorizontalScrollIsolationConnection: NestedScrollConnection =
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset = Offset(x = available.x, y = 0f)

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
            Velocity(x = available.x, y = 0f)
    }

/**
 * 基于共享标签芯片槽位渲染视频详情横向标签列表，支持四语言译名/原始 ID 一键切换、点击跳转标签搜索及长按查看复制。
 */
@Composable
internal fun VideoOverviewTagRow(tags: List<Tag>) {
    val tagI18NResolver = koinInject<TagI18NResolver>()
    val dictionaryVersion by tagI18NResolver.dictionaryVersion.collectAsState()
    val locales = LocalConfiguration.current.locales
    val router = LocalRouterProvider.current
    val context = LocalContext.current
    var showOriginal by remember(tags) { mutableStateOf(false) }
    var inspectedTag by remember { mutableStateOf<Tag?>(null) }

    val hasMeaningfulTranslation =
        remember(tags, locales, dictionaryVersion) {
            tags.any { tag -> tagI18NResolver.hasMeaningfulTranslation(tag.id, locales) }
        }

    LazyRow(
        // 将隔离连接置于 LazyRow 内部 scrollable 外层，阻止滑到尽头或标签不足一屏时触发简介/评论切页
        modifier = Modifier.fillMaxWidth().nestedScroll(HorizontalScrollIsolationConnection),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasMeaningfulTranslation) {
            item(key = "tag_translation_toggle") {
                // 使用普通 Surface + 内部 clickable，避免 Material3 clickable Surface 的 48dp 最小触控框撑高整行
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Row(
                        modifier =
                            Modifier.clickable { showOriginal = !showOriginal }
                                .padding(vertical = 4.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector =
                                if (showOriginal) Icons.Outlined.Translate else Icons.Outlined.Tag,
                            contentDescription =
                                stringResource(
                                    if (showOriginal) R.string.tag_show_translated
                                    else R.string.tag_show_original
                                ),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text =
                                stringResource(
                                    if (showOriginal) R.string.tag_show_translated_short
                                    else R.string.tag_show_original_short
                                ),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
        items(items = tags, key = { it.id }) { tag ->
            val label =
                remember(tag.id, locales, showOriginal, dictionaryVersion) {
                    if (showOriginal) tag.id else tagI18NResolver.displayName(tag, locales)
                }
            VideoOverviewTagChipSlot(
                text = label,
                onClick = { router.navigate("search?tag=${Uri.encode(tag.id)}") },
                onLongClick = { inspectedTag = tag },
            )
        }
    }

    inspectedTag?.let { tag ->
        val translatedName =
            remember(tag.id, locales, dictionaryVersion) {
                tagI18NResolver.displayName(tag, locales)
            }
        VideoTagDetailDialog(
            tag = tag,
            translatedName = translatedName,
            onCopy = { value ->
                context.writeToClipboard("tag", value)
                Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
            },
            onSearch = {
                inspectedTag = null
                router.navigate("search?tag=${Uri.encode(tag.id)}")
            },
            onDismiss = { inspectedTag = null },
        )
    }
}

@Composable
private fun VideoTagDetailDialog(
    tag: Tag,
    translatedName: String,
    onCopy: (String) -> Unit,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.tag_detail_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TagDetailCopyRow(
                    label = stringResource(R.string.tag_detail_translation),
                    value = translatedName,
                    onCopy = { onCopy(translatedName) },
                )
                TagDetailCopyRow(
                    label = stringResource(R.string.tag_detail_original_id),
                    value = tag.id,
                    onCopy = { onCopy(tag.id) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSearch) {
                Text(text = stringResource(R.string.tag_search_videos))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun TagDetailCopyRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = stringResource(R.string.copy),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 居中展示视频已删除或详情加载失败的提示区及可选重试按钮。 */
@Composable
internal fun VideoStatusNotice(
    icon: ImageVector,
    iconTint: Color,
    text: String,
    textColor: Color,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = iconTint,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = textColor,
                textAlign = TextAlign.Center,
            )
            if (actionText != null && onActionClick != null) {
                Button(onClick = onActionClick) { Text(actionText) }
            }
        }
    }
}

/** 专门展示本地已下载视频离线回退信息的摘要卡片，避免伪造远端统计数据。 */
@Composable
internal fun LocalDownloadSummary(
    item: DownloadItem,
    status: LocalOfflineStatus,
    videoId: String,
) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.video_local_details_hint),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val statusText = resolveOfflineStatusMessage(status)
                    if (statusText != null) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (item.thumbnail.isNotBlank()) {
                    WorkModeCoverBox(
                        modifier =
                            Modifier.width(120.dp)
                                .aspectRatio(16f / 9f)
                                .clip(MaterialTheme.shapes.small)
                    ) {
                        AsyncImage(
                            model = item.thumbnail,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // 本地离线记录标题与主标题保持相同角色字体层级
                    Text(
                        text = item.title,
                        style =
                            MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                            ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (
                        status !is LocalOfflineStatus.VideoDeleted &&
                            item.authorName.isNotBlank()
                    ) {
                        Text(
                            text = item.authorName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = item.time.toLocalDateTimeString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LocalVideoBadge()

                Spacer(modifier = Modifier.weight(1f))

                IconButton(onClick = { context.shareLink("https://www.iwara.tv/video/$videoId") }) {
                    Icon(Icons.Outlined.Share, null)
                }
            }
        }
    }
}

@Composable
private fun resolveOfflineStatusMessage(status: LocalOfflineStatus): String? =
    when (status) {
        is LocalOfflineStatus.VideoDeleted -> stringResource(R.string.video_online_video_deleted)
        LocalOfflineStatus.AuthorDeleted -> stringResource(R.string.video_online_author_deleted)
        LocalOfflineStatus.VideoOrAuthorUnavailable -> stringResource(R.string.video_online_removed)
        is LocalOfflineStatus.LoadFailed ->
            status.reason?.takeIf { it.isNotBlank() }?.let {
                stringResource(R.string.video_details_load_failed, it)
            }
    }
