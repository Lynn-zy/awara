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
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAvatar
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.player.videoQualityDisplayName
import me.rerere.awara.ui.page.video.LocalOfflineStatus
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.prettyFileSize
import me.rerere.awara.util.toLocalDateString

/** 站上已经没有这个视频了，只剩本地文件。没有简介和评论可看。 */
internal val LocalOfflineStatus.isRemovedOnline: Boolean
    get() = this !is LocalOfflineStatus.LoadFailed

/**
 * 站上已删除、本地还留着的视频：标题、作者和文件信息。
 *
 * @param status 站上是视频没了，还是连作者也没了
 * @param listModifier 挂在滚动内容外面
 */
@Composable
internal fun VideoLocalInfo(
    item: DownloadItem,
    status: LocalOfflineStatus,
    followLoading: Boolean,
    onFollowClick: () -> Unit,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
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
                text = removedMessage(status),
                style = Awara.typography.footnote,
                color = Awara.colors.labelSecondary,
            )
        }
        AwaraListGroup(title = stringResource(R.string.comment_tag_author)) {
            customItem(onClick = openAuthor) {
                AuthorRow(item, author, followLoading, onFollowClick)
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

@Composable
private fun AuthorRow(
    item: DownloadItem,
    author: User?,
    followLoading: Boolean,
    onFollowClick: () -> Unit,
) {
    val name =
        author?.name ?: item.authorName.ifBlank { stringResource(R.string.download_unknown_author) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AwaraAvatar(
            model = author?.avatar?.toAvatarUrl() ?: item.authorAvatar.ifBlank { null },
            displayName = name,
            size = 40.dp,
        )
        AwaraText(
            text = name,
            style = Awara.typography.headline,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (author != null) {
            AwaraButton(
                text = stringResource(if (author.following) R.string.unfollow else R.string.follow),
                onClick = onFollowClick,
                variant = AwaraButtonVariant.Secondary,
                size = AwaraButtonSize.Small,
                enabled = !followLoading,
                selected = author.following,
            )
        }
    }
}

@Composable
private fun removedMessage(status: LocalOfflineStatus): String =
    stringResource(
        when (status) {
            is LocalOfflineStatus.VideoDeleted -> R.string.video_online_video_deleted
            LocalOfflineStatus.AuthorDeleted -> R.string.video_online_author_deleted
            else -> R.string.video_online_removed
        }
    )
