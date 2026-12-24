package me.rerere.awara.ui.page

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面只能用 `ui/component/awara` 里的共享组件，不能直接引用 Material3，否则切换界面风格时这部分不会变。
 *
 * 还没重做的页面列在 `material3-page-exemptions.txt` 里，每重做一个就删掉对应的一行。
 */
class PageMaterial3UsageTest {
    private val pageDirectory = File("src/main/java/me/rerere/awara/ui/page")

    private val exemptions =
        requireNotNull(javaClass.classLoader?.getResource("material3-page-exemptions.txt"))
            .readText()
            .lines()
            .filter { it.isNotBlank() }

    private val filesUsingMaterial3 =
        pageDirectory
            .walk()
            .filter { it.extension == "kt" && "androidx.compose.material3" in it.readText() }
            .map { it.relativeTo(pageDirectory).invariantSeparatorsPath }
            .toSet()

    @Test
    fun pagesDoNotUseMaterial3Directly() {
        assertTrue("找不到页面目录：${pageDirectory.absolutePath}", pageDirectory.isDirectory)
        assertEquals(
            "这些页面直接引用了 Material3，请改用 ui/component/awara 里的共享组件",
            emptySet<String>(),
            filesUsingMaterial3 - exemptions.toSet(),
        )
    }

    @Test
    fun exemptionsOnlyListFilesStillUsingMaterial3() {
        assertEquals(
            "这些文件已经不再引用 Material3 或已经删除，请从 material3-page-exemptions.txt 里删掉",
            emptySet<String>(),
            exemptions.toSet() - filesUsingMaterial3,
        )
        assertEquals("名单里有重复的行", exemptions.distinct(), exemptions)
    }

    @Test
    fun experimentalMaterial3ExpressiveApiStaysInsideSharedControls() {
        val sourceRoot = File("src/main/java")
        val allowedPrefix = "me/rerere/awara/ui/component/awara/"
        val forbiddenTokens =
            listOf(
                "ExperimentalMaterial3ExpressiveApi",
                "ContainedLoadingIndicator",
                "androidx.compose.material3.LoadingIndicator",
                "MaterialShapes",
            )
        val violations =
            sourceRoot
                .walk()
                .filter { it.extension == "kt" }
                .map { it to it.relativeTo(sourceRoot).invariantSeparatorsPath }
                .filterNot { (_, path) -> path.startsWith(allowedPrefix) }
                .filter { (file, _) ->
                    val content = file.readText()
                    forbiddenTokens.any { token -> token in content }
                }
                .map { (_, path) -> path }
                .toList()
        assertEquals(
            "实验性的 Material3 接口只允许在 ui/component/awara 共享组件内部使用",
            emptyList<String>(),
            violations,
        )
    }
}
