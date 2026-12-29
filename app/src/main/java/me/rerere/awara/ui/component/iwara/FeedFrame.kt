package me.rerere.awara.ui.component.iwara

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.style.Awara

/** 翻页时新的一页从旁边多远滑进来，取自原型 `ui.js` 的 `enterList` */
private val PAGE_ENTER_DISTANCE = 20.dp
private const val ENTER_THRESHOLD = 0.004f

/**
 * 换了一批内容就回到开头。
 *
 * 在画出新内容之前就滚好，不会闪一下旧位置。批次归零有两种情况：显示着的时候归零，是整个列表重新开始，要回到开头；
 * 刚显示就是零，是应用被回收后恢复，第一批到的时候留在恢复出来的位置。
 */
@Composable
internal fun ReturnToStartEffect(batch: Int, returnToStart: () -> Unit) {
    var shown by rememberSaveable { mutableIntStateOf(batch) }
    var isFirstFrame by remember { mutableStateOf(true) }
    SideEffect {
        val isRestored = isFirstFrame && batch == 0
        if (shown != 0 && shown != batch && !isRestored) returnToStart()
        shown = batch
        isFirstFrame = false
    }
}

/**
 * 一批内容正在出现。
 *
 * @property side 从哪一侧来，-1 是左边，1 是右边，0 是原地淡入
 * @property replacesSkeleton 换掉的是骨架屏，骨架屏要等它出来了再退下，否则中间会整片黑一下
 */
private class BatchEnter(
    val progress: Animatable<Float, AnimationVector1D>,
    val side: Int,
    val replacesSkeleton: Boolean,
)

/**
 * 换了一批内容就让整块重新出现一次：翻页时从对应的一侧滑入，其他情况只淡入。
 *
 * 上一次还没走完又换了一批，就从当时的透明度接着走。切走再回来时内容没换，直接显示。
 */
@Composable
private fun rememberBatchEnter(feed: PagedFeedState<*>): BatchEnter {
    val motion = Awara.motion
    val latest = remember { arrayOfNulls<BatchEnter>(1) }
    val showedSkeleton = remember { booleanArrayOf(false) }
    // 新内容排出来的那一帧就要是透明的，所以在组合时换，不能等到副作用里
    val enter =
        remember(feed.batch) {
            val previous = latest[0]?.progress
            val start =
                when {
                    previous == null -> 1f
                    previous.isRunning -> previous.value
                    else -> 0f
                }
            val side =
                when (feed.batchEntrance) {
                    BatchEntrance.InPlace -> 0
                    BatchEntrance.FromNextPage -> 1
                    BatchEntrance.FromPreviousPage -> -1
                }
            BatchEnter(
                    progress = Animatable(start, ENTER_THRESHOLD),
                    side = if (motion.reduced) 0 else side,
                    replacesSkeleton = showedSkeleton[0],
                )
                .also { latest[0] = it }
        }
    SideEffect { showedSkeleton[0] = feed.waitsForFirstBatch }
    LaunchedEffect(enter) {
        val spring = if (enter.side == 0) motion.fade else motion.layout
        enter.progress.animateTo(1f, spring.spec(ENTER_THRESHOLD))
    }
    return enter
}

/** 列表那块地方现在显示什么。只有 [Items] 可以滚。 */
internal enum class FeedDisplay {
    Skeleton,
    Failed,
    Empty,

    /** 有内容，但都被本地黑名单过滤了，也没有更多可以加载 */
    AllHidden,
    Items,
}

/** @param hasVisibleItems 有没有能显示的内容，被本地黑名单过滤掉的不算 */
internal fun PagedFeedState<*>.display(hasVisibleItems: Boolean): FeedDisplay {
    val canLoadMore = mode == BrowseMode.Waterfall && tail != FeedTail.End
    return when {
        waitsForFirstBatch -> FeedDisplay.Skeleton
        uiState is UiState.Error -> FeedDisplay.Failed
        items.isEmpty() -> FeedDisplay.Empty
        !hasVisibleItems && !canLoadMore -> FeedDisplay.AllHidden
        else -> FeedDisplay.Items
    }
}

/**
 * 列表的外框：没有列表可显示时换成对应的状态，否则显示 [list]。
 *
 * @param emptyText 一条都没有时说什么
 * @param allHiddenText 有内容，但都是黑名单里的人的、完全隐藏了，这时说什么
 */
@Composable
internal fun FeedFrame(
    feed: PagedFeedState<*>,
    hasVisibleItems: Boolean,
    emptyIcon: ImageVector,
    topPadding: Dp,
    bottomPadding: Dp,
    onRetry: () -> Unit,
    skeleton: @Composable () -> Unit,
    emptyText: String = stringResource(R.string.feed_empty),
    allHiddenText: String = stringResource(R.string.blocklist_filtered_empty),
    list: @Composable () -> Unit,
) {
    val betweenBars = Modifier.padding(top = topPadding, bottom = bottomPadding)
    val display = feed.display(hasVisibleItems)
    val enter = rememberBatchEnter(feed)
    val isLoading = display == FeedDisplay.Skeleton
    val isSkeletonLeaving by
        remember(enter) {
            derivedStateOf { enter.replacesSkeleton && enter.progress.value < 1f }
        }
    if (isLoading || isSkeletonLeaving) {
        val loading = stringResource(R.string.feed_tail_loading)
        SkeletonFrame(
            topPadding = topPadding,
            modifier =
                if (isLoading) Modifier.semantics { contentDescription = loading }
                else
                    Modifier.clearAndSetSemantics {}
                        .graphicsLayer { alpha = 1f - enter.progress.value },
            skeleton = skeleton,
        )
    }
    val entering =
        Modifier.graphicsLayer {
            val progress = enter.progress.value
            alpha = progress.coerceIn(0f, 1f)
            translationX = enter.side * PAGE_ENTER_DISTANCE.toPx() * (1f - progress)
        }
    Box(entering) {
        FeedContent(feed, display, emptyIcon, emptyText, allHiddenText, betweenBars, onRetry, list)
    }
}

/** 骨架屏以外的几种状态，骨架屏由外面画。 */
@Composable
private fun FeedContent(
    feed: PagedFeedState<*>,
    display: FeedDisplay,
    emptyIcon: ImageVector,
    emptyText: String,
    allHiddenText: String,
    betweenBars: Modifier,
    onRetry: () -> Unit,
    list: @Composable () -> Unit,
) {
    when (display) {
        FeedDisplay.Skeleton -> Unit
        FeedDisplay.Failed -> {
            val reason = (feed.uiState as? UiState.Error)?.reason
            AwaraErrorState(reason?.asString().orEmpty(), onRetry, betweenBars)
        }
        FeedDisplay.Empty ->
            AwaraEmptyState(emptyText, betweenBars, emptyIcon)
        FeedDisplay.AllHidden ->
            AwaraEmptyState(allHiddenText, betweenBars, emptyIcon)
        FeedDisplay.Items -> list()
    }
}

/** 骨架比屏幕高时裁掉下面，不能让最后一行被压扁。 */
@Composable
private fun SkeletonFrame(
    topPadding: Dp,
    modifier: Modifier,
    skeleton: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize().clipToBounds()) {
        Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(top = topPadding)) {
            skeleton()
        }
    }
}
