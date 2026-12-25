package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter

/**
 * 共享组件内部使用的 Coil 异步图片加载容器，统一处理按裁切解码、骨架加载态与缺图/失败兜底。
 *
 * 使用 [AsyncImage] 在布局测量阶段即按 [ContentScale.Crop]（`Scale.FILL`）向 Coil 请求目标尺寸，
 * 避免按 `Scale.FIT` 解码偏小导致放大发糊；同时将加载骨架垫在图片底层，已命中内存缓存的图片重新挂载时
 * 首帧即可直接覆盖骨架绘制，避免返回列表闪灰块。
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

    // 与 AsyncImage 共用 key(model)，确保 model 切换时本地 state 与 Coil Painter 生命周期严格同步
    key(model) {
        var state by remember {
            mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Loading(null))
        }
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            if (state is AsyncImagePainter.State.Loading) {
                AwaraSkeleton(modifier = Modifier.fillMaxSize(), shape = loadingShape)
            }
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onState = { state = it },
                modifier = Modifier.fillMaxSize(),
            )
            if (state is AsyncImagePainter.State.Error || state is AsyncImagePainter.State.Empty) {
                fallback()
            }
        }
    }
}
