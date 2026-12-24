package me.rerere.awara.ui.style

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity

/**
 * 文字大小不随系统字体设置变化的 Activity。
 *
 * 在 Activity 的资源配置里固定，而不是在 Compose 里改 `LocalDensity`：弹窗和菜单各有自己的窗口，
 * 会重新读取 Activity 的配置，只改 `LocalDensity` 时它们仍会跟着系统变大。
 */
abstract class FixedTextSizeActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        applyOverrideConfiguration(Configuration().apply { fontScale = 1f })
    }
}
