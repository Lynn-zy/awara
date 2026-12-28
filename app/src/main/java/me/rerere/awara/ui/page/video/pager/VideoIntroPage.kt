package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraSkeleton
import me.rerere.awara.ui.component.awara.AwaraSkeletonTextLine
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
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
    gridState: LazyStaggeredGridState,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
) {
    val state = vm.state
    val details = state.details
    // 应用被系统回收后回来，要等下面几段都到齐再放列表，否则滚动位置会被截短
    var waitsForAll by remember { mutableStateOf(gridState.firstVisibleItemIndex > 0) }
    val hasContent = details.displayVideo != null || details is VideoDetailsState.Local
    val isReady = hasContent && !details.isLoading && (!waitsForAll || state.introSettled)
    // 只等第一次。之后刷新时也会重新加载这几段，不能再换回占位
    LaunchedEffect(isReady) { if (isReady) waitsForAll = false }
    AwaraPullToRefresh(
        onRefresh = vm::refreshDetails,
        listState = gridState,
        modifier = modifier,
        enabled = isReady,
    ) {
        Box(listModifier.fillMaxSize()) {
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
                isReady -> VideoOverviewPage(vm, gridState)
                else -> VideoIntroSkeleton()
            }
        }
    }
}

@Composable
private fun PrivateVideoNotice(details: VideoDetailsState.Online.Private) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
        VideoOverviewAuthorCard(user = details.privateUser, onClickSub = null)
        AwaraEmptyState(
            message = stringResource(R.string.errors_private_video),
            icon = Awara.icons.privateLock,
            modifier = Modifier.padding(top = 32.dp),
            scrollable = false,
        )
    }
}

/** 视频信息还没到时的占位：标题两行、播放数据、简介两行、四个按钮、作者和一行标签。 */
@Composable
private fun VideoIntroSkeleton() {
    val typography = Awara.typography
    val cardShape = RoundedCornerShape(Awara.shapes.large)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            AwaraSkeletonTextLine(0.94f, typography.title3)
            AwaraSkeletonTextLine(0.56f, typography.title3)
            AwaraSkeletonTextLine(0.44f, typography.footnote)
        }
        Column {
            AwaraSkeletonTextLine(0.96f, typography.subhead)
            AwaraSkeletonTextLine(0.68f, typography.subhead)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { AwaraSkeleton(Modifier.weight(1f).height(56.dp), cardShape) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AwaraSkeleton(Modifier.size(40.dp), CircleShape)
            Column(Modifier.weight(1f)) {
                AwaraSkeletonTextLine(0.6f, typography.headline)
                AwaraSkeletonTextLine(0.4f, typography.footnote)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { AwaraSkeleton(Modifier.size(width = 64.dp, height = 32.dp), CircleShape) }
        }
    }
}
