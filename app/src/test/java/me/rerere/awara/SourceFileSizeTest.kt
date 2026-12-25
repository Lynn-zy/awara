package me.rerere.awara

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 源文件体积提醒，规则和目的见 `AGENTS.md`「代码组织」。
 *
 * 只做一件事、拆开更难读的文件可以保留，排定要重做的旧界面可以暂缓，
 * 都在 `large-file-exemptions.txt` 按「路径 | 理由」各占一行写明。
 */
class SourceFileSizeTest {
    private val sourceRoot = File("src/main/java/me/rerere/awara")

    private val exemptionReasons =
        requireNotNull(javaClass.classLoader?.getResource("large-file-exemptions.txt"))
            .readText()
            .lines()
            .filter { it.isNotBlank() }
            .associate { it.substringBefore("|").trim() to it.substringAfter("|", "").trim() }

    private val largeFiles =
        sourceRoot
            .walk()
            .filter { it.extension == "kt" }
            .associate { it.relativeTo(sourceRoot).invariantSeparatorsPath to countCodeLines(it.readText()) }
            .filter { (path, lines) -> lines > MAX_CODE_LINES && !path.startsWith("ui/page/lab/") }

    @Test
    fun largeFilesAreSplitOrExplained() {
        assertTrue("找不到源码目录：${sourceRoot.absolutePath}", sourceRoot.isDirectory)
        assertEquals(
            "这些文件的纯代码超过 $MAX_CODE_LINES 行。先看是不是混了几件事：是就按职责拆开；" +
                "只做一件事、拆开更难读，或是排定要重做的旧界面，就写进 large-file-exemptions.txt 并说明理由",
            emptyMap<String, Int>(),
            largeFiles - exemptionReasons.keys,
        )
    }

    @Test
    fun exemptionsAreStillNeededAndExplained() {
        assertEquals(
            "这些文件已经不超过 $MAX_CODE_LINES 行或已经删除，请从 large-file-exemptions.txt 里删掉",
            emptySet<String>(),
            exemptionReasons.keys - largeFiles.keys,
        )
        assertEquals(
            "名单里的文件要写明保留的理由",
            emptySet<String>(),
            exemptionReasons.filterValues { it.isEmpty() }.keys,
        )
    }

    @Test
    fun codeLinesExcludeCommentsBlankLinesAndImports() {
        val source =
            """
            package me.rerere.awara

            import java.io.File

            /**
             * 说明
             */
            class Sample {
                // 原因
                /* 单行块注释 */
                val mimeType = "video/*" // 行尾注释不影响这一行

                val next = 1
                val player = open(
                    /* source = */ null,
                )
            }
            """
                .trimIndent()

        assertEquals(7, countCodeLines(source))
    }

    private fun countCodeLines(source: String): Int {
        var insideBlockComment = false
        return source.lineSequence().map { it.trim() }.count { line ->
            // 只认行首的注释开头，字符串里的 "video/*" 不算
            if (!insideBlockComment && line.startsWith("/*")) insideBlockComment = true
            val code =
                when {
                    !insideBlockComment -> line
                    "*/" in line -> line.substringAfter("*/").trim()
                    else -> ""
                }
            if (insideBlockComment && "*/" in line) insideBlockComment = false
            code.isNotEmpty() &&
                !code.startsWith("//") &&
                !code.startsWith("import ") &&
                !code.startsWith("package ")
        }
    }

    private companion object {
        const val MAX_CODE_LINES = 700
    }
}
