package me.rerere.awara.ui.component.image

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImagePainter
import kotlin.math.abs
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.HandlePageBack
import me.rerere.awara.ui.component.awara.LinearVelocityTracker
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.findActivityOrNull
import me.rerere.awara.util.writeToClipboard

/** 往下拖时，按钮和说明比黑底先消失 */
private const val CONTROLS_FADE_SPEED = 3f

/** 盖在页面上的大图。画在哪里见 [drawPreviewed]。 */
@Composable
internal fun ImagePreviewOverlay(preview: ImagePreviewState) {
    val snackbar = rememberAwaraSnackbarState()
    val snackbarHost = remember(snackbar) { movableContentOf { AwaraSnackbarHost(snackbar) } }
    val saver = rememberImageSaver(snackbar)
    val context = LocalContext.current
    val copied = stringResource(R.string.copied_to_clipboard)
    Box(Modifier.fillMaxSize()) {
        preview.shown?.let { shown ->
            key(shown) {
                OnBlackBackdrop {
                    FlyingImage(
                        preview = preview,
                        shown = shown,
                        isSaving = saver.isSaving,
                        onSave = { saver.save(shown.current.image.url) },
                        onCopyLink = {
                            context.writeToClipboard("image_url", shown.current.image.url)
                            snackbar.show(copied)
                        },
                    )
                }
            }
        }
        // 保存到一半就关掉大图，结果的提示条会出现在页面上，那时要用页面自己的颜色
        Box(Modifier.align(Alignment.BottomCenter)) {
            if (preview.shown == null) snackbarHost() else OnBlackBackdrop(snackbarHost)
        }
    }
}

@Composable
private fun FlyingImage(
    preview: ImagePreviewState,
    shown: ShownPreview,
    isSaving: Boolean,
    onSave: () -> Unit,
    onCopyLink: () -> Unit,
) {
    val count = shown.gallery.images.size
    if (preview.isOpen) {
        HandlePageBack(enabled = true, onBack = preview::close)
        LightSystemBarIcons()
        val focus = LocalFocusManager.current
        LaunchedEffect(Unit) { focus.clearFocus() }
        LaunchedEffect(Unit) {
            var from = shown.pager.currentPage
            snapshotFlow { shown.pager.currentPage }
                .collect { page ->
                    if (page != from) preview.onTurned(shown, from, page)
                    from = page
                }
        }
    }
    Box(
        Modifier.fillMaxSize()
            .then(if (preview.isOpen) Modifier else Modifier.clearAndSetSemantics {})
            .graphicsLayer { if (shown.fades) alpha = shown.progress.value.coerceIn(0f, 1f) }
            .drawBehind { drawRect(Color.Black, alpha = shown.backdropAlpha()) }
    ) {
        // 关闭时不留翻页器，点按才能直接落到下面的页面上
        if (preview.isOpen && count > 1) {
            AwaraPager(shown.pager, isListMoving = { false }, preloadedPages = 1) { page ->
                PreviewedPage(preview, shown, page, isHere = shown.pager.settledPage == page)
            }
        } else {
            PreviewedPage(preview, shown, shown.pager.currentPage, isHere = true)
        }
        Spacer(Modifier.fillMaxSize().drawBehind { drawCovers(preview, shown) })
        if (!preview.isOpen) return@Box
        PreviewBar(
            pageNumber = if (count > 1) "${shown.pager.currentPage + 1} / $count" else "",
            isSaving = isSaving,
            onClose = preview::close,
            onCopyLink = onCopyLink,
            onSave = onSave,
            modifier = Modifier.graphicsLayer { alpha = shown.controlsAlpha() },
        )
    }
}

/**
 * 一张大图。
 *
 * @param isHere 是不是停在这一张。旁边的先用小图顶着，翻到了才下载原图；翻走以后复原，下次翻回来不是放大着的
 */
@Composable
private fun PreviewedPage(
    preview: ImagePreviewState,
    shown: ShownPreview,
    page: Int,
    isHere: Boolean,
) {
    val image = shown.pageAt(page)
    remember(image, isHere) { image.findThumbnail() }
    var attempt by remember { mutableIntStateOf(0) }
    val url = image.image.url.takeIf { isHere || image.fullImage != null }
    val painter =
        key(attempt) { rememberFullImagePainter(url, crossfade = image.thumbnail == null) }
    val state = if (url == null) AsyncImagePainter.State.Empty else painter.state
    if (state is AsyncImagePainter.State.Success) SideEffect { image.fullImage = state.painter }
    image.zoom.KeepUp(image.size)
    LaunchedEffect(isHere) { if (!isHere && image.zoom.isZoomed) image.zoom.settleToRest() }

    // 关闭时点按直接落到下面的页面上，缩到一半还能再点小图放大回来，或者马上点页面的返回按钮
    val whileOpen =
        if (preview.isOpen) {
            Modifier.previewSemantics(
                    image.image.description,
                    pageTurnActions(shown.pager, page),
                    preview::close,
                )
                .dragsToDismiss(preview, shown)
                .zoomGestures(image.zoom, onTap = preview::close)
        } else {
            Modifier
        }
    Box(Modifier.fillMaxSize().then(whileOpen).drawBehind { drawPreviewed(preview, shown, image) }) {
        if (!preview.isOpen) return@Box
        // 顶着的图已经够清楚，就悄悄换成原图，不用加载圈挡着
        if (state is AsyncImagePainter.State.Loading && image.looksSharp) return@Box
        FullImageStatus(
            state = state,
            onRetry = { attempt++ },
            modifier =
                Modifier.align(Alignment.Center).graphicsLayer { alpha = shown.controlsAlpha() },
        )
    }
}

/** 图片以外的按钮和说明此刻有多清楚：起飞到后半程才出现，往下拖时先消失。 */
private fun ShownPreview.controlsAlpha(): Float {
    val opened = if (fades) 1f else (progress.value * 2 - 1).coerceIn(0f, 1f)
    val dragged = drag.fraction(current.zoom.viewport.height) * CONTROLS_FADE_SPEED
    return opened * (1f - dragged).coerceIn(0f, 1f)
}

/** 顶上的关闭、页码、复制链接和保存。后面垫一层往下变淡的黑色，很高的白色图片上也看得清。 */
@Composable
private fun PreviewBar(
    pageNumber: String,
    isSaving: Boolean,
    onClose: () -> Unit,
    onCopyLink: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                // 点到按钮之间的空隙，或者保存中禁用的按钮，不能算成点图片关闭
                .pointerInput(Unit) { detectTapGestures {} }
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)
                    )
                )
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .padding(start = 8.dp, top = 4.dp, end = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraIconButton(
            icon = Awara.icons.close,
            contentDescription = stringResource(R.string.close),
            onClick = onClose,
            tint = Color.White,
        )
        AwaraText(
            text = pageNumber,
            modifier = Modifier.weight(1f),
            style = Awara.typography.headline.copy(fontFeatureSettings = "tnum", textAlign = TextAlign.Center),
            color = Color.White,
            maxLines = 1,
        )
        AwaraIconButton(
            icon = Awara.icons.link,
            contentDescription = stringResource(R.string.copy_image_link),
            onClick = onCopyLink,
            tint = Color.White,
        )
        AwaraButton(
            text = stringResource(R.string.image_save),
            onClick = onSave,
            modifier = Modifier.padding(start = 4.dp),
            variant = AwaraButtonVariant.Subtle,
            icon = Awara.icons.download,
            enabled = !isSaving,
        )
    }
}

@Composable
private fun Modifier.previewSemantics(
    description: String,
    pageTurns: List<CustomAccessibilityAction>,
    onClose: () -> Unit,
): Modifier {
    val title = stringResource(R.string.image_preview)
    val close = stringResource(R.string.close)
    return semantics {
        paneTitle = title
        contentDescription = description.ifBlank { title }
        role = Role.Image
        customActions = pageTurns
        onClick(close) {
            onClose()
            true
        }
    }
}

/** 黑底上的状态栏和导航栏图标用白色，关闭后改回原来的。 */
@Composable
private fun LightSystemBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivityOrNull()?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val darkStatusIcons = bars?.isAppearanceLightStatusBars ?: false
        val darkNavigationIcons = bars?.isAppearanceLightNavigationBars ?: false
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = darkStatusIcons
            bars?.isAppearanceLightNavigationBars = darkNavigationIcons
        }
    }
}

/** 没放大时往下拖，图片跟着手指走，松手关闭或者弹回。横着拖和往上拖不管。 */
private fun Modifier.dragsToDismiss(preview: ImagePreviewState, shown: ShownPreview): Modifier =
    pointerInput(preview, shown) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (shown.current.zoom.isZoomed) return@awaitEachGesture
            val velocityX = LinearVelocityTracker()
            val velocityY = LinearVelocityTracker()
            fun track(finger: PointerInputChange) {
                val moved = finger.position - down.position
                velocityX.add(finger.uptimeMillis, moved.x)
                velocityY.add(finger.uptimeMillis, moved.y)
            }
            track(down)
            val height = size.height.toFloat()
            val drag = shown.drag
            var last = awaitDownwardDrag(down, ::track) ?: return@awaitEachGesture
            val moved = last.position - down.position
            drag.grab(last.position)
            drag.move(moved * (1 - viewConfiguration.touchSlop / moved.getDistance()), height)
            last.consume()
            while (true) {
                val finger = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                // 第二根手指按下来缩放，或者系统收走了手势
                if (finger == null || finger.isConsumed) {
                    drag.settle(Offset.Zero, preview.motion)
                    break
                }
                track(finger)
                finger.consume()
                if (!finger.pressed) {
                    preview.releaseDrag(
                        Offset(
                            velocityX.calculateVelocity(finger.uptimeMillis),
                            velocityY.calculateVelocity(finger.uptimeMillis),
                        )
                    )
                    break
                }
                drag.move(finger.position - last.position, height)
                last = finger
            }
        }
    }

/** 等一根手指往下走过触摸阈值，返回那一刻的位置。走了别的方向、多了手指或者被拿走了，返回空。 */
private suspend fun AwaitPointerEventScope.awaitDownwardDrag(
    down: PointerInputChange,
    onMove: (PointerInputChange) -> Unit,
): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent()
        val finger = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (!finger.pressed || finger.isConsumed && finger.previousPressed) return null
        if (event.changes.count { it.pressed } > 1) return null
        onMove(finger)
        val moved = finger.position - down.position
        if (moved.getDistance() <= viewConfiguration.touchSlop) continue
        return finger.takeIf { moved.y > abs(moved.x) }
    }
}
