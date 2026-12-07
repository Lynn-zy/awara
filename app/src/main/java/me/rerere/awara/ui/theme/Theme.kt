package me.rerere.awara.ui.theme

import android.app.Activity
import android.os.Build
import android.util.Log
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.page.setting.DarkModeOption
import me.rerere.awara.ui.page.setting.SettingKeys
import me.rerere.compose_setting.preference.rememberBooleanPreference
import me.rerere.compose_setting.preference.rememberIntPreference

private const val TAG = "Theme"

private val darkColorScheme = darkColorScheme()

private val lightColorScheme = lightColorScheme()

val LocalDarkMode = staticCompositionLocalOf<Boolean> {
    error("No dark mode provided")
}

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
    val lightMode = when (DarkModeOption.fromValue(darkMode)) {
        DarkModeOption.FOLLOW_SYSTEM -> !isSystemInDarkTheme()
        DarkModeOption.LIGHT -> true
        DarkModeOption.DARK -> false
    }
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (!lightMode) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        lightMode -> lightColorScheme
        else -> darkColorScheme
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
            content = content
        )
    }
}