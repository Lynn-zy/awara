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
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraColors
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

internal val CARD_AUTHOR_AVATAR_SIZE = 18.dp
private val CARD_AUTHOR_AVATAR_ICON_SIZE = 12.dp

/**
 * 卡片作者行使用的 18dp 圆形头像，支持远程图片、本地资源与无头像兜底。
 *
 * 无头像时使用 [Awara.colors] 语义容器色配对呈现确定性首字符占位，缺作者时展示中性用户图标，
 * 且屏蔽自身读屏文本，避免紧邻作者名时被重复朗读。
 *
 * @param model Coil 支持的头像数据（URL、Drawable、Bitmap 等），为空时直接走兜底占位
 * @param displayName 可选作者显示名，用于无头像时的首字符占位；缺作者传 `null` 展示中性用户图标
 */
@Composable
internal fun CardAuthorAvatar(
    model: Any?,
    displayName: String?,
    modifier: Modifier = Modifier,
) {
    AwaraAsyncImage(
        model = model,
        loadingShape = CircleShape,
        fallback = { AvatarFallback(displayName = displayName) },
        modifier = modifier.size(CARD_AUTHOR_AVATAR_SIZE).clip(CircleShape),
    )
}

@Suppress("DEPRECATION")
@Composable
private fun AvatarFallback(displayName: String?) {
    val colors = Awara.colors
    val initial = remember(displayName) { extractAvatarInitial(displayName) }
    if (initial == null) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(colors.fill)
                    .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Awara.icons.user,
                contentDescription = null,
                tint = colors.labelSecondary,
                modifier = Modifier.size(CARD_AUTHOR_AVATAR_ICON_SIZE),
            )
        }
        return
    }

    val (containerColor, contentColor) = resolveAvatarTone(displayName.orEmpty(), colors)
    val baseStyle = Awara.typography.caption2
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
