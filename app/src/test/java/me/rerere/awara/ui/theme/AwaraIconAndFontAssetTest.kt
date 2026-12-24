package me.rerere.awara.ui.theme

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import me.rerere.awara.ui.theme.icon.AwaraIconCatalog
import me.rerere.awara.ui.theme.icon.AwaraIconSet
import me.rerere.awara.ui.theme.icon.AwaraIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验内置双套矢量图标、标题字体与第三方许可证素材的完整性。
 */
class AwaraIconAndFontAssetTest {
    private val prototypeKeyToSemanticName: Map<String, String> =
        mapOf(
            "arrow-back" to "back",
            "arrow-bend-up-left" to "reply",
            "arrow-circle-down" to "downloading",
            "arrow-clockwise" to "refresh",
            "arrow-counter-clockwise" to "reset",
            "arrow-elbow-down-left" to "keyboardReturn",
            "arrow-fat-up" to "keyboardShift",
            "arrow-line-up" to "scrollToTop",
            "arrow-right" to "arrowForward",
            "arrow-square-out" to "openInNew",
            "arrow-up" to "arrowUp",
            "backspace" to "backspace",
            "battery-high" to "battery",
            "bell-simple" to "notifications",
            "books" to "library",
            "calendar-blank" to "calendar",
            "calendar-dots" to "dateRange",
            "caret-down" to "chevronDown",
            "caret-left" to "chevronLeft",
            "caret-right" to "chevronRight",
            "caret-up" to "chevronUp",
            "cell-signal-full" to "signal",
            "chat-circle" to "comment",
            "check" to "check",
            "check-circle" to "checkCircle",
            "clipboard-text" to "paste",
            "clock-counter-clockwise" to "history",
            "cloud-slash" to "cloudOff",
            "compass" to "discover",
            "copy" to "copy",
            "corners-in" to "fullscreenExit",
            "corners-out" to "fullscreen",
            "device-rotate" to "screenRotate",
            "dots-six-vertical" to "dragHandle",
            "dots-three" to "more",
            "dots-three-circle" to "moreCircle",
            "download-simple" to "download",
            "envelope-simple" to "message",
            "export" to "share",
            "eye" to "visibility",
            "eye-slash" to "visibilityOff",
            "fast-forward" to "fastForward",
            "file-video" to "videoFile",
            "film-strip" to "movie",
            "flask" to "lab",
            "folder" to "folder",
            "folder-open" to "folderOpen",
            "frame-corners" to "aspectRatio",
            "funnel" to "filter",
            "gear-six" to "settings",
            "github-logo" to "github",
            "globe-simple" to "language",
            "heart" to "like",
            "hourglass-medium" to "hourglass",
            "image" to "image",
            "images" to "images",
            "infinity" to "autoPlayNext",
            "info" to "info",
            "lightning" to "priorityStart",
            "link" to "link",
            "list-bullets" to "listView",
            "lock-simple" to "privateLock",
            "magnifying-glass" to "search",
            "microphone" to "microphone",
            "palette" to "palette",
            "paper-plane-right" to "send",
            "pause" to "pause",
            "pencil-simple" to "edit",
            "play" to "play",
            "play-circle" to "player",
            "playlist" to "playlist",
            "plus" to "add",
            "prohibit" to "block",
            "repeat" to "repeat",
            "repeat-once" to "repeatOne",
            "rewind" to "rewind",
            "skip-back" to "skipPrevious",
            "skip-forward" to "skipNext",
            "sliders-horizontal" to "tune",
            "smiley" to "emoji",
            "sort-ascending" to "sort",
            "speaker-high" to "volume",
            "squares-four" to "gridView",
            "stack" to "subscriptions",
            "style" to "interfaceStyle",
            "sun" to "brightness",
            "tag" to "tag",
            "trash" to "delete",
            "user" to "user",
            "user-check" to "userCheck",
            "user-circle" to "profile",
            "user-plus" to "userAdd",
            "users" to "users",
            "video-camera" to "video",
            "warning-circle" to "warning",
            "wifi-high" to "wifi",
            "wifi-slash" to "wifiOff",
            "x" to "close",
            "x-circle" to "cancel",
        )

    private fun findRepoRoot(): File {
        var current = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(current, "app/src/main/assets/licenses").isDirectory) {
                return current
            }
            current = current.parentFile ?: return current
        }
        error("无法定位仓库根目录，当前工作目录：${System.getProperty("user.dir")}")
    }

    private fun collectVectorPaths(group: VectorGroup): List<List<PathNode>> {
        val result = mutableListOf<List<PathNode>>()
        for (node in group) {
            when (node) {
                is VectorPath -> result.add(node.pathData)
                is VectorGroup -> result.addAll(collectVectorPaths(node))
            }
        }
        return result
    }

    private fun assertValidIconVector(
        icon: ImageVector,
        label: String,
    ): List<List<PathNode>> {
        assertEquals("$label 默认宽度应为 24dp", 24.dp, icon.defaultWidth)
        assertEquals("$label 默认高度应为 24dp", 24.dp, icon.defaultHeight)
        assertTrue("$label 视口宽度必须大于 0", icon.viewportWidth > 0f)
        assertTrue("$label 视口高度必须大于 0", icon.viewportHeight > 0f)
        val paths = collectVectorPaths(icon.root)
        assertTrue("$label 至少应包含一条矢量路径", paths.isNotEmpty())
        assertTrue(
            "$label 每条矢量路径都应包含有效的绘图指令节点",
            paths.all { it.isNotEmpty() },
        )
        return paths
    }

    @Test
    fun allCatalogIconsBuildValidVectorsAndMatchIconSetInterface() {
        val catalog = AwaraIconCatalog.entries
        assertTrue("语义图标清单不应为空", catalog.isNotEmpty())
        assertEquals(
            "语义图标名称必须唯一",
            catalog.size,
            catalog.map { it.name }.toSet().size,
        )

        val expectedGetterCount =
            AwaraIconSet::class.java.declaredMethods.count { method ->
                method.name.startsWith("get") &&
                    method.parameterCount == 0 &&
                    method.returnType == ImageVector::class.java
            }
        val catalogGetterCount = catalog.sumOf { if (it.hasFilled) 2 else 1 }
        assertEquals(
            "AwaraIconCatalog.entries 应完整收录 AwaraIconSet 的全部属性",
            expectedGetterCount,
            catalogGetterCount,
        )

        val materialSet = AwaraIcons.MaterialSymbols
        val phosphorSet = AwaraIcons.Phosphor

        assertNotEquals(
            "MaterialSymbols 的 error 与 cancel 应为不同图形",
            collectVectorPaths(materialSet.error.root),
            collectVectorPaths(materialSet.cancel.root),
        )
        assertNotEquals(
            "Phosphor 的 error 与 cancel 应为不同图形",
            collectVectorPaths(phosphorSet.error.root),
            collectVectorPaths(phosphorSet.cancel.root),
        )

        for (entry in catalog) {
            val msRegularPaths = assertValidIconVector(entry.resolve(materialSet), "MaterialSymbols.${entry.name}")
            val phRegularPaths = assertValidIconVector(entry.resolve(phosphorSet), "Phosphor.${entry.name}")
            assertNotEquals(
                "${entry.name} 的 Material Symbols 与 Phosphor 矢量路径不应相同",
                msRegularPaths,
                phRegularPaths,
            )

            val resolveFilled = entry.resolveFilled
            if (resolveFilled != null) {
                val msFilledPaths = assertValidIconVector(resolveFilled(materialSet), "MaterialSymbols.${entry.name}Filled")
                val phFilledPaths = assertValidIconVector(resolveFilled(phosphorSet), "Phosphor.${entry.name}Filled")
                assertNotEquals(
                    "Phosphor.${entry.name} 的描边与实心矢量路径应不同",
                    phRegularPaths,
                    phFilledPaths,
                )
                assertNotEquals(
                    "${entry.name}Filled 的两套矢量路径不应相同",
                    msFilledPaths,
                    phFilledPaths,
                )
            }
        }
        assertTrue("应包含原型中区分描边与实心的双态图标", catalog.any { it.hasFilled })
    }

    @Test
    fun prototypeIconMapKeysAreCompletelyCovered() {
        val repoRoot = findRepoRoot()
        val prototypeIconsJs = File(repoRoot, "docs/design/prototype/js/icons.js")
        assertTrue("应存在 Material 3 原型图标映射表", prototypeIconsJs.isFile)

        val keyPattern = Regex("""['"]?([a-z0-9-]+)['"]?\s*:\s*'[a-z0-9_]+'""")
        val prototypeKeys =
            keyPattern.findAll(prototypeIconsJs.readText(Charsets.UTF_8))
                .map { it.groupValues[1] }
                .toSet()
        assertTrue("原型图标映射表应包含有效条目", prototypeKeys.size >= 90)

        val missingKeys = prototypeKeys - prototypeKeyToSemanticName.keys
        assertEquals("Material 3 原型 icons.js 的全部用途名都必须有映射", emptySet<String>(), missingKeys)

        val catalogNames = AwaraIconCatalog.entries.map { it.name }.toSet()
        val unimplementedNames = prototypeKeyToSemanticName.values.toSet() - catalogNames
        assertEquals("全部原型映射用途名都必须在 AwaraIconCatalog.entries 中实现", emptySet<String>(), unimplementedNames)
    }

    @Test
    fun fontAndThirdPartyLicensesAreBundled() {
        val repoRoot = findRepoRoot()

        val fontFile = File(repoRoot, "app/src/main/res/font/plus_jakarta_sans.ttf")
        assertTrue("应打包 Plus Jakarta Sans 字体文件", fontFile.isFile)
        assertTrue("Plus Jakarta Sans 字体文件体积异常偏小", fontFile.length() > 100_000L)

        val brandFamily =
            requireNotNull(AwaraFonts.Brand as? FontListFontFamily) {
                "AwaraFonts.Brand 应为打包字体的 FontListFontFamily"
            }
        val registeredWeights = brandFamily.fonts.map { it.weight }.toSet()
        assertEquals(
            "Plus Jakarta Sans 应注册 400–800 五档字重",
            setOf(
                FontWeight.Normal,
                FontWeight.Medium,
                FontWeight.SemiBold,
                FontWeight.Bold,
                FontWeight.ExtraBold,
            ),
            registeredWeights,
        )
        assertEquals(FontFamily.SansSerif, AwaraFonts.Plain)
        assertEquals(FontFamily.Monospace, AwaraFonts.Mono)

        val licenseDir = File(repoRoot, "app/src/main/assets/licenses")
        val materialLicense = File(licenseDir, "LICENSE-MATERIAL-SYMBOLS.txt")
        val phosphorLicense = File(licenseDir, "LICENSE-PHOSPHOR.txt")
        val fontLicense = File(licenseDir, "LICENSE-PLUS-JAKARTA-SANS.txt")
        val noticeFile = File(licenseDir, "THIRD_PARTY_NOTICES.txt")

        assertTrue("应收录 Material Symbols 许可证", materialLicense.isFile)
        assertTrue("应收录 Phosphor 许可证", phosphorLicense.isFile)
        assertTrue("应收录 Plus Jakarta Sans 许可证", fontLicense.isFile)
        assertTrue("应收录第三方素材许可汇总说明", noticeFile.isFile)

        assertTrue(
            "Material Symbols 许可证应为 Apache 2.0",
            materialLicense.readText(Charsets.UTF_8).contains("Apache License"),
        )
        assertTrue(
            "Phosphor 许可证应为 MIT",
            phosphorLicense.readText(Charsets.UTF_8).contains("MIT License"),
        )
        assertTrue(
            "Plus Jakarta Sans 许可证应为 SIL OFL",
            fontLicense.readText(Charsets.UTF_8).contains("SIL OPEN FONT LICENSE"),
        )
    }
}
