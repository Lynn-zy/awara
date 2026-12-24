package me.rerere.awara.ui.theme

import android.R
import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * 一次读取后缓存的系统壁纸色板快照，供旧页面 `MaterialTheme` 与新体系 `AwaraColors` 共用。
 *
 * 字段对应 Android 12+ 系统色板的固定明度档位（`_0` = 100，`_100` = 90，…，`_1000` = 0），
 * 便于在纯 JVM 单测中直接构造多色相色板检验对比度。
 */
@Immutable
internal data class WallpaperPalette(
    val accent1_0: Color,
    val accent1_100: Color,
    val accent1_200: Color,
    val accent1_600: Color,
    val accent1_700: Color,
    val accent1_800: Color,
    val accent1_900: Color,
    val accent2_0: Color,
    val accent2_100: Color,
    val accent2_200: Color,
    val accent2_600: Color,
    val accent2_700: Color,
    val accent2_800: Color,
    val accent2_900: Color,
    val accent3_0: Color,
    val accent3_100: Color,
    val accent3_200: Color,
    val accent3_600: Color,
    val accent3_700: Color,
    val accent3_800: Color,
    val accent3_900: Color,
    val neutral1_0: Color,
    val neutral1_10: Color,
    val neutral1_50: Color,
    val neutral1_100: Color,
    val neutral1_800: Color,
    val neutral1_900: Color,
    val neutral1_1000: Color,
    val neutral2_100: Color,
    val neutral2_200: Color,
    val neutral2_400: Color,
    val neutral2_500: Color,
    val neutral2_700: Color,
)

/** 从 Android 12+ 系统壁纸色板一次性读取全部所需色阶。 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun readWallpaperPalette(context: Context): WallpaperPalette {
    fun color(@ColorRes id: Int) = Color(context.getColor(id))

    return WallpaperPalette(
        accent1_0 = color(R.color.system_accent1_0),
        accent1_100 = color(R.color.system_accent1_100),
        accent1_200 = color(R.color.system_accent1_200),
        accent1_600 = color(R.color.system_accent1_600),
        accent1_700 = color(R.color.system_accent1_700),
        accent1_800 = color(R.color.system_accent1_800),
        accent1_900 = color(R.color.system_accent1_900),
        accent2_0 = color(R.color.system_accent2_0),
        accent2_100 = color(R.color.system_accent2_100),
        accent2_200 = color(R.color.system_accent2_200),
        accent2_600 = color(R.color.system_accent2_600),
        accent2_700 = color(R.color.system_accent2_700),
        accent2_800 = color(R.color.system_accent2_800),
        accent2_900 = color(R.color.system_accent2_900),
        accent3_0 = color(R.color.system_accent3_0),
        accent3_100 = color(R.color.system_accent3_100),
        accent3_200 = color(R.color.system_accent3_200),
        accent3_600 = color(R.color.system_accent3_600),
        accent3_700 = color(R.color.system_accent3_700),
        accent3_800 = color(R.color.system_accent3_800),
        accent3_900 = color(R.color.system_accent3_900),
        neutral1_0 = color(R.color.system_neutral1_0),
        neutral1_10 = color(R.color.system_neutral1_10),
        neutral1_50 = color(R.color.system_neutral1_50),
        neutral1_100 = color(R.color.system_neutral1_100),
        neutral1_800 = color(R.color.system_neutral1_800),
        neutral1_900 = color(R.color.system_neutral1_900),
        neutral1_1000 = color(R.color.system_neutral1_1000),
        neutral2_100 = color(R.color.system_neutral2_100),
        neutral2_200 = color(R.color.system_neutral2_200),
        neutral2_400 = color(R.color.system_neutral2_400),
        neutral2_500 = color(R.color.system_neutral2_500),
        neutral2_700 = color(R.color.system_neutral2_700),
    )
}

/**
 * 从系统的壁纸色板推出 Material3 配色方案（供旧页面使用）。
 *
 * 不用 Material3 的 `dynamicLightColorScheme`：它在 Android 14 以上改读系统现成的配色，
 * 而有的系统不按壁纸更新那一套，取到的是固定的深色调。壁纸色板没有这个问题。
 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun wallpaperColorScheme(context: Context, lightMode: Boolean): ColorScheme =
    wallpaperColorScheme(readWallpaperPalette(context), lightMode)

internal fun wallpaperColorScheme(palette: WallpaperPalette, lightMode: Boolean): ColorScheme =
    if (lightMode) {
        lightColorScheme(
            primary = palette.accent1_600,
            onPrimary = palette.accent1_0,
            primaryContainer = palette.accent1_100,
            onPrimaryContainer = palette.accent1_900,
            inversePrimary = palette.accent1_200,
            secondary = palette.accent2_600,
            onSecondary = palette.accent2_0,
            secondaryContainer = palette.accent2_100,
            onSecondaryContainer = palette.accent2_900,
            tertiary = palette.accent3_600,
            onTertiary = palette.accent3_0,
            tertiaryContainer = palette.accent3_100,
            onTertiaryContainer = palette.accent3_900,
            background = palette.neutral1_10,
            onBackground = palette.neutral1_900,
            surface = palette.neutral1_10,
            onSurface = palette.neutral1_900,
            surfaceVariant = palette.neutral2_100,
            onSurfaceVariant = palette.neutral2_700,
            inverseSurface = palette.neutral1_800,
            inverseOnSurface = palette.neutral1_50,
            outline = palette.neutral2_500,
            outlineVariant = palette.neutral2_200,
        )
    } else {
        darkColorScheme(
            primary = palette.accent1_200,
            onPrimary = palette.accent1_800,
            primaryContainer = palette.accent1_700,
            onPrimaryContainer = palette.accent1_100,
            inversePrimary = palette.accent1_600,
            secondary = palette.accent2_200,
            onSecondary = palette.accent2_800,
            secondaryContainer = palette.accent2_700,
            onSecondaryContainer = palette.accent2_100,
            tertiary = palette.accent3_200,
            onTertiary = palette.accent3_800,
            tertiaryContainer = palette.accent3_700,
            onTertiaryContainer = palette.accent3_100,
            background = palette.neutral1_900,
            onBackground = palette.neutral1_100,
            surface = palette.neutral1_900,
            onSurface = palette.neutral1_100,
            surfaceVariant = palette.neutral2_700,
            onSurfaceVariant = palette.neutral2_200,
            inverseSurface = palette.neutral1_100,
            inverseOnSurface = palette.neutral1_800,
            outline = palette.neutral2_400,
            outlineVariant = palette.neutral2_700,
        )
    }
