package me.rerere.awara.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import me.rerere.awara.R

/**
 * 重新设计素材字体族定义。
 *
 * - [Brand] 使用内置的 Plus Jakarta Sans 可变字体（提供 Regular 至 ExtraBold 五档字重，
 *   对应 Material 3 Expressive 原型的 Display / Headline / Title Large 与数值强调槽位）；
 *   中文与日文字符不在该字形范围内，渲染时由系统字体回退链路自动接管。
 * - [Plain] 使用系统默认无衬线字体，确保中文、日文与常规正文直接使用系统字体。
 * - [Mono] 使用系统等宽字体，用于代码、调试信息与规则表达式。
 */
@OptIn(ExperimentalTextApi::class)
object AwaraFonts {
    val Brand: FontFamily =
        FontFamily(
            Font(
                resId = R.font.plus_jakarta_sans,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400)),
            ),
            Font(
                resId = R.font.plus_jakarta_sans,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500)),
            ),
            Font(
                resId = R.font.plus_jakarta_sans,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(600)),
            ),
            Font(
                resId = R.font.plus_jakarta_sans,
                weight = FontWeight.Bold,
                variationSettings = FontVariation.Settings(FontVariation.weight(700)),
            ),
            Font(
                resId = R.font.plus_jakarta_sans,
                weight = FontWeight.ExtraBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(800)),
            ),
        )

    val Plain: FontFamily = FontFamily.SansSerif

    val Mono: FontFamily = FontFamily.Monospace
}
