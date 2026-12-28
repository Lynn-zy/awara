package me.rerere.awara.ui.component.image

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.util.lerp
import coil.ImageLoader
import coil.imageLoader
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.awara.ui.component.awara.DRAG_MOMENTUM_SECONDS
import me.rerere.awara.ui.component.awara.rubberBand
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraMotion

/** 放大进度离终点这么近就算停下，和原型一样 */
private const val PROGRESS_THRESHOLD = 0.002f

/** 往下拖，加上惯性能到可视区高度的这么多，松手就关闭 */
private const val DISMISS_FRACTION = 0.2f

/** 往下拖到可视区高度的这么多时，黑底完全变淡、图片缩得最小 */
private const val DRAG_FADE_FRACTION = 0.6f

/** 往下拖时图片最多缩小多少 */
private const val DRAG_SHRINK = 0.3f

/** 甩着关闭时，进度的初速度最多这么大（每秒），免得小图就在旁边时一闪而过 */
private const val MAX_PROGRESS_VELOCITY = 10f

/**
 * 要放大看的一张图。
 *
 * @property url 原图的地址，保存和复制链接也用它
 * @property description 读屏文字
 * @property thumbnail 页面上的小图在内存缓存里的键，原图加载出来以前先用它顶着
 */
@Immutable
data class PreviewImage(
    val url: String,
    val description: String,
    val thumbnail: MemoryCache.Key = MemoryCache.Key(url),
)

/** 当前页面的大图预览，由 [ImagePreviewHost] 提供。 */
val LocalImagePreview =
    staticCompositionLocalOf<ImagePreviewState> { error("外面没有 ImagePreviewHost") }

/** 一个页面的大图预览：从小图放大到全屏，关闭时缩回去。同一时间只有一张。 */
@Stable
class ImagePreviewState
internal constructor(private val scope: CoroutineScope, private val imageLoader: () -> ImageLoader) {
    internal lateinit var motion: AwaraMotion
    internal var density = 1f
    internal var host: LayoutCoordinates? = null
    internal val covers = mutableSetOf<ImagePreviewCover>()

    /** 正在显示的图，包括正在缩回去的 */
    internal var shown: ShownPreview? by mutableStateOf(null)
        private set

    /** 是不是打开着。已经开始关闭的不算 */
    var isOpen: Boolean by mutableStateOf(false)
        private set

    /**
     * 打开大图。这张图正在缩回去时，从当时的大小接着放大。
     *
     * @param source 从哪张小图放大
     */
    fun open(image: PreviewImage, source: ImagePreviewSource) {
        val current = shown
        isOpen = true
        if (current != null && current.source === source && current.image == image) {
            current.zoom.settleToRest()
            current.drag.settle(Offset.Zero, motion)
            scope.launch { current.progress.animateTo(1f, progressSpec()) }
            return
        }
        current?.source?.isAway = false
        val thumbnail = imageLoader().memoryCache?.get(image.thumbnail)?.bitmap?.asImageBitmap()
        val opened = ShownPreview(image, source, thumbnail, ZoomableState(scope), PreviewDrag(scope))
        opened.fades = motion.reduced || slotOf(source) == null
        source.isAway = !opened.fades
        shown = opened
        scope.launch { opened.progress.animateTo(1f, progressSpec()) }
    }

    /** 关闭大图，缩回小图那里；小图已经滚出屏幕时原地淡出。 */
    fun close() = close(velocity = Offset.Zero)

    private fun close(velocity: Offset) {
        val closing = shown ?: return
        if (!isOpen) return
        isOpen = false
        val slot = slotOf(closing.source)
        if (slot == null) closing.fades = true
        val start = if (slot == null || closing.fades) null else progressVelocity(closing, slot, velocity)
        scope.launch {
            closing.progress.animateTo(
                0f,
                progressSpec(),
                initialVelocity = start ?: closing.progress.velocity,
            )
            // 中途又打开的话，上面那段动画已经被取消，走不到这里；换成看另一张图了就不用收尾
            if (shown === closing) {
                closing.source.isAway = false
                shown = null
            }
        }
    }

    /** 往下拖的手指松开了：按位置和速度决定关闭还是弹回。 */
    internal fun releaseDrag(velocity: Offset) {
        val drag = shown?.drag ?: return
        val height = host?.size?.height ?: return
        if (drag.offset.y + velocity.y * DRAG_MOMENTUM_SECONDS > height * DISMISS_FRACTION) {
            close(velocity)
        } else {
            drag.settle(velocity, motion)
        }
    }

    internal fun slotOf(source: ImagePreviewSource): PreviewSlot? =
        host?.let { source.slotIn(it, density) }

    private fun progressSpec() =
        if (motion.reduced) motion.fade.spec(PROGRESS_THRESHOLD)
        else motion.page.spec(PROGRESS_THRESHOLD)

    /** 手指的速度换算成放大进度的速度，图片离手那一刻不会突然变快或变慢。慢慢松手时返回空。 */
    private fun progressVelocity(
        closing: ShownPreview,
        slot: PreviewSlot,
        velocity: Offset,
    ): Float? {
        if (velocity == Offset.Zero) return null
        val path = closing.openRect().center - slot.rect.center
        val length = path.getDistanceSquared()
        if (length < 1f) return null
        return ((velocity.x * path.x + velocity.y * path.y) / length)
            .coerceIn(-MAX_PROGRESS_VELOCITY, MAX_PROGRESS_VELOCITY)
    }
}

/** 正在显示的那张大图。 */
@Stable
internal class ShownPreview(
    val image: PreviewImage,
    val source: ImagePreviewSource,
    val thumbnail: ImageBitmap?,
    val zoom: ZoomableState,
    val drag: PreviewDrag,
) {
    /** 0 在小图那里，1 完全放大 */
    val progress = Animatable(0f, PROGRESS_THRESHOLD)

    /** 整块淡入淡出，不飞：减少动态效果时，或者小图不在屏幕上时 */
    var fades by mutableStateOf(false)

    /** 小图最后一次量到的样子。飞回去的路上小图没了（列表刷新）就飞向原来的位置 */
    var lastSlot: PreviewSlot? = null

    /** 完全放大时图片在哪里，算上缩放和往下拖 */
    fun openRect(): Rect =
        drag.applyTo(zoom.transform.imageRect(zoom.fitted, zoom.viewport), zoom.viewport.height)

    /** 此刻图片在哪里 */
    fun rect(slot: PreviewSlot?): Rect =
        if (slot == null) openRect() else lerp(slot.rect, openRect(), progress.value)

    /** 除了图片以外的东西有多不透明，往下拖时跟着变淡 */
    fun backdropAlpha(): Float =
        (if (fades) 1f else progress.value.coerceIn(0f, 1f)) * (1f - drag.fraction(zoom.viewport.height))
}

/** 没放大时往下拖：图片跟着手指，越往下越小。 */
@Stable
internal class PreviewDrag(private val scope: CoroutineScope) {
    private var finger = Offset.Zero
    private var settling: Job? = null

    /** 手指按着图片的哪里，缩小时这一点不动。弹回到一半又按住时还用上次的，换了会跳 */
    private var grabbedAt = Offset.Zero

    var offset by mutableStateOf(Offset.Zero)
        private set

    fun grab(at: Offset) {
        settling?.cancel()
        finger = offset
        if (offset == Offset.Zero) grabbedAt = at
    }

    /** [height] 是可视区的高度，拖回起点上方时有阻力 */
    fun move(pan: Offset, height: Float) {
        finger += pan
        offset = finger.copy(y = if (finger.y < 0) -rubberBand(-finger.y, height / 2) else finger.y)
    }

    /** 弹回原处 */
    fun settle(velocity: Offset, motion: AwaraMotion) {
        settling?.cancel()
        settling =
            scope.launch {
                animate(
                    Offset.VectorConverter,
                    offset,
                    Offset.Zero,
                    velocity,
                    motion.page.spec(Offset(0.5f, 0.5f)),
                ) { value, _ ->
                    offset = value
                }
            }
    }

    /** 往下拖了多少，1 是黑底完全变淡 */
    fun fraction(height: Float): Float =
        if (height <= 0f) 0f else (offset.y / (height * DRAG_FADE_FRACTION)).coerceIn(0f, 1f)

    fun applyTo(rect: Rect, height: Float): Rect {
        if (offset == Offset.Zero) return rect
        val scale = 1f - DRAG_SHRINK * fraction(height)
        val topLeft = grabbedAt + (rect.topLeft - grabbedAt) * scale + offset
        return Rect(topLeft, Size(rect.width * scale, rect.height * scale))
    }
}

/** 从 [slot] 的圆角连续变成直角。 */
internal fun ShownPreview.cornerRadius(slot: PreviewSlot?): Float =
    if (slot == null) 0f else lerp(slot.cornerRadius, 0f, progress.value).coerceAtLeast(0f)

@Composable
internal fun rememberImagePreviewState(): ImagePreviewState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val state = remember(scope, context) { ImagePreviewState(scope) { context.imageLoader } }
    val motion = Awara.motion
    val density = LocalDensity.current.density
    SideEffect {
        state.motion = motion
        state.density = density
    }
    return state
}
