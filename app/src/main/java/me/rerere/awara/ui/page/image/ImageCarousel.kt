package me.rerere.awara.ui.page.image

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.memory.MemoryCache
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.toImageLarge
import me.rerere.awara.data.entity.toImageOriginal
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.image.FullImageStatus
import me.rerere.awara.ui.component.image.ImagePreviewSource
import me.rerere.awara.ui.component.image.LocalImagePreview
import me.rerere.awara.ui.component.image.PreviewGallery
import me.rerere.awara.ui.component.image.PreviewImage
import me.rerere.awara.ui.component.image.imagePreviewSource
import me.rerere.awara.ui.component.image.pageTurnActions
import me.rerere.awara.ui.style.Awara

/** 中间那张最多占这么宽，两边露出前后两张，点开时放大得也明显 */
private const val CARD_WIDTH_FRACTION = 0.76f
private val CARD_GAP = 10.dp

/** 在一张上停了这么久（毫秒）才下载原图，一路翻过去的不下载 */
private const val ORIGINAL_DELAY_MS = 300L

/**
 * 一组图片左右排开，点中间那张从原处放大成大图，在大图里也能翻，翻到哪张就缩回哪张。
 *
 * @param title 作品标题，读屏时用
 */
@Composable
internal fun ImageCarousel(
    files: List<File>,
    title: String,
    pager: PagerState,
    modifier: Modifier = Modifier,
) {
    val preview = LocalImagePreview.current
    val scope = rememberCoroutineScope()
    val turning = Awara.motion.page.spec<Float>(0.001f)
    val sources = remember(files) { files.map { ImagePreviewSource() } }
    val descriptions =
        files.indices.map { page ->
            stringResource(R.string.image_page_description, title, page + 1, files.size)
        }
    fun openAt(page: Int) {
        if (page != pager.currentPage) {
            scope.launch { pager.animateScrollToPage(page, animationSpec = turning) }
            return
        }
        val images =
            files.mapIndexed { index, file ->
                PreviewImage(
                    url = file.toImageOriginal(),
                    description = descriptions[index],
                    thumbnail = MemoryCache.Key(file.toImageLarge().orEmpty()),
                )
            }
        preview.open(PreviewGallery(images, sources::get, onTurn = pager::scrollToPage), page)
    }
    // 停下来看过的才用原图。大图开着时由它去下载，页面上不再下一份
    val viewed = remember(files) { mutableStateListOf<Int>() }
    LaunchedEffect(pager.settledPage, preview.isOpen) {
        if (preview.isOpen) return@LaunchedEffect
        delay(ORIGINAL_DELAY_MS)
        if (pager.settledPage !in viewed) viewed += pager.settledPage
    }
    BoxWithConstraints(modifier) {
        val sidePadding = maxWidth * (1 - CARD_WIDTH_FRACTION) / 2
        AwaraPager(
            state = pager,
            isListMoving = { false },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = sidePadding),
            pageSpacing = CARD_GAP,
        ) { page ->
            ImageCard(
                file = files[page],
                description = descriptions[page],
                source = sources[page],
                pager = pager,
                page = page,
                mayLoadOriginal = page in viewed && !preview.isOpen,
                onOpen = { openAt(page) },
            )
        }
    }
}

/** @param mayLoadOriginal 可以去下载原图。已经下载好的，不管这个都一直用原图 */
@Composable
private fun ImageCard(
    file: File,
    description: String,
    source: ImagePreviewSource,
    pager: PagerState,
    page: Int,
    mayLoadOriginal: Boolean,
    onOpen: () -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val compressed = key(attempt) { rememberCardPainter(file.toImageLarge()) }
    var hasOriginal by remember { mutableStateOf(false) }
    val original =
        rememberCardPainter(file.toImageOriginal().takeIf { mayLoadOriginal || hasOriginal })
    val isOriginalReady = original.state is AsyncImagePainter.State.Success
    SideEffect { hasOriginal = isOriginalReady }
    val state = if (isOriginalReady) original.state else compressed.state
    val painter = (state as? AsyncImagePainter.State.Success)?.painter
    val corner = Awara.shapes.large
    val pageTurns = pageTurnActions(pager, page)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (painter != null) {
            val size = painter.intrinsicSize
            Image(
                painter = painter,
                contentDescription = description,
                modifier =
                    Modifier.aspectRatio(size.width / size.height)
                        .imagePreviewSource(source, corner)
                        .clip(RoundedCornerShape(corner))
                        .clickable(
                            onClickLabel = stringResource(R.string.image_open_full),
                            role = Role.Button,
                            onClick = onOpen,
                        )
                        .semantics { customActions = pageTurns },
            )
        }
        FullImageStatus(state, onRetry = { attempt++ })
    }
}

/** 解码到一屏大小就够清楚，省内存。 */
@Composable
private fun rememberCardPainter(url: String?): AsyncImagePainter {
    val context = LocalContext.current
    val request =
        remember(context, url) {
            val screen = context.resources.displayMetrics
            ImageRequest.Builder(context)
                .data(url)
                .size(screen.widthPixels, screen.heightPixels)
                .build()
        }
    return rememberAsyncImagePainter(request)
}
