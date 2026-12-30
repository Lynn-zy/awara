package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import me.rerere.awara.ui.style.Awara

private const val POP_START_SCALE = 0.6f

/**
 * 从没喜欢变成喜欢时，图标缩小再弹回来。取消喜欢和减少动态效果时不弹。
 *
 * @return 图标此刻的缩放
 */
@Composable
internal fun rememberLikePop(liked: Boolean): () -> Float {
    val reduced = Awara.motion.reduced
    val spec = Awara.motion.pop.spec(0.002f)
    val scale = remember { Animatable(1f) }
    var wasLiked by remember { mutableStateOf(liked) }
    LaunchedEffect(liked, reduced, spec) {
        val becameLiked = liked && !wasLiked
        wasLiked = liked
        when {
            reduced -> scale.snapTo(1f)
            becameLiked -> {
                scale.snapTo(POP_START_SCALE)
                scale.animateTo(1f, animationSpec = spec)
            }
            scale.value != 1f -> scale.animateTo(1f, animationSpec = spec)
        }
    }
    return { scale.value }
}
