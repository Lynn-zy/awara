package me.rerere.awara.ui.theme

import android.R
import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * 从系统的壁纸色板推出配色方案。
 *
 * 不用 Material3 的 `dynamicLightColorScheme`：它在 Android 14 以上改读系统现成的配色，
 * 而有的系统不按壁纸更新那一套，取到的是固定的深色调。壁纸色板没有这个问题。
 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun wallpaperColorScheme(context: Context, lightMode: Boolean): ColorScheme {
    fun color(@ColorRes id: Int) = Color(context.getColor(id))

    return if (lightMode) {
        lightColorScheme(
            primary = color(R.color.system_accent1_600),
            onPrimary = color(R.color.system_accent1_0),
            primaryContainer = color(R.color.system_accent1_100),
            onPrimaryContainer = color(R.color.system_accent1_900),
            inversePrimary = color(R.color.system_accent1_200),
            secondary = color(R.color.system_accent2_600),
            onSecondary = color(R.color.system_accent2_0),
            secondaryContainer = color(R.color.system_accent2_100),
            onSecondaryContainer = color(R.color.system_accent2_900),
            tertiary = color(R.color.system_accent3_600),
            onTertiary = color(R.color.system_accent3_0),
            tertiaryContainer = color(R.color.system_accent3_100),
            onTertiaryContainer = color(R.color.system_accent3_900),
            background = color(R.color.system_neutral1_10),
            onBackground = color(R.color.system_neutral1_900),
            surface = color(R.color.system_neutral1_10),
            onSurface = color(R.color.system_neutral1_900),
            surfaceVariant = color(R.color.system_neutral2_100),
            onSurfaceVariant = color(R.color.system_neutral2_700),
            inverseSurface = color(R.color.system_neutral1_800),
            inverseOnSurface = color(R.color.system_neutral1_50),
            outline = color(R.color.system_neutral2_500),
        )
    } else {
        darkColorScheme(
            primary = color(R.color.system_accent1_200),
            onPrimary = color(R.color.system_accent1_800),
            primaryContainer = color(R.color.system_accent1_700),
            onPrimaryContainer = color(R.color.system_accent1_100),
            inversePrimary = color(R.color.system_accent1_600),
            secondary = color(R.color.system_accent2_200),
            onSecondary = color(R.color.system_accent2_800),
            secondaryContainer = color(R.color.system_accent2_700),
            onSecondaryContainer = color(R.color.system_accent2_100),
            tertiary = color(R.color.system_accent3_200),
            onTertiary = color(R.color.system_accent3_800),
            tertiaryContainer = color(R.color.system_accent3_700),
            onTertiaryContainer = color(R.color.system_accent3_100),
            background = color(R.color.system_neutral1_900),
            onBackground = color(R.color.system_neutral1_100),
            surface = color(R.color.system_neutral1_900),
            onSurface = color(R.color.system_neutral1_100),
            surfaceVariant = color(R.color.system_neutral2_700),
            onSurfaceVariant = color(R.color.system_neutral2_200),
            inverseSurface = color(R.color.system_neutral1_100),
            inverseOnSurface = color(R.color.system_neutral1_800),
            outline = color(R.color.system_neutral2_400),
        )
    }
}
