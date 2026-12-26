package me.rerere.awara.ui.hooks

import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import me.rerere.awara.util.findActivity

@Composable
fun rememberWindowSizeClass(): WindowSizeClass {
    val context = LocalContext.current
    return calculateWindowSizeClass(
        context.findActivity()
    )
}

/** 是不是手机竖屏那么窄。更宽时用侧边导航代替底部导航。 */
@Composable
fun isCompactWidth(): Boolean =
    rememberWindowSizeClass().widthSizeClass == WindowWidthSizeClass.Compact
