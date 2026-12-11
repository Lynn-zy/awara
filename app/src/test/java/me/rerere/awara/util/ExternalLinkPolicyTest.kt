package me.rerere.awara.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证裸链接极简站点名缩略、信任站点键归一化与白名单持久化行为。 */
class ExternalLinkPolicyTest {

    @Test
    fun formatAbbreviatedWebLinkLabelResolvesKnownBrandsAndStripsComSuffixForUnknownSites() {
        assertEquals("FANBOX", formatAbbreviatedWebLinkLabel("https://creator.fanbox.cc/posts/123"))
        assertEquals("Patreon", formatAbbreviatedWebLinkLabel("https://www.patreon.com/win123wwe"))
        assertEquals("MEGA", formatAbbreviatedWebLinkLabel("https://mega.nz/file/abc#secret"))
        assertEquals("Google Drive", formatAbbreviatedWebLinkLabel("https://drive.google.com/drive/folders/1"))
        assertEquals("Ci-en", formatAbbreviatedWebLinkLabel("https://ci-en.dlsite.com/creator/123"))
        assertEquals("X", formatAbbreviatedWebLinkLabel("https://twitter.com/example_user"))
        assertEquals("Iwara", formatAbbreviatedWebLinkLabel("https://www.iwara.tv/profile/admin"))

        // 未知 .com 站点不显示 .com，其余辨识后缀（如 .co.jp / .org / .io）与 IP 保留
        assertEquals("my-unknown-site", formatAbbreviatedWebLinkLabel("https://www.my-unknown-site.com/a/b"))
        assertEquals("sample.co.jp", formatAbbreviatedWebLinkLabel("https://sub.sample.co.jp/page"))
        assertEquals("archive.org", formatAbbreviatedWebLinkLabel("https://web.archive.org/web/1"))
        assertEquals("127.0.0.1", formatAbbreviatedWebLinkLabel("http://127.0.0.1:8080/test"))
        assertEquals("mailto:hello@example.com", formatAbbreviatedWebLinkLabel("mailto:hello@example.com"))
    }

    @Test
    fun resolveTrustedSiteKeyGroupsSubdomainsWhileIsolatingPublicHostingSuffixes() {
        assertEquals("patreon.com", resolveTrustedSiteKey("https://www.patreon.com/win123wwe"))
        assertEquals("patreon.com", resolveTrustedSiteKey("https://patreon.com/other"))
        assertEquals("fanbox.cc", resolveTrustedSiteKey("https://creator-a.fanbox.cc/posts/1"))
        assertEquals("fanbox.cc", resolveTrustedSiteKey("https://creator-b.fanbox.cc/posts/2"))
        // Mozilla Public Suffix List 中 github.io 为公共托管后缀，不同作者子域相互隔离
        assertEquals("alice.github.io", resolveTrustedSiteKey("https://alice.github.io/site"))
        assertEquals("bob.github.io", resolveTrustedSiteKey("https://bob.github.io/site"))
        assertNull(resolveTrustedSiteKey("mailto:test@example.com"))
    }

    @Test
    fun trustedExternalLinkStorePersistsAndSkipsConfirmationForTrustedOrIwaraSites() {
        var persisted = ""
        val store = TrustedExternalLinkStore(readText = { persisted }, writeText = { persisted = it })

        // Iwara 官方站点免弹窗确认（兼容尾点），其余外部站点默认提示
        assertFalse(shouldPromptExternalLinkConfirmation("https://www.iwara.tv/register", store))
        assertFalse(shouldPromptExternalLinkConfirmation("https://www.iwara.tv./register", store))
        assertTrue(shouldPromptExternalLinkConfirmation("https://mega.nz/file/abc", store))
        // 非标准主机名（OkHttp 无法解析）采用保守策略 fail-closed，继续弹窗确认而非直接放行
        assertTrue(shouldPromptExternalLinkConfirmation("https://evil_site.com/phish", store))

        store.trust("MEGA.NZ.")
        assertFalse(shouldPromptExternalLinkConfirmation("https://mega.nz/file/other", store))
        assertTrue(shouldPromptExternalLinkConfirmation("https://patreon.com/creator", store))

        // 重建存储后依然记住已信任站点
        val reloaded = TrustedExternalLinkStore(readText = { persisted }, writeText = { persisted = it })
        assertTrue(reloaded.isTrusted("mega.nz"))
        assertFalse(shouldPromptExternalLinkConfirmation("https://mega.nz/folder/xyz", reloaded))

        // 损坏的持久化 JSON 安全回退为空白名单，不崩溃
        val corrupted = TrustedExternalLinkStore(readText = { "{broken" }, writeText = {})
        assertFalse(corrupted.isTrusted("mega.nz"))
    }
}
