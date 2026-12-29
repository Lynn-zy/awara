package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAvatar
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraFollowButton
import me.rerere.awara.ui.component.awara.AwaraFollowState
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.player.videoQualityDisplayName
import me.rerere.awara.ui.page.video.LocalOfflineStatus
import me.rerere.awara.ui.page.video.canChangeFollowing
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.prettyFileSize
import me.rerere.awara.util.toLocalDateString

/** 站上已经没有这个视频了，只剩本地文件。没有简介和评论可看。 */
internal val LocalOfflineStatus.isRemovedOnline: Boolean
    get() = this !is LocalOfflineStatus.LoadFailed

/**
 * 只有本地文件可用时的信息：标题、站上是什么情况、作者和文件信息。
 *
 * @param status 站上是视频没了、连作者也没了，还是这次没加载出来
 * @param listModifier 挂在滚动内容外面
 * @param onRetry 重新去拿站上的信息，站上已经没有时不传
 */
@Composable
internal fun VideoLocalInfo(
    item: DownloadItem,
    status: LocalOfflineStatus,
    isFollowing: Boolean,
    onFollowClick: () -> Unit,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    val router = LocalRouterProvider.current
    val author = (status as? LocalOfflineStatus.VideoDeleted)?.author
    val openAuthor: (() -> Unit)? =
        author?.profileIdentifier?.let { { router.navigate("user/$it") } }
    Column(
        modifier =
            modifier
                .then(listModifier)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Awara.spacing.pageEdge, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AwaraText(text = item.title, style = Awara.typography.title3)
            AwaraText(
                text = statusMessage(status),
                style = Awara.typography.footnote,
                color = Awara.colors.labelSecondary,
            )
            if (onRetry != null) {
                AwaraButton(
                    text = stringResource(R.string.retry),
                    onClick = onRetry,
                    variant = AwaraButtonVariant.Secondary,
                    size = AwaraButtonSize.Small,
                )
            }
        }
        AwaraListGroup(title = stringResource(R.string.comment_tag_author)) {
            customItem(onClick = openAuthor) {
                AuthorRow(
                    name =
                        author?.name
                            ?: item.authorName.ifBlank {
                                stringResource(R.string.download_unknown_author)
                            },
                    avatar = author?.avatar?.toAvatarUrl() ?: item.authorAvatar.ifBlank { null },
                ) {
                    if (author != null && canChangeFollowing(author, isFollowing)) {
                        AwaraFollowButton(
                            state =
                                if (isFollowing) AwaraFollowState.Following
                                else AwaraFollowState.NotFollowing,
                            onClick = onFollowClick,
                        )
                    }
                }
            }
        }
        FileInfo(item)
    }
}

@Composable
private fun FileInfo(item: DownloadItem) {
    val rows =
        listOfNotNull(
            if (item.quality.isBlank()) null
            else R.string.video_local_file_quality to videoQualityDisplayName(item.quality),
            if (item.sizeBytes <= 0) null
            else R.string.video_local_file_size to prettyFileSize(item.sizeBytes),
            R.string.video_local_file_date to item.time.toLocalDateString(),
        )
            .map { (label, value) -> stringResource(label) to value }
    AwaraListGroup(title = stringResource(R.string.video_local_file)) {
        rows.forEach { (label, value) -> item(title = label, trailingText = value) }
    }
}

/** 列表分组里的一行作者，[trailing] 放在行尾。 */
@Composable
internal fun AuthorRow(name: String, avatar: Any?, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AwaraAvatar(model = avatar, displayName = name, size = 40.dp)
        AwaraText(
            text = name,
            style = Awara.typography.headline,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun statusMessage(status: LocalOfflineStatus): String =
    when (status) {
        is LocalOfflineStatus.VideoDeleted -> stringResource(R.string.video_online_video_deleted)
        LocalOfflineStatus.AuthorDeleted -> stringResource(R.string.video_online_author_deleted)
        is LocalOfflineStatus.LoadFailed ->
            status.reason
                ?.takeIf { it.isNotBlank() }
                ?.let { stringResource(R.string.video_details_load_failed, it) }
                ?: stringResource(R.string.load_failed)
        else -> stringResource(R.string.video_online_removed)
    }
