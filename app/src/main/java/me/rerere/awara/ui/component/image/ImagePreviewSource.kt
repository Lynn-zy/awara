package me.rerere.awara.ui.component.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

/**
 * 页面上的一张小图，大图预览从它这里放大，关闭时缩回它这里。
 *
 * 用 [rememberImagePreviewSource] 创建，用 [imagePreviewSource] 标在图片上。
 */
@Stable
class ImagePreviewSource internal constructor() {
    internal var coordinates: LayoutCoordinates? = null
    internal var cornerRadius: Dp = 0.dp

    /** 图正在预览里，原处空着，不会同时看到两张 */
    internal var isAway by mutableStateOf(false)
}

@Composable
fun rememberImagePreviewSource(): ImagePreviewSource = remember { ImagePreviewSource() }

/**
 * 标出大图预览从哪里放大。要标在图片本身上，不要标在带边框或者留白的容器上，否则起飞时会跳一下。
 *
 * 图片上的点按不要带水波纹（`indication = null`）。图飞走以后原处不画，水波纹要等图落回来才补播，看着像闪了一下。
 *
 * @param cornerRadius 小图的圆角，放大时连续变成直角。圆形的传 [Dp.Infinity]
 */
fun Modifier.imagePreviewSource(source: ImagePreviewSource, cornerRadius: Dp = 0.dp): Modifier =
    onPlaced {
            source.coordinates = it
            source.cornerRadius = cornerRadius
        }
        .drawWithContent { if (!source.isAway) drawContent() }

/**
 * 压在小图上面的东西，例如悬浮的输入栏和页码条。图从它们下面飞出来、再飞回它们下面，不会突然盖在上面。
 */
fun Modifier.staysAboveImagePreview(): Modifier = this then CoverElement(slidesOut = false)

/**
 * 大图打开时往下滑出屏幕的东西，例如图片详情的信息抽屉。它一直在黑底上面，跟着图片放大一起让开，往下拖着关闭时跟着回来。
 *
 * @param distance 要走多少像素才完全在屏幕外
 */
@Composable
fun Modifier.slidesOutForImagePreview(distance: () -> Float): Modifier {
    val preview = LocalImagePreview.current
    return this.graphicsLayer { translationY = distance() * preview.openness }
        .then(CoverElement(slidesOut = true))
}

private data class CoverElement(val slidesOut: Boolean) : ModifierNodeElement<ImagePreviewCover>() {
    override fun create() = ImagePreviewCover(slidesOut)

    override fun update(node: ImagePreviewCover) {
        node.slidesOut = slidesOut
    }

    override fun InspectorInfo.inspectableProperties() {
        name = if (slidesOut) "slidesOutForImagePreview" else "staysAboveImagePreview"
    }
}

/**
 * 预览打开期间把自己的样子录下来，由预览在图片上方再画一遍。
 *
 * @property slidesOut 自己会滑出屏幕，不用变淡
 */
internal class ImagePreviewCover(var slidesOut: Boolean) :
    Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {
    private var preview: ImagePreviewState? = null
    private var coordinates: LayoutCoordinates? = null

    var picture: GraphicsLayer? = null
        private set

    override fun onAttach() {
        picture = requireGraphicsContext().createGraphicsLayer()
        preview = currentValueOf(LocalImagePreview).also { it.covers += this }
    }

    override fun onDetach() {
        preview?.let { it.covers -= this }
        preview = null
        coordinates = null
        picture?.let(requireGraphicsContext()::releaseGraphicsLayer)
        picture = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    /** 现在在 [host] 里的位置。 */
    fun boundsIn(host: LayoutCoordinates): Rect? =
        coordinates
            ?.takeIf { it.isAttached }
            ?.let { host.localBoundingBoxOf(it, clipBounds = false) }

    override fun ContentDrawScope.draw() {
        val layer = picture
        // 软件绘制（把界面画进位图）时，录下来的图层不能在别处重放
        val canRecord = drawContext.canvas.nativeCanvas.isHardwareAccelerated
        if (layer == null || preview?.shown == null || !canRecord) {
            drawContent()
            return
        }
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
    }
}

/**
 * 小图此刻的样子。
 *
 * @property rect 整张小图的位置，被裁掉的部分也算
 * @property visible 其中露在外面的部分
 * @property cornerRadius 圆角，单位是像素
 */
internal class PreviewSlot(val rect: Rect, val visible: Rect, val cornerRadius: Float)

/**
 * 量小图现在在 [host] 里的位置。按下时缩小的样子也照实量，图从看到的大小飞起。
 *
 * @param density 1dp 有多少像素
 * @return 小图已经不在屏幕上时返回空
 */
internal fun ImagePreviewSource.slotIn(host: LayoutCoordinates, density: Float): PreviewSlot? {
    val image = coordinates?.takeIf { it.isAttached && host.isAttached } ?: return null
    val rect = host.localBoundingBoxOf(image, clipBounds = false)
    val screen = Rect(Offset.Zero, host.size.toSize())
    val visible = host.localBoundingBoxOf(image, clipBounds = true).intersect(screen)
    if (visible.width <= 0f || visible.height <= 0f) return null
    val roundest = minOf(rect.width, rect.height) / 2
    return PreviewSlot(rect, visible, (cornerRadius.value * density).coerceAtMost(roundest))
}
