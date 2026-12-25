package me.rerere.awara.ui.component.iwara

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.formattedDuration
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
import me.rerere.awara.ui.hooks.rememberUnblockedWorks
import me.rerere.awara.ui.page.user.resolveUserDisplayName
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

private const val INSERTION_KEY = "insertion"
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
 * 工具行、下拉刷新和页码条由页面放在外面。
 *
 * @param videoOf 从列表的一条里取出视频；收藏、播单的一条不是视频本身
 * @param onRetry 首次加载失败后点「重试」
 * @param onLoadNext 瀑布模式接下一页，自动触发或由用户在列表末尾点
 * @param gridState 滚动位置；两种布局共用，切换后停在原来的作品附近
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
    bottomPadding: Dp = 0.dp,
    insertion: FeedInsertion? = null,
    layout: VideoListLayout = rememberVideoListLayout(),
    blocklist: UserBlocklist = koinInject(),
    coverOf: (Video) -> Any? = Video::listCover,
    onOpen: (Video) -> Unit = openWork { "video/${it.id}" },
) {
    val videos = rememberUnblockedWorks(feed.items, blocklist) { videoOf(it).user?.id }
    val entries =
        remember(feed, videos, insertion) {
            feedEntries(feed, videos, insertion) { videoOf(it).id }
        }
    val isCards = layout == VideoListLayout.Cards
    ReturnToStartEffect(feed.batch) { gridState.requestScrollToItem(0) }
    LoadNextPageEffect(feed, isNearEnd = gridState::isNearEnd, onLoadNext)

    BoxWithConstraints(modifier) {
        val columns = if (isCards) cardColumns(maxWidth) else rowColumns(maxWidth)
        FeedFrame(
            feed = feed,
            hasVisibleWorks = videos.isNotEmpty(),
            emptyIcon = Awara.icons.movie,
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
                contentPadding =
                    if (isCards) AwaraMediaCardDefaults.gridContentPadding(bottomPadding)
                    else PaddingValues(bottom = bottomPadding),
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
                        VideoWork(videoOf(item), isCards, coverOf, onOpen)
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
    LoadNextPageEffect(feed, isNearEnd = gridState::isNearEnd, onLoadNext)

    BoxWithConstraints(modifier) {
        val columns = cardColumns(maxWidth)
        FeedFrame(
            feed = feed,
            hasVisibleWorks = images.isNotEmpty(),
            emptyIcon = Awara.icons.images,
            bottomPadding = bottomPadding,
            onRetry = onRetry,
            skeleton = { AwaraImageMasonrySkeleton(columns = columns) },
        ) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                state = gridState,
                contentPadding = AwaraMediaCardDefaults.gridContentPadding(bottomPadding),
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

    data object Insertion : FeedEntry<Nothing> {
        override val key = INSERTION_KEY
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
        add(visible.count { keyOf(it) in above }, FeedEntry.Insertion)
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
        FeedEntry.Insertion -> insertion?.content?.invoke()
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

/** 没有列表可显示时换成对应的状态，否则显示 [list]。 */
@Composable
private fun <T> FeedFrame(
    feed: PagedFeedState<T>,
    hasVisibleWorks: Boolean,
    emptyIcon: ImageVector,
    bottomPadding: Dp,
    onRetry: () -> Unit,
    skeleton: @Composable () -> Unit,
    list: @Composable () -> Unit,
) {
    val state = feed.uiState
    val hasMore = feed.mode == BrowseMode.Waterfall && feed.tail != FeedTail.End
    val aboveBars = Modifier.padding(bottom = bottomPadding)
    when {
        feed.waitsForFirstBatch -> SkeletonFrame(skeleton)
        state is UiState.Error ->
            AwaraErrorState(state.reason?.asString().orEmpty(), onRetry, aboveBars)
        feed.items.isEmpty() ->
            AwaraEmptyState(stringResource(R.string.feed_empty), aboveBars, emptyIcon)
        !hasVisibleWorks && !hasMore ->
            AwaraEmptyState(
                stringResource(R.string.blocklist_filtered_empty),
                aboveBars,
                emptyIcon,
            )
        else -> list()
    }
}

/** 骨架比屏幕高时裁掉下面，不能让最后一行被压扁。 */
@Composable
private fun SkeletonFrame(skeleton: @Composable () -> Unit) {
    val loading = stringResource(R.string.feed_tail_loading)
    Box(Modifier.fillMaxSize().clipToBounds().semantics { contentDescription = loading }) {
        Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) { skeleton() }
    }
}

@Composable
private fun <T> openWork(route: (T) -> String): (T) -> Unit {
    val router = LocalRouterProvider.current
    return { router.navigate(route(it)) }
}

@Composable
private fun VideoWork(
    video: Video,
    isCard: Boolean,
    coverOf: (Video) -> Any?,
    onOpen: (Video) -> Unit,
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
