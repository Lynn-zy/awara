package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter

/**
 * 共享组件内部使用的 Coil 异步图片加载容器，统一处理骨架加载态与缺图/失败兜底。
 *
 * 始终挂载 `Image` 以便 Coil 从绘制尺寸触发实际加载，避免将 `Image` 藏在 `Success` 分支导致永远卡在 `Loading`。
 *
 * @param model Coil 支持的图片数据（URL、Bitmap、Drawable、资源 ID 等）；为空时直接渲染 [fallback]
 * @param loadingShape 加载中骨架占位的形状
 * @param fallback 无图或加载失败时展示的兜底内容
 * @param contentDescription 无障碍描述，装饰性图片传 `null`
 */
@Composable
internal fun AwaraAsyncImage(
    model: Any?,
    loadingShape: Shape,
    fallback: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    if (model == null) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) { fallback() }
        return
    }

    val painter = rememberAsyncImagePainter(model = model)
    val state = painter.state
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        when (state) {
            is AsyncImagePainter.State.Loading -> {
                AwaraSkeleton(modifier = Modifier.fillMaxSize(), shape = loadingShape)
            }
            is AsyncImagePainter.State.Error,
            AsyncImagePainter.State.Empty -> fallback()
            is AsyncImagePainter.State.Success -> Unit
        }
    }
}
