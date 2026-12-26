package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val SWITCH_TOUCH_SIZE = DpSize(60.dp, 48.dp)

/** 滑块从关到开走多远，两种风格相同。 */
private val THUMB_TRAVEL = 20.dp
private const val SWITCH_THRESHOLD = 0.004f

private val MATERIAL_SWITCH_SIZE = DpSize(52.dp, 32.dp)
private val MATERIAL_BORDER_WIDTH = 2.dp
private val MATERIAL_THUMB_OFF_SIZE = 16.dp
private val MATERIAL_THUMB_ON_SIZE = 24.dp
private val MATERIAL_THUMB_PRESSED_SIZE = 28.dp
private val MATERIAL_CHECK_ICON_SIZE = 16.dp

private val APPLE_SWITCH_SIZE = DpSize(51.dp, 31.dp)
private val APPLE_THUMB_SIZE = 27.dp

/** 按住时滑块拉长多少，相对滑块自己的宽度。 */
private const val APPLE_THUMB_STRETCH = 0.24f

/**
 * 开关。点一下切换，也可以按住滑块拖过去，松手时过半就切换。
 *
 * @param checked 当前开关状态，由调用方持有
 * @param onCheckedChange 点按或拖动切换时调用；调用方没有改 [checked] 时滑块回到原处
 * @param enabled 是否可操作
 * @param interactionSource 可选外部交互源，供父容器共享按压态反馈
 * @param tapsHandledByParent 整行都能点的列表项传 `true`：点按和读屏由那一行负责，这里只接拖动，不再是单独的控件
 */
@Composable
fun AwaraSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    tapsHandledByParent: Boolean = false,
) {
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val toggle: (Boolean) -> Unit = { on ->
        haptics.performToggle(on)
        onCheckedChange(on)
    }
    val thumb = remember { DraggableValue(if (checked) 1f else 0f, SWITCH_THRESHOLD) }
    thumb.SettleEffect(Awara.motion.control.spec(SWITCH_THRESHOLD)) { if (checked) 1f else 0f }
    val press by
        animateFloatAsState(
            targetValue = if (enabled && (isPressed || thumb.isDragging)) 1f else 0f,
            animationSpec = Awara.motion.control.spec(SWITCH_THRESHOLD),
            label = "awara_switch_press",
        )
    val isMaterial = Awara.style == AwaraStyle.Material3
    val visualSize = if (isMaterial) MATERIAL_SWITCH_SIZE else APPLE_SWITCH_SIZE
    val container =
        if (tapsHandledByParent) modifier.size(visualSize)
        else
            modifier
                .size(visualSize.width, SWITCH_TOUCH_SIZE.height)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = interactions,
                    indication = null,
                    onValueChange = toggle,
                )
    Box(container, contentAlignment = Alignment.Center) {
        Box(
            // 能拖的范围比画出来的大一圈，不占布局
            Modifier.requiredSize(SWITCH_TOUCH_SIZE)
                .then(if (enabled) Modifier.dragsThumb(thumb, checked, toggle) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (isMaterial) MaterialSwitch(enabled, on = { thumb.value }, press = { press })
            else AppleSwitch(enabled, on = { thumb.value }, press = { press })
        }
    }
}

/** 横着拖滑块，1:1 跟手，松手看停在哪一半。 */
@Composable
private fun Modifier.dragsThumb(
    thumb: DraggableValue,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
): Modifier {
    val currentChecked by rememberUpdatedState(checked)
    val currentOnToggle by rememberUpdatedState(onToggle)
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return pointerInput(thumb, forward) {
        val travel = THUMB_TRAVEL.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            trackHorizontalDrag(
                down = down,
                onStart = thumb::grab,
                onDrag = { thumb.dragTo((thumb.value + forward * it / travel).coerceIn(0f, 1f)) },
                onEnd = { velocity ->
                    val landing = thumb.value > 0.5f
                    thumb.release(velocity = 0f)
                    if (velocity != null && landing != currentChecked) currentOnToggle(landing)
                },
            )
        }
    }
}

/** 画法照原型：滑块从 16dp 长到 24dp，按住时 28dp；轨道、描边和勾都跟着位置渐变。 */
@Composable
private fun MaterialSwitch(enabled: Boolean, on: () -> Float, press: () -> Float) {
    val colors = Awara.colors
    val content = colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
    val container = colors.label.copy(alpha = DISABLED_CONTAINER_ALPHA)
    val trackOff = if (enabled) colors.fill else colors.fill.copy(alpha = DISABLED_CONTAINER_ALPHA)
    val trackOn = if (enabled) colors.accentFill else container
    val border = if (enabled) colors.outline else container
    val thumbOff = if (enabled) colors.outline else content
    val thumbOn = if (enabled) colors.onAccent else colors.card
    val check = if (enabled) colors.onAccentContainer else content
    val checkPainter = rememberVectorPainter(Awara.icons.check)
    Canvas(Modifier.size(MATERIAL_SWITCH_SIZE)) {
        val progress = on()
        drawTrack(lerp(trackOff, trackOn, progress))
        val stroke = MATERIAL_BORDER_WIDTH.toPx()
        drawRoundRect(
            color = border.copy(alpha = border.alpha * (1f - progress)),
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius((size.height - stroke) / 2),
            style = Stroke(stroke),
        )
        val resting = lerp(MATERIAL_THUMB_OFF_SIZE.toPx(), MATERIAL_THUMB_ON_SIZE.toPx(), progress)
        val diameter = lerp(resting, MATERIAL_THUMB_PRESSED_SIZE.toPx(), press())
        val center = Offset(thumbCenter(size.height / 2, progress), size.height / 2)
        drawCircle(lerp(thumbOff, thumbOn, progress), diameter / 2, center)

        val iconSize = MATERIAL_CHECK_ICON_SIZE.toPx()
        val shown = ((progress - 0.5f) * 2).coerceIn(0f, 1f)
        if (shown > 0f) {
            scale(progress.coerceIn(0.4f, 1f), center) {
                translate(center.x - iconSize / 2, center.y - iconSize / 2) {
                    with(checkPainter) {
                        draw(Size(iconSize, iconSize), alpha = shown, ColorFilter.tint(check))
                    }
                }
            }
        }
    }
}

/** 画法照原型：绿色随位置浮现，按住时滑块往空着的一侧拉长。 */
@Composable
private fun AppleSwitch(enabled: Boolean, on: () -> Float, press: () -> Float) {
    val colors = Awara.colors
    Canvas(
        Modifier.size(APPLE_SWITCH_SIZE).alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
    ) {
        val progress = on()
        drawTrack(lerp(colors.fill, colors.success, progress))
        val height = APPLE_THUMB_SIZE.toPx()
        val width = height * (1f + APPLE_THUMB_STRETCH * press())
        val inset = (size.height - height) / 2
        val centerWhenShort = thumbCenter(inset + height / 2, progress)
        // 靠哪边就从哪边往外拉
        val center = centerWhenShort + (width - height) * (0.5f - progressInLayout(progress))
        val topLeft = Offset(center - width / 2, inset)
        val corner = CornerRadius(height / 2)
        val shadow = 1.dp.toPx()
        drawRoundRect(
            Color.Black.copy(alpha = 0.16f),
            topLeft + Offset(0f, shadow),
            Size(width, height),
            corner,
        )
        drawRoundRect(colors.onAccent, topLeft, Size(width, height), corner)
    }
}

private fun DrawScope.drawTrack(color: Color) =
    drawRoundRect(color, cornerRadius = CornerRadius(size.height / 2))

/** 从左往右算的进度，从右往左排的语言里开关是反过来的。 */
private fun DrawScope.progressInLayout(progress: Float): Float =
    if (layoutDirection == LayoutDirection.Rtl) 1f - progress else progress

/** 滑块中心的横坐标，[start] 是靠左停住时的位置。 */
private fun DrawScope.thumbCenter(start: Float, progress: Float): Float =
    start + THUMB_TRAVEL.toPx() * progressInLayout(progress)
