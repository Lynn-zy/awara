package me.rerere.awara.ui.style

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow

internal const val MMKV_PACKAGE = "com.tencent.mmkv"
private const val MMKV_CLASS = "$MMKV_PACKAGE.MMKV"

/**
 * 测试环境没有 MMKV 的原生库，界面读设置时都得到默认值，要别的值先放进 [ints]。
 *
 * 用法：`@Config(shadows = [DefaultSettingsMmkv::class], instrumentedPackages = [MMKV_PACKAGE])`
 */
@Implements(className = MMKV_CLASS, isInAndroidSdk = false)
internal class DefaultSettingsMmkv {
    @Implementation fun getInt(key: String, default: Int): Int = ints[key] ?: default

    companion object {
        /** 用完要清空，别的测试也在用 */
        val ints = mutableMapOf<String, Int>()

        @Implementation
        @JvmStatic
        fun mmkvWithID(id: String): Any = Shadow.newInstanceOf(MMKV_CLASS)
    }
}
