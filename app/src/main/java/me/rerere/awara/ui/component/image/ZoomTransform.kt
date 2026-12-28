package me.rerere.awara.ui.component.image

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign
import me.rerere.awara.ui.component.awara.rubberBand

/** 最多放大到几倍 */
internal const val MAX_ZOOM = 5f

/** 双击放大到几倍 */
internal const val DOUBLE_TAP_ZOOM = 2.5f

/** 松手时放大不到这么多就当作没放大。两指捏合很难正好停在原样，差一点点也算放大的话，就翻不了页、拖不走了 */
private const val BARELY_ZOOMED = 1.05f

/** 缩得比原样小、放得比 [MAX_ZOOM] 大以后，手指的动作还剩多少作用，越小越捏不动 */
private const val BEYOND_ZOOM_EXPONENT = 0.35f

/**
 * 图片相对原样放大和挪动了多少。
 *
 * @property scale 放大到几倍，原样是 1
 * @property offset 图片中心离可视区中心多远，单位是像素
 */
@Immutable
internal data class ZoomTransform(val scale: Float, val offset: Offset) {
    companion object {
        val Rest = ZoomTransform(1f, Offset.Zero)
    }
}

/** 图片完整放进可视区的大小。[content] 还不知道时按铺满算。 */
internal fun fittedSize(content: Size, viewport: Size): Size {
    if (content.isEmpty() || viewport.isEmpty()) return viewport
    return content * minOf(viewport.width / content.width, viewport.height / content.height)
}

/** 放大到 [scale] 时，图片中心最多能离开可视区中心多远。再远就露出空白了；比可视区还小的那个方向不能动。 */
internal fun panLimit(fitted: Size, viewport: Size, scale: Float): Offset =
    Offset(
        ((fitted.width * scale - viewport.width) / 2).coerceAtLeast(0f),
        ((fitted.height * scale - viewport.height) / 2).coerceAtLeast(0f),
    )

/**
 * 以 [focus] 为准换到 [newScale]：手指按着的那一点图片留在原地。
 *
 * @param focus 离可视区中心多远
 */
internal fun ZoomTransform.scaledTo(newScale: Float, focus: Offset): ZoomTransform =
    ZoomTransform(newScale, focus - (focus - offset) * (newScale / scale))

/** 松手后该停在的样子：倍数回到 1 到 [MAX_ZOOM] 之间，不露出空白。 */
internal fun ZoomTransform.settled(focus: Offset, fitted: Size, viewport: Size): ZoomTransform {
    if (scale < BARELY_ZOOMED) return ZoomTransform.Rest
    val inRange = if (scale > MAX_ZOOM) scaledTo(MAX_ZOOM, focus) else this
    val limit = panLimit(fitted, viewport, inRange.scale)
    return inRange.copy(
        offset =
            Offset(
                inRange.offset.x.coerceIn(-limit.x, limit.x),
                inRange.offset.y.coerceIn(-limit.y, limit.y),
            )
    )
}

/** 手指捏到 [fingerScale] 倍时实际显示几倍：出了范围就越来越捏不动。 */
internal fun elasticScale(fingerScale: Float): Float {
    val inRange = fingerScale.coerceIn(1f, MAX_ZOOM)
    return inRange * (fingerScale / inRange).pow(BEYOND_ZOOM_EXPONENT)
}

/** [elasticScale] 反过来算，动画走到一半被按住时用。 */
internal fun fingerScale(shownScale: Float): Float {
    val inRange = shownScale.coerceIn(1f, MAX_ZOOM)
    return inRange * (shownScale / inRange).pow(1 / BEYOND_ZOOM_EXPONENT)
}

/** 手指拖到 [finger] 时实际挪多远：过了 [limit] 就越来越拖不动。[span] 是可视区在这个方向上多长。 */
internal fun elasticPan(finger: Float, limit: Float, span: Float): Float {
    val beyond = abs(finger) - limit
    if (beyond <= 0f || span <= 0f) return finger
    return sign(finger) * (limit + rubberBand(beyond, span))
}

/** [elasticPan] 反过来算，回弹到一半被按住时用。 */
internal fun fingerPan(shown: Float, limit: Float, span: Float): Float {
    val beyond = abs(shown) - limit
    if (beyond <= 0f || span <= 0f) return shown
    // rubberBand 的反函数。实际位移到不了 span，留一点余量免得除以 0
    val pulled = beyond.coerceAtMost(span * 0.95f)
    return sign(shown) * (limit + pulled * span / (0.55f * (span - pulled)))
}

/** 图片现在占可视区里的哪一块，可视区左上角为原点。 */
internal fun ZoomTransform.imageRect(fitted: Size, viewport: Size): Rect {
    val size = fitted * scale
    val center = Offset(viewport.width / 2, viewport.height / 2) + offset
    return Rect(center - Offset(size.width / 2, size.height / 2), size)
}

internal fun lerp(from: ZoomTransform, to: ZoomTransform, fraction: Float): ZoomTransform =
    ZoomTransform(
        lerp(from.scale, to.scale, fraction),
        androidx.compose.ui.geometry.lerp(from.offset, to.offset, fraction),
    )
