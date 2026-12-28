package me.rerere.awara.ui.style

import android.annotation.SuppressLint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.google.android.material.color.utilities.CorePalette
import kotlin.math.roundToInt
import me.rerere.awara.ui.theme.WallpaperPalette
import me.rerere.awara.ui.theme.wallpaperColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** 深浅两套静态与壁纸取色方案的文字与成对颜色均满足 WCAG AA >= 4.5:1，且壁纸色板不再回退默认紫色描边。 */
class AwaraColorsTest {
    @Test
    fun pairedColorsAndBodyTextAreReadableAcrossAllSchemes() {
        val schemes =
            buildList {
                for (darkTheme in listOf(false, true)) {
                    val mode = if (darkTheme) "深色" else "浅色"
                    add("Material3 静态 $mode" to material3Tokens(darkTheme, wallpaper = false).colors)
                    add("Material3 原型壁纸 $mode" to material3Tokens(darkTheme, wallpaper = true).colors)
                    add("Apple 静态 $mode" to appleTokens(darkTheme, wallpaper = false).colors)
                    add("Apple 原型壁纸 $mode" to appleTokens(darkTheme, wallpaper = true).colors)
                }
            }

        val unreadable = schemes.flatMap { (label, colors) -> findUnreadablePairs(label, colors) }
        assertEquals(emptyList<String>(), unreadable)
    }

    @Test
    fun systemWallpaperPalettesMeetWcagAaAcrossDiverseHues() {
        val seeds =
            listOf(
                "海蓝" to 0xFF005FA8.toInt(),
                "鼠尾草青" to 0xFF006A5E.toInt(),
                "绯红" to 0xFFB3261E.toInt(),
                "暖琥珀" to 0xFFC57B00.toInt(),
                "紫罗兰" to 0xFF6750A4.toInt(),
                "中性灰" to 0xFF60656C.toInt(),
            )
        val unreadable =
            seeds.flatMap { (name, seed) ->
                val palette = paletteFromSeed(seed)
                listOf(false, true).flatMap { darkTheme ->
                    val mode = if (darkTheme) "深色" else "浅色"
                    val m3Colors = material3Tokens(darkTheme, wallpaper = true, wallpaperPalette = palette).colors
                    val appleColors = appleTokens(darkTheme, wallpaper = true, wallpaperPalette = palette).colors
                    findUnreadablePairs("Material3 系统壁纸($name) $mode", m3Colors) +
                        findUnreadablePairs("Apple 系统壁纸($name) $mode", appleColors)
                }
            }

        assertEquals(emptyList<String>(), unreadable)
    }

    @Test
    fun wallpaperColorSchemeUsesNeutralPaletteForOutlineVariant() {
        val palette = paletteFromSeed(0xFF006A5E.toInt())
        val light = wallpaperColorScheme(palette, lightMode = true)
        val dark = wallpaperColorScheme(palette, lightMode = false)

        assertEquals(palette.neutral2_200, light.outlineVariant)
        assertEquals(palette.neutral2_700, dark.outlineVariant)
    }

    private fun findUnreadablePairs(schemeLabel: String, colors: AwaraColors): List<String> =
        colors.checkedPairs().mapNotNull { (name, foreground, background) ->
            val resolvedBg =
                if (background.alpha < 1f) background.compositeOver(colors.card) else background
            val resolvedFg =
                if (foreground.alpha < 1f) foreground.compositeOver(resolvedBg) else foreground
            val ratio = contrast(resolvedFg, resolvedBg)
            "$schemeLabel $name：$ratio".takeIf { ratio < 4.5 }
        }

    private fun AwaraColors.checkedPairs(): List<Triple<String, Color, Color>> =
        listOf(
            Triple("label on background", label, background),
            Triple("label on card", label, card),
            Triple("label on bar", label, bar),
            Triple("label on fillSecondary", label, fillSecondary),
            Triple("labelSecondary on background", labelSecondary, background),
            Triple("labelSecondary on card", labelSecondary, card),
            Triple("labelSecondary on bar", labelSecondary, bar),
            Triple("labelSecondary on fillSecondary", labelSecondary, fillSecondary),
            Triple("accent on background", accent, background),
            Triple("accent on card", accent, card),
            Triple("accent on bar", accent, bar),
            Triple("accentMuted on bar", accentMuted, bar),
            Triple("label on floating", label, floating),
            Triple("labelSecondary on floating", labelSecondary, floating),
            Triple("labelSecondary on fill", labelSecondary, fill),
            Triple("danger on background", danger, background),
            Triple("danger on card", danger, card),
            Triple("accentSoft", onAccentSoft, accentSoft),
            Triple("accentContainer", onAccentContainer, accentContainer),
            Triple("accentFill", onAccent, accentFill),
            Triple("dangerFill", onDanger, dangerFill),
            Triple("dangerSoft", onDangerSoft, dangerSoft),
            Triple("warningSoft", onWarningSoft, warningSoft),
            Triple("successSoft", onSuccessSoft, successSoft),
            Triple("highlightSoft", onHighlightSoft, highlightSoft),
            Triple("likeSoft", onLikeSoft, likeSoft),
            Triple("roleAdminSoft", onRoleAdminSoft, roleAdminSoft),
            Triple("roleModeratorSoft", onRoleModeratorSoft, roleModeratorSoft),
            Triple("rolePremiumSoft", onRolePremiumSoft, rolePremiumSoft),
            Triple("snackbar", onSnackbar, snackbar),
            Triple("snackbarAccent", snackbarAccent, snackbar),
        )

    @SuppressLint("RestrictedApi")
    private fun paletteFromSeed(seedColor: Int): WallpaperPalette {
        val core = CorePalette.of(seedColor)
        return WallpaperPalette(
            accent1_0 = Color(core.a1.tone(100)),
            accent1_100 = Color(core.a1.tone(90)),
            accent1_200 = Color(core.a1.tone(80)),
            accent1_600 = Color(core.a1.tone(40)),
            accent1_700 = Color(core.a1.tone(30)),
            accent1_800 = Color(core.a1.tone(20)),
            accent1_900 = Color(core.a1.tone(10)),
            accent2_0 = Color(core.a2.tone(100)),
            accent2_100 = Color(core.a2.tone(90)),
            accent2_200 = Color(core.a2.tone(80)),
            accent2_600 = Color(core.a2.tone(40)),
            accent2_700 = Color(core.a2.tone(30)),
            accent2_800 = Color(core.a2.tone(20)),
            accent2_900 = Color(core.a2.tone(10)),
            accent3_0 = Color(core.a3.tone(100)),
            accent3_100 = Color(core.a3.tone(90)),
            accent3_200 = Color(core.a3.tone(80)),
            accent3_600 = Color(core.a3.tone(40)),
            accent3_700 = Color(core.a3.tone(30)),
            accent3_800 = Color(core.a3.tone(20)),
            accent3_900 = Color(core.a3.tone(10)),
            neutral1_0 = Color(core.n1.tone(100)),
            neutral1_10 = Color(core.n1.tone(99)),
            neutral1_50 = Color(core.n1.tone(95)),
            neutral1_100 = Color(core.n1.tone(90)),
            neutral1_800 = Color(core.n1.tone(20)),
            neutral1_900 = Color(core.n1.tone(10)),
            neutral1_1000 = Color(core.n1.tone(0)),
            neutral2_100 = Color(core.n2.tone(90)),
            neutral2_200 = Color(core.n2.tone(80)),
            neutral2_400 = Color(core.n2.tone(60)),
            neutral2_500 = Color(core.n2.tone(50)),
            neutral2_700 = Color(core.n2.tone(30)),
        )
    }

    /** 对比度，保留两位小数。 */
    private fun contrast(first: Color, second: Color): Double {
        val lighter = maxOf(first.luminance(), second.luminance())
        val darker = minOf(first.luminance(), second.luminance())
        return ((lighter + 0.05) / (darker + 0.05) * 100).roundToInt() / 100.0
    }
}
