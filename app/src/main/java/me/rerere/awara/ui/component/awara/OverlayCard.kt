package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset

/** 阴影四周留白与阴影高度的比值；屏幕底部的阴影最长，实测约为高度的 3 倍。 */
private const val SHADOW_ROOM_PER_ELEVATION = 4

/**
 * 浮层卡片的外形、阴影和进退场动画。
 *
 * 半透明的图层会先画进一块与自身等大的缓冲区，伸出去的阴影会被切成直角灰底。
 * 这里让负责透明度的图层比卡片大一圈，把阴影也装进缓冲区，对外仍按卡片大小参与布局。
 *
 * 阴影不能移到这层外面：卡片半透明时会透出下面的阴影，看起来多一圈灰框。
 *
 * @param shape 卡片外形，同时决定裁剪与阴影轮廓
 * @param elevation 阴影高度
 * @param opacity 当前透明度（0–1），在绘制阶段读取
 * @param transform 位移与缩放，在绘制阶段读取
 */
internal fun Modifier.overlayCard(
    shape: Shape,
    elevation: Dp,
    opacity: () -> Float,
    transform: GraphicsLayerScope.() -> Unit,
): Modifier {
    val shadowRoom = elevation * SHADOW_ROOM_PER_ELEVATION
    return graphicsLayer(transform)
        .layout { measurable, constraints ->
            val room = shadowRoom.roundToPx()
            val placeable = measurable.measure(constraints.offset(room * 2, room * 2))
            layout(placeable.width - room * 2, placeable.height - room * 2) {
                placeable.place(-room, -room)
            }
        }
        .graphicsLayer { alpha = opacity() }
        .padding(shadowRoom)
        .shadow(elevation, shape, clip = true)
}
