package me.rerere.awara.ui.theme

import android.app.Activity
import android.os.Build
import android.util.Log
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import me.rerere.awara.BuildConfig
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.page.setting.DarkModeOption
import me.rerere.awara.ui.page.setting.SettingKeys
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.rememberSystemAnimationsRemoved
import me.rerere.compose_setting.preference.rememberBooleanPreference
import me.rerere.compose_setting.preference.rememberIntPreference

private const val TAG = "Theme"

private val DarkSurface = Color(0xFF1C1B1F)

private val LightSurface = Color(0xFFFFFBFE)

private val darkColorScheme =
    darkColorScheme(background = DarkSurface, surface = DarkSurface).withTonalContainers()

private val lightColorScheme =
    lightColorScheme(background = LightSurface, surface = LightSurface).withTonalContainers()

val LocalDarkMode = staticCompositionLocalOf<Boolean> {
    error("No dark mode provided")
}

/**
 * 按底色叠加主色的方式推出 `surfaceContainer` 系列颜色，供弹窗、菜单、卡片和导航栏使用。
 *
 * 现有页面按这种叠色设计。Material3 自带的是一组固定颜色，与壁纸或封面取出的配色对不上。
 */
internal fun ColorScheme.withTonalContainers(): ColorScheme =
    copy(
        surfaceBright = surface,
        surfaceDim = surface,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surfaceColorAtElevation(1.dp),
        surfaceContainer = surfaceColorAtElevation(3.dp),
        surfaceContainerHigh = surfaceColorAtElevation(6.dp),
        surfaceContainerHighest = surfaceVariant,
    )

@Composable
fun AwaraTheme(
    content: @Composable () -> Unit
) {
    val darkMode by rememberIntPreference(
        key = SettingKeys.DARK_MODE,
        default = DarkModeOption.FOLLOW_SYSTEM.value
    )
    val workMode by rememberBooleanPreference(
        key = SettingKeys.WORK_MODE,
        default = false
    )
    val reduceMotion by rememberBooleanPreference(
        key = SettingKeys.REDUCE_MOTION,
        default = false
    )
    // Apple 风格做完之前只在实验室里切换，正式版固定为 Material 3
    val style =
        if (BuildConfig.LAB_ENABLED) {
            val value by rememberIntPreference(
                key = SettingKeys.UI_STYLE,
                default = AwaraStyle.Material3.value
            )
            AwaraStyle.fromValue(value)
        } else {
            AwaraStyle.Material3
        }
    val reducedMotion = rememberSystemAnimationsRemoved() || reduceMotion
    val lightMode = when (DarkModeOption.fromValue(darkMode)) {
        DarkModeOption.FOLLOW_SYSTEM -> !isSystemInDarkTheme()
        DarkModeOption.LIGHT -> true
        DarkModeOption.DARK -> false
    }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val wallpaperPalette =
        remember(configuration) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                readWallpaperPalette(context)
            } else {
                null
            }
        }
    val colorScheme =
        remember(wallpaperPalette, lightMode) {
            when {
                wallpaperPalette != null ->
                    wallpaperColorScheme(wallpaperPalette, lightMode).withTonalContainers()
                lightMode -> lightColorScheme
                else -> darkColorScheme
            }
        }
    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(lightMode) {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightMode
                isAppearanceLightNavigationBars = lightMode
                Log.i(
                    TAG,
                    "AwaraTheme: isAppearanceLightStatusBars = $isAppearanceLightStatusBars"
                )
            }
        }
    }

    CompositionLocalProvider(
        LocalDarkMode provides !lightMode,
        LocalWorkMode provides workMode,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
        ) {
            AwaraStyleProvider(
                style = style,
                darkTheme = !lightMode,
                reducedMotion = reducedMotion,
                wallpaperColor = false,
                wallpaperPalette = wallpaperPalette,
                content = content,
            )
        }
    }
}
