package me.rerere.awara.ui.component.iwara

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withAnnotation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.awara.ui.theme.info
import me.rerere.awara.util.formatAbbreviatedWebLinkLabel
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.acceptChildren
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.ast.visitors.Visitor

private val BARE_URL_REGEX = Regex("""(?i)\b(?:https?://|mailto:)[^\s<>"'`，。；！？、（）【】]+""")
private val NON_PUBLIC_HOST_SUFFIXES = listOf(".local", ".localhost", ".internal", ".lan", ".home.arpa")

private const val LINK_ICON_INLINE_ID_PREFIX = "rich_link_icon:"

/** 内联网站图标占位替换文本：使用不换行空格（NBSP），既避免长链接在图标后折行拆开，又不会产生不可见乱码。 */
internal const val LINK_ICON_ALT_TEXT = "\u00A0"

/** 富文本解析后的渲染模型：包含带点击注解与内联图标占位的文本，以及去重后的目标网站主机集合。 */
@Stable
internal data class RichTextRenderModel(
    val text: AnnotatedString,
    val linkIconHosts: Set<String>,
)

/** 生成指定网站主机对应的内联图标占位键。 */
internal fun linkIconInlineId(host: String): String = "$LINK_ICON_INLINE_ID_PREFIX$host"

/**
 * 提取安全网页链接（仅 `http://` / `https://`）的规范化主机名；
 * 非网页链接（如 `mailto:`）或不安全链接返回 `null`。
 */
internal fun extractWebLinkHost(url: String): String? {
    val trimmed = url.trim()
    if (!isSafeUrl(trimmed)) return null
    val httpUrl = trimmed.toHttpUrlOrNull() ?: return null
    return httpUrl.host.trimEnd('.').takeIf { it.isNotEmpty() }
}

/**
 * 为公网域名构造站点 Favicon 请求地址；对 IP 地址或局域网保留主机返回 `null`，
 * 由前端直接展示本地默认链接图标，避免无意义或泄露内网地址的外部请求。
 */
internal fun buildWebsiteFaviconUrl(host: String): String? {
    val normalized = host.trim().lowercase(Locale.ROOT).trimEnd('.')
    if (normalized.isEmpty()) return null
    if (!normalized.contains('.')) return null
    if (normalized.contains(':') || normalized.all { it.isDigit() || it == '.' }) return null
    if (NON_PUBLIC_HOST_SUFFIXES.any { normalized.endsWith(it) }) return null
    val encodedHost = URLEncoder.encode(normalized, StandardCharsets.UTF_8.name())
    return "https://www.google.com/s2/favicons?domain=$encodedHost&sz=64"
}

/** 从普通文本中扫描出通过安全协议校验且已剥离尾部标点的裸 URL 区间。 */
internal data class SafeUrlMatch(val start: Int, val end: Int, val url: String)

/**
 * 扫描文本中的裸 URL（`http://` / `https://` / `mailto:`），剔除成对括号外的尾部标点，
 * 并仅保留通过 [isSafeUrl] 协议校验的安全匹配项。
 */
internal fun findSafeUrlsInPlainText(text: CharSequence): List<SafeUrlMatch> {
    if (text.isEmpty()) return emptyList()
    val results = mutableListOf<SafeUrlMatch>()
    for (match in BARE_URL_REGEX.findAll(text)) {
        val start = match.range.first
        var matchedUrl = match.value
        while (
            matchedUrl.isNotEmpty() &&
                (matchedUrl.endsWith('.') ||
                    matchedUrl.endsWith(',') ||
                    matchedUrl.endsWith(';') ||
                    (matchedUrl.endsWith(')') &&
                        matchedUrl.count { it == ')' } > matchedUrl.count { it == '(' }) ||
                    (matchedUrl.endsWith(']') &&
                        matchedUrl.count { it == ']' } > matchedUrl.count { it == '[' }) ||
                    matchedUrl.endsWith('"') ||
                    matchedUrl.endsWith('\''))
        ) {
            matchedUrl = matchedUrl.dropLast(1)
        }
        val end = start + matchedUrl.length
        if (matchedUrl.isNotEmpty() && isSafeUrl(matchedUrl)) {
            results.add(SafeUrlMatch(start = start, end = end, url = matchedUrl))
        }
    }
    return results
}

/**
 * 将普通文本中的安全裸 URL 高亮为可点击链接，并按需为网页链接前置网站图标占位，非安全或普通字符原样保留。
 *
 * @param builder 目标富文本构建器
 * @param rawText 经 Markdown 初次解析后的富文本内容
 * @param theme 富文本样式主题
 * @param linkIconHosts 收集需挂载内联网站图标的规范化主机名集合（副作用：向其中追加新发现的主机名）
 * @param formatBareWebUrl 裸网页链接的展示文案格式化器，默认缩略为简洁站点名
 * @param includeLinkIcons 是否在安全网页链接前追加内联网站图标占位
 */
@OptIn(ExperimentalTextApi::class)
internal fun appendSafeTextAndUrls(
    builder: AnnotatedString.Builder,
    rawText: AnnotatedString,
    theme: RichTextTheme,
    linkIconHosts: MutableSet<String>,
    formatBareWebUrl: (String) -> String = ::formatAbbreviatedWebLinkLabel,
    includeLinkIcons: Boolean = true,
) {
    val matches =
        findSafeUrlsInPlainText(rawText).filter { match ->
            rawText.getStringAnnotations("link", match.start, match.end).isEmpty()
        }
    if (matches.isEmpty()) {
        builder.append(rawText)
        return
    }
    var cursor = 0
    for (match in matches) {
        if (match.start > cursor) {
            builder.append(rawText.subSequence(cursor, match.start))
        }
        builder.appendLinkWithWebsiteIcon(
            displayText = rawText.subSequence(match.start, match.end),
            url = match.url,
            linkStyle = theme.link,
            linkIconHosts = linkIconHosts,
            formatBareWebUrl = formatBareWebUrl,
            includeLinkIcons = includeLinkIcons,
        )
        cursor = match.end
    }
    if (cursor < rawText.length) {
        builder.append(rawText.subSequence(cursor, rawText.length))
    }
}

/**
 * 向富文本构建器追加带点击注解的可点击链接；若链接为安全的 `http`/`https` 网页地址且 [includeLinkIcons]
 * 为 `true`，则在链接前追加内联网站图标占位，并将规范化主机名写入 [linkIconHosts]；
 * 当展示文本与目标网页链接一致（裸链接或同址 Markdown 链接）时调用 [formatBareWebUrl] 缩略显示。
 */
@OptIn(ExperimentalTextApi::class)
internal fun AnnotatedString.Builder.appendLinkWithWebsiteIcon(
    displayText: CharSequence,
    url: String,
    linkStyle: SpanStyle,
    linkIconHosts: MutableSet<String>,
    formatBareWebUrl: (String) -> String = ::formatAbbreviatedWebLinkLabel,
    includeLinkIcons: Boolean = true,
) {
    val host = extractWebLinkHost(url)
    val resolvedDisplayText: CharSequence =
        if (host != null && displayText.toString().trim().equals(url.trim(), ignoreCase = true)) {
            formatBareWebUrl(url)
        } else {
            displayText
        }
    withAnnotation("link", url) {
        if (includeLinkIcons && host != null) {
            linkIconHosts.add(host)
            appendInlineContent(id = linkIconInlineId(host), alternateText = LINK_ICON_ALT_TEXT)
        }
        withStyle(linkStyle) {
            if (resolvedDisplayText is AnnotatedString) {
                append(resolvedDisplayText)
            } else {
                append(resolvedDisplayText.toString())
            }
        }
    }
}

// 严格限定在文本绘制字符区域内查询链接，避免点击空白处或offset越界误触
internal fun findLinkAnnotationAt(
    pos: Offset,
    layoutResult: TextLayoutResult,
    annotatedString: AnnotatedString,
): String? {
    if (annotatedString.isEmpty()) return null
    if (pos.y < 0f || pos.y > layoutResult.size.height) return null
    val line = layoutResult.getLineForVerticalPosition(pos.y)
    if (line < 0 || line >= layoutResult.lineCount) return null

    val lineLeft = layoutResult.getLineLeft(line)
    val lineRight = layoutResult.getLineRight(line)
    if (pos.x < lineLeft || pos.x > lineRight) return null

    val offset = layoutResult.getOffsetForPosition(pos)
    if (offset !in 0 until annotatedString.length) return null

    val annotations = annotatedString.getStringAnnotations("link", offset, offset)
    return annotations.firstOrNull()?.item
}

/**
 * 解析并渲染 Markdown 与安全裸网址，为网页链接附加内联站点图标并支持点击跳转与长按选字。
 *
 * @param text 原始 Markdown 或纯文本内容
 * @param maxLines 最大显示行数
 * @param overflow 超出行数时的溢出处理方式
 * @param onLinkClick 点击安全链接回调，传入完整原始 URL
 * @param style 正文基础文本样式
 * @param linkColor 默认链接高亮色；未显式传入 [richTextTheme] 时用于链接与兜底图标着色
 * @param richTextTheme 标题与链接富文本样式主题
 * @param fallbackLinkIcon 站点图标未就绪或非公网主机时使用的回退链接图标
 */
@Composable
fun RichText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onLinkClick: (String) -> Unit,
    style: TextStyle = LocalTextStyle.current,
    linkColor: Color = Color.Unspecified,
    richTextTheme: RichTextTheme? = null,
    fallbackLinkIcon: ImageVector = Icons.Outlined.Link,
) {
    // 仅在未传入 richTextTheme 或其未指定链接色时才回退旧 MaterialTheme.colorScheme.info，避免在 AwaraStyleProvider 独立预览中触碰 LocalDarkMode
    val resolvedTheme =
        richTextTheme
            ?: RichTextTheme(
                title1 = MaterialTheme.typography.titleLarge.toSpanStyle(),
                title2 = MaterialTheme.typography.titleMedium.toSpanStyle(),
                title3 = MaterialTheme.typography.titleSmall.toSpanStyle(),
                link = SpanStyle(color = linkColor.takeOrElse { MaterialTheme.colorScheme.info }),
            )
    val renderModel =
        remember(text, resolvedTheme) { buildRichTextRenderModel(text, resolvedTheme) }
    val annotatedString = renderModel.text
    val resolvedLinkTint =
        resolvedTheme.link.color.takeOrElse {
            linkColor.takeOrElse { MaterialTheme.colorScheme.info }
        }
    val inlineContent =
        rememberLinkIconInlineContent(
            hosts = renderModel.linkIconHosts,
            style = style,
            fallbackTint = resolvedLinkTint,
            fallbackIcon = fallbackLinkIcon,
        )
    val layoutResult = remember { mutableStateOf<TextLayoutResult?>(null) }
    val longPressTimeoutMillis = LocalViewConfiguration.current.longPressTimeoutMillis
    val hasLinks =
        remember(annotatedString) {
            annotatedString.getStringAnnotations("link", 0, annotatedString.length).isNotEmpty()
        }
    // 仅在存在链接时附加点击检测，且长按时让度给父级SelectionContainer
    val pressIndicator =
        if (hasLinks) {
            modifier.pointerInput(annotatedString, onLinkClick) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val up = withTimeoutOrNull(longPressTimeoutMillis) { waitForUpOrCancellation() }
                    if (up != null) {
                        layoutResult.value?.let { layout ->
                            findLinkAnnotationAt(up.position, layout, annotatedString)?.let { url ->
                                up.consume()
                                onLinkClick(url)
                            }
                        }
                    }
                }
            }
        } else {
            modifier
        }
    Text(
        text = annotatedString,
        inlineContent = inlineContent,
        maxLines = maxLines,
        overflow = overflow,
        modifier = pressIndicator,
        onTextLayout = { layoutResult.value = it },
        style = style,
    )
}

/**
 * 根据目标网站主机集合与当前文本字号，构建并缓存内联网站图标的 [InlineTextContent] 映射。
 */
@Composable
internal fun rememberLinkIconInlineContent(
    hosts: Set<String>,
    style: TextStyle,
    fallbackTint: Color,
    fallbackIcon: ImageVector = Icons.Outlined.Link,
): Map<String, InlineTextContent> {
    val localTextStyle = LocalTextStyle.current
    val resolvedFontSize =
        when {
            style.fontSize.isSpecified -> style.fontSize
            localTextStyle.fontSize.isSpecified -> localTextStyle.fontSize
            else -> 14.sp
        }
    return remember(hosts, resolvedFontSize, fallbackTint, fallbackIcon) {
        if (hosts.isEmpty()) return@remember emptyMap()
        val iconHeight = resolvedFontSize * 1.15f
        val placeholderWidth = resolvedFontSize * 1.38f
        hosts.associate { host ->
            linkIconInlineId(host) to
                InlineTextContent(
                    placeholder =
                        Placeholder(
                            width = placeholderWidth,
                            height = iconHeight,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                        )
                ) {
                    RichTextLinkFavicon(
                        host = host,
                        fallbackTint = fallbackTint,
                        fallbackIcon = fallbackIcon,
                    )
                }
        }
    }
}

@Composable
private fun RichTextLinkFavicon(host: String, fallbackTint: Color, fallbackIcon: ImageVector) {
    val context = LocalContext.current
    val faviconUrl = remember(host) { buildWebsiteFaviconUrl(host) }
    // 占位宽于高，左对齐正方形图标以自然留出右侧文字呼吸间距
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        val iconModifier = Modifier.fillMaxHeight().aspectRatio(1f)
        if (faviconUrl == null) {
            LinkFallbackIcon(tint = fallbackTint, icon = fallbackIcon, modifier = iconModifier)
            return@Box
        }
        val request =
            remember(context, faviconUrl) {
                // 使用透明 Drawable 覆盖全局默认占位图/错误红叉，避免失败时触发无效资源解码
                val transparent = ColorDrawable(AndroidColor.TRANSPARENT)
                ImageRequest.Builder(context)
                    .data(faviconUrl)
                    .size(64)
                    .crossfade(false)
                    .placeholder(transparent)
                    .error(transparent)
                    .fallback(transparent)
                    .build()
            }
        val painter = rememberAsyncImagePainter(model = request)
        val isLoaded = painter.state is AsyncImagePainter.State.Success
        Box(modifier = iconModifier, contentAlignment = Alignment.Center) {
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier.fillMaxSize()
                        .clip(RoundedCornerShape(3.dp))
                        .alpha(if (isLoaded) 1f else 0f),
            )
            if (!isLoaded) {
                LinkFallbackIcon(
                    tint = fallbackTint,
                    icon = fallbackIcon,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun LinkFallbackIcon(tint: Color, icon: ImageVector, modifier: Modifier) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = modifier,
    )
}

@Stable
data class RichTextTheme(
    val title1: SpanStyle,
    val title2: SpanStyle,
    val title3: SpanStyle,
    val link: SpanStyle,
)

private class RichTextRenderContext(
    val theme: RichTextTheme,
    val linkIconHosts: MutableSet<String>,
    val formatBareWebUrl: (String) -> String,
    val includeLinkIcons: Boolean,
)

/**
 * 解析 Markdown 与裸链接并生成最终富文本渲染模型，同时按需收集需要挂载内联图标的网站主机名。
 *
 * @param text 原始 Markdown 或纯文本内容
 * @param theme 标题与链接样式
 * @param formatBareWebUrl 裸网页链接或同址 Markdown 链接的展示文本格式化器
 * @param includeLinkIcons 是否在网页链接前追加内联网站图标占位
 * @return 含样式、点击注解与待挂载站点图标主机集合的渲染模型
 */
internal fun buildRichTextRenderModel(
    text: String,
    theme: RichTextTheme,
    formatBareWebUrl: (String) -> String = ::formatAbbreviatedWebLinkLabel,
    includeLinkIcons: Boolean = true,
): RichTextRenderModel {
    val syntaxTree = parseCommonMarkTree(text)
    val context =
        RichTextRenderContext(
            theme = theme,
            linkIconHosts = linkedSetOf(),
            formatBareWebUrl = formatBareWebUrl,
            includeLinkIcons = includeLinkIcons,
        )
    val rendered = buildAnnotatedString { handle(syntaxTree, text, context) }
    val finalText = buildAnnotatedString {
        appendSafeTextAndUrls(
            builder = this,
            rawText = rendered,
            theme = context.theme,
            linkIconHosts = context.linkIconHosts,
            formatBareWebUrl = context.formatBareWebUrl,
            includeLinkIcons = context.includeLinkIcons,
        )
    }
    return RichTextRenderModel(text = finalText, linkIconHosts = context.linkIconHosts)
}

private fun AnnotatedString.Builder.visitChildren(
    parent: ASTNode,
    text: String,
    context: RichTextRenderContext,
) {
    parent.acceptChildren(
        object : Visitor {
            override fun visitNode(node: ASTNode) {
                handle(node, text, context)
            }
        }
    )
}

private fun extractInlineLinkParts(node: ASTNode, text: String): Pair<String, String> {
    val textNode = node.children.firstOrNull { it.type.name == "LINK_TEXT" }
    val destinationNode = node.children.firstOrNull { it.type.name == "LINK_DESTINATION" }
    val displayText =
        textNode?.let {
            val raw = it.getTextInNode(text).toString()
            if (raw.startsWith("[") && raw.endsWith("]")) raw.substring(1, raw.length - 1) else raw
        } ?: ""
    val destination =
        destinationNode
            ?.getTextInNode(text)
            ?.toString()
            ?.trim()
            ?.removeSurrounding("<", ">") ?: ""
    return displayText to destination
}

@OptIn(ExperimentalTextApi::class)
private fun AnnotatedString.Builder.handle(
    node: ASTNode,
    text: String,
    context: RichTextRenderContext,
) {
    when (node.type.toString()) {
        "WHITE_SPACE" -> {
            append(" ")
        }

        "Markdown:EOL" -> {
            append("\n")
        }

        "Markdown::",
        "Markdown:(",
        "Markdown:)",
        "Markdown:[",
        "Markdown:]",
        "Markdown:!" -> append(node.getTextInNode(text))

        "Markdown:AUTOLINK" -> {
            append(node.getTextInNode(text).toString().removeSurrounding("<", ">"))
        }

        "Markdown:ATX_1" -> {
            pushStyle(context.theme.title1)
            visitChildren(node, text, context)
            pop()
        }

        "Markdown:ATX_2" -> {
            pushStyle(context.theme.title2)
            visitChildren(node, text, context)
            pop()
        }

        "Markdown:ATX_3" -> {
            pushStyle(context.theme.title3)
            visitChildren(node, text, context)
            pop()
        }

        // 图片语法（![alt](url)）在纯富文本中保留可点击文本但不挂站点图标，避免与普通网页链接混淆
        "Markdown:IMAGE" -> {
            val linkNode = node.children.firstOrNull { it.type.name == "INLINE_LINK" }
            if (linkNode == null) {
                append(node.getTextInNode(text))
                return
            }
            val (displayText, destination) = extractInlineLinkParts(linkNode, text)
            if (destination.isNotEmpty() && displayText.isNotEmpty() && isSafeUrl(destination)) {
                withAnnotation("link", destination) {
                    withStyle(context.theme.link) { append(displayText) }
                }
            } else {
                append(displayText)
            }
        }

        "Markdown:INLINE_LINK" -> {
            val (displayText, destination) = extractInlineLinkParts(node, text)
            if (destination.isNotEmpty() && displayText.isNotEmpty() && isSafeUrl(destination)) {
                appendLinkWithWebsiteIcon(
                    displayText = displayText,
                    url = destination,
                    linkStyle = context.theme.link,
                    linkIconHosts = context.linkIconHosts,
                    formatBareWebUrl = context.formatBareWebUrl,
                    includeLinkIcons = context.includeLinkIcons,
                )
            } else {
                append(displayText)
            }
        }

        "Markdown:STRONG" -> {
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            visitChildren(node, text, context)
            pop()
        }

        "Markdown:TEXT" -> {
            append(node.getTextInNode(text))
        }

        else -> {
            if (node.children.isNotEmpty()) {
                visitChildren(node, text, context)
            }
        }
    }
}
