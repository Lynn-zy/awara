package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.Video
import me.rerere.awara.ui.component.ext.DynamicStaggeredGridCells
import me.rerere.awara.ui.component.ext.plus
import me.rerere.awara.ui.component.iwara.MediaCard
import me.rerere.awara.ui.hooks.rememberUnblockedWorks
import me.rerere.awara.ui.page.video.LocalOfflineStatus
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState

@Composable
internal fun VideoOverviewPage(vm: VideoVM, gridState: LazyStaggeredGridState) {
    val state = vm.state
    val details = state.details
    val displayVideo = details.displayVideo
    // 仅过滤额外推荐，不阻止当前作品正常播放，也不影响本地历史记录。
    val authorVideos =
        rememberUnblockedWorks(state.userMoreVideos) {
                // 此列表由明确的作者查询获得，条目缺失作者摘要时可使用已确认的当前作者。
                it.user?.id ?: displayVideo?.user?.id
            }
            .filter { it.id != vm.id }
    val relatedVideos =
        rememberUnblockedWorks(state.relatedVideos) { it.user?.id }.filter { it.id != vm.id }

    LazyVerticalStaggeredGrid(
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        columns = DynamicStaggeredGridCells(),
        verticalItemSpacing = 8.dp,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(8.dp) + WindowInsets.navigationBars.asPaddingValues(),
    ) {
        offlineFallbackSection(
            details = details,
            videoId = vm.id,
            onRetry = vm::retryDetails,
        )

        displayVideo?.let { video ->
            item(span = StaggeredGridItemSpan.FullLine) {
                VideoInfoCard(
                    video = video,
                    videoId = vm.id,
                    details = details,
                    likeLoading = state.likeLoading,
                    addedPlaylistCount = state.playlist.count { it.added == true },
                    onRequestOnlineUrls = { onSuccess -> vm.requestOnlineUrls(onSuccess) },
                    onLikeClick = vm::likeOrUnlike,
                    playlistSheet = { onDismiss ->
                        PlaylistSheet(vm = vm, onDismissRequest = onDismiss)
                    },
                    likesSheet = { onDismiss ->
                        VideoLikesSheet(
                            vm = vm,
                            fallbackTotalCount = video.numLikes,
                            onDismissRequest = onDismiss,
                        )
                    },
                )
            }

            item(span = StaggeredGridItemSpan.FullLine) {
                if (video.user == null || video.user.deletedAt != null) {
                    VideoAuthorUnavailableCard()
                } else {
                    VideoOverviewAuthorCard(
                        user = video.user,
                        onClickSub = vm::followOrUnfollow,
                        followLoading = state.followLoading,
                    )
                }
            }

            if (video.tags.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    VideoOverviewTagRow(tags = video.tags)
                }
            }

            authorMoreVideosSection(
                video = video,
                authorVideos = authorVideos,
                loading = state.userMoreVideosLoading,
                error = state.userMoreVideosError,
                onRetry = vm::loadUserMoreVideos,
            )

            relatedVideosSection(relatedVideos = relatedVideos)
        }
    }
}

private fun LazyStaggeredGridScope.offlineFallbackSection(
    details: VideoDetailsState,
    videoId: String,
    onRetry: () -> Unit,
) {
    val fallback =
        (details as? VideoDetailsState.Local)?.metadata
            as? VideoDetailsState.Local.Metadata.OfflineFallback ?: return
    val reason = (fallback.status as? LocalOfflineStatus.LoadFailed)?.reason
    item(span = StaggeredGridItemSpan.FullLine) {
        LocalDownloadSummary(details.item, reason, videoId, onRetry)
    }
}

private fun LazyStaggeredGridScope.authorMoreVideosSection(
    video: Video,
    authorVideos: List<Video>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
) {
    val hasValidAuthor = video.user != null && video.user.deletedAt == null
    if (!hasValidAuthor || (!loading && error == null && authorVideos.isEmpty())) {
        return
    }
    item(span = StaggeredGridItemSpan.FullLine) { Spacer(modifier = Modifier.height(16.dp)) }
    item(span = StaggeredGridItemSpan.FullLine) {
        Text(
            text = stringResource(R.string.video_author_more),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
    when {
        loading && authorVideos.isEmpty() ->
            item(span = StaggeredGridItemSpan.FullLine) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        error != null && authorVideos.isEmpty() ->
            item(span = StaggeredGridItemSpan.FullLine) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.video_author_more_failed, error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) { Text(text = stringResource(R.string.retry)) }
                }
            }
        else ->
            items(items = authorVideos, key = { v -> "author_${v.id}" }) { v ->
                MediaCard(media = v)
            }
    }
}

private fun LazyStaggeredGridScope.relatedVideosSection(relatedVideos: List<Video>) {
    if (relatedVideos.isEmpty()) return
    item(span = StaggeredGridItemSpan.FullLine) { Spacer(modifier = Modifier.height(16.dp)) }
    item(span = StaggeredGridItemSpan.FullLine) {
        Text(
            text = stringResource(R.string.video_related),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
    items(items = relatedVideos, key = { v -> "related_${v.id}" }) { v ->
        MediaCard(media = v)
    }
}
