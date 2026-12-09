package me.rerere.awara.data.tag

import java.time.Instant
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.util.JsonInstance

internal const val IWARA_TAGS_ASSET_PATH = "data/iwara_tags.min.json"
internal const val IWARA_TAGS_CACHE_DIR = "tag_dictionary"
internal const val IWARA_TAGS_CACHE_FILE = "iwara_tags.min.json"
internal const val IWARA_TAGS_CDN_URL =
    "https://cdn.jsdelivr.net/gh/FoxSensei001/LoveIwara@master/tool/data/iwara_tags/iwara_tags.min.json"

/**
 * 支持的标签词库语言键，与词库 JSON 中的 `n` 字段一一对应。
 */
enum class TagLocaleKey(val jsonKey: String) {
    ZH_CN("zh-CN"),
    ZH_TW("zh-TW"),
    JA("ja"),
    EN("en"),
}

/**
 * 标签词库快照元信息，用于冷启动选新及远端热更新防降级判定。
 *
 * @property version 词库格式版本号
 * @property rev 词库内容指纹，用于识别仅修订译名、条数不变的更新
 * @property count 词库收录的标签条目数
 * @property builtAt 词库构建时间（UTC），用于比较本地与远端先后关系
 */
data class TagDictionarySnapshot(
    val version: Int,
    val rev: String,
    val count: Int,
    val builtAt: Instant,
)

/**
 * 单条标签词库记录，直接平铺四语言译名以避免每条目额外分配 Map。
 */
data class TagDictionaryEntry(
    val id: String,
    val type: String,
    val sensitive: Boolean,
    val zhCn: String,
    val zhTw: String,
    val ja: String,
    val en: String,
) {
    /** 返回指定语言下的译名；当前语言缺失时回退英文，再缺失返回空串。 */
    fun localizedName(localeKey: TagLocaleKey): String {
        val primary =
            when (localeKey) {
                TagLocaleKey.ZH_CN -> zhCn
                TagLocaleKey.ZH_TW -> zhTw
                TagLocaleKey.JA -> ja
                TagLocaleKey.EN -> en
            }
        return primary.ifBlank { en }
    }

    /** 转换为业务通用 [Tag] 实体。 */
    fun toTag(): Tag = Tag(id = id, type = type, sensitive = sensitive)
}

/**
 * 按首选语言列表解析词库语言键。
 *
 * @param languageTags 按优先级排列的 BCP-47 语言标签列表
 * @return 对应的词库语言键；未命中中文或日文时回退 [TagLocaleKey.EN]
 */
fun resolveTagLocaleKey(languageTags: List<String>): TagLocaleKey {
    for (rawTag in languageTags) {
        val normalized = rawTag.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) continue
        when {
            normalized.startsWith("ja") -> return TagLocaleKey.JA
            normalized.startsWith("zh") -> {
                val isTraditional =
                    normalized.contains("hant") ||
                        normalized.contains("-tw") ||
                        normalized.contains("_tw") ||
                        normalized.contains("-hk") ||
                        normalized.contains("_hk") ||
                        normalized.contains("-mo") ||
                        normalized.contains("_mo")
                return if (isTraditional) TagLocaleKey.ZH_TW else TagLocaleKey.ZH_CN
            }
            normalized.startsWith("en") -> return TagLocaleKey.EN
        }
    }
    return TagLocaleKey.EN
}

/** 将原始标签 ID 中的下划线替换为空格，作为无译名时的可读兜底展示。 */
fun prettifyTagId(tagId: String): String = tagId.replace('_', ' ')

/**
 * 从词库原始 JSON 中提取版本、指纹、条目数与构建时间。
 *
 * @param rawJson 紧凑词库 JSON 原文
 * @return 合法快照信息；格式损坏、缺少 `rev`/`builtAt` 或为空词库时返回 `null`
 */
fun peekTagDictionarySnapshot(rawJson: String): TagDictionarySnapshot? {
    return runCatching {
            val root = JsonInstance.parseToJsonElement(rawJson).jsonObject
            val tags = root["tags"]?.jsonObject ?: return null
            if (tags.isEmpty()) return null
            extractTagDictionarySnapshot(root, tags)
        }
        .getOrNull()
}

private fun extractTagDictionarySnapshot(
    root: JsonObject,
    tags: JsonObject,
): TagDictionarySnapshot? {
    val rev = root["rev"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return null
    val builtAt =
        root["builtAt"]?.jsonPrimitive?.content?.let {
            runCatching { Instant.parse(it) }.getOrNull()
        } ?: return null
    return TagDictionarySnapshot(
        version = root["version"]?.jsonPrimitive?.intOrNull ?: return null,
        rev = rev,
        count = tags.size,
        builtAt = builtAt,
    )
}

/**
 * 判断冷启动时是否应优先采用内置打包词库而非本地 CDN 缓存。
 *
 * @param cache 本地缓存快照，未命中缓存时为 `null`
 * @param asset 内置资产快照
 * @return 返回 `true` 表示应使用内置资产
 */
fun assetBeatsCache(
    cache: TagDictionarySnapshot?,
    asset: TagDictionarySnapshot?,
): Boolean {
    if (cache == null) return true
    if (asset == null) return false
    return asset.builtAt.isAfter(cache.builtAt)
}

/**
 * 判断远端拉取的词库是否早于当前已加载版本。
 *
 * @param loaded 当前内存词库快照，未加载时为 `null`
 * @param incoming 远端新拉取的快照
 * @return 远端构建时间早于本地时返回 `true`，拦截滞后 CDN 降级
 */
fun isStaleIncoming(
    loaded: TagDictionarySnapshot?,
    incoming: TagDictionarySnapshot,
): Boolean {
    val loadedSnapshot = loaded ?: return false
    return incoming.builtAt.isBefore(loadedSnapshot.builtAt)
}

/**
 * 判断远端词库是否需要触发内存词典重建。
 *
 * @param loaded 当前内存词库快照，未加载时为 `null`
 * @param incoming 远端新拉取的快照
 * @return 远端未滞后且内容指纹 `rev` 发生变化时返回 `true`
 */
fun shouldRebuildDictionary(
    loaded: TagDictionarySnapshot?,
    incoming: TagDictionarySnapshot,
): Boolean {
    if (loaded == null || loaded.count == 0) return true
    if (isStaleIncoming(loaded, incoming)) return false
    return loaded.rev != incoming.rev
}

/**
 * 不可变标签本地化词库快照，支持四语言展示名查询与多语言本地模糊搜索。
 */
class TagDictionary(
    val snapshot: TagDictionarySnapshot?,
    val entries: Map<String, TagDictionaryEntry>,
) {
    /**
     * 查询标签在指定语言下的展示名；词库未收录或译名缺失时回退美化后的原始 ID。
     *
     * @param tagId 原始标签 ID
     * @param localeKey 目标展示语言键
     * @return 展示文本
     */
    fun displayName(tagId: String, localeKey: TagLocaleKey): String {
        val localized = entries[tagId]?.localizedName(localeKey).orEmpty()
        return localized.ifEmpty { prettifyTagId(tagId) }
    }

    /**
     * 判断该标签在词库中是否收录了区别于原始 ID 的有效本地化译名。
     *
     * 未收录标签仅将下划线替换为空格，不视为拥有译名，避免误显译文/原文切换按钮。
     */
    fun hasMeaningfulTranslation(tagId: String, localeKey: TagLocaleKey): Boolean {
        val localized = entries[tagId]?.localizedName(localeKey).orEmpty()
        return localized.isNotEmpty() && localized != tagId
    }

    /**
     * 返回「译名 (原始ID)」格式；当译名与原始 ID 语义一致时仅返回译名。
     */
    fun displayNameWithId(tagId: String, localeKey: TagLocaleKey): String {
        val localized = displayName(tagId, localeKey)
        if (
            localized.equals(tagId, ignoreCase = true) ||
                localized.equals(prettifyTagId(tagId), ignoreCase = true)
        ) {
            return localized
        }
        return "$localized ($tagId)"
    }

    /**
     * 在本地词库中按原始 ID 与多语言译名搜索匹配标签。
     *
     * @param query 搜索关键词
     * @param localeKey 当前展示语言键
     * @param limit 返回数量上限
     * @return 按相关度排序的匹配标签列表
     */
    fun searchLocal(
        query: String,
        localeKey: TagLocaleKey,
        limit: Int = 30,
    ): List<Tag> {
        val normalizedQuery = query.trim().lowercase(Locale.ROOT)
        if (normalizedQuery.isEmpty() || entries.isEmpty() || limit <= 0) return emptyList()

        val scored = ArrayList<ScoredEntry>()
        for (entry in entries.values) {
            val lowerId = entry.id.lowercase(Locale.ROOT)
            val lowerPrimary = entry.localizedName(localeKey).lowercase(Locale.ROOT)
            val score =
                when {
                    lowerId == normalizedQuery || lowerPrimary == normalizedQuery -> 0
                    lowerId.startsWith(normalizedQuery) -> 1
                    lowerPrimary.isNotEmpty() && lowerPrimary.startsWith(normalizedQuery) -> 2
                    matchesOtherLocalePrefix(entry, localeKey, normalizedQuery) -> 3
                    lowerPrimary.contains(normalizedQuery) -> 4
                    lowerId.contains(normalizedQuery) -> 5
                    matchesOtherLocaleContains(entry, localeKey, normalizedQuery) -> 6
                    else -> -1
                }
            if (score >= 0) {
                scored.add(ScoredEntry(entry, score))
            }
        }

        scored.sortWith(compareBy<ScoredEntry> { it.score }.thenBy { it.entry.id })
        return scored.take(limit).map { it.entry.toTag() }
    }

    private fun matchesOtherLocalePrefix(
        entry: TagDictionaryEntry,
        primaryLocale: TagLocaleKey,
        normalizedQuery: String,
    ): Boolean =
        (primaryLocale != TagLocaleKey.ZH_CN && startsWithIgnoreCase(entry.zhCn, normalizedQuery)) ||
            (primaryLocale != TagLocaleKey.ZH_TW && startsWithIgnoreCase(entry.zhTw, normalizedQuery)) ||
            (primaryLocale != TagLocaleKey.JA && startsWithIgnoreCase(entry.ja, normalizedQuery)) ||
            (primaryLocale != TagLocaleKey.EN && startsWithIgnoreCase(entry.en, normalizedQuery))

    private fun matchesOtherLocaleContains(
        entry: TagDictionaryEntry,
        primaryLocale: TagLocaleKey,
        normalizedQuery: String,
    ): Boolean =
        (primaryLocale != TagLocaleKey.ZH_CN && containsIgnoreCase(entry.zhCn, normalizedQuery)) ||
            (primaryLocale != TagLocaleKey.ZH_TW && containsIgnoreCase(entry.zhTw, normalizedQuery)) ||
            (primaryLocale != TagLocaleKey.JA && containsIgnoreCase(entry.ja, normalizedQuery)) ||
            (primaryLocale != TagLocaleKey.EN && containsIgnoreCase(entry.en, normalizedQuery))

    private fun startsWithIgnoreCase(value: String, normalizedQuery: String): Boolean =
        value.isNotEmpty() && value.lowercase(Locale.ROOT).startsWith(normalizedQuery)

    private fun containsIgnoreCase(value: String, normalizedQuery: String): Boolean =
        value.isNotEmpty() && value.lowercase(Locale.ROOT).contains(normalizedQuery)

    private data class ScoredEntry(val entry: TagDictionaryEntry, val score: Int)

    companion object {
        /** 空词典占位实例，用于在词库尚未就绪时安全回退。 */
        val EMPTY = TagDictionary(snapshot = null, entries = emptyMap())

        /**
         * 将紧凑词库 JSON 解析为不可变 [TagDictionary]。
         *
         * @param rawJson 词库 JSON 原文
         * @return 解析成功的词库对象；格式非法、缺少关键元信息或无条目时返回 `null`
         */
        fun parse(rawJson: String): TagDictionary? {
            return runCatching {
                    val root = JsonInstance.parseToJsonElement(rawJson).jsonObject
                    val tagsObject = root["tags"]?.jsonObject ?: return null
                    if (tagsObject.isEmpty()) return null
                    val snapshot = extractTagDictionarySnapshot(root, tagsObject) ?: return null
                    val parsedEntries = LinkedHashMap<String, TagDictionaryEntry>(tagsObject.size)
                    for ((id, element) in tagsObject) {
                        val tagObject = element as? JsonObject ?: continue
                        val names = tagObject["n"] as? JsonObject
                        val type = tagObject["y"]?.jsonPrimitive?.content ?: "general"
                        val sensitive = tagObject["s"]?.jsonPrimitive?.intOrNull == 1
                        parsedEntries[id] =
                            TagDictionaryEntry(
                                id = id,
                                type = type,
                                sensitive = sensitive,
                                zhCn = names?.get(TagLocaleKey.ZH_CN.jsonKey)?.jsonPrimitive?.content.orEmpty(),
                                zhTw = names?.get(TagLocaleKey.ZH_TW.jsonKey)?.jsonPrimitive?.content.orEmpty(),
                                ja = names?.get(TagLocaleKey.JA.jsonKey)?.jsonPrimitive?.content.orEmpty(),
                                en = names?.get(TagLocaleKey.EN.jsonKey)?.jsonPrimitive?.content.orEmpty(),
                            )
                    }
                    if (parsedEntries.isEmpty()) return null
                    TagDictionary(snapshot = snapshot, entries = parsedEntries)
                }
                .getOrNull()
        }
    }
}
