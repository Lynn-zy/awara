package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraColors
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

internal val CARD_AUTHOR_AVATAR_SIZE = 18.dp

/**
 * 圆形用户头像，支持远程图片加载、缺图时的确定性首字语义占位与无账号中性图标占位。
 *
 * 头像本身屏蔽读屏语义，避免与紧邻的昵称或用户名被重复朗读。
 *
 * @param model Coil 支持的头像数据（URL、Drawable、Bitmap 等），为空时直接显示占位
 * @param displayName 可选用户显示名；非空时用于无图首字占位，为 `null` 时展示中性用户图标
 * @param size 头像直径
 * @param useFilledPlaceholderIcon 中性图标占位时是否使用实心用户图标（如资料行未登录态）
 */
@Composable
fun AwaraAvatar(
    model: Any?,
    displayName: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    useFilledPlaceholderIcon: Boolean = false,
) {
    AwaraAsyncImage(
        model = model,
        loadingShape = CircleShape,
        fallback = {
            AwaraAvatarFallback(
                displayName = displayName,
                size = size,
                useFilledPlaceholderIcon = useFilledPlaceholderIcon,
            )
        },
        modifier = modifier.size(size).clip(CircleShape),
    )
}

@Suppress("DEPRECATION")
@Composable
private fun AwaraAvatarFallback(
    displayName: String?,
    size: Dp,
    useFilledPlaceholderIcon: Boolean,
) {
    val colors = Awara.colors
    val initial = remember(displayName) { extractAvatarInitial(displayName) }
    if (initial == null) {
        val iconSize = (size * 0.54f).coerceAtLeast(12.dp)
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(colors.fill)
                    .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (useFilledPlaceholderIcon) Awara.icons.userFilled else Awara.icons.user,
                contentDescription = null,
                tint = colors.labelSecondary,
                modifier = Modifier.size(iconSize),
            )
        }
        return
    }

    val (containerColor, contentColor) = resolveAvatarTone(displayName.orEmpty(), colors)
    val baseStyle =
        when {
            size >= 52.dp -> Awara.typography.title2
            size >= 40.dp -> Awara.typography.title3
            size >= 28.dp -> Awara.typography.footnote
            else -> Awara.typography.caption2
        }
    val style =
        baseStyle.copy(
            fontFamily =
                if (Awara.style == AwaraStyle.Material3) AwaraFonts.Brand else baseStyle.fontFamily,
            fontWeight = FontWeight.Bold,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(containerColor)
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        AwaraText(
            text = initial,
            style = style,
            color = contentColor,
            maxLines = 1,
        )
    }
}

private fun resolveAvatarTone(seed: String, colors: AwaraColors): Pair<Color, Color> {
    val pairs =
        listOf(
            colors.accentSoft to colors.onAccentSoft,
            colors.accentContainer to colors.onAccentContainer,
            colors.highlightSoft to colors.onHighlightSoft,
            colors.likeSoft to colors.onLikeSoft,
            colors.successSoft to colors.onSuccessSoft,
            colors.warningSoft to colors.onWarningSoft,
        )
    val hash = seed.hashCode()
    val index = ((hash % pairs.size) + pairs.size) % pairs.size
    return pairs[index]
}

private fun extractAvatarInitial(displayName: String?): String? {
    val trimmed = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val codePoint = trimmed.codePointAt(0)
    return String(Character.toChars(codePoint)).uppercase()
}
