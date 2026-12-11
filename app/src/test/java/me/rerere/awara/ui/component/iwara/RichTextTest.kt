package me.rerere.awara.ui.component.iwara

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val INLINE_CONTENT_ANNOTATION_TAG = "androidx.compose.foundation.text.inlineContent"

class RichTextTest {
    private val theme =
        RichTextTheme(
            title1 = SpanStyle(),
            title2 = SpanStyle(),
            title3 = SpanStyle(),
            link = SpanStyle(),
        )

    private fun stripInlineIconPlaceholders(annotated: AnnotatedString): String {
        val iconRanges =
            annotated
                .getStringAnnotations(INLINE_CONTENT_ANNOTATION_TAG, 0, annotated.length)
                .sortedBy { it.start }
        val result = StringBuilder(annotated.length)
        var cursor = 0
        for (range in iconRanges) {
            assertEquals(LINK_ICON_ALT_TEXT, annotated.text.substring(range.start, range.end))
            result.append(annotated.text, cursor, range.start)
            cursor = range.end
        }
        result.append(annotated.text, cursor, annotated.length)
        return result.toString()
    }

    @Test
    fun plainDescriptionUrlsAbbreviateToSiteLabelAndAttachWebsiteIconOnlyForHttpLinks() {
        val description = "地址：https://iwara.tv/video/abc123。\n邮箱 mailto:hello@example.com"
        val model = buildRichTextRenderModel(description, theme)
        val result = model.text
        // 仅 http/https 链接前插入不换行空格（NBSP）占位，并将裸网页链接缩略为站点简称
        assertEquals("\u00A0", LINK_ICON_ALT_TEXT)
        assertEquals(
            "地址：Iwara。\n邮箱 mailto:hello@example.com",
            stripInlineIconPlaceholders(result),
        )
        assertEquals(setOf("iwara.tv"), model.linkIconHosts)
        assertEquals(
            listOf("https://iwara.tv/video/abc123", "mailto:hello@example.com"),
            result.getStringAnnotations("link", 0, result.length).map { it.item },
        )
        // 验证内联图标占位恰好位于网页链接起始处，并包含在 link 点击注解范围内
        val inlineAnnotations =
            result.getStringAnnotations(INLINE_CONTENT_ANNOTATION_TAG, 0, result.length)
        assertEquals(1, inlineAnnotations.size)
        val iconAnnotation = inlineAnnotations.single()
        assertEquals(linkIconInlineId("iwara.tv"), iconAnnotation.item)
        val linkAtIcon =
            result.getStringAnnotations("link", iconAnnotation.start, iconAnnotation.start)
        assertEquals("https://iwara.tv/video/abc123", linkAtIcon.single().item)
    }

    @Test
    fun angleBracketUrlsAbbreviateRemainClickableAndAttachIcon() {
        val model = buildRichTextRenderModel("<https://creator.fanbox.cc/posts/99>", theme)
        val result = model.text
        assertEquals("FANBOX", stripInlineIconPlaceholders(result))
        assertEquals(setOf("creator.fanbox.cc"), model.linkIconHosts)
        assertEquals(
            "https://creator.fanbox.cc/posts/99",
            result.getStringAnnotations("link", 0, result.length).single().item,
        )
        assertEquals(
            listOf(linkIconInlineId("creator.fanbox.cc")),
            result.getStringAnnotations(INLINE_CONTENT_ANNOTATION_TAG, 0, result.length).map {
                it.item
            },
        )
    }

    @Test
    fun testSafeUrlValidation() {
        // 验证允许的合法安全协议头
        assertTrue(isSafeUrl("http://example.com"))
        assertTrue(isSafeUrl("https://iwara.tv/video/123"))
        assertTrue(isSafeUrl("mailto:support@iwara.tv"))
        assertTrue(isSafeUrl("HTTPS://EXAMPLE.COM/UPPER"))
        assertTrue(isSafeUrl("  https://example.com/spaced  "))

        // 验证必须拦截的高危与非标准协议头
        assertFalse(isSafeUrl("javascript:alert(1)"))
        assertFalse(isSafeUrl("JAVASCRIPT:alert(document.cookie)"))
        assertFalse(isSafeUrl("file:///system/bin/sh"))
        assertFalse(isSafeUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(isSafeUrl("content://media/external/images/media/1"))
        assertFalse(isSafeUrl("data:text/html;base64,PHNjcmlwdD4="))
        assertFalse(isSafeUrl("about:blank"))
        assertFalse(isSafeUrl("plain_string_without_scheme"))
        assertFalse(isSafeUrl(""))
    }

    @Test
    fun testAppendSafeTextAndUrlsPreservesSurroundingTextAndAbbreviatesBareWebUrls() {
        val raw = "访问 https://mega.nz/file/abc#key 即可，或联系 mailto:admin@iwara.tv。还有javascript:test无效链接。"
        val hosts = linkedSetOf<String>()
        val result = buildAnnotatedString {
            appendSafeTextAndUrls(this, AnnotatedString(raw), theme, hosts)
        }
        assertEquals(
            "访问 MEGA 即可，或联系 mailto:admin@iwara.tv。还有javascript:test无效链接。",
            stripInlineIconPlaceholders(result),
        )
        assertEquals(setOf("mega.nz"), hosts)

        val linkAnnotations = result.getStringAnnotations("link", 0, result.length)
        val annotatedUrls = linkAnnotations.map { it.item }
        assertTrue(annotatedUrls.contains("https://mega.nz/file/abc#key"))
        assertTrue(annotatedUrls.contains("mailto:admin@iwara.tv"))
        assertFalse(annotatedUrls.any { it.startsWith("javascript") })
    }

    @Test
    fun testTrailingPunctuationSanitization() {
        val raw = "参见(https://www.unknown-example.com/help)."
        val hosts = linkedSetOf<String>()
        val result = buildAnnotatedString {
            appendSafeTextAndUrls(this, AnnotatedString(raw), theme, hosts)
        }
        assertEquals("参见(unknown-example).", stripInlineIconPlaceholders(result))
        assertEquals(setOf("www.unknown-example.com"), hosts)
        val links = result.getStringAnnotations("link", 0, result.length)
        assertEquals(1, links.size)
        // 链接后部的括号和句号被剥离为普通文本，不进入跳转URL
        assertEquals("https://www.unknown-example.com/help", links.first().item)
    }

    @Test
    fun testMarkdownInlineLinkSafeUnsafeAndNoDuplicateIconWhenLabelIsUrl() {
        val markdown =
            "[安全链接](https://Twitter.com/user) 与 [https://patreon.com/u](https://patreon.com/u) 与 [危险脚本](javascript:alert(1))"
        val model = buildRichTextRenderModel(markdown, theme)
        val result = model.text
        val links = result.getStringAnnotations("link", 0, result.length)
        assertEquals(
            listOf("https://Twitter.com/user", "https://patreon.com/u"),
            links.map { it.item },
        )
        assertEquals(setOf("twitter.com", "patreon.com"), model.linkIconHosts)
        // 即使 Markdown 显示文字本身也是 URL，也不会被裸链接扫描重复插入第二个图标，并自动缩略为品牌简称
        val inlineIcons =
            result.getStringAnnotations(INLINE_CONTENT_ANNOTATION_TAG, 0, result.length)
        assertEquals(
            listOf(linkIconInlineId("twitter.com"), linkIconInlineId("patreon.com")),
            inlineIcons.map { it.item },
        )
        assertEquals("安全链接 与 Patreon 与 危险脚本", stripInlineIconPlaceholders(result))
    }

    @Test
    fun markdownImageDoesNotAttachWebsiteIcon() {
        val markdown = "![预览图](https://i.imgur.com/demo.png) 参考 [主页](https://x.com/demo)"
        val model = buildRichTextRenderModel(markdown, theme)
        val result = model.text
        assertEquals(setOf("x.com"), model.linkIconHosts)
        assertEquals(
            listOf(linkIconInlineId("x.com")),
            result.getStringAnnotations(INLINE_CONTENT_ANNOTATION_TAG, 0, result.length).map {
                it.item
            },
        )
        assertEquals(
            listOf("https://i.imgur.com/demo.png", "https://x.com/demo"),
            result.getStringAnnotations("link", 0, result.length).map { it.item },
        )
        assertEquals("预览图 参考 主页", stripInlineIconPlaceholders(result))
    }

    @Test
    fun testExtractWebLinkHostAndFaviconUrlBoundaries() {
        assertEquals("x.com", extractWebLinkHost("https://X.COM/creator"))
        assertEquals("www.pixiv.net", extractWebLinkHost("http://www.pixiv.net/users/1"))
        assertEquals("127.0.0.1", extractWebLinkHost("http://127.0.0.1:8080/test"))
        assertNull(extractWebLinkHost("mailto:hello@example.com"))
        assertNull(extractWebLinkHost("javascript:alert(1)"))

        assertEquals(
            "https://www.google.com/s2/favicons?domain=x.com&sz=64",
            buildWebsiteFaviconUrl("X.COM."),
        )
        assertEquals(
            "https://www.google.com/s2/favicons?domain=www.pixiv.net&sz=64",
            buildWebsiteFaviconUrl("www.pixiv.net"),
        )
        // IP 地址、localhost 与局域网保留域名不向外部 Favicon 服务发请求
        assertNull(buildWebsiteFaviconUrl("127.0.0.1"))
        assertNull(buildWebsiteFaviconUrl("::1"))
        assertNull(buildWebsiteFaviconUrl("localhost"))
        assertNull(buildWebsiteFaviconUrl("nas.local"))
        assertNull(buildWebsiteFaviconUrl("router.internal"))
    }
}
