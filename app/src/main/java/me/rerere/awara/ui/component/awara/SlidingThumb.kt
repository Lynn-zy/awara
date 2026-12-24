package me.rerere.awara.ui.component.awara

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * 在等宽的几格后面画一块滑动的底色，标出选中项。
 *
 * @param count 一共几格
 * @param cornerRadius 底色的圆角
 * @param position 底色此刻的位置，以格为单位，可以是小数；只在绘制时读取，滑动时不会重组
 */
internal fun Modifier.slidingThumb(
    color: Color,
    count: Int,
    cornerRadius: Dp,
    position: () -> Float,
): Modifier = drawBehind {
    if (count <= 0) return@drawBehind
    val slotWidth = size.width / count
    val left = position() * slotWidth
    drawRoundRect(
        color = color,
        topLeft =
            Offset(
                x =
                    if (layoutDirection == LayoutDirection.Rtl) size.width - left - slotWidth
                    else left,
                y = 0f,
            ),
        size = Size(slotWidth, size.height),
        cornerRadius = CornerRadius(cornerRadius.toPx()),
    )
}
