package me.rerere.awara.ui.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Test

/** 成对的底色和前景色放在卡片上时，对比度不低于 WCAG AA 对正文的要求。 */
class AwaraColorsTest {
    @Test
    fun pairedColorsAreReadable() {
        val unreadable =
            listOf(false, true)
                .flatMap { darkTheme -> listOf(material3Tokens(darkTheme), appleTokens(darkTheme)) }
                .flatMapIndexed { index, tokens ->
                    val colors = tokens.colors
                    colors.pairs().mapNotNull { (name, foreground, background) ->
                        val ratio = contrast(foreground, background.compositeOver(colors.card))
                        "${tokens.style} ${if (index < 2) "浅色" else "深色"} $name：$ratio"
                            .takeIf { ratio < 4.5 }
                    }
                }
        assertEquals(emptyList<String>(), unreadable)
    }

    private fun AwaraColors.pairs(): List<Triple<String, Color, Color>> =
        listOf(
            Triple("accentSoft", onAccentSoft, accentSoft),
            Triple("accentContainer", onAccentContainer, accentContainer),
            Triple("accentFill", onAccent, accentFill),
            Triple("dangerFill", onDanger, dangerFill),
            Triple("dangerSoft", onDangerSoft, dangerSoft),
            Triple("warningSoft", onWarningSoft, warningSoft),
            Triple("successSoft", onSuccessSoft, successSoft),
            Triple("highlightSoft", onHighlightSoft, highlightSoft),
            Triple("likeSoft", onLikeSoft, likeSoft),
            Triple("snackbar", onSnackbar, snackbar),
            Triple("snackbarAccent", snackbarAccent, snackbar),
        )

    /** 对比度，保留两位小数。 */
    private fun contrast(first: Color, second: Color): Double {
        val lighter = maxOf(first.luminance(), second.luminance())
        val darker = minOf(first.luminance(), second.luminance())
        return ((lighter + 0.05) / (darker + 0.05) * 100).roundToInt() / 100.0
    }
}
