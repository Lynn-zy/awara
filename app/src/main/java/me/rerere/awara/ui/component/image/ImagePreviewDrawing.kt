package me.rerere.awara.ui.component.image

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter

/** 每一帧重新量小图的位置：按下的缩小会自己放开，页面也可能在收回途中滚动。整块淡入淡出时为空。 */
private fun ImagePreviewState.measuredSlot(shown: ShownPreview): PreviewSlot? =
    if (shown.fades) null
    else (slotOf(shown.source) ?: shown.lastSlot).also { shown.lastSlot = it }

/** 画出此刻的 [image]。正在看的这张画在小图飞往全屏的途中，翻页时旁边的画在它自己的位置。 */
internal fun DrawScope.drawPreviewed(
    preview: ImagePreviewState,
    shown: ShownPreview,
    image: PreviewedImage,
) {
    // 只画一张：缩略图垫在下面会从透明图片的边上透出一圈模糊的影子
    val painter = image.fullImage ?: image.thumbnail?.let(::BitmapPainter) ?: return
    if (image !== shown.current) {
        drawCropped(painter, image.openRect())
        return
    }
    val slot = preview.measuredSlot(shown)
    val rect = shown.rect(slot)
    clipToSlot(shown, slot, rect) { drawCropped(painter, rect) }
}

/** 压在小图上面的东西，在图片上面再画一遍，随着放大变淡。会自己滑走的照原样画。 */
internal fun DrawScope.drawCovers(preview: ImagePreviewState, shown: ShownPreview) {
    val slot = preview.measuredSlot(shown) ?: return
    drawCovers(preview, slot, alpha = 1f - shown.progress.value * 2)
}

/** 裁成此刻的圆角。小图被滚动区边缘挡住的部分一开始也不露出来，随着放大慢慢放开。 */
private fun DrawScope.clipToSlot(
    shown: ShownPreview,
    slot: PreviewSlot?,
    rect: Rect,
    draw: DrawScope.() -> Unit,
) {
    val hidden = if (slot == null) 0f else 1f - shown.progress.value.coerceIn(0f, 1f)
    val shape =
        Path().apply { addRoundRect(RoundRect(rect, CornerRadius(shown.cornerRadius(slot)))) }
    clipRect(
        left = rect.left + hidden * (slot?.let { it.visible.left - it.rect.left } ?: 0f),
        top = rect.top + hidden * (slot?.let { it.visible.top - it.rect.top } ?: 0f),
        right = rect.right - hidden * (slot?.let { it.rect.right - it.visible.right } ?: 0f),
        bottom = rect.bottom - hidden * (slot?.let { it.rect.bottom - it.visible.bottom } ?: 0f),
    ) {
        clipPath(shape, block = draw)
    }
}

/** 按 [rect] 裁切着铺满，和页面上裁切显示的小图对得上。 */
private fun DrawScope.drawCropped(painter: Painter, rect: Rect) {
    val image = painter.intrinsicSize
    val size =
        if (image.isUnspecified || image.isEmpty()) rect.size
        else image * maxOf(rect.width / image.width, rect.height / image.height)
    translate(rect.center.x - size.width / 2, rect.center.y - size.height / 2) {
        with(painter) { draw(size) }
    }
}

/** 会变淡的，只画真的压在小图上的那几个，别的跟着页面一起被黑底盖住。 */
private fun DrawScope.drawCovers(preview: ImagePreviewState, slot: PreviewSlot, alpha: Float) {
    val host = preview.host?.takeIf { it.isAttached } ?: return
    if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return
    for (cover in preview.covers) {
        val picture = cover.picture ?: continue
        val bounds = cover.boundsIn(host) ?: continue
        translate(bounds.left, bounds.top) {
            if (cover.slidesOut) drawLayer(picture)
            else if (bounds.overlaps(slot.visible)) {
                drawFaded(alpha, bounds.size) { drawLayer(picture) }
            }
        }
    }
}

/** 整块变淡。直接改录下来的图层会连页面上的原件一起变淡。 */
private fun DrawScope.drawFaded(alpha: Float, area: Size, draw: DrawScope.() -> Unit) {
    if (alpha <= 0f) return
    val canvas = drawContext.canvas
    val paint = Paint().also { it.alpha = alpha.coerceAtMost(1f) }
    canvas.saveLayer(Rect(0f, 0f, area.width, area.height), paint)
    draw()
    canvas.restore()
}
