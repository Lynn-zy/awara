package me.rerere.awara.data.source

import me.rerere.compose_setting.preference.mmkvPreference

/** 登录令牌的读写边界，单测里换成内存里的实现。 */
internal interface SessionTokenStorage {
    /** 读取刷新令牌；没登录时返回空串。 */
    fun readRefreshToken(): String

    /** 读取访问令牌，可能已经过期；没有时返回空串。 */
    fun readAccessToken(): String

    /** 保存新的访问令牌（副作用：更新本地存储中的 `access_token`）。 */
    fun writeAccessToken(token: String)

    /** 清除全部登录令牌（副作用：删除 `refresh_token` 与 `access_token`）。 */
    fun clearTokens()
}

internal object MmkvSessionTokenStorage : SessionTokenStorage {
    override fun readRefreshToken(): String = mmkvPreference.getString("refresh_token", "").orEmpty()

    override fun readAccessToken(): String = mmkvPreference.getString("access_token", "").orEmpty()

    override fun writeAccessToken(token: String) {
        mmkvPreference.putString("access_token", token)
    }

    override fun clearTokens() {
        mmkvPreference.remove("refresh_token")
        mmkvPreference.remove("access_token")
    }
}
