package me.rerere.awara.data.download

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import me.rerere.awara.data.entity.Video

internal const val IWARA_DOWNLOAD_FILE_PREFIX = "Iwara - "

/** 默认下载文件名模板（与官网标准下载格式完全一致）。 */
const val DEFAULT_DOWNLOAD_NAME_TEMPLATE = "Iwara - {title} [{id}] [{quality}]"

// 视频标题最大字符数与 UTF-8 字节数上限（保留单文件名 255 字节安全余量）
private const val MAX_TITLE_CHARS = 60
private const val MAX_TITLE_UTF8_BYTES = 120
private const val MAX_AUTHOR_CHARS = 32
private const val MAX_AUTHOR_UTF8_BYTES = 60
private const val MAX_AUTHOR_ID_CHARS = 32
private const val MAX_RESOURCE_ID_CHARS = 32
private const val MAX_QUALITY_CHARS = 16
// 文件名主干（不含 .mp4）的 UTF-8 字节总上限，为扩展名与系统重名序号 "(99)" 预留余量
private const val MAX_FILENAME_STEM_UTF8_BYTES = 232
private const val MIN_TRUNCATED_SEGMENT_BYTES = 12
private val INVALID_FILENAME_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
private val ISO_DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE

/** 下载命名模板支持的花括号占位符枚举。 */
enum class DownloadNamePlaceholder(val key: String) {
    TITLE("title"),
    ID("id"),
    QUALITY("quality"),
    AUTHOR("author"),
    AUTHOR_ID("author_id"),
    DATE("date");

    /** 模板中书写的完整占位符文本，例如 `{title}`。 */
    val token: String
        get() = "{$key}"

    companion object {
        private val BY_KEY = entries.associateBy { it.key }

        /** 根据小写键名解析占位符，未知键返回 null。 */
        fun fromKey(key: String): DownloadNamePlaceholder? = BY_KEY[key.lowercase()]
    }
}

/** 下载命名模板的语法分段（字面文本或变量占位符）。 */
sealed interface DownloadTemplateSegment {
    data class Literal(val text: String) : DownloadTemplateSegment

    data class Placeholder(val placeholder: DownloadNamePlaceholder) : DownloadTemplateSegment
}

/** 下载命名模板校验失败原因枚举。 */
enum class DownloadTemplateError {
    BLANK,
    FORBIDDEN_PATH_SEPARATOR,
    CONTROL_CHARACTER,
    UNMATCHED_BRACE,
    UNKNOWN_PLACEHOLDER,
    MISSING_TITLE,
    MISSING_ID,
    ADJACENT_PLACEHOLDERS,
}

/** 下载命名模板校验结果。 */
sealed interface DownloadTemplateValidationResult {
    data class Valid(
        val normalizedTemplate: String,
        val segments: List<DownloadTemplateSegment>,
    ) : DownloadTemplateValidationResult

    data class Invalid(
        val error: DownloadTemplateError,
        val detail: String = "",
    ) : DownloadTemplateValidationResult
}

/**
 * 构建下载文件名所需的视频元数据输入。
 *
 * @property title 视频标题
 * @property resourceId 视频页面唯一标识
 * @property quality 下载清晰度标识（如 `"source"`、`"540"`、`"360"`）
 * @property authorName 作者显示名称
 * @property authorId 作者 ID/用户名
 * @property publishedAtEpochSeconds 视频发布时间戳（秒），`<= 0` 时回退至 [fallbackDate]
 * @property fallbackDate 缺失发布时间时的回退日期（默认当天）
 * @property zoneId 日期格式化时区（默认 UTC 以确保跨端确定性）
 */
data class DownloadFileNameInput(
    val title: String,
    val resourceId: String,
    val quality: String,
    val authorName: String = "",
    val authorId: String = "",
    val publishedAtEpochSeconds: Long = 0L,
    val fallbackDate: LocalDate = LocalDate.now(ZoneOffset.UTC),
    val zoneId: ZoneId = ZoneOffset.UTC,
)

/**
 * 校验并解析下载命名模板。
 *
 * 强校验规则：
 * - 模板不能为空，禁止包含路径分隔符（`/`、`\`）和控制字符；
 * - 所有花括号必须成对匹配，且仅允许 [DownloadNamePlaceholder] 定义的占位符；
 * - 必须同时包含 `{title}` 与 `{id}`；
 * - 任意两个占位符之间必须至少存在一个字面分隔字符，保证模板可稳定反推为本地扫描正则。
 *
 * @param rawTemplate 用户输入的模板原文
 * @return 校验通过返回 [DownloadTemplateValidationResult.Valid]，失败返回具体错误码
 */
fun validateDownloadNameTemplate(rawTemplate: String): DownloadTemplateValidationResult {
    val trimmed = rawTemplate.trim()
    if (trimmed.isEmpty()) {
        return DownloadTemplateValidationResult.Invalid(DownloadTemplateError.BLANK)
    }
    if (trimmed.contains('/') || trimmed.contains('\\')) {
        return DownloadTemplateValidationResult.Invalid(
            DownloadTemplateError.FORBIDDEN_PATH_SEPARATOR
        )
    }
    if (trimmed.any { it.code in 0..0x1F || it.code == 0x7F }) {
        return DownloadTemplateValidationResult.Invalid(DownloadTemplateError.CONTROL_CHARACTER)
    }

    val segments = mutableListOf<DownloadTemplateSegment>()
    val literalBuffer = StringBuilder()
    var index = 0
    while (index < trimmed.length) {
        when (val ch = trimmed[index]) {
            '{' -> {
                val closeIdx = trimmed.indexOf('}', startIndex = index + 1)
                if (closeIdx < 0) {
                    return DownloadTemplateValidationResult.Invalid(
                        DownloadTemplateError.UNMATCHED_BRACE
                    )
                }
                val inner = trimmed.substring(index + 1, closeIdx)
                if (inner.contains('{') || inner.isBlank()) {
                    return DownloadTemplateValidationResult.Invalid(
                        DownloadTemplateError.UNMATCHED_BRACE
                    )
                }
                val placeholder =
                    DownloadNamePlaceholder.fromKey(inner.trim())
                        ?: return DownloadTemplateValidationResult.Invalid(
                            error = DownloadTemplateError.UNKNOWN_PLACEHOLDER,
                            detail = "{$inner}",
                        )
                if (literalBuffer.isNotEmpty()) {
                    segments += DownloadTemplateSegment.Literal(literalBuffer.toString())
                    literalBuffer.clear()
                }
                segments += DownloadTemplateSegment.Placeholder(placeholder)
                index = closeIdx + 1
            }
            '}' -> {
                return DownloadTemplateValidationResult.Invalid(
                    DownloadTemplateError.UNMATCHED_BRACE
                )
            }
            else -> {
                literalBuffer.append(ch)
                index++
            }
        }
    }
    if (literalBuffer.isNotEmpty()) {
        segments += DownloadTemplateSegment.Literal(literalBuffer.toString())
    }

    val placeholders =
        segments.filterIsInstance<DownloadTemplateSegment.Placeholder>().map { it.placeholder }
    if (DownloadNamePlaceholder.TITLE !in placeholders) {
        return DownloadTemplateValidationResult.Invalid(DownloadTemplateError.MISSING_TITLE)
    }
    if (DownloadNamePlaceholder.ID !in placeholders) {
        return DownloadTemplateValidationResult.Invalid(DownloadTemplateError.MISSING_ID)
    }
    for (i in 0 until segments.size - 1) {
        if (
            segments[i] is DownloadTemplateSegment.Placeholder &&
                segments[i + 1] is DownloadTemplateSegment.Placeholder
        ) {
            return DownloadTemplateValidationResult.Invalid(
                DownloadTemplateError.ADJACENT_PLACEHOLDERS
            )
        }
    }
    return DownloadTemplateValidationResult.Valid(
        normalizedTemplate = trimmed,
        segments = segments,
    )
}

/**
 * 将清晰度标识规范化为文件名中的画质标签。
 *
 * 原画统一输出为 `"Source"`，数字清晰度去除可选的 `p`/`P` 后缀（如 `"360p"` -> `"360"`），
 * 空白或非法输入回退为 `"unknown"`。
 *
 * @param quality 原始清晰度标识（如 `"source"`、`"360"`、`"540p"`）
 * @return 适合拼入文件名的安全画质标签
 */
fun formatDownloadQualityTag(quality: String): String {
    val trimmed = quality.trim()
    if (trimmed.isEmpty()) return "unknown"
    if (trimmed.equals("source", ignoreCase = true)) return "Source"
    val numericPart = trimmed.removeSuffix("p").removeSuffix("P")
    if (numericPart.isNotEmpty() && numericPart.all { it in '0'..'9' }) {
        return numericPart.take(MAX_QUALITY_CHARS)
    }
    return sanitizeFileNamePart(
        raw = trimmed.replace("[", "_").replace("]", "_"),
        maxChars = MAX_QUALITY_CHARS,
        maxUtf8Bytes = MAX_QUALITY_CHARS,
        fallback = "unknown",
    )
}

/**
 * 按指定命名模板（默认采用官网格式 `Iwara - {title} [{id}] [{quality}]`）构建确定性下载文件名。
 *
 * 若传入模板未通过校验，自动回退至 [DEFAULT_DOWNLOAD_NAME_TEMPLATE]；文件名主干超长时优先截断
 * `{title}` 与 `{author}`，确保 `{id}` 永远完整不被截断。
 *
 * @param input 视频元数据输入
 * @param template 下载命名模板（不含 `.mp4` 扩展名）
 * @return 净化且确定性的 `.mp4` 文件名
 */
fun buildDownloadFileName(
    input: DownloadFileNameInput,
    template: String = DEFAULT_DOWNLOAD_NAME_TEMPLATE,
): String {
    val validTemplate =
        (validateDownloadNameTemplate(template) as? DownloadTemplateValidationResult.Valid)
            ?: (validateDownloadNameTemplate(DEFAULT_DOWNLOAD_NAME_TEMPLATE)
                as DownloadTemplateValidationResult.Valid)

    val safeId =
        sanitizeFileNamePart(
            raw = input.resourceId.replace("[", "_").replace("]", "_"),
            maxChars = MAX_RESOURCE_ID_CHARS,
            maxUtf8Bytes = MAX_RESOURCE_ID_CHARS,
            fallback = "unknown",
        )
    val safeQuality = formatDownloadQualityTag(input.quality)
    val safeAuthorId =
        sanitizeFileNamePart(
            raw = input.authorId.replace("[", "_").replace("]", "_"),
            maxChars = MAX_AUTHOR_ID_CHARS,
            maxUtf8Bytes = MAX_AUTHOR_ID_CHARS,
            fallback = "unknown",
        )
    val safeDate = formatDownloadDateTag(input.publishedAtEpochSeconds, input.fallbackDate, input.zoneId)

    val sanitizedLiterals =
        validTemplate.segments.map { segment ->
            when (segment) {
                is DownloadTemplateSegment.Literal -> sanitizeTemplateLiteral(segment.text)
                is DownloadTemplateSegment.Placeholder -> ""
            }
        }

    var titleByteBudget = MAX_TITLE_UTF8_BYTES
    var authorByteBudget = MAX_AUTHOR_UTF8_BYTES

    val fixedBytes =
        validTemplate.segments.withIndex().sumOf { (idx, segment) ->
            when (segment) {
                is DownloadTemplateSegment.Literal -> sanitizedLiterals[idx].utf8ByteCount()
                is DownloadTemplateSegment.Placeholder ->
                    when (segment.placeholder) {
                        DownloadNamePlaceholder.TITLE,
                        DownloadNamePlaceholder.AUTHOR -> 0
                        DownloadNamePlaceholder.ID -> safeId.utf8ByteCount()
                        DownloadNamePlaceholder.QUALITY -> safeQuality.utf8ByteCount()
                        DownloadNamePlaceholder.AUTHOR_ID -> safeAuthorId.utf8ByteCount()
                        DownloadNamePlaceholder.DATE -> safeDate.utf8ByteCount()
                    }
            }
        }
    val titleCount =
        validTemplate.segments.count {
            it is DownloadTemplateSegment.Placeholder && it.placeholder == DownloadNamePlaceholder.TITLE
        }
    val authorCount =
        validTemplate.segments.count {
            it is DownloadTemplateSegment.Placeholder && it.placeholder == DownloadNamePlaceholder.AUTHOR
        }

    val initialTitle =
        sanitizeFileNamePart(
            raw = input.title,
            maxChars = MAX_TITLE_CHARS,
            maxUtf8Bytes = titleByteBudget,
            fallback = "video",
        )
    val rawAuthor = input.authorName.ifBlank { input.authorId }
    val initialAuthor =
        sanitizeFileNamePart(
            raw = rawAuthor,
            maxChars = MAX_AUTHOR_CHARS,
            maxUtf8Bytes = authorByteBudget,
            fallback = "unknown",
        )
    val totalBytes =
        fixedBytes +
            titleCount * initialTitle.utf8ByteCount() +
            authorCount * initialAuthor.utf8ByteCount()

    val (safeTitle, safeAuthor) =
        if (totalBytes <= MAX_FILENAME_STEM_UTF8_BYTES) {
            initialTitle to initialAuthor
        } else {
            val available = (MAX_FILENAME_STEM_UTF8_BYTES - fixedBytes).coerceAtLeast(0)
            // 超限时优先压缩标题与作者，保证视频 ID 永远不被截断
            val totalDynamicSlots = (titleCount * 2 + authorCount).coerceAtLeast(1)
            val perUnit = (available / totalDynamicSlots).coerceAtLeast(MIN_TRUNCATED_SEGMENT_BYTES)
            titleByteBudget = minOf(MAX_TITLE_UTF8_BYTES, perUnit * 2)
            authorByteBudget = minOf(MAX_AUTHOR_UTF8_BYTES, perUnit)
            val shrunkTitle =
                sanitizeFileNamePart(
                    raw = input.title,
                    maxChars = MAX_TITLE_CHARS,
                    maxUtf8Bytes = titleByteBudget,
                    fallback = "video",
                )
            val shrunkAuthor =
                sanitizeFileNamePart(
                    raw = rawAuthor,
                    maxChars = MAX_AUTHOR_CHARS,
                    maxUtf8Bytes = authorByteBudget,
                    fallback = "unknown",
                )
            shrunkTitle to shrunkAuthor
        }

    val stem =
        buildString {
                validTemplate.segments.forEachIndexed { idx, segment ->
                    when (segment) {
                        is DownloadTemplateSegment.Literal -> append(sanitizedLiterals[idx])
                        is DownloadTemplateSegment.Placeholder ->
                            when (segment.placeholder) {
                                DownloadNamePlaceholder.TITLE -> append(safeTitle)
                                DownloadNamePlaceholder.ID -> append(safeId)
                                DownloadNamePlaceholder.QUALITY -> append(safeQuality)
                                DownloadNamePlaceholder.AUTHOR -> append(safeAuthor)
                                DownloadNamePlaceholder.AUTHOR_ID -> append(safeAuthorId)
                                DownloadNamePlaceholder.DATE -> append(safeDate)
                            }
                    }
                }
            }
            .replace(Regex("\\.{2,}"), "_")
            .trim(' ', '.')
            .ifEmpty { "${IWARA_DOWNLOAD_FILE_PREFIX}${safeTitle} [${safeId}] [${safeQuality}]" }

    return "$stem.mp4"
}

/** 作者在文件名和下载记录里用的标识：优先用户名，没有时用 id。 */
internal val Video.downloadAuthorId: String
    get() = user?.username ?: user?.id.orEmpty()

/**
 * 视频下载成 [quality] 画质后的文件名，和真正保存时一致。
 *
 * @param template 下载命名模板
 */
internal fun Video.downloadFileName(quality: String, template: String): String =
    buildDownloadFileName(
        title = title,
        resourceId = id,
        quality = quality,
        authorName = user?.name.orEmpty(),
        authorId = downloadAuthorId,
        publishedAtEpochSeconds = createdAt.epochSecond,
        template = template,
    )

/**
 * 便捷重载：构建默认官网格式或指定模板的下载文件名。
 *
 * @param title 视频标题原始字符串
 * @param resourceId 视频页面唯一标识（如 `ox1pVQB5CC2Vxw`）
 * @param quality 下载清晰度标识（如 `"source"`、`"540"`、`"360"`）
 * @return 净化且确定性的下载文件名，例如 `Iwara - 标题 [ox1pVQB5CC2Vxw] [Source].mp4`
 */
fun buildDownloadFileName(
    title: String,
    resourceId: String,
    quality: String,
    authorName: String = "",
    authorId: String = "",
    publishedAtEpochSeconds: Long = 0L,
    template: String = DEFAULT_DOWNLOAD_NAME_TEMPLATE,
): String =
    buildDownloadFileName(
        input =
            DownloadFileNameInput(
                title = title,
                resourceId = resourceId,
                quality = quality,
                authorName = authorName,
                authorId = authorId,
                publishedAtEpochSeconds = publishedAtEpochSeconds,
            ),
        template = template,
    )

/**
 * 校验给定的路径或 URI 是否属于受限的 Android 系统目录（如 Android/data 或 Android/obb）。
 *
 * 防止用户通过自定义目录或路径穿越将下载文件保存至系统严格限制的私有目录中。
 *
 * @param raw 待检测的原始路径或 URI 字符串
 * @return 若匹配受限目录返回 true，否则返回 false
 */
internal fun isRestrictedAndroidPath(raw: String): Boolean {
    if (raw.isBlank()) return false
    val decoded =
        raw.replace("%3A", ":", ignoreCase = true)
            .replace("%2F", "/", ignoreCase = true)
            .replace('\\', '/')
    val segments = decoded.split('/', ':').filter { it.isNotEmpty() }
    for (i in 0 until segments.size - 1) {
        if (
            segments[i].equals("android", ignoreCase = true) &&
                (segments[i + 1].equals("data", ignoreCase = true) ||
                    segments[i + 1].equals("obb", ignoreCase = true))
        ) {
            return true
        }
    }
    return false
}

private fun formatDownloadDateTag(
    publishedAtEpochSeconds: Long,
    fallbackDate: LocalDate,
    zoneId: ZoneId,
): String {
    val date =
        if (publishedAtEpochSeconds > 0L) {
            runCatching { Instant.ofEpochSecond(publishedAtEpochSeconds).atZone(zoneId).toLocalDate() }
                .getOrDefault(fallbackDate)
        } else {
            fallbackDate
        }
    return ISO_DATE_FORMATTER.format(date)
}

/** 净化模板中的静态字面片段，移除非法文件系统符号但保留合理的空格与分隔符。 */
private fun sanitizeTemplateLiteral(raw: String): String {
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
            ch in INVALID_FILENAME_CHARS -> {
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

private fun String.utf8ByteCount(): Int = toByteArray(Charsets.UTF_8).size

/**
 * 净化文件名片段（标题、作者或资源 ID），去除控制字符、非法符号并处理路径穿越序列。
 */
private fun sanitizeFileNamePart(
    raw: String,
    maxChars: Int,
    maxUtf8Bytes: Int,
    fallback: String,
): String {
    val cleaned =
        buildString(raw.length) {
                var lastWasWhitespace = false
                for (ch in raw) {
                    val code = ch.code
                    if (code in 0..0x1F || code == 0x7F) continue
                    when {
                        ch.isWhitespace() -> {
                            if (!lastWasWhitespace) {
                                append(' ')
                                lastWasWhitespace = true
                            }
                        }
                        ch in INVALID_FILENAME_CHARS -> {
                            append('_')
                            lastWasWhitespace = false
                        }
                        else -> {
                            append(ch)
                            lastWasWhitespace = false
                        }
                    }
                }
            }
            .replace(Regex("\\.{2,}"), "_")
            .replace(Regex("_+"), "_")
            .trim(' ', '.', '_')

    val truncated = truncateUtf8(cleaned, maxChars, maxUtf8Bytes).trim(' ', '.', '_')
    return truncated.ifEmpty { fallback }
}

/**
 * 按 UTF-8 字节数和字符数上限截断字符串，确保截断不会割裂 Unicode 代理对（Surrogate Pair）。
 */
private fun truncateUtf8(input: String, maxChars: Int, maxUtf8Bytes: Int): String {
    if (input.isEmpty()) return ""
    val sb = StringBuilder()
    var charCount = 0
    var byteCount = 0
    var index = 0
    while (index < input.length && charCount < maxChars) {
        val codePoint = input.codePointAt(index)
        val charLen = Character.charCount(codePoint)
        val cpBytes =
            when {
                codePoint <= 0x7F -> 1
                codePoint <= 0x7FF -> 2
                codePoint <= 0xFFFF -> 3
                else -> 4
            }
        if (charCount + charLen > maxChars || byteCount + cpBytes > maxUtf8Bytes) {
            break
        }
        sb.appendCodePoint(codePoint)
        charCount += charLen
        byteCount += cpBytes
        index += charLen
    }
    return sb.toString()
}
