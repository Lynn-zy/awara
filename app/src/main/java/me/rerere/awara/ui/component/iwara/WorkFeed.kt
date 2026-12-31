package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import me.rerere.awara.data.repo.LikeChanges
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraBlockedWorkCard
import me.rerere.awara.ui.component.awara.AwaraBlockedWorkRow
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
import me.rerere.awara.ui.detailRoute
import me.rerere.awara.ui.hooks.BlockedDisplay
import me.rerere.awara.ui.hooks.rememberBlockedDisplay
import me.rerere.awara.ui.hooks.rememberListedWorks
import me.rerere.awara.ui.hooks.shownLikesOf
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
 * @param emptyText 一部作品都没有时说什么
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
    emptyText: String = stringResource(R.string.feed_empty),
    layout: VideoListLayout = rememberVideoListLayout(),
    blocklist: UserBlocklist = koinInject(),
    likeChanges: LikeChanges = koinInject(),
    coverOf: (Video) -> Any? = Video::listCover,
    onOpen: (Video) -> Unit = openRoute(Video::detailRoute),
    onOpenAuthor: (profile: String) -> Unit = openProfile(),
) {
    val videos = rememberListedWorks(feed.items, blocklist) { videoOf(it).user?.id }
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
            hasVisibleItems = videos.isNotEmpty(),
            emptyIcon = Awara.icons.movie,
            emptyText = emptyText,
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
                        VideoWork(
                            videoOf(item),
                            isCards,
                            blocklist = blocklist,
                            likeChanges = likeChanges,
                            coverOf = coverOf,
                            onOpen = onOpen,
                            onOpenAuthor = onOpenAuthor,
                        )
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
    emptyText: String = stringResource(R.string.feed_empty),
    blocklist: UserBlocklist = koinInject(),
    likeChanges: LikeChanges = koinInject(),
    coverOf: (Image) -> Any? = Image::listCover,
    onOpen: (Image) -> Unit = openRoute { "image/${it.id}" },
    onOpenAuthor: (profile: String) -> Unit = openProfile(),
) {
    val images = rememberListedWorks(feed.items, blocklist) { imageOf(it).user.id }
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
            hasVisibleItems = images.isNotEmpty(),
            emptyIcon = Awara.icons.images,
            emptyText = emptyText,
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
                        ImageWork(
                            imageOf(item),
                            blocklist,
                            likeChanges,
                            coverOf,
                            onOpen,
                            onOpenAuthor,
                        )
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

/** 屏幕上是不是可以滚的列表，而不是骨架、空状态或加载失败。拉黑作者后会跟着变。 */
@Composable
fun showsWorkList(feed: PagedFeedState<out Media>): Boolean {
    val visible = rememberListedWorks(feed.items) { it.user?.id }
    return feed.display(visible.isNotEmpty()) == FeedDisplay.Items
}

@Composable
private fun <T> openRoute(route: (T) -> String): (T) -> Unit {
    val router = LocalRouterProvider.current
    return { router.navigate(route(it)) }
}

@Composable
private fun openProfile(): (profile: String) -> Unit = openRoute { "user/$it" }

/**
 * 列表里的一部视频，按「作品列表布局」设置画成卡片或一行。作者在黑名单里时画成占位，点了照样能看。
 *
 * @param isCard 双列卡片，否则是单列里的一行
 */
@Composable
internal fun VideoWork(
    video: Video,
    isCard: Boolean,
    modifier: Modifier = Modifier,
    blocklist: UserBlocklist = koinInject(),
    likeChanges: LikeChanges = koinInject(),
    coverOf: (Video) -> Any? = Video::listCover,
    onOpen: (Video) -> Unit = openRoute(Video::detailRoute),
    onOpenAuthor: (profile: String) -> Unit = openProfile(),
) {
    if (rememberBlockedDisplay(blocklist)(video.user?.id) == BlockedDisplay.Folded) {
        val text = stringResource(R.string.blocked_video)
        if (isCard) AwaraBlockedWorkCard(text, onClick = { onOpen(video) }, modifier)
        else AwaraBlockedWorkRow(text, onClick = { onOpen(video) }, modifier)
        return
    }
    val openAuthor = video.user?.profileIdentifier?.let { { onOpenAuthor(it) } }
    val likes = shownLikesOf(video, likeChanges)
    val likesText = formatCompactCount(likes.count)
    val time = formatPublishedAgo(video.createdAt)
    if (isCard) {
        AwaraVideoCard(
            title = video.title.trim(),
            coverModel = coverOf(video),
            likesText = likesText,
            relativeTime = time,
            duration = video.formattedDuration,
            authorName = resolveUserDisplayName(video.user),
            authorAvatarModel = video.user?.avatar?.toAvatarUrl(),
            onClick = { onOpen(video) },
            modifier = modifier,
            onAuthorClick = openAuthor,
            isLiked = likes.isLiked,
            isPrivate = video.private,
        )
    } else {
        AwaraVideoRow(
            title = video.title.trim(),
            coverModel = coverOf(video),
            likesText = likesText,
            relativeTime = time,
            duration = video.formattedDuration,
            authorName = resolveUserDisplayName(video.user),
            authorAvatarModel = video.user?.avatar?.toAvatarUrl(),
            onClick = { onOpen(video) },
            modifier = modifier,
            onAuthorClick = openAuthor,
            isLiked = likes.isLiked,
            isPrivate = video.private,
        )
    }
}

@Composable
private fun ImageWork(
    image: Image,
    blocklist: UserBlocklist,
    likeChanges: LikeChanges,
    coverOf: (Image) -> Any?,
    onOpen: (Image) -> Unit,
    onOpenAuthor: (profile: String) -> Unit,
) {
    if (rememberBlockedDisplay(blocklist)(image.user.id) == BlockedDisplay.Folded) {
        AwaraBlockedWorkCard(
            text = stringResource(R.string.blocked_image),
            onClick = { onOpen(image) },
            coverAspectRatio = image.coverRatio ?: AwaraMediaCardDefaults.GridCoverAspectRatio,
        )
        return
    }
    val likes = shownLikesOf(image, likeChanges)
    AwaraImageCard(
        title = image.title.trim(),
        coverModel = coverOf(image),
        likesText = formatCompactCount(likes.count),
        relativeTime = formatPublishedAgo(image.createdAt),
        authorName = resolveUserDisplayName(image.user),
        authorAvatarModel = image.user.avatar?.toAvatarUrl(),
        onClick = { onOpen(image) },
        onAuthorClick = image.user.profileIdentifier?.let { { onOpenAuthor(it) } },
        coverAspectRatio = image.coverRatio ?: AwaraMediaCardDefaults.GridCoverAspectRatio,
        imageCount = image.numImages,
        isLiked = likes.isLiked,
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
