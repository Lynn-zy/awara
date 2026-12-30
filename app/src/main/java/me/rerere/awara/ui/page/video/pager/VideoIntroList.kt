package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.formattedDuration
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraMediaCardDefaults
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraVideoCardSkeleton
import me.rerere.awara.ui.component.awara.AwaraVideoRowSkeleton
import me.rerere.awara.ui.component.awara.AwaraWorkShelf
import me.rerere.awara.ui.component.awara.AwaraWorkShelfHeader
import me.rerere.awara.ui.component.awara.AwaraWorkShelfItem
import me.rerere.awara.ui.component.awara.AwaraWorkShelfSkeleton
import me.rerere.awara.ui.component.iwara.VideoListLayout
import me.rerere.awara.ui.component.iwara.VideoWork
import me.rerere.awara.ui.component.iwara.cardColumns
import me.rerere.awara.ui.component.iwara.listCover
import me.rerere.awara.ui.component.iwara.rememberVideoListLayout
import me.rerere.awara.ui.component.iwara.rowColumns
import me.rerere.awara.ui.detailRoute
import me.rerere.awara.ui.hooks.rememberIsBlocked
import me.rerere.awara.ui.hooks.rememberListedWorks
import me.rerere.awara.ui.page.video.VideoSection
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.style.Awara

private val SECTION_BOTTOM_GAP = 8.dp
private val LIST_BOTTOM_GAP = 8.dp

/**
 * 「简介」的内容：视频信息、作者的其他视频、类似视频。
 *
 * 类似视频和发现页一样，按「作品列表布局」设置排成双列卡片或单列列表。
 */
@Composable
internal fun VideoIntroList(
    vm: VideoVM,
    video: Video,
    gridState: LazyGridState,
    onLikesClick: () -> Unit,
    onPlaylistClick: () -> Unit,
    onDownloadClick: () -> Unit,
) {
    val state = vm.state
    val isAuthorBlocked = rememberIsBlocked(video.user?.id)
    val shelfAuthor = video.user?.takeIf { it.deletedAt == null && !isAuthorBlocked }
    val authorVideos = state.authorVideos
    // 作者那段还没定下来就先不放类似视频，否则放出来以后又会往下跳
    val isRelatedWaiting = shelfAuthor != null && authorVideos is VideoSection.Waiting
    val related = if (isRelatedWaiting) VideoSection.Waiting else state.relatedVideos
    val relatedVideos =
        rememberListedWorks((related as? VideoSection.Loaded)?.videos.orEmpty()) { it.user?.id }
    val isCards = rememberVideoListLayout() == VideoListLayout.Cards
    val edge = if (isCards) AwaraMediaCardDefaults.GridHorizontalPadding else 0.dp
    val rowGap = if (isCards) AwaraMediaCardDefaults.GridRowSpacing else 0.dp
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints {
        val columns = if (isCards) cardColumns(maxWidth) else rowColumns(maxWidth)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding =
                PaddingValues(start = edge, end = edge, bottom = bottomInset + LIST_BOTTOM_GAP),
            horizontalArrangement =
                Arrangement.spacedBy(
                    if (isCards) AwaraMediaCardDefaults.GridColumnSpacing else 0.dp
                ),
        ) {
            fullRow("info", edge) {
                VideoInfo(
                    vm = vm,
                    video = video,
                    onLikesClick = onLikesClick,
                    onPlaylistClick = onPlaylistClick,
                    onDownloadClick = onDownloadClick,
                )
            }
            if (shelfAuthor != null) {
                authorSection(authorVideos, shelfAuthor, edge, onRetry = vm::loadAuthor)
            }
            val worksModifier = Modifier.padding(bottom = rowGap)
            when (related) {
                VideoSection.Waiting -> {
                    fullRow("related_title", edge) { RelatedTitle() }
                    items(columns * 2) {
                        if (isCards) AwaraVideoCardSkeleton(worksModifier) else AwaraVideoRowSkeleton()
                    }
                }
                is VideoSection.Failed -> {
                    fullRow("related_title", edge) { RelatedTitle() }
                    fullRow("related_failed", edge) { SectionFailure(related, vm::loadRelatedVideos) }
                }
                is VideoSection.Loaded ->
                    if (relatedVideos.isNotEmpty()) {
                        fullRow("related_title", edge) { RelatedTitle() }
                        items(relatedVideos, key = { "related_${it.id}" }) {
                            VideoWork(it, isCards, worksModifier)
                        }
                    }
            }
        }
    }
}

private fun LazyGridScope.authorSection(
    section: VideoSection,
    author: User,
    edge: Dp,
    onRetry: () -> Unit,
) {
    if (section is VideoSection.Loaded && section.videos.isEmpty()) return
    fullRow("author_videos", edge) {
        val router = LocalRouterProvider.current
        val title = stringResource(R.string.video_author_more)
        val openAuthor = author.profileIdentifier?.let { { router.navigate("user/$it") } }
        Column(Modifier.padding(bottom = SECTION_BOTTOM_GAP)) {
            when (section) {
                VideoSection.Waiting -> AwaraWorkShelfSkeleton()
                is VideoSection.Failed -> {
                    AwaraWorkShelfHeader(title, onActionClick = openAuthor)
                    SectionFailure(section, onRetry)
                }
                is VideoSection.Loaded -> {
                    val routes = section.videos.associate { it.id to it.detailRoute() }
                    AwaraWorkShelf(
                        title = title,
                        items = section.videos.map(Video::toShelfItem),
                        onItemClick = { router.navigate(routes.getValue(it.id)) },
                        onActionClick = openAuthor,
                    )
                }
            }
        }
    }
}

private fun Video.toShelfItem() =
    AwaraWorkShelfItem(
        id = id,
        title = title,
        coverModel = listCover(),
        duration = formattedDuration,
        isPrivate = private,
    )

@Composable
private fun RelatedTitle() = AwaraWorkShelfHeader(stringResource(R.string.video_related))

/** 一段没加载出来：只在这一段里说明原因，可以单独重试。 */
@Composable
private fun SectionFailure(failure: VideoSection.Failed, onRetry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = stringResource(R.string.video_section_failed, failure.reason.asString()),
            style = Awara.typography.footnote,
            color = Awara.colors.labelSecondary,
            modifier = Modifier.weight(1f),
        )
        AwaraButton(
            text = stringResource(R.string.retry),
            onClick = onRetry,
            variant = AwaraButtonVariant.Secondary,
            size = AwaraButtonSize.Small,
            enabled = !failure.isRetrying,
        )
    }
}

/** 占一整行、左右铺满的内容，不受列表两边边距 [edge] 的限制。 */
private fun LazyGridScope.fullRow(key: String, edge: Dp, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) {
        Column(
            Modifier.layout { measurable, constraints ->
                val edgePx = edge.roundToPx()
                val placeable = measurable.measure(constraints.offset(horizontal = edgePx * 2))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-edgePx, 0) }
            }
        ) {
            content()
        }
    }
