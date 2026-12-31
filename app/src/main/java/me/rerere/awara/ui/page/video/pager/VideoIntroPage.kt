package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import me.rerere.awara.R
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraVideoIntroSkeleton
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.iwara.LikersFailure
import me.rerere.awara.ui.component.iwara.WorkLikersSheet
import me.rerere.awara.ui.component.iwara.reactionClick
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.style.Awara

/**
 * 「简介」这一页：视频信息和相关视频，以及加载中、加载失败、私享这几种状态。
 *
 * 下拉刷新只换内容，播放不中断。
 *
 * @param gridState 滚动位置，由页面持有
 * @param listModifier 挂在内容外面、下拉刷新里面
 */
@Composable
internal fun VideoIntroPage(
    vm: VideoVM,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
) {
    val state = vm.state
    val details = state.details
    val hasContent = details.displayVideo != null || details is VideoDetailsState.Local
    // 应用被系统回收后回来，要等下面几段都到齐再放列表，否则滚动位置会被截短。
    // 只等第一次，之后刷新时也会重新加载这几段，不能再换回占位
    val canPlaceList =
        vm.isIntroShown || gridState.firstVisibleItemIndex == 0 || state.introSettled
    val isReady = hasContent && !details.isLoading && canPlaceList
    LaunchedEffect(isReady) { if (isReady) vm.isIntroShown = true }
    val snackbar = rememberAwaraSnackbarState()
    Box(modifier) {
        AwaraPullToRefresh(
            onRefresh = vm::refreshDetails,
            listState = gridState,
            enabled = isReady,
        ) {
            Box(listModifier.fillMaxSize()) {
                val video = state.shownVideo
                when {
                    details is VideoDetailsState.Online.Private -> PrivateVideoNotice(details)
                    details is VideoDetailsState.Online.Failed ->
                        if (details.isOnlineRemoved) {
                            AwaraEmptyState(
                                message = stringResource(R.string.video_online_removed),
                                icon = Awara.icons.delete,
                            )
                        } else {
                            AwaraErrorState(
                                reason = details.errorReason.orEmpty(),
                                onRetry = vm::retryDetails,
                            )
                        }
                    !isReady -> IntroSkeleton()
                    video != null -> {
                        // 播单与点赞抽屉挂在网格外，避免下滑回收简介行时销毁抽屉状态或漏掉迟到的反馈提示
                        var showsPlaylists by remember(video.id) { mutableStateOf(false) }
                        var showsLikers by remember(video.id) { mutableStateOf(false) }
                        VideoDownloadHost(vm, video, snackbar) { onDownloadClick ->
                            VideoIntroList(
                                vm = vm,
                                video = video,
                                gridState = gridState,
                                onLikesClick = { showsLikers = true },
                                onPlaylistClick = { showsPlaylists = true },
                                onDownloadClick = onDownloadClick,
                            )
                        }
                        PlaylistSheet(
                            visible = showsPlaylists,
                            vm = vm,
                            snackbar = snackbar,
                            onDismissRequest = { showsPlaylists = false },
                        )
                        WorkLikersSheet(
                            visible = showsLikers,
                            likers = vm.likers,
                            title = stringResource(R.string.video_liked_users_title),
                            emptyMessage = stringResource(R.string.video_liked_users_empty),
                            fallbackTotal = video.numLikes,
                            authorFollowFailures = remember(vm) { vm.events.followFailures() },
                            pageSnackbar = snackbar,
                            onDismissRequest = { showsLikers = false },
                        )
                    }
                    details is VideoDetailsState.Local -> LocalFileNotice(vm, details)
                }
            }
        }
        AwaraSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

private fun Flow<VideoEvent>.followFailures(): Flow<LikersFailure.Follow> =
    filterIsInstance<VideoEvent.FollowFailed>().map { LikersFailure.Follow(it.following, it.reason) }

/** 骨架比页面高时裁掉下面，不能把最后几行压扁。 */
@Composable
private fun IntroSkeleton() {
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AwaraVideoIntroSkeleton(Modifier.wrapContentHeight(Alignment.Top, unbounded = true))
    }
}

/** 本地文件照常能放，只是站上的信息没拿到。 */
@Composable
private fun LocalFileNotice(vm: VideoVM, details: VideoDetailsState.Local) {
    val fallback = details.metadata as? VideoDetailsState.Local.Metadata.OfflineFallback ?: return
    VideoLocalInfo(
        item = details.item,
        status = fallback.status,
        isFollowing = vm.state.isFollowing,
        onFollowClick = reactionClick(vm.state.isFollowing, vm::followOrUnfollow),
        onRetry = vm::retryDetails,
    )
}

@Composable
private fun PrivateVideoNotice(details: VideoDetailsState.Online.Private) {
    val router = LocalRouterProvider.current
    val author = details.privateUser
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Awara.spacing.pageEdge, vertical = 18.dp)
    ) {
        if (author != null) {
            AwaraListGroup {
                customItem(
                    onClick = author.profileIdentifier?.let { { router.navigate("user/$it") } }
                ) {
                    AuthorRow(
                        name =
                            resolveUserDisplayName(author)
                                ?: stringResource(R.string.download_unknown_author),
                        avatar = author.avatar?.toAvatarUrl(),
                    )
                }
            }
        }
        AwaraEmptyState(
            message = stringResource(R.string.errors_private_video),
            icon = Awara.icons.privateLock,
            modifier = Modifier.padding(top = 32.dp),
            scrollable = false,
        )
    }
}
