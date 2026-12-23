package me.rerere.awara.ui.theme

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import java.io.File
import me.rerere.awara.ui.theme.icon.AwaraIconPack
import me.rerere.awara.ui.theme.icon.AwaraIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验内置双套矢量图标、标题字体与第三方许可证素材的完整性。
 */
class AwaraIconAndFontAssetTest {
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

    private fun collectVectorPaths(group: VectorGroup): List<VectorPath> {
        val result = mutableListOf<VectorPath>()
        for (node in group) {
            when (node) {
                is VectorPath -> result.add(node)
                is VectorGroup -> result.addAll(collectVectorPaths(node))
            }
        }
        return result
    }

    private fun assertValidIconVector(
        icon: ImageVector,
        label: String,
    ) {
        assertEquals("$label 默认宽度应为 24dp", 24.dp, icon.defaultWidth)
        assertEquals("$label 默认高度应为 24dp", 24.dp, icon.defaultHeight)
        assertTrue("$label 视口宽度必须大于 0", icon.viewportWidth > 0f)
        assertTrue("$label 视口高度必须大于 0", icon.viewportHeight > 0f)
        val paths = collectVectorPaths(icon.root)
        assertTrue("$label 至少应包含一条矢量路径", paths.isNotEmpty())
        assertTrue(
            "$label 每条矢量路径都应包含有效的绘图指令节点",
            paths.all { it.pathData.isNotEmpty() },
        )
    }

    @Test
    fun allCatalogIconsBuildValidVectorsInBothPacks() {
        val catalog = AwaraIcons.catalog
        assertTrue("语义图标清单不应为空", catalog.isNotEmpty())
        assertEquals(
            "语义图标名称必须唯一",
            catalog.size,
            catalog.map { it.name }.toSet().size,
        )

        val materialSet = AwaraIcons.forPack(AwaraIconPack.MaterialSymbols)
        val phosphorSet = AwaraIcons.forPack(AwaraIconPack.Phosphor)

        for (entry in catalog) {
            val msRegular = entry.resolve(materialSet)
            val phRegular = entry.resolve(phosphorSet)
            assertValidIconVector(msRegular, "MaterialSymbols.${entry.name}")
            assertValidIconVector(phRegular, "Phosphor.${entry.name}")
            assertNotEquals(
                "${entry.name} 的两套图标应使用各自独立的实现",
                msRegular.name,
                phRegular.name,
            )

            if (entry.hasFilled) {
                val resolveFilled = entry.resolveFilled
                assertNotNull("${entry.name} 声明包含实心变体但未提供解析函数", resolveFilled)
                val msFilled = resolveFilled!!.invoke(materialSet)
                val phFilled = resolveFilled.invoke(phosphorSet)
                assertValidIconVector(msFilled, "MaterialSymbols.${entry.name}Filled")
                assertValidIconVector(phFilled, "Phosphor.${entry.name}Filled")
                assertNotEquals(
                    "Phosphor.${entry.name} 的描边与实心应为不同矢量",
                    phRegular.name,
                    phFilled.name,
                )
            }
        }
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

        val coveredKeys = AwaraIcons.catalog.mapNotNull { it.prototypeKey }.toSet()
        val missingKeys = prototypeKeys - coveredKeys
        assertEquals("Material 3 原型 icons.js 的全部用途名都必须被覆盖", emptySet<String>(), missingKeys)
    }

    @Test
    fun fontAndThirdPartyLicensesAreBundled() {
        val repoRoot = findRepoRoot()

        val fontFile = File(repoRoot, "app/src/main/res/font/plus_jakarta_sans.ttf")
        assertTrue("应打包 Plus Jakarta Sans 字体文件", fontFile.isFile)
        assertTrue("Plus Jakarta Sans 字体文件体积异常偏小", fontFile.length() > 100_000L)

        // 确认字体族声明可正常访问
        assertNotNull(AwaraFonts.Brand)
        assertNotNull(AwaraFonts.Plain)
        assertNotNull(AwaraFonts.Mono)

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
