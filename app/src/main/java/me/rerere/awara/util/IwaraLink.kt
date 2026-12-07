package me.rerere.awara.util

import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val iwaraIdentifier = Regex("[A-Za-z0-9._~-]+")

/**
 * 将合法的 Iwara 站内链接解析为应用内 Navigation 路由；不支持或存在安全风险的链接返回 null。
 *
 * @param url 原始链接文本
 * @return 应用内路由（如 `video/abc123`、`user/name`），无法匹配时返回 null
 */
internal fun parseIwaraRoute(url: String): String? {
    val trimmed = url.trim()
    // OkHttp HttpUrl 对空用户名（如 https://@iwara.tv/...）会产出空 username，需在原始 authority 中显式拦截 @
    val authority =
        trimmed.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
    if (authority.contains('@')) return null
    val httpUrl = trimmed.toHttpUrlOrNull() ?: return null
    if (httpUrl.scheme.lowercase(Locale.ROOT) !in setOf("http", "https")) return null
    if (httpUrl.host.lowercase(Locale.ROOT) !in setOf("iwara.tv", "www.iwara.tv")) return null
    if (httpUrl.username.isNotEmpty() || httpUrl.password.isNotEmpty()) return null
    if (httpUrl.port !in setOf(80, 443)) return null
    val segments = httpUrl.encodedPathSegments.filter { it.isNotEmpty() }
    val identifier =
        segments
            .getOrNull(1)
            ?.let {
                runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull()
            }
            ?.takeIf { it.matches(iwaraIdentifier) && it != "." && it != ".." } ?: return null
    return when (segments.firstOrNull()?.lowercase(Locale.ROOT)) {
        "video" -> "video/$identifier"
        "image" -> "image/$identifier"
        "playlist" -> "playlist/$identifier"
        "profile",
        "user" ->
            if (segments.getOrNull(2)?.lowercase(Locale.ROOT) == "playlists") {
                "user/$identifier/playlists"
            } else {
                "user/$identifier"
            }
        else -> null
    }
}
