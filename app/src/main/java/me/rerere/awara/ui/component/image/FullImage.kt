package me.rerere.awara.ui.component.image

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyleProvider

/** 原图解码后最长的一边不超过这么多像素。放大到 5 倍也够清楚，再大有的手机会画不出来 */
private const val MAX_DECODED_PX = 4096

/** 加载超过这么久（毫秒）才显示加载圈，很快加载完的不闪一下 */
private const val LOADING_HINT_DELAY_MS = 300L

/** 加载圈和失败说明压在图片上，垫一层深色才看得清 */
private val StatusBackground = Color.Black.copy(alpha = 0.7f)

/** 压在黑底上的东西一直用深色主题的颜色，不随应用的浅色主题变。 */
@Composable
internal fun OnBlackBackdrop(content: @Composable () -> Unit) =
    AwaraStyleProvider(
        style = Awara.style,
        darkTheme = true,
        reducedMotion = Awara.motion.reduced,
        content = content,
    )

/** 全屏看图用的图片，解码到放大也清楚的大小。 */
@Composable
internal fun rememberFullImagePainter(url: String?, crossfade: Boolean = true): AsyncImagePainter {
    val context = LocalContext.current
    val request =
        remember(context, url, crossfade) {
            ImageRequest.Builder(context)
                .data(url)
                .size(MAX_DECODED_PX)
                .crossfade(crossfade)
                .build()
        }
    return rememberAsyncImagePainter(request)
}

/** 大图没有加载出来时，图片中间显示加载圈，或者失败的说明和重试。 */
@Composable
internal fun FullImageStatus(
    state: AsyncImagePainter.State,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is AsyncImagePainter.State.Loading -> {
            var isSlow by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(LOADING_HINT_DELAY_MS)
                isSlow = true
            }
            if (isSlow) {
                Box(
                    modifier.size(56.dp).background(StatusBackground, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraLoadingIndicator(prominent = false, color = Color.White)
                }
            }
        }
        is AsyncImagePainter.State.Error ->
            Column(
                modifier =
                    modifier
                        .background(StatusBackground, RoundedCornerShape(Awara.shapes.medium))
                        // 没点准「重试」，不能算成点图片
                        .pointerInput(Unit) { detectTapGestures {} }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AwaraText(stringResource(R.string.image_load_failed), color = Color.White)
                AwaraButton(
                    text = stringResource(R.string.retry),
                    onClick = onRetry,
                    variant = AwaraButtonVariant.Secondary,
                    icon = Awara.icons.refresh,
                )
            }
        is AsyncImagePainter.State.Success,
        AsyncImagePainter.State.Empty -> Unit
    }
}
