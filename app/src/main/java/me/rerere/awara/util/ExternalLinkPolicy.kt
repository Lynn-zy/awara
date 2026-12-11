package me.rerere.awara.util

import java.util.Locale
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

// 精确主机优先表：区分同主域名下的独立产品（如 Google Drive / Ci-en / 百度网盘等）
private val EXACT_HOST_BRAND_LABELS =
    mapOf(
        "drive.google.com" to "Google Drive",
        "docs.google.com" to "Google Docs",
        "sheets.google.com" to "Google Sheets",
        "forms.gle" to "Google Forms",
        "ci-en.dlsite.com" to "Ci-en",
        "ci-en.net" to "Ci-en",
        "pan.baidu.com" to "Baidu Netdisk",
        "danbooru.donmai.us" to "Danbooru",
        "onedrive.live.com" to "OneDrive",
        "music.youtube.com" to "YouTube Music",
    )

// 按可注册主域名（eTLD+1）匹配的高频创作者、社交与网盘平台简称
private val DOMAIN_BRAND_LABELS =
    mapOf(
        "fanbox.cc" to "FANBOX",
        "patreon.com" to "Patreon",
        "fantia.jp" to "Fantia",
        "booth.pm" to "BOOTH",
        "gumroad.com" to "Gumroad",
        "subscribestar.adult" to "SubscribeStar",
        "subscribestar.com" to "SubscribeStar",
        "afdian.com" to "Afdian",
        "afdian.net" to "Afdian",
        "ko-fi.com" to "Ko-fi",
        "buymeacoffee.com" to "Buy Me a Coffee",
        "skeb.jp" to "Skeb",
        "dlsite.com" to "DLsite",
        "enty.jp" to "Enty",
        "itch.io" to "itch.io",
        "linktr.ee" to "Linktree",
        "lit.link" to "lit.link",
        "carrd.co" to "Carrd",
        "potofu.me" to "Potofu",
        "profcard.info" to "Profcard",
        "pixiv.net" to "Pixiv",
        "x.com" to "X",
        "twitter.com" to "X",
        "t.co" to "X",
        "bsky.app" to "Bluesky",
        "discord.gg" to "Discord",
        "discord.com" to "Discord",
        "discordapp.com" to "Discord",
        "t.me" to "Telegram",
        "telegram.me" to "Telegram",
        "telegram.org" to "Telegram",
        "reddit.com" to "Reddit",
        "instagram.com" to "Instagram",
        "facebook.com" to "Facebook",
        "fb.com" to "Facebook",
        "weibo.com" to "Weibo",
        "weibo.cn" to "Weibo",
        "deviantart.com" to "DeviantArt",
        "artstation.com" to "ArtStation",
        "gelbooru.com" to "Gelbooru",
        "iwara.tv" to "Iwara",
        "youtube.com" to "YouTube",
        "youtu.be" to "YouTube",
        "bilibili.com" to "Bilibili",
        "b23.tv" to "Bilibili",
        "nicovideo.jp" to "Niconico",
        "nico.ms" to "Niconico",
        "twitch.tv" to "Twitch",
        "tiktok.com" to "TikTok",
        "vimeo.com" to "Vimeo",
        "mega.nz" to "MEGA",
        "mega.co.nz" to "MEGA",
        "dropbox.com" to "Dropbox",
        "1drv.ms" to "OneDrive",
        "mediafire.com" to "MediaFire",
        "gofile.io" to "Gofile",
        "pixeldrain.com" to "Pixeldrain",
        "bowlroll.net" to "BowlRoll",
        "catbox.moe" to "Catbox",
        "workupload.com" to "Workupload",
        "gigafile.nu" to "GigaFile",
        "alipan.com" to "Aliyun Drive",
        "aliyundrive.com" to "Aliyun Drive",
        "github.com" to "GitHub",
        "gitlab.com" to "GitLab",
        "huggingface.co" to "Hugging Face",
        "civitai.com" to "Civitai",
    )

private data class ParsedWebHost(
    val host: String,
    val registrableDomain: String,
)

private fun parseWebHost(url: String): ParsedWebHost? {
    val httpUrl = url.trim().toHttpUrlOrNull() ?: return null
    val host = normalizeHost(httpUrl.host)
    if (host.isEmpty()) return null
    return ParsedWebHost(
        host = host,
        registrableDomain = resolveRegistrableDomain(httpUrl, host),
    )
}

/**
 * 将 `http`/`https` 裸链接缩略为极简站点名称：高频平台优先返回规范品牌简称（如 `FANBOX`、`MEGA`），
 * 未知站点提取可注册主域名并剥离冗余的 `.com` 后缀；非网页链接返回原字符串。
 *
 * @param url 原始链接文本
 * @return 用于富文本内联展示的简洁站点文本
 */
fun formatAbbreviatedWebLinkLabel(url: String): String {
    val trimmed = url.trim()
    val parsed = parseWebHost(trimmed) ?: return trimmed

    EXACT_HOST_BRAND_LABELS[parsed.host]?.let { return it }
    DOMAIN_BRAND_LABELS[parsed.registrableDomain]?.let { return it }

    return if (parsed.registrableDomain.endsWith(".com")) {
        parsed.registrableDomain.removeSuffix(".com").takeIf { it.isNotEmpty() }
            ?: parsed.registrableDomain
    } else {
        parsed.registrableDomain
    }
}

/**
 * 解析外链「一律信任此站点」所对应的规范化站点键。
 *
 * 使用 Mozilla Public Suffix List（OkHttp `topPrivateDomain`）归并同站点子域（如 `www.patreon.com` → `patreon.com`、
 * `creator.fanbox.cc` → `fanbox.cc`），同时保留公共托管平台（如 `user.github.io`）的独立隔离粒度。
 *
 * @param url 目标外部网页链接
 * @return 规范化小写站点键；非有效 `http`/`https` 链接返回 `null`
 */
fun resolveTrustedSiteKey(url: String): String? = parseWebHost(url)?.registrableDomain

/**
 * 判断外部网页链接在跳转前是否需要弹出安全风险提示。
 *
 * Iwara 官方站域名与用户已勾选「一律信任此站点」的域名免提示放行；无法被标准 HTTP 解析器
 * 规范化的异常链接采用保守策略（fail-closed）继续弹窗提示，防止非常规主机名绕过确认。
 *
 * @param url 目标 `http`/`https` 外部链接
 * @param trustedSiteStore 已信任站点本地存储
 * @return 需要弹出风险确认提示时返回 `true`
 */
fun shouldPromptExternalLinkConfirmation(
    url: String,
    trustedSiteStore: TrustedExternalLinkStore,
): Boolean {
    val parsed = parseWebHost(url) ?: return true
    if (isIwaraHost(parsed.host)) return false
    return !trustedSiteStore.isTrusted(parsed.registrableDomain)
}

private fun normalizeHost(rawHost: String): String =
    rawHost.trim().lowercase(Locale.ROOT).trimEnd('.')

private fun resolveRegistrableDomain(httpUrl: HttpUrl, normalizedHost: String): String {
    val topPrivate = runCatching { httpUrl.topPrivateDomain() }.getOrNull()
    val candidate = topPrivate?.let(::normalizeHost)?.takeIf { it.isNotEmpty() }
    return candidate ?: normalizedHost.removePrefix("www.")
}

/**
 * 本机持久化已信任外部站点白名单（跨账号共用，登出不清除）。
 *
 * @param readText 读取持久化 JSON；空字符串表示尚未保存
 * @param writeText 写入完整 JSON 快照
 */
class TrustedExternalLinkStore(
    private val readText: () -> String,
    private val writeText: (String) -> Unit,
) {
    private val trustedSites = linkedSetOf<String>()

    init {
        trustedSites.addAll(load())
    }

    /** 检查给定站点键是否已被用户设为一律信任。 */
    @Synchronized
    fun isTrusted(siteKey: String): Boolean {
        val normalized = normalizeHost(siteKey)
        return normalized.isNotEmpty() && normalized in trustedSites
    }

    /** 将指定站点键加入持久化信任白名单；已存在时幂等跳过写入。 */
    @Synchronized
    fun trust(siteKey: String) {
        val normalized = normalizeHost(siteKey)
        if (normalized.isEmpty() || normalized in trustedSites) return
        val updated = LinkedHashSet(trustedSites).apply { add(normalized) }
        writeText(JsonInstance.encodeToString(updated.toList()))
        trustedSites.add(normalized)
    }

    private fun load(): List<String> {
        val stored = readText()
        if (stored.isBlank()) return emptyList()
        return try {
            JsonInstance.decodeFromString<List<String>>(stored)
                .map(::normalizeHost)
                .filter { it.isNotEmpty() }
                .distinct()
        } catch (_: SerializationException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }
}
