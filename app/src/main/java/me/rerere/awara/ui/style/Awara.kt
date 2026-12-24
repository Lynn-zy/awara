package me.rerere.awara.ui.style

import android.os.Build
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import me.rerere.awara.ui.theme.WallpaperPalette
import me.rerere.awara.ui.theme.icon.AwaraIconSet
import me.rerere.awara.ui.theme.readWallpaperPalette

/**
 * 界面风格。页面、导航和操作两种风格共用，只有外观不同。
 *
 * @property value 持久化整数编码
 */
enum class AwaraStyle(val value: Int) {
    Material3(0),
    Apple(1);

    companion object {
        /** 根据持久化的整数值解析界面风格，异常值回退为 [Material3]。 */
        fun fromValue(value: Int): AwaraStyle = entries.firstOrNull { it.value == value } ?: Material3
    }
}

/** 一种风格在当前明暗下的全部取值。两种风格的名字相同，值各有一套。 */
@Immutable
internal data class AwaraTokens(
    val style: AwaraStyle,
    val colors: AwaraColors,
    val typography: AwaraTypography,
    val shapes: AwaraShapes,
    val spacing: AwaraSpacing,
    val motion: AwaraMotion,
    val press: AwaraPress,
    val icons: AwaraIconSet,
)

private val LocalAwaraTokens =
    staticCompositionLocalOf<AwaraTokens> { error("AwaraStyleProvider 未提供") }

/** 页面和共享组件读取当前风格取值的入口。 */
object Awara {
    /** 当前风格。只给 `ui/component/awara` 里的共享组件选择画法用，页面不要按它分支。 */
    internal val style: AwaraStyle
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.style

    val colors: AwaraColors
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.colors

    val typography: AwaraTypography
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.typography

    val shapes: AwaraShapes
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.shapes

    val spacing: AwaraSpacing
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.spacing

    val motion: AwaraMotion
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.motion

    val press: AwaraPress
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.press

    val icons: AwaraIconSet
        @Composable @ReadOnlyComposable get() = LocalAwaraTokens.current.icons
}

/**
 * 把一种风格的取值提供给 [content]，并同步 Material 3 内部控件使用的 [MaterialTheme.motionScheme]。
 *
 * 切换风格时只换取值，[content] 始终在同一个位置，里面的导航栈、滚动位置和输入内容因此不会重建。
 *
 * @param style 要使用的风格
 * @param darkTheme 是否为深色
 * @param reducedMotion 是否减少动态效果
 * @param wallpaperColor 是否开启跟随壁纸取色
 * @param wallpaperPalette 可选外部缓存好的系统壁纸色板，传入时避免重复读取系统颜色资源
 */
@Composable
internal fun AwaraStyleProvider(
    style: AwaraStyle,
    darkTheme: Boolean,
    reducedMotion: Boolean,
    wallpaperColor: Boolean = false,
    wallpaperPalette: WallpaperPalette? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val inPreview = LocalInspectionMode.current
    val resolvedPalette =
        wallpaperPalette
            ?: remember(wallpaperColor, configuration, inPreview) {
                if (wallpaperColor && !inPreview && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    readWallpaperPalette(context)
                } else {
                    null
                }
            }
    val tokens =
        remember(style, darkTheme, reducedMotion, wallpaperColor, resolvedPalette) {
            val base =
                when (style) {
                    AwaraStyle.Material3 -> material3Tokens(darkTheme, wallpaperColor, resolvedPalette)
                    AwaraStyle.Apple -> appleTokens(darkTheme, wallpaperColor, resolvedPalette)
                }
            if (reducedMotion) base.copy(motion = base.motion.reduce()) else base
        }
    val motionScheme = remember(tokens.motion) { tokens.motion.toMotionScheme() }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        motionScheme = motionScheme,
    ) {
        CompositionLocalProvider(
            LocalAwaraTokens provides tokens,
            LocalContentColor provides tokens.colors.label,
            content = content,
        )
    }
}
