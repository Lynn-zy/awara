package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider

/** 压在视频画面和黑底上的东西一直用深色主题的颜色，不随应用的浅色主题变。 */
@Composable
internal fun OnBlackBackdrop(content: @Composable () -> Unit) =
    AwaraStyleProvider(
        style = Awara.style,
        darkTheme = true,
        reducedMotion = Awara.motion.reduced,
        content = content,
    )

/**
 * 直接压在画面上的控件和提示用的取值。
 *
 * 画面亮暗都有，底色要够深才看得清字。视频画面画在单独的一层里，模糊不到它，所以 Apple 风格这里没有毛玻璃，底色比原型深一档。
 */
object AwaraOnMediaDefaults {
    /** 文字和图标 */
    val ContentColor = Color.White

    /** 总时长这类次要文字 */
    val SecondaryContentColor = Color.White.copy(alpha = 0.74f)

    /** 进度条、音量条还没到的部分 */
    val TrackColor = Color.White.copy(alpha = 0.28f)

    /** 提示胶囊和悬浮按钮的底色 */
    val PillColor: Color
        @Composable
        get() =
            when (Awara.style) {
                AwaraStyle.Material3 -> Color(0xFF101012).copy(alpha = 0.78f)
                AwaraStyle.Apple -> Color(0xFF1C1C1E).copy(alpha = 0.72f)
            }

    /** 拖动预览、失败说明这类有几行内容的底色 */
    val PanelColor: Color
        @Composable
        get() =
            when (Awara.style) {
                AwaraStyle.Material3 -> Color(0xFF121214).copy(alpha = 0.92f)
                AwaraStyle.Apple -> Color(0xFF141416).copy(alpha = 0.88f)
            }

    /** 已经播过的部分和滑块 */
    val ProgressColor: Color
        @Composable
        get() =
            when (Awara.style) {
                AwaraStyle.Material3 -> Awara.colors.mediaAccent
                AwaraStyle.Apple -> ContentColor
            }

    /** 时间、倍速、提示胶囊里的字。数字等宽，变化时不左右晃 */
    val labelStyle: TextStyle
        @Composable
        get() {
            val typography = Awara.typography
            val base =
                when (Awara.style) {
                    AwaraStyle.Material3 -> typography.caption
                    AwaraStyle.Apple -> typography.footnote
                }
            return base.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
        }

    /** 没有底色、直接写在画面上的字要带它，亮的画面上才看得清 */
    val TextShadow =
        Shadow(color = Color.Black.copy(alpha = 0.45f), offset = Offset(0f, 2f), blurRadius = 6f)
}

/**
 * 画面上的一行小字：提示、倍速、清晰度。
 *
 * @param hasShadow 字后面没有底色时要带阴影，亮的画面上才看得清
 */
@Composable
fun AwaraOnMediaText(text: String, modifier: Modifier = Modifier, hasShadow: Boolean = false) {
    val style = AwaraOnMediaDefaults.labelStyle
    AwaraText(
        text = text,
        modifier = modifier,
        style = if (hasShadow) style.copy(shadow = AwaraOnMediaDefaults.TextShadow) else style,
        color = AwaraOnMediaDefaults.ContentColor,
        maxLines = 1,
    )
}

/** 提示胶囊里配在字旁边的小图标，意思字里已经说了，读屏时跳过。 */
@Composable
fun AwaraOnMediaIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = AwaraOnMediaDefaults.ContentColor,
    )
}

/** 画面上的提示胶囊。只是告诉用户发生了什么，点不了。 */
@Composable
fun AwaraOnMediaPill(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .background(AwaraOnMediaDefaults.PillColor, CircleShape)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * 画面上的图标按钮，没有底色，按下时在图标后面亮起一块。
 *
 * @param touchSize 可点的大小。播放器底栏一行要放很多东西，比别处的按钮小
 * @param dimmed 画得淡一些，表示这个功能现在是关着的，仍然能点
 */
@Composable
fun AwaraOnMediaIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    touchSize: DpSize,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dimmed: Boolean = false,
) {
    Box(
        modifier =
            modifier
                .size(touchSize)
                .onMediaPress(enabled, onClick)
                .alpha(if (!enabled) DISABLED_CONTENT_ALPHA else if (dimmed) 0.45f else 1f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = AwaraOnMediaDefaults.ContentColor,
        )
    }
}

/** 画面上可以点的东西：按下马上亮起一块圆角底，松手就褪。 */
@Composable
fun Modifier.onMediaPress(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale = if (Awara.style == AwaraStyle.Apple) Awara.press.iconScale else 1f
    return clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
        .awaraPressScale(pressed && enabled, pressScale)
        .clip(CircleShape)
        .background(if (pressed) Color.White.copy(alpha = 0.18f) else Color.White.faded())
}

/** 画面上的加载圈。 */
@Composable
fun AwaraOnMediaLoading(modifier: Modifier = Modifier) {
    when (Awara.style) {
        AwaraStyle.Material3 -> AwaraLoadingIndicator(modifier)
        AwaraStyle.Apple ->
            AwaraLoadingIndicator(
                modifier,
                prominent = false,
                color = AwaraOnMediaDefaults.ContentColor,
            )
    }
}
