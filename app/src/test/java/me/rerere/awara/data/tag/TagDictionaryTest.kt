package me.rerere.awara.data.tag

import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlinx.coroutines.runBlocking
import me.rerere.awara.di.TagI18NResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagDictionaryTest {
    private val sampleJsonV1 =
        """
        {
          "version": 2,
          "rev": "rev-aaa",
          "builtAt": "2026-11-20T00:00:00Z",
          "count": 3,
          "tags": {
            "genshin_impact": {
              "y": "general",
              "s": 0,
              "n": { "zh-CN": "原神", "zh-TW": "原神", "ja": "原神", "en": "Genshin Impact" }
            },
            "hatsune_miku": {
              "y": "character",
              "s": 0,
              "n": { "zh-CN": "初音未来", "zh-TW": "初音未來", "ja": "初音ミク", "en": "Hatsune Miku" }
            },
            "overwatch": {
              "y": "general",
              "s": 0,
              "n": { "zh-CN": "守望先锋", "zh-TW": "鬥陣特攻", "ja": "オーバーウォッチ", "en": "Overwatch" }
            }
          }
        }
        """.trimIndent()

    private val sampleJsonV2SameCountDifferentRev =
        """
        {
          "version": 2,
          "rev": "rev-bbb",
          "builtAt": "2026-11-25T00:00:00Z",
          "count": 3,
          "tags": {
            "genshin_impact": {
              "y": "general",
              "s": 0,
              "n": { "zh-CN": "原神(已修正)", "zh-TW": "原神", "ja": "原神", "en": "Genshin Impact" }
            },
            "hatsune_miku": {
              "y": "character",
              "s": 0,
              "n": { "zh-CN": "初音未来", "zh-TW": "初音未來", "ja": "初音ミク", "en": "Hatsune Miku" }
            },
            "overwatch": {
              "y": "general",
              "s": 0,
              "n": { "zh-CN": "守望先锋", "zh-TW": "鬥陣特攻", "ja": "オーバーウォッチ", "en": "Overwatch" }
            }
          }
        }
        """.trimIndent()

    @Test
    fun resolvesFourLocalesAndFallbacksCorrectly() {
        assertEquals(TagLocaleKey.ZH_CN, resolveTagLocaleKey(listOf("zh-CN")))
        assertEquals(TagLocaleKey.ZH_CN, resolveTagLocaleKey(listOf("zh-Hans-CN")))
        assertEquals(TagLocaleKey.ZH_TW, resolveTagLocaleKey(listOf("zh-TW")))
        assertEquals(TagLocaleKey.ZH_TW, resolveTagLocaleKey(listOf("zh-Hant-HK")))
        assertEquals(TagLocaleKey.JA, resolveTagLocaleKey(listOf("ja-JP")))
        assertEquals(TagLocaleKey.EN, resolveTagLocaleKey(listOf("en-US")))
        assertEquals(TagLocaleKey.EN, resolveTagLocaleKey(listOf("fr-FR")))
    }

    @Test
    fun parsesAndLocalizesTagsAcrossLanguages() {
        val dictionary = TagDictionary.parse(sampleJsonV1)
        assertNotNull(dictionary)
        dictionary!!

        assertEquals(3, dictionary.snapshot?.count)
        assertEquals("rev-aaa", dictionary.snapshot?.rev)
        assertEquals("原神", dictionary.displayName("genshin_impact", TagLocaleKey.ZH_CN))
        assertEquals("鬥陣特攻", dictionary.displayName("overwatch", TagLocaleKey.ZH_TW))
        assertEquals("初音ミク", dictionary.displayName("hatsune_miku", TagLocaleKey.JA))
        assertEquals("Genshin Impact", dictionary.displayName("genshin_impact", TagLocaleKey.EN))
        assertEquals("unknown tag id", dictionary.displayName("unknown_tag_id", TagLocaleKey.ZH_CN))
        assertEquals("原神 (genshin_impact)", dictionary.displayNameWithId("genshin_impact", TagLocaleKey.ZH_CN))
        assertEquals("Genshin Impact", dictionary.displayNameWithId("genshin_impact", TagLocaleKey.EN))
        assertTrue(dictionary.hasMeaningfulTranslation("genshin_impact", TagLocaleKey.ZH_CN))
        assertFalse(dictionary.hasMeaningfulTranslation("unknown_tag_id", TagLocaleKey.ZH_CN))
    }

    @Test
    fun multilingualLocalSearchFindsMatchesAcrossLanguages() {
        val dictionary = TagDictionary.parse(sampleJsonV1)!!

        val cnMatches = dictionary.searchLocal("初音", TagLocaleKey.ZH_CN)
        assertEquals(listOf("hatsune_miku"), cnMatches.map { it.id })

        val jpMatchesOnCnUi = dictionary.searchLocal("初音ミク", TagLocaleKey.ZH_CN)
        assertEquals(listOf("hatsune_miku"), jpMatchesOnCnUi.map { it.id })

        val idPrefixMatches = dictionary.searchLocal("gen", TagLocaleKey.ZH_CN)
        assertEquals(listOf("genshin_impact"), idPrefixMatches.map { it.id })
    }

    @Test
    fun antiDowngradeAndRevFingerprintRulesWork() {
        val older = TagDictionarySnapshot(2, "aaa", 3, Instant.parse("2026-11-20T00:00:00Z"))
        val newerSameCount = TagDictionarySnapshot(2, "bbb", 3, Instant.parse("2026-11-25T00:00:00Z"))

        assertTrue(assetBeatsCache(cache = older, asset = newerSameCount))
        assertFalse(assetBeatsCache(cache = newerSameCount, asset = older))

        assertTrue(isStaleIncoming(loaded = newerSameCount, incoming = older))
        assertFalse(shouldRebuildDictionary(loaded = newerSameCount, incoming = older))
        assertTrue(shouldRebuildDictionary(loaded = older, incoming = newerSameCount))
        assertNull(peekTagDictionarySnapshot("""{"version":1,"count":1,"tags":{"a":{"y":"general","s":0,"n":{"en":"A"}}}}"""))
    }

    @Test
    fun hotUpdateAppliesNewerRevAndIgnoresStaleRemote() = runBlocking {
        val tempDir = Files.createTempDirectory("awara-tag-dict-test").toFile()
        try {
            val cacheFile = File(tempDir, IWARA_TAGS_CACHE_FILE)
            var remotePayload: String? = sampleJsonV2SameCountDifferentRev

            val resolver =
                TagI18NResolver(
                    readAssetJson = { sampleJsonV1 },
                    cacheFile = cacheFile,
                    fetchRemoteJson = { remotePayload },
                )

            resolver.ensureLoadedSync()
            assertEquals("rev-aaa", resolver.currentSnapshot()?.rev)
            val versionAfterLocal = resolver.dictionaryVersion.value

            val applied = resolver.refreshFromRemote()
            assertTrue(applied)
            assertEquals("rev-bbb", resolver.currentSnapshot()?.rev)
            assertTrue(resolver.dictionaryVersion.value > versionAfterLocal)
            assertTrue(cacheFile.isFile)

            remotePayload = sampleJsonV1
            val appliedStale = resolver.refreshFromRemote()
            assertFalse(appliedStale)
            assertEquals("rev-bbb", resolver.currentSnapshot()?.rev)
            assertEquals("rev-bbb", peekTagDictionarySnapshot(cacheFile.readText())?.rev)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun bundledAssetParsesCleanlyAndHasExpectedEntries() {
        val assetFile = File("src/main/assets/$IWARA_TAGS_ASSET_PATH")
        assertTrue("缺少内置标签词库资产: ${assetFile.absolutePath}", assetFile.isFile)
        val parsed = TagDictionary.parse(assetFile.readText())
        assertNotNull(parsed)
        parsed!!
        assertTrue("词库条目数过少: ${parsed.snapshot?.count}", (parsed.snapshot?.count ?: 0) >= 2500)
        assertTrue(parsed.entries.containsKey("genshin_impact"))
        assertTrue(parsed.entries.containsKey("hatsune_miku"))
    }
}
