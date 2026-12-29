package me.rerere.awara.ui.component.iwara

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberOverscrollEffect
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
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.formattedDuration
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.thumbnailUrl
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.data.entity.toImageLarge
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraFeedTail
import me.rerere.awara.ui.component.awara.AwaraImageCard
import me.rerere.awara.ui.component.awara.AwaraImageMasonrySkeleton
import me.rerere.awara.ui.component.awara.AwaraMediaCardDefaults
import me.rerere.awara.ui.component.awara.AwaraVideoCard
import me.rerere.awara.ui.component.awara.AwaraVideoGridSkeleton
import me.rerere.awara.ui.component.awara.AwaraVideoListSkeleton
import me.rerere.awara.ui.component.awara.AwaraVideoRow
import me.rerere.awara.ui.component.awara.LoadNextPageEffect
import me.rerere.awara.ui.component.awara.isNearEnd
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.detailRoute
import me.rerere.awara.ui.hooks.rememberUnblockedWorks
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatCompactCount
import me.rerere.awara.util.formatPublishedAgo
import org.koin.compose.koinInject

/** 卡片至少这么宽。比旧列表的 150dp 窄一点，因为新卡片的边距和间距更大，同样宽的屏幕上列数不能变少 */
private val CARD_MIN_WIDTH = 146.dp
private val CARD_COLUMNS = 2..4

/** 单列列表在宽屏上放得下时排成几列，每列至少这么宽 */
private val ROW_MIN_WIDTH = 360.dp
private val ROW_COLUMNS = 1..3

/** 翻页时新的一页从旁边多远滑进来，取自原型 `ui.js` 的 `enterList` */
private val PAGE_ENTER_DISTANCE = 20.dp
private const val ENTER_THRESHOLD = 0.004f

private const val INSERTION_KEY_PREFIX = "insertion-"
private const val TAIL_KEY = "tail"

/**
 * 插在两部作品之间、占一整行的内容，例如「上次看到这里」。
 *
 * @param beforeKey 插在哪一部作品前面，传它的 id。这部作品不在列表里时不显示，被黑名单过滤时位置不变
 */
class FeedInsertion(val beforeKey: String, val content: @Composable () -> Unit)

/**
 * 视频作品列表，按「作品列表布局」设置排成双列卡片或单列列表。
 *
 * 负责首次加载、空、失败、整页被过滤和列表末尾这些状态，换一批内容时回到开头，瀑布模式下自动接下一页。
 * 换上来的内容整块淡入，翻页时还从对应的一侧滑进来。工具行、下拉刷新和页码条由页面放在外面。
 *
 * @param videoOf 从列表的一条里取出视频；收藏、播单的一条不是视频本身
 * @param onRetry 首次加载失败后点「重试」
 * @param onLoadNext 瀑布模式接下一页，自动触发或由用户在列表末尾点
 * @param gridState 滚动位置；两种布局共用，切换后停在原来的作品附近
 * @param topPadding 盖在列表上面的顶栏的高度，顶栏收起时也不要改，否则列表会跳
 * @param bottomPadding 列表最后要为底部导航、页码条留出的高度
 * @param coverOf 封面图片，Coil 能加载的类型都可以
 * @param onOpen 点一部作品，默认打开它的详情页
 */
@Composable
fun <T> VideoFeed(
    feed: PagedFeedState<T>,
    videoOf: (T) -> Video,
    onRetry: () -> Unit,
    onLoadNext: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    overscrollEffect: OverscrollEffect? = rememberOverscrollEffect(),
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    insertion: FeedInsertion? = null,
    layout: VideoListLayout = rememberVideoListLayout(),
    blocklist: UserBlocklist = koinInject(),
    coverOf: (Video) -> Any? = Video::listCover,
    onOpen: (Video) -> Unit = openWork(Video::detailRoute),
) {
    val videos = rememberUnblockedWorks(feed.items, blocklist) { videoOf(it).user?.id }
    val entries =
        remember(feed, videos, insertion) {
            feedEntries(feed, videos, insertion) { videoOf(it).id }
        }
    val isCards = layout == VideoListLayout.Cards
    ReturnToStartEffect(feed.batch) { gridState.requestScrollToItem(0) }
    RevealTopInsertionEffect(
        entries = entries,
        isAtStart = {
            gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        },
        returnToStart = { gridState.requestScrollToItem(0) },
    )
    LoadNextPageEffect(feed, isNearEnd = gridState::isNearEnd, onLoadNext)

    BoxWithConstraints(modifier) {
        val columns = if (isCards) cardColumns(maxWidth) else rowColumns(maxWidth)
        FeedFrame(
            feed = feed,
            hasVisibleWorks = videos.isNotEmpty(),
            emptyIcon = Awara.icons.movie,
            topPadding = topPadding,
            bottomPadding = bottomPadding,
            onRetry = onRetry,
            skeleton = {
                if (isCards) AwaraVideoGridSkeleton(columns = columns)
                else AwaraVideoListSkeleton(columns = columns)
            },
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                state = gridState,
                overscrollEffect = overscrollEffect,
                contentPadding =
                    if (isCards) {
                        AwaraMediaCardDefaults.gridContentPadding(bottomPadding, topPadding)
                    } else {
                        PaddingValues(top = topPadding, bottom = bottomPadding)
                    },
                horizontalArrangement =
                    Arrangement.spacedBy(
                        if (isCards) AwaraMediaCardDefaults.GridColumnSpacing else 0.dp
                    ),
                verticalArrangement =
                    Arrangement.spacedBy(
                        if (isCards) AwaraMediaCardDefaults.GridRowSpacing else 0.dp
                    ),
            ) {
                items(
                    count = entries.size,
                    key = { entries[it].key },
                    span = { index ->
                        GridItemSpan(if (entries[index].isFullRow) maxLineSpan else 1)
                    },
                    contentType = { entries[it]::class },
                ) { index ->
                    FeedRow(entries[index], insertion, feed.tail, onLoadNext) { item ->
                        VideoWork(videoOf(item), isCards, coverOf = coverOf, onOpen = onOpen)
                    }
                }
            }
        }
    }
}

/**
 * 图片作品列表，固定用瀑布流，按图片自己的比例排。其余和 [VideoFeed] 相同。
 *
 * @param imageOf 从列表的一条里取出图片作品
 */
@Composable
fun <T> ImageFeed(
    feed: PagedFeedState<T>,
    imageOf: (T) -> Image,
    onRetry: () -> Unit,
    onLoadNext: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    overscrollEffect: OverscrollEffect? = rememberOverscrollEffect(),
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    insertion: FeedInsertion? = null,
    blocklist: UserBlocklist = koinInject(),
    coverOf: (Image) -> Any? = Image::listCover,
    onOpen: (Image) -> Unit = openWork { "image/${it.id}" },
) {
    val images = rememberUnblockedWorks(feed.items, blocklist) { imageOf(it).user.id }
    val entries =
        remember(feed, images, insertion) {
            feedEntries(feed, images, insertion) { imageOf(it).id }
        }
    ReturnToStartEffect(feed.batch) { gridState.requestScrollToItem(0) }
    RevealTopInsertionEffect(
        entries = entries,
        isAtStart = {
            gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        },
        returnToStart = { gridState.requestScrollToItem(0) },
    )
    LoadNextPageEffect(feed, isNearEnd = gridState::isNearEnd, onLoadNext)

    BoxWithConstraints(modifier) {
        val columns = cardColumns(maxWidth)
        FeedFrame(
            feed = feed,
            hasVisibleWorks = images.isNotEmpty(),
            emptyIcon = Awara.icons.images,
            topPadding = topPadding,
            bottomPadding = bottomPadding,
            onRetry = onRetry,
            skeleton = { AwaraImageMasonrySkeleton(columns = columns) },
        ) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                state = gridState,
                overscrollEffect = overscrollEffect,
                contentPadding =
                    AwaraMediaCardDefaults.gridContentPadding(bottomPadding, topPadding),
                horizontalArrangement =
                    Arrangement.spacedBy(AwaraMediaCardDefaults.GridColumnSpacing),
                verticalItemSpacing = AwaraMediaCardDefaults.MasonryVerticalSpacing,
            ) {
                items(
                    count = entries.size,
                    key = { entries[it].key },
                    span = { index ->
                        if (entries[index].isFullRow) StaggeredGridItemSpan.FullLine
                        else StaggeredGridItemSpan.SingleLane
                    },
                    contentType = { entries[it]::class },
                ) { index ->
                    FeedRow(entries[index], insertion, feed.tail, onLoadNext) { item ->
                        ImageWork(imageOf(item), coverOf, onOpen)
                    }
                }
            }
        }
    }
}

/** 列表里的一格。 */
internal sealed interface FeedEntry<out T> {
    val key: String

    data class Work<T>(override val key: String, val item: T) : FeedEntry<T>

    /** 键里带着位置：列表按第一项的键保持位置，这一行移走时不能把列表也带过去。 */
    data class Insertion(val beforeKey: String) : FeedEntry<Nothing> {
        override val key = INSERTION_KEY_PREFIX + beforeKey
    }

    data object Tail : FeedEntry<Nothing> {
        override val key = TAIL_KEY
    }

    val isFullRow: Boolean
        get() = this !is Work
}

/**
 * 排出列表里从上到下的每一格。
 *
 * @param visible [PagedFeedState.items] 里去掉黑名单作者之后剩下的，顺序不变；一部都不剩时不放插入的内容
 */
internal fun <T> feedEntries(
    feed: PagedFeedState<T>,
    visible: List<T>,
    insertion: FeedInsertion?,
    keyOf: (T) -> String,
): List<FeedEntry<T>> = buildList {
    visible.mapTo(this) { FeedEntry.Work(keyOf(it), it) }
    val target = insertion?.let { feed.items.indexOfFirst { item -> keyOf(item) == it.beforeKey } }
    if (visible.isNotEmpty() && target != null && target >= 0) {
        val above = feed.items.take(target).mapTo(mutableSetOf(), keyOf)
        add(visible.count { keyOf(it) in above }, FeedEntry.Insertion(insertion.beforeKey))
    }
    if (feed.mode == BrowseMode.Waterfall) add(FeedEntry.Tail)
}

@Composable
private fun <T> FeedRow(
    entry: FeedEntry<T>,
    insertion: FeedInsertion?,
    tail: FeedTail,
    onLoadNext: () -> Unit,
    work: @Composable (T) -> Unit,
) {
    when (entry) {
        is FeedEntry.Work -> work(entry.item)
        is FeedEntry.Insertion -> insertion?.content?.invoke()
        FeedEntry.Tail -> AwaraFeedTail(tail, onLoadNext)
    }
}

/**
 * 换了一批内容就回到开头。
 *
 * 在画出新内容之前就滚好，不会闪一下旧位置。批次归零有两种情况：显示着的时候归零，是整个列表重新开始，要回到开头；
 * 刚显示就是零，是应用被回收后恢复，第一批到的时候留在恢复出来的位置。
 */
@Composable
private fun ReturnToStartEffect(batch: Int, returnToStart: () -> Unit) {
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
 * 停在开头时，新插到最上面的那一行要露出来。列表自己会跟着原来第一部作品走，把它挡在顶栏后面。
 *
 * 列表刚显示时也算新插的：不在屏幕上的时候，这一行可能已经换过位置。
 *
 * @param isAtStart 列表是不是停在开头，应用被回收后恢复、还没有排出内容时也要准
 */
@Composable
private fun RevealTopInsertionEffect(
    entries: List<FeedEntry<*>>,
    isAtStart: () -> Boolean,
    returnToStart: () -> Unit,
) {
    val isOnTop = entries.firstOrNull() is FeedEntry.Insertion
    var wasOnTop by remember { mutableStateOf(false) }
    SideEffect {
        if (isOnTop && !wasOnTop && isAtStart()) returnToStart()
        wasOnTop = isOnTop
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

/** 列表那块地方现在显示什么。只有 [Works] 可以滚。 */
private enum class FeedDisplay {
    Skeleton,
    Failed,
    Empty,

    /** 有作品，但都被本地黑名单过滤了，也没有更多可以加载 */
    AllHidden,
    Works,
}

private fun PagedFeedState<*>.display(hasVisibleWorks: Boolean): FeedDisplay {
    val canLoadMore = mode == BrowseMode.Waterfall && tail != FeedTail.End
    return when {
        waitsForFirstBatch -> FeedDisplay.Skeleton
        uiState is UiState.Error -> FeedDisplay.Failed
        items.isEmpty() -> FeedDisplay.Empty
        !hasVisibleWorks && !canLoadMore -> FeedDisplay.AllHidden
        else -> FeedDisplay.Works
    }
}

/** 屏幕上是不是可以滚的列表，而不是骨架、空状态或加载失败。拉黑作者后会跟着变。 */
@Composable
fun showsWorkList(feed: PagedFeedState<out Media>): Boolean {
    val visible = rememberUnblockedWorks(feed.items) { it.user?.id }
    return feed.display(visible.isNotEmpty()) == FeedDisplay.Works
}

/** 没有列表可显示时换成对应的状态，否则显示 [list]。 */
@Composable
private fun <T> FeedFrame(
    feed: PagedFeedState<T>,
    hasVisibleWorks: Boolean,
    emptyIcon: ImageVector,
    topPadding: Dp,
    bottomPadding: Dp,
    onRetry: () -> Unit,
    skeleton: @Composable () -> Unit,
    list: @Composable () -> Unit,
) {
    val betweenBars = Modifier.padding(top = topPadding, bottom = bottomPadding)
    val display = feed.display(hasVisibleWorks)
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
    Box(entering) { FeedContent(feed, display, emptyIcon, betweenBars, onRetry, list) }
}

/** 骨架屏以外的几种状态，骨架屏由外面画。 */
@Composable
private fun <T> FeedContent(
    feed: PagedFeedState<T>,
    display: FeedDisplay,
    emptyIcon: ImageVector,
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
            AwaraEmptyState(stringResource(R.string.feed_empty), betweenBars, emptyIcon)
        FeedDisplay.AllHidden ->
            AwaraEmptyState(
                stringResource(R.string.blocklist_filtered_empty),
                betweenBars,
                emptyIcon,
            )
        FeedDisplay.Works -> list()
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

@Composable
private fun <T> openWork(route: (T) -> String): (T) -> Unit {
    val router = LocalRouterProvider.current
    return { router.navigate(route(it)) }
}

/**
 * 列表里的一部视频，按「作品列表布局」设置画成卡片或一行。
 *
 * @param isCard 双列卡片，否则是单列里的一行
 */
@Composable
internal fun VideoWork(
    video: Video,
    isCard: Boolean,
    modifier: Modifier = Modifier,
    coverOf: (Video) -> Any? = Video::listCover,
    onOpen: (Video) -> Unit = openWork(Video::detailRoute),
) {
    val likes = formatCompactCount(video.numLikes)
    val time = formatPublishedAgo(video.createdAt)
    if (isCard) {
        AwaraVideoCard(
            title = video.title.trim(),
            coverModel = coverOf(video),
            likesText = likes,
            relativeTime = time,
            duration = video.formattedDuration,
            authorName = resolveUserDisplayName(video.user),
            authorAvatarModel = video.user?.avatar?.toAvatarUrl(),
            onClick = { onOpen(video) },
            modifier = modifier,
            isPrivate = video.private,
        )
    } else {
        AwaraVideoRow(
            title = video.title.trim(),
            coverModel = coverOf(video),
            likesText = likes,
            relativeTime = time,
            duration = video.formattedDuration,
            authorName = resolveUserDisplayName(video.user),
            authorAvatarModel = video.user?.avatar?.toAvatarUrl(),
            onClick = { onOpen(video) },
            modifier = modifier,
            isPrivate = video.private,
        )
    }
}

@Composable
private fun ImageWork(image: Image, coverOf: (Image) -> Any?, onOpen: (Image) -> Unit) {
    AwaraImageCard(
        title = image.title.trim(),
        coverModel = coverOf(image),
        likesText = formatCompactCount(image.numLikes),
        relativeTime = formatPublishedAgo(image.createdAt),
        authorName = resolveUserDisplayName(image.user),
        authorAvatarModel = image.user.avatar?.toAvatarUrl(),
        onClick = { onOpen(image) },
        coverAspectRatio = image.coverRatio ?: AwaraMediaCardDefaults.GridCoverAspectRatio,
        imageCount = image.numImages,
    )
}

/** 还没处理完的视频没有文件，也就没有封面。 */
internal fun Video.listCover(): String? =
    if (file == null && embedUrl == null) null else thumbnailUrl()

/** 小图被服务端裁成了 220×160，知道原图比例时要用保持原比例的大图。 */
internal fun Image.listCover(): String? =
    if (coverRatio == null) thumbnailUrl() else thumbnail.toImageLarge()

internal val Image.coverRatio: Float?
    get() {
        val width = thumbnail.width?.takeIf { it > 0 } ?: return null
        val height = thumbnail.height?.takeIf { it > 0 } ?: return null
        return width.toFloat() / height
    }

/** 屏幕宽 [width] 时双列卡片和图片瀑布流排几列。 */
internal fun cardColumns(width: Dp): Int {
    val gap = AwaraMediaCardDefaults.GridColumnSpacing
    val content = width - AwaraMediaCardDefaults.GridHorizontalPadding * 2
    return ((content + gap) / (CARD_MIN_WIDTH + gap)).toInt().coerceIn(CARD_COLUMNS)
}

/** 屏幕宽 [width] 时单列列表排几列。 */
internal fun rowColumns(width: Dp): Int = (width / ROW_MIN_WIDTH).toInt().coerceIn(ROW_COLUMNS)
