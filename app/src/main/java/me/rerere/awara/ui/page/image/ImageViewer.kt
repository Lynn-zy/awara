package me.rerere.awara.ui.page.image

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import coil.compose.AsyncImagePainter
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.toImageLarge
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.image.FullImageStatus
import me.rerere.awara.ui.component.image.rememberFullImagePainter
import me.rerere.awara.ui.component.image.rememberZoomableState
import me.rerere.awara.ui.component.image.zoomable
import me.rerere.awara.ui.style.Awara

/**
 * 整屏看图，左右滑动翻页，每张都能放大。
 *
 * @param title 作品标题，读屏时用
 * @param onTap 点了一下图片。双击放大时不会调用
 */
@Composable
internal fun ImageViewer(
    files: List<File>,
    title: String,
    pager: PagerState,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val turning = Awara.motion.page.spec<Float>(0.001f)
    val previous = stringResource(R.string.image_previous)
    val next = stringResource(R.string.image_next)
    // 开关控制、读屏的动作菜单不会滑动，翻页要另外给动作
    fun turnTo(page: Int, label: String): CustomAccessibilityAction? =
        if (page !in files.indices) null
        else
            CustomAccessibilityAction(label) {
                scope.launch { pager.animateScrollToPage(page, animationSpec = turning) }
                true
            }
    AwaraPager(
        state = pager,
        isListMoving = { false },
        modifier = modifier,
        preloadedPages = 1,
    ) { page ->
        ViewedImage(
            url = files[page].toImageLarge(),
            description =
                stringResource(R.string.image_page_description, title, page + 1, files.size),
            pageTurns = listOfNotNull(turnTo(page - 1, previous), turnTo(page + 1, next)),
            isSettledHere = pager.settledPage == page,
            onTap = onTap,
        )
    }
}

/**
 * @param pageTurns 给辅助功能用的「上一张」「下一张」
 * @param isSettledHere 是不是翻到了这一张。翻走以后复原，下次翻回来不是放大着的
 */
@Composable
private fun ViewedImage(
    url: String?,
    description: String,
    pageTurns: List<CustomAccessibilityAction>,
    isSettledHere: Boolean,
    onTap: () -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val painter = key(attempt) { rememberFullImagePainter(url) }
    val state = painter.state
    val size = (state as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize ?: Size.Zero
    val zoom = rememberZoomableState(size)
    LaunchedEffect(isSettledHere) { if (!isSettledHere && zoom.isZoomed) zoom.settleToRest() }
    val toggleLabel = stringResource(R.string.image_toggle_info)
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painter,
            contentDescription = description,
            modifier =
                Modifier.fillMaxSize()
                    .semantics {
                        onClick(toggleLabel) {
                            onTap()
                            true
                        }
                        customActions = pageTurns
                    }
                    .zoomable(zoom, onTap),
        )
        FullImageStatus(state, onRetry = { attempt++ }, Modifier.align(Alignment.Center))
    }
}
