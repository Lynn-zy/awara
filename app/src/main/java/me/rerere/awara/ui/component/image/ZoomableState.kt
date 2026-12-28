package me.rerere.awara.ui.component.image

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.Awara

/** 离边不到这么多像素就算到边了 */
private const val EDGE_TOLERANCE_PX = 1f

/** 图片显示的宽高变化不到可视区的这么多，就当没变 */
private const val SAME_SIZE_TOLERANCE = 0.01f

/**
 * 一张图片放大和平移到了哪里。手指的动作由 [zoomGestures] 送进来，松手后自己停好。
 *
 * 用 [rememberZoomableState] 创建。
 */
@Stable
class ZoomableState internal constructor(private val scope: CoroutineScope) {
    internal lateinit var spring: FiniteAnimationSpec<Float>
    internal lateinit var decay: DecayAnimationSpec<Float>

    /** 图片的大小，只用来算宽高比。不知道时当作和可视区一样 */
    private var contentSize: Size by mutableStateOf(Size.Zero)

    /** 可视区的大小 */
    internal var viewport: Size by mutableStateOf(Size.Zero)
        private set

    internal var transform by mutableStateOf(ZoomTransform.Rest)
        private set

    internal val fitted: Size
        get() = fittedSize(contentSize, viewport)

    /** 动画停下后的样子。没有动画时就是现在的样子 */
    private var rest = ZoomTransform.Rest
    private var settling: Job? = null
    private var flinging: Job? = null

    /** 是不是放大着。正在缩回原样的不算 */
    val isZoomed: Boolean
        get() = rest.scale > 1f

    /** 手指实际捏到几倍、拖到哪里。显示出来的要再过一遍阻力 */
    private var fingerZoom = 1f
    private var fingerOffset = Offset.Zero

    /**
     * 手指碰到图片：正在滑的停住。放大、缩小的动画接着走，真的开始拖了才接管。
     *
     * @return 是不是停住了正在滑的图片。是的话这一下就是为了停住它，不能再当成点按
     */
    internal fun touch(): Boolean {
        val wasFlinging = flinging?.isActive == true
        if (wasFlinging) stopMoving()
        return wasFlinging
    }

    /** 碰了一下没有拖就抬起来：刚才要是停在了拖过头的地方，接着弹回去 */
    internal fun untouch() {
        if (settling?.isActive == true) return
        val target = transform.settled(Offset.Zero, fitted, viewport)
        if (target != transform) settleTo(target)
    }

    /** 开始拖或者捏，从现在的样子接着走 */
    internal fun grab() {
        stopMoving()
        val limit = panLimit(fitted, viewport, transform.scale)
        fingerZoom = fingerScale(transform.scale)
        fingerOffset =
            Offset(
                fingerPan(transform.offset.x, limit.x, viewport.width),
                fingerPan(transform.offset.y, limit.y, viewport.height),
            )
    }

    /**
     * 手指动了一下。
     *
     * @param centroid 动之前几根手指的中点，以可视区左上角为原点
     * @param pan 中点挪了多少
     * @param zoom 手指间的距离变成原来的几倍
     */
    internal fun move(centroid: Offset, pan: Offset, zoom: Float) {
        fingerZoom *= zoom
        val scale = elasticScale(fingerZoom)
        val moved = ZoomTransform(transform.scale, fingerOffset).scaledTo(scale, focus(centroid))
        fingerOffset = moved.offset + pan
        val limit = panLimit(fitted, viewport, scale)
        transform =
            ZoomTransform(
                scale,
                Offset(
                    elasticPan(fingerOffset.x, limit.x, viewport.width),
                    elasticPan(fingerOffset.y, limit.y, viewport.height),
                ),
            )
        rest = transform
    }

    /**
     * 手指都抬起来了。倍数超出范围的弹回去；否则顺着 [velocity] 滑一段，到边停住。
     *
     * @param centroid 最后一次动作时手指的中点
     */
    internal fun release(centroid: Offset, velocity: Offset) {
        val target = transform.settled(focus(centroid), fitted, viewport)
        if (target.scale != transform.scale) {
            settleTo(target)
            return
        }
        rest = target
        val limit = panLimit(fitted, viewport, transform.scale)
        flinging =
            scope.launch {
                launch {
                    glide(transform.offset.x, velocity.x, limit.x) {
                        transform = transform.copy(offset = transform.offset.copy(x = it))
                    }
                }
                launch {
                    glide(transform.offset.y, velocity.y, limit.y) {
                        transform = transform.copy(offset = transform.offset.copy(y = it))
                    }
                }
            }
    }

    /** 双击：没放大就以点的地方为准放大，放大着就复原 */
    internal fun toggleZoom(at: Offset) {
        val focus = focus(at)
        settleTo(
            if (isZoomed) ZoomTransform.Rest
            else transform.scaledTo(DOUBLE_TAP_ZOOM, focus).settled(focus, fitted, viewport)
        )
    }

    /** 慢慢回到原样 */
    internal fun settleToRest() = settleTo(ZoomTransform.Rest)

    /**
     * 换了可视区或者图片的大小，例如转屏、大图加载出来。放大着的留在原来的倍数，但不能露出空白。
     *
     * 缩略图和大图的宽高比差一点点舍入误差，显示出来的大小没变就不动，免得打断正在走的动画。
     */
    internal fun resize(viewport: Size = this.viewport, content: Size = contentSize) {
        val before = fitted
        val sameViewport = viewport == this.viewport
        this.viewport = viewport
        contentSize = content
        val sameContent =
            abs(fitted.width - before.width) <= viewport.width * SAME_SIZE_TOLERANCE &&
                abs(fitted.height - before.height) <= viewport.height * SAME_SIZE_TOLERANCE
        if (sameViewport && sameContent) return
        stopMoving()
        transform = transform.settled(Offset.Zero, fitted, viewport)
        rest = transform
    }

    /** 横着往 [panX] 的方向拖，是不是已经到边了。到边以后再拖，该让外面的翻页 */
    internal fun isAtEdge(panX: Float): Boolean {
        val limit = panLimit(fitted, viewport, transform.scale).x
        return if (panX > 0) transform.offset.x >= limit - EDGE_TOLERANCE_PX
        else transform.offset.x <= -limit + EDGE_TOLERANCE_PX
    }

    private fun focus(position: Offset): Offset = position - viewport.center

    private fun settleTo(target: ZoomTransform) {
        stopMoving()
        rest = target
        val from = transform
        settling =
            scope.launch {
                animate(0f, 1f, animationSpec = spring) { fraction, _ ->
                    transform = lerp(from, target, fraction)
                }
            }
    }

    private fun stopMoving() {
        settling?.cancel()
        flinging?.cancel()
        rest = transform
    }

    /** 一个方向上的惯性：已经拖过头的弹回边上，没过头的滑到停下或者到边为止。 */
    private suspend fun glide(from: Float, velocity: Float, limit: Float, onMove: (Float) -> Unit) {
        val edge = from.coerceIn(-limit, limit)
        if (edge != from) {
            animate(from, edge, velocity, spring) { value, _ -> onMove(value) }
            return
        }
        AnimationState(from, velocity).animateDecay(decay) {
            onMove(value.coerceIn(-limit, limit))
            // 从边上往里滑时，第一帧还在边上，不能算到头
            if (abs(value) >= limit && value * this.velocity >= 0f) cancelAnimation()
        }
    }
}

/**
 * 创建并记住一张图片的缩放状态。
 *
 * @param contentSize 图片的大小，加载出来以前传 [Size.Zero]
 */
@Composable
fun rememberZoomableState(contentSize: Size = Size.Zero): ZoomableState {
    val scope = rememberCoroutineScope()
    return remember(scope) { ZoomableState(scope) }.also { it.KeepUp(contentSize) }
}

/** 图片大小和动效档位变了以后告诉缩放状态。 */
@Composable
internal fun ZoomableState.KeepUp(contentSize: Size) {
    val spring = Awara.motion.page.spec(visibilityThreshold = 0.001f)
    val decay = rememberSplineBasedDecay<Float>()
    SideEffect {
        this.spring = spring
        this.decay = decay
        resize(content = contentSize)
    }
}
