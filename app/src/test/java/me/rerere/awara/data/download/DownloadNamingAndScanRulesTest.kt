package me.rerere.awara.data.download

import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.entity.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 验证自定义下载命名模板、模板反推扫描规则、双模式自定义扫描正则、多规则优先级、
 * ReDoS 步数保护、配置 JSON 编解码以及有界子目录递归枚举。
 */
class DownloadNamingAndScanRulesTest {

    @Test
    fun validateDownloadNameTemplateEnforcesRequiredTokensAndSafety() {
        assertTrue(validateDownloadNameTemplate(DEFAULT_DOWNLOAD_NAME_TEMPLATE) is DownloadTemplateValidationResult.Valid)
        assertTrue(validateDownloadNameTemplate("{author} - {title} [{id}]") is DownloadTemplateValidationResult.Valid)
        assertTrue(validateDownloadNameTemplate("{date}_{author_id}_{title}_{id}_{quality}") is DownloadTemplateValidationResult.Valid)

        assertEquals(
            DownloadTemplateError.BLANK,
            (validateDownloadNameTemplate("   ") as DownloadTemplateValidationResult.Invalid).error,
        )
        assertEquals(
            DownloadTemplateError.FORBIDDEN_PATH_SEPARATOR,
            (validateDownloadNameTemplate("{author}/{title} [{id}]") as DownloadTemplateValidationResult.Invalid).error,
        )
        assertEquals(
            DownloadTemplateError.UNMATCHED_BRACE,
            (validateDownloadNameTemplate("{title} [{id") as DownloadTemplateValidationResult.Invalid).error,
        )
        assertEquals(
            DownloadTemplateError.UNMATCHED_BRACE,
            (validateDownloadNameTemplate("{title} [{id}]}") as DownloadTemplateValidationResult.Invalid).error,
        )
        assertEquals(
            DownloadTemplateError.UNKNOWN_PLACEHOLDER,
            (validateDownloadNameTemplate("{title} [{id}] [{foo}]") as DownloadTemplateValidationResult.Invalid).error,
        )
        assertEquals(
            DownloadTemplateError.MISSING_TITLE,
            (validateDownloadNameTemplate("Iwara - [{id}]") as DownloadTemplateValidationResult.Invalid).error,
        )
        assertEquals(
            DownloadTemplateError.MISSING_ID,
            (validateDownloadNameTemplate("Iwara - {title}") as DownloadTemplateValidationResult.Invalid).error,
        )
        assertEquals(
            DownloadTemplateError.ADJACENT_PLACEHOLDERS,
            (validateDownloadNameTemplate("{title}{id}") as DownloadTemplateValidationResult.Invalid).error,
        )
    }

    @Test
    fun buildDownloadFileNameSupportsAllPlaceholdersFallbacksAndPreservesIdUnderTruncation() {
        val input =
            DownloadFileNameInput(
                title = "Dance Stage 4K",
                resourceId = "ox1pVQB5CC2Vxw",
                quality = "source",
                authorName = "Alice MMD",
                authorId = "alice_mmd",
                publishedAtEpochSeconds = 1_741_305_600L, // 2025-03-07 UTC
                fallbackDate = LocalDate.of(2026, 1, 1),
            )
        assertEquals(
            "2025-03-07 - Alice MMD (alice_mmd) - Dance Stage 4K [ox1pVQB5CC2Vxw] [Source].mp4",
            buildDownloadFileName(
                input = input,
                template = "{date} - {author} ({author_id}) - {title} [{id}] [{quality}]",
            ),
        )

        // 作者名缺失时回退 authorId，发布时间缺失时回退 fallbackDate
        val missingOptional =
            DownloadFileNameInput(
                title = "Only Title",
                resourceId = "vidAbc12345",
                quality = "540",
                authorName = "",
                authorId = "creator_handle",
                publishedAtEpochSeconds = 0L,
                fallbackDate = LocalDate.of(2026, 5, 20),
            )
        assertEquals(
            "2026-05-20 - creator_handle - Only Title [vidAbc12345].mp4",
            buildDownloadFileName(
                input = missingOptional,
                template = "{date} - {author} - {title} [{id}]",
            ),
        )

        // 超长静态前缀+标题+作者时，总字节受限且 ID 必须完整保留
        val extremeTemplate = "${"Prefix_".repeat(15)}{author} - {title} [{id}] [{quality}]"
        val longInput =
            DownloadFileNameInput(
                title = "超长中文视频标题".repeat(15),
                resourceId = "KeepThisExactId99",
                quality = "source",
                authorName = "超长作者名称".repeat(10),
            )
        val built = buildDownloadFileName(longInput, extremeTemplate)
        assertTrue("总文件名 UTF-8 字节数不得超过 255", built.toByteArray(Charsets.UTF_8).size <= 255)
        assertTrue("视频 ID 绝不可被截断", built.contains("[KeepThisExactId99]"))
    }

    @Test
    fun customDownloadTemplateAutoDerivesReversibleScanRule() {
        val templates =
            listOf(
                "{author} - {title} [{id}] [{quality}]",
                "{date} - {author} - {title} [{id}]",
                "{title}_{id}_{quality}",
                "Iwara: {title} ({id})", // 含非法字符 `:`，落盘净化为 `_`，反推规则应能自动匹配
            )
        val sample =
            DownloadFileNameInput(
                title = "[MMD] 作品 (Special)",
                resourceId = "ox1pVQB5CC2Vxw",
                quality = "540",
                authorName = "Creator",
                authorId = "creator_1",
                publishedAtEpochSeconds = 1_741_305_600L,
            )

        for (template in templates) {
            val fileName = buildDownloadFileName(sample, template)
            val engine = DownloadScanRuleEngine(downloadTemplate = template)
            val matched = engine.matchFileName(fileName)
            assertNotNull("模板 $template 生成的文件 $fileName 应被自动反推规则识别", matched)
            assertEquals(MatchedScanRuleSource.DownloadTemplate, matched!!.source)
            assertEquals("ox1pVQB5CC2Vxw", matched.parsed.resourceId)
            assertEquals("[MMD] 作品 (Special)", matched.parsed.title)
            if (template.contains("{quality}")) {
                assertEquals("540", matched.parsed.quality)
            } else {
                assertEquals("", matched.parsed.quality)
            }
        }
    }

    @Test
    fun customTemplateAndRegexScanRulesParseMixedFormatsWithPriorityAndRedosGuard() {
        val underscoreRule =
            CustomScanRule(
                id = "r1",
                pattern = "{title}_{id}",
                mode = ScanRuleMode.TEMPLATE,
            )
        val regexShorthandRule =
            CustomScanRule(
                id = "r2",
                pattern = """^.+?\s+-\s+{title}\s*\({id}\)(?:\s*\[{quality}\])?$""",
                mode = ScanRuleMode.REGEX,
            )
        val nativeNamedGroupRule =
            CustomScanRule(
                id = "r3",
                pattern = """^(?<id>[A-Za-z0-9]{6,32})\s*--\s*(?<title>.+)$""",
                mode = ScanRuleMode.REGEX,
            )

        val engine =
            DownloadScanRuleEngine(
                downloadTemplate = "{author} - {title} [{id}]",
                customRules = listOf(underscoreRule, regexShorthandRule, nativeNamedGroupRule),
            )

        val m1 = engine.matchFileName("A_B_C_abc123XYZ (1).mp4")
        assertNotNull(m1)
        assertEquals(MatchedScanRuleSource.Custom(underscoreRule), m1!!.source)
        assertEquals("A_B_C", m1.parsed.title)
        assertEquals("abc123XYZ", m1.parsed.resourceId)

        val m2 = engine.matchFileName("yt-dlp - Cool Dance (ox1pVQB5CC2Vxw) [Source].mkv")
        assertNotNull(m2)
        assertEquals(MatchedScanRuleSource.Custom(regexShorthandRule), m2!!.source)
        assertEquals("Cool Dance", m2.parsed.title)
        assertEquals("ox1pVQB5CC2Vxw", m2.parsed.resourceId)
        assertEquals("source", m2.parsed.quality)

        val m3 = engine.matchFileName("vid987654 -- Native Title.webm")
        assertNotNull(m3)
        assertEquals(MatchedScanRuleSource.Custom(nativeNamedGroupRule), m3!!.source)
        assertEquals("Native Title", m3.parsed.title)
        assertEquals("vid987654", m3.parsed.resourceId)

        // Source 画质标签不可被误判为视频 ID
        assertEquals(false, isValidIwaraResourceId("Source"))

        // 兜底识别当前下载模板与官网默认格式
        val mTemplate = engine.matchFileName("Alice - My Video [vidTemplate12].mp4")
        assertNotNull(mTemplate)
        assertEquals(MatchedScanRuleSource.DownloadTemplate, mTemplate!!.source)

        val mOfficial = engine.matchFileName("Iwara - Official Video [vidOfficial99] [360].mp4")
        assertNotNull(mOfficial)
        assertEquals(MatchedScanRuleSource.OfficialDefault, mOfficial!!.source)
        assertEquals("360", mOfficial.parsed.quality)

        // 校验后行断言不误判为命名组，且灾难性回溯正则在步数上限内安全中止不卡死
        assertEquals(
            ScanRuleError.MISSING_ID_GROUP,
            (validateAndCompileScanRule("""(?<=prefix)(?<title>.+)""", ScanRuleMode.REGEX) as ScanRuleValidationResult.Invalid).error,
        )
        val evilCompiled =
            (validateAndCompileScanRule("""^(?<title>(a+)+)_(?<id>[A-Za-z0-9]{6,32})!$""", ScanRuleMode.REGEX)
                as ScanRuleValidationResult.Valid).compiled
        assertNull(evilCompiled.matchStem("${"a".repeat(35)}_abc123XYZ"))
    }

    @Test
    fun preferencesJsonSerializationHandlesRoundTripDeduplicationAndCorruptPayload() {
        val rules =
            listOf(
                CustomScanRule("1", "{author} - {title} [{id}]", ScanRuleMode.TEMPLATE),
                CustomScanRule("2", "{title} \\[{id}\\]", ScanRuleMode.REGEX),
            )
        val encoded = DownloadNamingPreferences.encodeCustomScanRules(rules)
        assertEquals(rules, DownloadNamingPreferences.decodeCustomScanRules(encoded))

        val withDuplicate =
            rules +
                CustomScanRule("3", " {author} - {title} [{id}] ", ScanRuleMode.TEMPLATE) +
                CustomScanRule("4", "{AUTHOR}  -  {TITLE} [{ID}]", ScanRuleMode.TEMPLATE)
        assertEquals(
            rules,
            DownloadNamingPreferences.decodeCustomScanRules(
                DownloadNamingPreferences.encodeCustomScanRules(withDuplicate)
            ),
        )
        assertEquals(emptyList<CustomScanRule>(), DownloadNamingPreferences.decodeCustomScanRules("{corrupted"))
        assertEquals(
            DEFAULT_DOWNLOAD_NAME_TEMPLATE,
            DownloadNamingPreferences.normalizeStoredDownloadTemplate("{missing_id_only_title}"),
        )
    }

    @Test
    fun collectLegacyDirectoryFilesSupportsBoundedRecursiveSubfolders() {
        val root = Files.createTempDirectory("awara_scan_test").toFile()
        try {
            val topFile = File(root, "Iwara - Top [topVid1234] [Source].mp4").apply { writeBytes(ByteArray(16)) }
            val subDir = File(root, "CreatorA").apply { mkdirs() }
            val subFile = File(subDir, "CreatorA - Nested [subVid5678].mkv").apply { writeBytes(ByteArray(16)) }
            val hiddenDir = File(root, ".hidden").apply { mkdirs() }
            File(hiddenDir, "Iwara - Hidden [hidVid9999] [Source].mp4").apply { writeBytes(ByteArray(16)) }
            val deepDir = File(subDir, "lvl2").apply { mkdirs() }
            File(deepDir, "Iwara - TooDeep [deepVid000] [Source].mp4").apply { writeBytes(ByteArray(16)) }

            val singleLevel =
                DownloadDirectoryEnumerator.collectLegacyDirectoryFiles(
                    rootDir = root,
                    includeSubfolders = false,
                    maxDepth = 1,
                    uriForFile = { it.toURI().toString() },
                )
            assertEquals(listOf(topFile.name), singleLevel.map { it.displayName })

            val recursiveDepth1 =
                DownloadDirectoryEnumerator.collectLegacyDirectoryFiles(
                    rootDir = root,
                    includeSubfolders = true,
                    maxDepth = 1,
                    uriForFile = { it.toURI().toString() },
                )
            assertEquals(setOf(topFile.name, subFile.name), recursiveDepth1.map { it.displayName }.toSet())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun folderScannerAppliesConfiguredCustomRulesAndForwardsIncludeSubfolders() = runBlocking {
        var receivedIncludeSubfolders: Boolean? = null
        val importedTitles = mutableListOf<String>()
        val fakeDataSource =
            object : DownloadScanDataSource {
                override suspend fun scanLocalDirectory(
                    treeUriString: String?,
                    includeSubfolders: Boolean,
                ): LocalDirectoryScanSnapshot {
                    receivedIncludeSubfolders = includeSubfolders
                    return LocalDirectoryScanSnapshot(
                        files =
                            listOf(
                                ScannedFileCandidate(
                                    uriString = "content://saf/mixed1",
                                    displayName = "Alice - Mixed Custom [customId123].mkv",
                                    sizeBytes = 2048L,
                                    lastModifiedMillis = Instant.now().toEpochMilli(),
                                ),
                                ScannedFileCandidate(
                                    uriString = "content://saf/mixed2",
                                    displayName = "Iwara - Official One [officialId45] [Source].mp4",
                                    sizeBytes = 4096L,
                                    lastModifiedMillis = Instant.now().toEpochMilli(),
                                ),
                            ),
                        existingItems = emptyList(),
                    )
                }

                override suspend fun inspectLocalVideo(
                    uriString: String,
                    extractMediaInfo: Boolean,
                ): LocalVideoInspection =
                    LocalVideoInspection(
                        exists = true,
                        mediaInfo = ProbedVideoMediaInfo(durationMs = 30_000L, width = 1920, height = 1080),
                    )

                override suspend fun fetchOnlineVideo(resourceId: String): Video =
                    error("unused in sync assertions")

                override suspend fun syncRepository(
                    operations: ScanRepositorySync
                ): ScanRepositorySyncResult {
                    importedTitles += operations.newItems.map { "${it.resourceId}:${it.title}:${it.quality}" }
                    return ScanRepositorySyncResult(insertedIds = emptyList())
                }
            }

        val scanner =
            DownloadFolderScanner(
                dataSource = fakeDataSource,
                readNamingConfig = {
                    DownloadNamingConfig(
                        downloadTemplate = DEFAULT_DOWNLOAD_NAME_TEMPLATE,
                        customScanRules =
                            listOf(
                                CustomScanRule(
                                    id = "c1",
                                    pattern = "{author} - {title} [{id}]",
                                    mode = ScanRuleMode.TEMPLATE,
                                )
                            ),
                    )
                },
            )

        val summary = scanner.scanAndImport(treeUriString = "content://saf/root", includeSubfolders = true)
        assertEquals(true, receivedIncludeSubfolders)
        assertEquals(2, summary.newlyImportedCount)
        assertEquals(
            listOf("customId123:Mixed Custom:source", "officialId45:Official One:source"),
            importedTitles,
        )
    }
}
