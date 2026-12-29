package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.data.entity.DEFAULT_AVATAR_URL
import me.rerere.awara.ui.style.Awara

internal val CARD_AUTHOR_AVATAR_SIZE = 18.dp

/**
 * 圆形用户头像。
 *
 * 没设置头像、账号已注销、图片加载不出来时，都显示网站的默认头像，不用名字的首字代替。连默认头像也加载不出来
 * （没联网）时才换成人形图标。没有读屏文字，名字由旁边的文字读出来。
 *
 * @param model Coil 支持的头像数据（URL、Drawable、Bitmap 等），为空时用默认头像
 * @param size 头像直径
 */
@Composable
fun AwaraAvatar(model: Any?, size: Dp, modifier: Modifier = Modifier) {
    val circle = modifier.size(size).clip(CircleShape)
    if (model == null) {
        DefaultAvatar(size, circle)
        return
    }
    AwaraAsyncImage(
        model = model,
        loadingShape = CircleShape,
        fallback = { DefaultAvatar(size, Modifier.fillMaxSize()) },
        modifier = circle,
    )
}

/** 没登录、正在恢复登录时的头像，这时还不知道是谁。 */
@Composable
internal fun AwaraGuestAvatar(size: Dp, modifier: Modifier = Modifier) =
    PersonIcon(Awara.icons.userFilled, size, modifier.size(size).clip(CircleShape))

@Composable
private fun DefaultAvatar(size: Dp, modifier: Modifier) =
    AwaraAsyncImage(
        model = DEFAULT_AVATAR_URL,
        loadingShape = CircleShape,
        fallback = { PersonIcon(Awara.icons.user, size, Modifier.fillMaxSize()) },
        modifier = modifier,
    )

@Composable
private fun PersonIcon(icon: ImageVector, size: Dp, modifier: Modifier) {
    val colors = Awara.colors
    Box(modifier.background(colors.fill), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.labelSecondary,
            modifier = Modifier.size((size * 0.54f).coerceAtLeast(12.dp)),
        )
    }
}
