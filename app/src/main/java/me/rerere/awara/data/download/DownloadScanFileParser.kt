package me.rerere.awara.data.download

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException
import kotlinx.serialization.Serializable
import me.rerere.awara.data.entity.videoQualityRank

/** 本地扫描支持识别的视频文件扩展名集合（下载落盘仍固定生成 `.mp4`）。 */
val SUPPORTED_SCAN_VIDEO_EXTENSIONS = setOf(".mp4", ".mkv", ".webm")

// 系统重名消歧自动追加的序号后缀正则，例如 " (1)" 或 "(2)"
private val DISAMBIGUATION_SUFFIX_REGEX = Regex("\\s*\\(\\d+\\)$")
// 常见分辨率+帧率后缀（如 1080p60、2160p60fps），避免误判为 Iwara 视频 ID
private val RESOLUTION_FPS_TAG_REGEX = Regex("^\\d{3,4}p\\d{2,3}(fps)?$", RegexOption.IGNORE_CASE)
// 官网标准下载名尾部的 `[视频ID] [画质]` 结构
private val OFFICIAL_NAME_BODY_REGEX = Regex("""^(.+)\s+\[([^\[\]]+)\]\s*\[([^\[\]]+)\]$""")
// 官网画质标签中的纯数字或带 p 分辨率格式（如 360、540、720p、1080）
private val NUMERIC_QUALITY_TAG_REGEX = Regex("""^\d{2,5}p?$""", RegexOption.IGNORE_CASE)
// 进阶正则模式下的简写令牌（不干扰 `{6,32}` 等标准正则量词）
private val REGEX_SHORTHAND_TOKEN_REGEX = Regex("""\{(title|id|quality)\}""", RegexOption.IGNORE_CASE)
// 单次正则匹配允许的最大字符读取步数，防止极端嵌套量词触发 ReDoS 卡死扫描线程
private const val MAX_REGEX_MATCH_STEPS = 50_000

/**
 * 从本地视频文件名解析出的标题、视频资源 ID 与清晰度。
 *
 * @property title 从文件名提取的视频标题
 * @property resourceId Iwara 视频页面唯一标识
 * @property quality 规范化后的清晰度键值（如 `"source"`、`"540"`、`"360"`；未提供或无法识别时为空串，由本地分辨率推断）
 */
data class ParsedIwaraFileName(
    val title: String,
    val resourceId: String,
    val quality: String,
)

/** 自定义扫描规则的编写模式。 */
@Serializable
enum class ScanRuleMode {
    /** 免转义占位符模板模式，例如 `{*} - {title} [{id}]`。 */
    TEMPLATE,

    /** 进阶正则模式，支持 `{title}`/`{id}`/`{quality}` 简写令牌及标准 `(?<name>...)` 命名捕获组。 */
    REGEX,
}

/**
 * 用户持久化保存的自定义扫描规则。
 *
 * @property id 规则唯一标识（用于列表稳定 key 与编辑定位）
 * @property pattern 模板表达式或正则表达式原文
 * @property mode 规则语法模式
 */
@Serializable
data class CustomScanRule(
    val id: String,
    val pattern: String,
    val mode: ScanRuleMode,
)

/** 命中扫描解析的规则来源标识（用于实时测试区高亮反馈与调试）。 */
sealed interface MatchedScanRuleSource {
    data class Custom(val rule: CustomScanRule) : MatchedScanRuleSource

    data object DownloadTemplate : MatchedScanRuleSource

    data object OfficialDefault : MatchedScanRuleSource
}

/** 单次文件名匹配结果（包含解析值与命中的规则来源）。 */
data class ScanFileMatchResult(
    val parsed: ParsedIwaraFileName,
    val source: MatchedScanRuleSource,
)

/** 自定义扫描规则校验失败原因枚举。 */
enum class ScanRuleError {
    BLANK,
    UNMATCHED_BRACE,
    UNKNOWN_PLACEHOLDER,
    ADJACENT_PLACEHOLDERS,
    MISSING_TITLE_GROUP,
    MISSING_ID_GROUP,
    INVALID_REGEX,
}

/** 自定义扫描规则校验与编译结果。 */
sealed interface ScanRuleValidationResult {
    data class Valid(val compiled: CompiledScanRule) : ScanRuleValidationResult

    data class Invalid(
        val error: ScanRuleError,
        val detail: String = "",
    ) : ScanRuleValidationResult
}

/** 扫描规则预编译对象，封装编译后的 [Pattern] 与可用命名捕获组元数据。 */
class CompiledScanRule
internal constructor(
    internal val pattern: Pattern,
    private val hasQualityGroup: Boolean,
) {
    /**
     * 对已剥离扩展名与重名序号的文件名主干执行整串匹配，受 ReDoS 步数上限保护。
     *
     * @param stem 预处理后的文件名主干
     * @return 匹配且 ID 合法时返回 [ParsedIwaraFileName]，否则返回 null
     */
    fun matchStem(stem: String): ParsedIwaraFileName? {
        if (stem.isBlank()) return null
        val bounded = BoundedCharSequence(stem, MAX_REGEX_MATCH_STEPS)
        val matcher = pattern.matcher(bounded)
        val matched =
            try {
                matcher.matches()
            } catch (_: RegexMatchBudgetExceededException) {
                return null
            }
        if (!matched) return null

        val title = runCatching { matcher.group("title") }.getOrNull()?.trim().orEmpty()
        val resourceId = runCatching { matcher.group("id") }.getOrNull()?.trim().orEmpty()
        if (title.isEmpty() || !isValidIwaraResourceId(resourceId)) return null

        val quality =
            if (!hasQualityGroup) {
                ""
            } else {
                val rawQuality = runCatching { matcher.group("quality") }.getOrNull().orEmpty()
                if (rawQuality.isBlank()) "" else parseOfficialQualityTag(rawQuality).orEmpty()
            }
        return ParsedIwaraFileName(title = title, resourceId = resourceId, quality = quality)
    }
}

/**
 * 组合多条自定义规则、当前下载模板自动推导规则与官网默认规则的扫描解析引擎。
 *
 * 匹配优先级固定为：
 * 1. 用户自定义规则（按列表顺序）；
 * 2. 当前下载命名模板自动推导规则（与官网默认模板相同时自动跳过以免重复）；
 * 3. 官网默认格式规则（`Iwara - 标题 [视频ID] [画质]`）。
 */
class DownloadScanRuleEngine(
    downloadTemplate: String = DEFAULT_DOWNLOAD_NAME_TEMPLATE,
    customRules: List<CustomScanRule> = emptyList(),
) {
    private val compiledCustomRules: List<Pair<CustomScanRule, CompiledScanRule>> =
        customRules.mapNotNull { rule ->
            val valid =
                validateAndCompileScanRule(rule.pattern, rule.mode) as? ScanRuleValidationResult.Valid
            valid?.let { rule to it.compiled }
        }

    private val compiledDownloadTemplateRule: CompiledScanRule? =
        run {
            val normalized = downloadTemplate.trim()
            if (normalized.isEmpty() || normalized == DEFAULT_DOWNLOAD_NAME_TEMPLATE) {
                null
            } else {
                (compileDownloadTemplateScanRule(normalized) as? ScanRuleValidationResult.Valid)?.compiled
            }
        }

    /** 当前引擎是否启用了基于自定义下载模板自动推导的扫描规则。 */
    val hasAutoDownloadTemplateRule: Boolean
        get() = compiledDownloadTemplateRule != null

    /**
     * 对完整文件名按优先级执行匹配，并返回解析结果与命中的规则来源。
     *
     * @param fileName 原始文件名（含扩展名）
     * @return 命中时返回 [ScanFileMatchResult]，未命中或非支持视频扩展名返回 null
     */
    fun matchFileName(fileName: String): ScanFileMatchResult? {
        val stem = extractSupportedVideoStem(fileName) ?: return null
        for ((rule, compiled) in compiledCustomRules) {
            compiled.matchStem(stem)?.let { parsed ->
                return ScanFileMatchResult(parsed, MatchedScanRuleSource.Custom(rule))
            }
        }
        compiledDownloadTemplateRule?.matchStem(stem)?.let { parsed ->
            return ScanFileMatchResult(parsed, MatchedScanRuleSource.DownloadTemplate)
        }
        parseOfficialVideoStem(stem)?.let { parsed ->
            return ScanFileMatchResult(parsed, MatchedScanRuleSource.OfficialDefault)
        }
        return null
    }

    /** 仅返回解析出的 [ParsedIwaraFileName]，供扫描导入链路使用。 */
    fun parseFileName(fileName: String): ParsedIwaraFileName? = matchFileName(fileName)?.parsed
}

/**
 * 校验字符串是否为合法的 Iwara 视频资源 ID。
 *
 * 规则：长度在 6..32 之间，仅由 ASCII 字母与数字组成，至少包含一个字母（过滤相机纯数字文件名），
 * 且不等于兜底占位值 "unknown" 或常见分辨率帧率标签（如 1080p60fps）。
 *
 * @param candidate 待校验的候选 ID 字符串
 * @return 若符合 Iwara 视频 ID 特征则返回 true
 */
internal fun isValidIwaraResourceId(candidate: String): Boolean {
    if (candidate.length !in 6..32) return false
    if (candidate.equals("unknown", ignoreCase = true)) return false
    if (candidate.equals("source", ignoreCase = true)) return false
    if (!candidate.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }) return false
    if (candidate.none { it in 'A'..'Z' || it in 'a'..'z' }) return false
    if (RESOLUTION_FPS_TAG_REGEX.matches(candidate)) return false
    return true
}

/**
 * 生成自定义扫描规则用于判重的规范化键。
 *
 * 模板模式编译期对占位符大小写、花括号内空白与字面量连续空白不敏感，因此同步折叠为统一小写形式，
 * 避免语义完全等价的模板绕过去重；正则模式仅做首尾去空白。
 *
 * @param pattern 原始规则表达式
 * @param mode 规则语法模式
 * @return 用于等价判重的 `(mode, normalizedPattern)` 键
 */
internal fun canonicalCustomScanRuleKey(
    pattern: String,
    mode: ScanRuleMode,
): Pair<ScanRuleMode, String> {
    val trimmed = pattern.trim()
    val normalized =
        when (mode) {
            ScanRuleMode.REGEX -> trimmed
            ScanRuleMode.TEMPLATE ->
                trimmed
                    .replace(Regex("""\s+"""), " ")
                    .replace(Regex("""\{\s*([A-Za-z_*]+)\s*\}""")) { match ->
                        "{${match.groupValues[1].lowercase()}}"
                    }
        }
    return mode to normalized
}

/**
 * 校验并编译用户自定义的扫描规则（支持模板模式与进阶正则模式）。
 *
 * @param rawPattern 用户输入的模板或正则文本
 * @param mode 规则语法模式
 * @return 校验通过返回 [ScanRuleValidationResult.Valid]，失败返回具体错误码
 */
fun validateAndCompileScanRule(
    rawPattern: String,
    mode: ScanRuleMode,
): ScanRuleValidationResult =
    when (mode) {
        ScanRuleMode.TEMPLATE -> compileScanTemplateRule(rawPattern, sanitizeLiterals = false)
        ScanRuleMode.REGEX -> compileCustomRegexRule(rawPattern)
    }

/**
 * 从下载命名模板自动反推并编译本地扫描规则。
 *
 * 对模板静态字面段执行与下载命名一致的字符净化，确保模板中包含非法文件系统符号被替换为 `_` 后，
 * 自动推导规则仍能精确扫回已下载的视频文件。
 */
internal fun compileDownloadTemplateScanRule(downloadTemplate: String): ScanRuleValidationResult {
    val validation = validateDownloadNameTemplate(downloadTemplate)
    if (validation !is DownloadTemplateValidationResult.Valid) {
        return ScanRuleValidationResult.Invalid(ScanRuleError.INVALID_REGEX)
    }
    return compileScanTemplateRule(validation.normalizedTemplate, sanitizeLiterals = true)
}

/**
 * 解析官网标准 Iwara 下载文件名（格式：`Iwara - 视频标题 [视频ID] [画质].(mp4|mkv|webm)`，兼容末尾 ` (1)` 重名序号）。
 *
 * @param fileName 原始文件名
 * @return 解析成功返回 [ParsedIwaraFileName]，不符合规则则返回 null
 */
fun parseIwaraDownloadFileName(fileName: String): ParsedIwaraFileName? {
    val stem = extractSupportedVideoStem(fileName) ?: return null
    return parseOfficialVideoStem(stem)
}

/**
 * 校验文件扩展名是否属于受支持的视频封装格式，并剥离扩展名与系统重名序号（如 ` (1)`）。
 *
 * @param fileName 原始文件名（含扩展名）
 * @return 支持的封装格式且主干非空时返回剥离后的文件名主干，否则返回 null
 */
internal fun extractSupportedVideoStem(fileName: String): String? {
    val trimmed = fileName.trim()
    val matchedExt =
        SUPPORTED_SCAN_VIDEO_EXTENSIONS.firstOrNull { ext ->
            trimmed.length > ext.length && trimmed.endsWith(ext, ignoreCase = true)
        } ?: return null
    val rawStem = trimmed.substring(0, trimmed.length - matchedExt.length)
    val baseStem = rawStem.replace(DISAMBIGUATION_SUFFIX_REGEX, "").trim()
    return baseStem.ifEmpty { null }
}

private fun parseOfficialVideoStem(baseStem: String): ParsedIwaraFileName? {
    if (!baseStem.startsWith(IWARA_DOWNLOAD_FILE_PREFIX, ignoreCase = true)) return null
    val body = baseStem.substring(IWARA_DOWNLOAD_FILE_PREFIX.length).trim()
    val match = OFFICIAL_NAME_BODY_REGEX.matchEntire(body) ?: return null
    val title = match.groupValues[1].trim()
    val resourceId = match.groupValues[2].trim()
    val quality = parseOfficialQualityTag(match.groupValues[3]) ?: return null
    if (title.isEmpty() || !isValidIwaraResourceId(resourceId)) return null
    return ParsedIwaraFileName(title = title, resourceId = resourceId, quality = quality)
}

private fun parseOfficialQualityTag(rawQuality: String): String? {
    val trimmed = rawQuality.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.equals("source", ignoreCase = true)) return "source"
    if (trimmed.equals("unknown", ignoreCase = true)) return ""
    if (NUMERIC_QUALITY_TAG_REGEX.matches(trimmed)) {
        return trimmed.removeSuffix("p").removeSuffix("P")
    }
    return null
}

private enum class ScanTemplateToken(val key: String) {
    TITLE("title"),
    ID("id"),
    QUALITY("quality"),
    AUTHOR("author"),
    AUTHOR_ID("author_id"),
    DATE("date"),
    WILDCARD("*");

    companion object {
        private val BY_KEY = entries.associateBy { it.key }

        fun fromKey(key: String): ScanTemplateToken? = BY_KEY[key.lowercase()]
    }
}

private sealed interface ScanTemplateSegment {
    data class Literal(val text: String) : ScanTemplateSegment

    data class Token(val token: ScanTemplateToken) : ScanTemplateSegment
}

private fun compileScanTemplateRule(
    rawTemplate: String,
    sanitizeLiterals: Boolean,
): ScanRuleValidationResult {
    val trimmed = rawTemplate.trim()
    if (trimmed.isEmpty()) {
        return ScanRuleValidationResult.Invalid(ScanRuleError.BLANK)
    }

    val segments = mutableListOf<ScanTemplateSegment>()
    val literalBuffer = StringBuilder()
    var index = 0
    while (index < trimmed.length) {
        when (val ch = trimmed[index]) {
            '{' -> {
                val closeIdx = trimmed.indexOf('}', startIndex = index + 1)
                if (closeIdx < 0) {
                    return ScanRuleValidationResult.Invalid(ScanRuleError.UNMATCHED_BRACE)
                }
                val inner = trimmed.substring(index + 1, closeIdx)
                if (inner.contains('{') || inner.isBlank()) {
                    return ScanRuleValidationResult.Invalid(ScanRuleError.UNMATCHED_BRACE)
                }
                val token =
                    ScanTemplateToken.fromKey(inner.trim())
                        ?: return ScanRuleValidationResult.Invalid(
                            error = ScanRuleError.UNKNOWN_PLACEHOLDER,
                            detail = "{$inner}",
                        )
                if (literalBuffer.isNotEmpty()) {
                    segments += ScanTemplateSegment.Literal(literalBuffer.toString())
                    literalBuffer.clear()
                }
                segments += ScanTemplateSegment.Token(token)
                index = closeIdx + 1
            }
            '}' -> {
                return ScanRuleValidationResult.Invalid(ScanRuleError.UNMATCHED_BRACE)
            }
            else -> {
                literalBuffer.append(ch)
                index++
            }
        }
    }
    if (literalBuffer.isNotEmpty()) {
        segments += ScanTemplateSegment.Literal(literalBuffer.toString())
    }

    val tokens = segments.filterIsInstance<ScanTemplateSegment.Token>().map { it.token }
    if (ScanTemplateToken.TITLE !in tokens) {
        return ScanRuleValidationResult.Invalid(ScanRuleError.MISSING_TITLE_GROUP)
    }
    if (ScanTemplateToken.ID !in tokens) {
        return ScanRuleValidationResult.Invalid(ScanRuleError.MISSING_ID_GROUP)
    }
    for (i in 0 until segments.size - 1) {
        if (segments[i] is ScanTemplateSegment.Token && segments[i + 1] is ScanTemplateSegment.Token) {
            return ScanRuleValidationResult.Invalid(ScanRuleError.ADJACENT_PLACEHOLDERS)
        }
    }

    var emittedTitle = false
    var emittedId = false
    var emittedQuality = false
    val regexBuilder = StringBuilder("^")
    segments.forEachIndexed { idx, segment ->
        when (segment) {
            is ScanTemplateSegment.Literal -> {
                val literal =
                    if (sanitizeLiterals) sanitizeScanTemplateLiteral(segment.text) else segment.text
                regexBuilder.append(escapeTemplateLiteralToRegex(literal))
            }
            is ScanTemplateSegment.Token -> {
                when (segment.token) {
                    ScanTemplateToken.TITLE -> {
                        if (!emittedTitle) {
                            regexBuilder.append("(?<title>.+)")
                            emittedTitle = true
                        } else {
                            regexBuilder.append(".+?")
                        }
                    }
                    ScanTemplateToken.ID -> {
                        if (!emittedId) {
                            regexBuilder.append("(?<id>[A-Za-z0-9]{6,32})")
                            emittedId = true
                        } else {
                            regexBuilder.append("[A-Za-z0-9]{6,32}")
                        }
                    }
                    ScanTemplateToken.QUALITY -> {
                        val prevLiteral = (segments.getOrNull(idx - 1) as? ScanTemplateSegment.Literal)?.text.orEmpty()
                        val nextLiteral = (segments.getOrNull(idx + 1) as? ScanTemplateSegment.Literal)?.text.orEmpty()
                        val qualityExpr =
                            if (prevLiteral.endsWith("[") && nextLiteral.startsWith("]")) {
                                """[^\[\]]+?"""
                            } else {
                                """[^\[\]\s]+?"""
                            }
                        if (!emittedQuality) {
                            regexBuilder.append("(?<quality>").append(qualityExpr).append(")")
                            emittedQuality = true
                        } else {
                            regexBuilder.append(qualityExpr)
                        }
                    }
                    ScanTemplateToken.DATE -> regexBuilder.append("""\d{4}-\d{2}-\d{2}""")
                    ScanTemplateToken.AUTHOR,
                    ScanTemplateToken.AUTHOR_ID,
                    ScanTemplateToken.WILDCARD -> regexBuilder.append(".+?")
                }
            }
        }
    }
    regexBuilder.append("$")

    return try {
        val compiled = Pattern.compile(regexBuilder.toString(), Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
        ScanRuleValidationResult.Valid(
            CompiledScanRule(
                pattern = compiled,
                hasQualityGroup = emittedQuality,
            )
        )
    } catch (e: PatternSyntaxException) {
        ScanRuleValidationResult.Invalid(ScanRuleError.INVALID_REGEX, e.description.orEmpty())
    }
}

private fun compileCustomRegexRule(rawRegex: String): ScanRuleValidationResult {
    val trimmed = rawRegex.trim()
    if (trimmed.isEmpty()) {
        return ScanRuleValidationResult.Invalid(ScanRuleError.BLANK)
    }
    val expanded =
        REGEX_SHORTHAND_TOKEN_REGEX.replace(trimmed) { match ->
            when (match.groupValues[1].lowercase()) {
                "title" -> "(?<title>.+)"
                "id" -> "(?<id>[A-Za-z0-9]{6,32})"
                "quality" -> """(?<quality>[^\[\]\s]+)"""
                else -> match.value
            }
        }
    val groupNames = extractNamedGroupNames(expanded)
    if ("title" !in groupNames) {
        return ScanRuleValidationResult.Invalid(ScanRuleError.MISSING_TITLE_GROUP)
    }
    if ("id" !in groupNames) {
        return ScanRuleValidationResult.Invalid(ScanRuleError.MISSING_ID_GROUP)
    }
    return try {
        val compiled = Pattern.compile(expanded, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
        ScanRuleValidationResult.Valid(
            CompiledScanRule(
                pattern = compiled,
                hasQualityGroup = "quality" in groupNames,
            )
        )
    } catch (e: PatternSyntaxException) {
        ScanRuleValidationResult.Invalid(ScanRuleError.INVALID_REGEX, e.description.orEmpty())
    }
}

/** 解析 Java 正则中的命名捕获组名（跳过转义字符与字符类 `[...]`，不误判后行断言 `(?<=` / `(?<!`）。 */
private fun extractNamedGroupNames(pattern: String): Set<String> {
    val names = mutableSetOf<String>()
    var i = 0
    var inCharClass = false
    while (i < pattern.length) {
        val ch = pattern[i]
        if (ch == '\\') {
            i += 2
            continue
        }
        if (inCharClass) {
            if (ch == ']') inCharClass = false
            i++
            continue
        }
        if (ch == '[') {
            inCharClass = true
            i++
            continue
        }
        if (ch == '(' && i + 3 < pattern.length && pattern[i + 1] == '?' && pattern[i + 2] == '<') {
            val nameStart = i + 3
            val first = pattern[nameStart]
            if (first in 'A'..'Z' || first in 'a'..'z') {
                var end = nameStart + 1
                while (end < pattern.length && (pattern[end] in 'A'..'Z' || pattern[end] in 'a'..'z' || pattern[end] in '0'..'9')) {
                    end++
                }
                if (end < pattern.length && pattern[end] == '>') {
                    names += pattern.substring(nameStart, end)
                    i = end + 1
                    continue
                }
            }
        }
        i++
    }
    return names
}

private fun escapeTemplateLiteralToRegex(literal: String): String {
    val sb = StringBuilder()
    val chunk = StringBuilder()
    var lastWasSpace = false
    for (ch in literal) {
        if (ch.isWhitespace()) {
            if (chunk.isNotEmpty()) {
                sb.append(Pattern.quote(chunk.toString()))
                chunk.clear()
            }
            if (!lastWasSpace) {
                sb.append("\\s+")
                lastWasSpace = true
            }
        } else {
            chunk.append(ch)
            lastWasSpace = false
        }
    }
    if (chunk.isNotEmpty()) {
        sb.append(Pattern.quote(chunk.toString()))
    }
    return sb.toString()
}

private val TEMPLATE_LITERAL_INVALID_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

private fun sanitizeScanTemplateLiteral(raw: String): String {
    val sb = StringBuilder(raw.length)
    var lastWasWhitespace = false
    for (ch in raw) {
        val code = ch.code
        if (code in 0..0x1F || code == 0x7F) continue
        when {
            ch.isWhitespace() -> {
                if (!lastWasWhitespace) {
                    sb.append(' ')
                    lastWasWhitespace = true
                }
            }
            ch in TEMPLATE_LITERAL_INVALID_CHARS -> {
                sb.append('_')
                lastWasWhitespace = false
            }
            else -> {
                sb.append(ch)
                lastWasWhitespace = false
            }
        }
    }
    return sb.toString().replace(Regex("\\.{2,}"), "_")
}

private class RegexMatchBudgetExceededException : RuntimeException()

private class StepCounter(val limit: Int) {
    var steps: Int = 0
}

/** 带字符读取步数上限的 CharSequence 包装，防止恶意或误写的高回溯正则阻塞线程。 */
private class BoundedCharSequence(
    private val delegate: CharSequence,
    private val counter: StepCounter,
) : CharSequence {
    constructor(delegate: CharSequence, maxSteps: Int) : this(delegate, StepCounter(maxSteps))

    override val length: Int
        get() = delegate.length

    override fun get(index: Int): Char {
        if (++counter.steps > counter.limit) {
            throw RegexMatchBudgetExceededException()
        }
        return delegate[index]
    }

    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
        BoundedCharSequence(delegate.subSequence(startIndex, endIndex), counter)

    override fun toString(): String = delegate.toString()
}

/**
 * 根据本地视频像素宽高（及可选的在线原始宽高）推断 Iwara 清晰度标识。
 *
 * Iwara 转码档位仅包含 360p 与 540p，任何短边大于 540 或达到原始上传尺寸的视频均为原画 `source`。
 *
 * @param width 本地视频像素宽度
 * @param height 本地视频像素高度
 * @param originalWidth 在线接口返回的原视频像素宽度（可选）
 * @param originalHeight 在线接口返回的原视频像素高度（可选）
 * @return 清晰度键值（如 `"source"`、`"540"`、`"360"` 或空字符串）
 */
fun inferIwaraVideoQuality(
    width: Int,
    height: Int,
    originalWidth: Int? = null,
    originalHeight: Int? = null,
): String {
    if (width <= 0 || height <= 0) return ""
    val localShortSide = minOf(width, height)
    if (
        originalWidth != null &&
            originalHeight != null &&
            originalWidth > 0 &&
            originalHeight > 0 &&
            localShortSide >= minOf(originalWidth, originalHeight)
    ) {
        return "source"
    }
    return when {
        localShortSide > 540 -> "source"
        localShortSide in 480..540 -> "540"
        localShortSide in 240..360 -> "360"
        else -> localShortSide.toString()
    }
}

/**
 * 筛选目录中符合扫描规则且非空的候选文件，按 `resourceId` 择优去重。
 *
 * 同一视频 ID 优先选择画质更高者；画质相同则取文件体积更大者。
 *
 * @param files 目录列举出的原始文件列表
 * @param ruleEngine 扫描规则解析引擎（默认采用官网默认规则）
 * @return 按发现顺序排列的 `resourceId -> (解析名, 最佳候选文件)` 映射
 */
internal fun selectBestScannedCandidates(
    files: List<ScannedFileCandidate>,
    ruleEngine: DownloadScanRuleEngine = DownloadScanRuleEngine(),
): Map<String, Pair<ParsedIwaraFileName, ScannedFileCandidate>> {
    val bestByResourceId = LinkedHashMap<String, Pair<ParsedIwaraFileName, ScannedFileCandidate>>()
    for (candidate in files) {
        if (candidate.sizeBytes <= 0L) continue
        val parsed = ruleEngine.parseFileName(candidate.displayName) ?: continue
        val previous = bestByResourceId[parsed.resourceId]
        if (previous == null || isBetterScannedCandidate(parsed, candidate, previous)) {
            bestByResourceId[parsed.resourceId] = parsed to candidate
        }
    }
    return bestByResourceId
}

private fun isBetterScannedCandidate(
    parsed: ParsedIwaraFileName,
    candidate: ScannedFileCandidate,
    previous: Pair<ParsedIwaraFileName, ScannedFileCandidate>,
): Boolean {
    val candidateRank = videoQualityRank(parsed.quality)
    val previousRank = videoQualityRank(previous.first.quality)
    if (candidateRank != previousRank) return candidateRank > previousRank
    return candidate.sizeBytes > previous.second.sizeBytes
}
