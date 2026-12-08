package me.rerere.awara.data.download

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import me.rerere.compose_setting.preference.mmkvPreference

/**
 * 下载命名模板与本地扫描规则的配置快照。
 *
 * @property downloadTemplate 当前生效的下载文件名模板（未含 `.mp4` 扩展名）
 * @property customScanRules 用户自定义的本地扫描规则列表（按匹配优先级排序）
 * @property includeSubfolders 本地导入扫描默认是否递归包含子文件夹
 */
data class DownloadNamingConfig(
    val downloadTemplate: String = DEFAULT_DOWNLOAD_NAME_TEMPLATE,
    val customScanRules: List<CustomScanRule> = emptyList(),
    val includeSubfolders: Boolean = false,
)

/**
 * 下载命名模板与本地扫描规则的 MMKV 持久化读写入口。
 *
 * 将编解码逻辑抽离为纯函数，便于 JVM 单元测试直接验证序列化与异常回退而不依赖 Android MMKV。
 */
object DownloadNamingPreferences {
    const val PREFERENCE_KEY_NAME_TEMPLATE = "setting.download_name_template"
    const val PREFERENCE_KEY_SCAN_RULES = "setting.download_scan_rules"
    const val PREFERENCE_KEY_SCAN_INCLUDE_SUBFOLDERS = "setting.download_scan_include_subfolders"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * 读取当前持久化的下载文件名模板，空白或非法值回退至官网默认模板。
     *
     * @return 校验合法的下载文件名模板（不含 `.mp4` 扩展名）
     */
    fun readDownloadTemplate(): String {
        val raw =
            mmkvPreference
                .getString(PREFERENCE_KEY_NAME_TEMPLATE, DEFAULT_DOWNLOAD_NAME_TEMPLATE)
                .orEmpty()
        return normalizeStoredDownloadTemplate(raw)
    }

    /**
     * 持久化已通过校验的下载文件名模板至 MMKV。
     *
     * @param template 待保存的下载文件名模板
     * @throws IllegalArgumentException 当模板校验不通过时抛出
     */
    fun saveDownloadTemplate(template: String) {
        val valid = validateDownloadNameTemplate(template) as? DownloadTemplateValidationResult.Valid
            ?: throw IllegalArgumentException("Invalid download name template")
        mmkvPreference.putString(PREFERENCE_KEY_NAME_TEMPLATE, valid.normalizedTemplate)
    }

    /** 重置下载文件名模板为官网默认值并写入 MMKV。 */
    fun resetDownloadTemplate() {
        mmkvPreference.putString(PREFERENCE_KEY_NAME_TEMPLATE, DEFAULT_DOWNLOAD_NAME_TEMPLATE)
    }

    /**
     * 读取当前持久化的自定义扫描规则列表，自动过滤空项与重复规则。
     *
     * @return 按优先级排序的去重自定义扫描规则列表
     */
    fun readCustomScanRules(): List<CustomScanRule> {
        val raw = mmkvPreference.getString(PREFERENCE_KEY_SCAN_RULES, "").orEmpty()
        return decodeCustomScanRules(raw)
    }

    /**
     * 持久化保存自定义扫描规则列表至 MMKV。
     *
     * @param rules 按匹配优先级排序的规则列表
     */
    fun saveCustomScanRules(rules: List<CustomScanRule>) {
        mmkvPreference.putString(PREFERENCE_KEY_SCAN_RULES, encodeCustomScanRules(rules))
    }

    /**
     * 读取上次扫描是否包含子文件夹的偏好设置。
     *
     * @return true 表示默认递归扫描嵌套子目录
     */
    fun readIncludeSubfolders(): Boolean =
        mmkvPreference.getBoolean(PREFERENCE_KEY_SCAN_INCLUDE_SUBFOLDERS, false)

    /**
     * 持久化是否包含子文件夹的偏好设置至 MMKV。
     *
     * @param includeSubfolders 是否递归扫描子目录
     */
    fun saveIncludeSubfolders(includeSubfolders: Boolean) {
        mmkvPreference.putBoolean(PREFERENCE_KEY_SCAN_INCLUDE_SUBFOLDERS, includeSubfolders)
    }

    /**
     * 读取完整命名与扫描配置快照。
     *
     * @return 汇总当前下载模板、自定义扫描规则与子目录开关的 [DownloadNamingConfig]
     */
    fun readConfig(): DownloadNamingConfig =
        DownloadNamingConfig(
            downloadTemplate = readDownloadTemplate(),
            customScanRules = readCustomScanRules(),
            includeSubfolders = readIncludeSubfolders(),
        )

    /** 校验存储中的模板字符串，异常或损坏时回退至默认官网模板。 */
    internal fun normalizeStoredDownloadTemplate(raw: String): String {
        val valid = validateDownloadNameTemplate(raw) as? DownloadTemplateValidationResult.Valid
        return valid?.normalizedTemplate ?: DEFAULT_DOWNLOAD_NAME_TEMPLATE
    }

    /** 将自定义扫描规则列表序列化为 JSON 字符串。 */
    internal fun encodeCustomScanRules(rules: List<CustomScanRule>): String =
        json.encodeToString(ListSerializer(CustomScanRule.serializer()), rules)

    /** 从 JSON 字符串反序列化自定义扫描规则列表，数据损坏时安全回退为空列表并自动去除重复项。 */
    internal fun decodeCustomScanRules(raw: String): List<CustomScanRule> {
        if (raw.isBlank()) return emptyList()
        val decoded =
            runCatching {
                    json.decodeFromString(ListSerializer(CustomScanRule.serializer()), raw)
                }
                .getOrElse { emptyList() }
        val seenKeys = HashSet<Pair<ScanRuleMode, String>>(decoded.size)
        return decoded.mapNotNull { rule ->
            val normalizedPattern = rule.pattern.trim()
            if (normalizedPattern.isEmpty()) return@mapNotNull null
            if (!seenKeys.add(canonicalCustomScanRuleKey(normalizedPattern, rule.mode))) {
                return@mapNotNull null
            }
            if (normalizedPattern == rule.pattern) rule else rule.copy(pattern = normalizedPattern)
        }
    }
}
