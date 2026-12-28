package me.rerere.awara.ui.component.image

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import kotlin.math.abs
import kotlinx.coroutines.delay
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.HandlePageBack
import me.rerere.awara.ui.component.awara.LinearVelocityTracker
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.util.findActivityOrNull
import me.rerere.awara.util.writeToClipboard

/** 原图解码后最长的一边不超过这么多像素。放大到 5 倍也够清楚，再大有的手机会画不出来 */
private const val MAX_DECODED_PX = 4096

/** 加载超过这么久（毫秒）才显示加载圈，很快加载完的不闪一下 */
private const val LOADING_HINT_DELAY_MS = 300L

/** 加载圈和失败说明压在图片上，垫一层深色才看得清 */
private val StatusBackground = Color.Black.copy(alpha = 0.7f)

/** 往下拖时，按钮和说明比黑底先消失 */
private const val CONTROLS_FADE_SPEED = 3f

/** 盖在页面上的大图。画在哪里见 [drawFlyingImage]。 */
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
                        onSave = { saver.save(shown.image.url) },
                        onCopyLink = {
                            context.writeToClipboard("image_url", shown.image.url)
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

/** 压在黑底上的东西一直用深色主题的颜色，不随应用的浅色主题变。 */
@Composable
private fun OnBlackBackdrop(content: @Composable () -> Unit) =
    AwaraStyleProvider(
        style = Awara.style,
        darkTheme = true,
        reducedMotion = Awara.motion.reduced,
        content = content,
    )

@Composable
private fun FlyingImage(
    preview: ImagePreviewState,
    shown: ShownPreview,
    isSaving: Boolean,
    onSave: () -> Unit,
    onCopyLink: () -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val painter = key(attempt) { rememberFullImagePainter(shown) }
    val state = painter.state
    val fullImage = (state as? AsyncImagePainter.State.Success)?.painter
    shown.zoom.KeepUp(
        fullImage?.intrinsicSize
            ?: shown.thumbnail?.let { Size(it.width.toFloat(), it.height.toFloat()) }
            ?: Size.Zero
    )
    if (preview.isOpen) {
        HandlePageBack(enabled = true, onBack = preview::close)
        LightSystemBarIcons()
        val focus = LocalFocusManager.current
        LaunchedEffect(Unit) { focus.clearFocus() }
    }

    // 关闭时点按直接落到下面的页面上，缩到一半还能再点小图放大回来，或者马上点页面的返回按钮
    val whileOpen =
        if (preview.isOpen) {
            Modifier.previewSemantics(shown.image.description, preview::close)
                .dragsToDismiss(preview, shown)
                .zoomGestures(shown.zoom, onTap = preview::close)
        } else {
            Modifier.clearAndSetSemantics {}
        }
    Box(
        Modifier.fillMaxSize()
            .then(whileOpen)
            .graphicsLayer { if (shown.fades) alpha = shown.progress.value.coerceIn(0f, 1f) }
            .drawBehind { drawFlyingImage(preview, shown, fullImage) }
    ) {
        if (!preview.isOpen) return@Box
        val fading = Modifier.graphicsLayer { alpha = shown.controlsAlpha() }
        LoadingStatus(state, onRetry = { attempt++ }, fading.align(Alignment.Center))
        PreviewBar(
            isSaving = isSaving,
            onClose = preview::close,
            onCopyLink = onCopyLink,
            onSave = onSave,
            modifier = fading,
        )
    }
}

/** 图片以外的按钮和说明此刻有多清楚：起飞到后半程才出现，往下拖时先消失。 */
private fun ShownPreview.controlsAlpha(): Float {
    val opened = if (fades) 1f else (progress.value * 2 - 1).coerceIn(0f, 1f)
    val dragged = drag.fraction(zoom.viewport.height) * CONTROLS_FADE_SPEED
    return opened * (1f - dragged).coerceIn(0f, 1f)
}

@Composable
private fun rememberFullImagePainter(shown: ShownPreview): AsyncImagePainter {
    val context = LocalContext.current
    val request =
        remember(context, shown) {
            ImageRequest.Builder(context)
                .data(shown.image.url)
                .size(MAX_DECODED_PX)
                .crossfade(shown.thumbnail == null)
                .build()
        }
    return rememberAsyncImagePainter(request)
}

/** 大图没有加载出来时，图片中间显示加载圈，或者失败的说明和重试。 */
@Composable
private fun LoadingStatus(
    state: AsyncImagePainter.State,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is AsyncImagePainter.State.Loading -> {
            var isSlow by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(LOADING_HINT_DELAY_MS)
                isSlow = true
            }
            if (isSlow) {
                Box(
                    modifier.size(56.dp).background(StatusBackground, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraLoadingIndicator(prominent = false, color = Color.White)
                }
            }
        }
        is AsyncImagePainter.State.Error ->
            Column(
                modifier =
                    modifier
                        .background(StatusBackground, RoundedCornerShape(Awara.shapes.medium))
                        // 没点准「重试」，不能算成点图片关闭
                        .pointerInput(Unit) { detectTapGestures {} }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AwaraText(stringResource(R.string.image_load_failed), color = Color.White)
                AwaraButton(
                    text = stringResource(R.string.retry),
                    onClick = onRetry,
                    variant = AwaraButtonVariant.Secondary,
                    icon = Awara.icons.refresh,
                )
            }
        is AsyncImagePainter.State.Success,
        AsyncImagePainter.State.Empty -> Unit
    }
}

/** 顶上的关闭、复制链接和保存。后面垫一层往下变淡的黑色，很高的白色图片上也看得清。 */
@Composable
private fun PreviewBar(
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
        Spacer(Modifier.weight(1f))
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
private fun Modifier.previewSemantics(description: String, onClose: () -> Unit): Modifier {
    val title = stringResource(R.string.image_preview)
    val close = stringResource(R.string.close)
    return semantics {
        paneTitle = title
        contentDescription = description.ifBlank { title }
        role = Role.Image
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
            if (shown.zoom.isZoomed) return@awaitEachGesture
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
