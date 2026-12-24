package me.rerere.awara.ui.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import me.rerere.awara.ui.theme.AwaraFonts
import me.rerere.awara.ui.theme.icon.AwaraIcons

/** Material 3 风格的取值，来自 `docs/design/prototype`。 */
internal fun material3Tokens(darkTheme: Boolean): AwaraTokens =
    AwaraTokens(
        style = AwaraStyle.Material3,
        colors = if (darkTheme) DarkColors else LightColors,
        typography = MaterialTypography,
        shapes =
            AwaraShapes(
                extraSmall = 4.dp,
                small = 8.dp,
                medium = 12.dp,
                large = 16.dp,
                extraLarge = 20.dp,
                bubble = 20.dp,
                popup = 28.dp,
                sheet = 28.dp,
            ),
        spacing =
            AwaraSpacing(
                pageEdge = 16.dp,
                group = 20.dp,
                row = 2.dp,
                content = 12.dp,
                hairline = 1.dp,
            ),
        motion =
            AwaraMotion(
                page = AwaraSpring(0.34f, 0.88f),
                sheet = AwaraSpring(0.32f, 0.86f),
                popup = AwaraSpring(0.24f, 0.72f),
                popupOut = AwaraSpring(0.16f, 1f),
                control = AwaraSpring(0.23f, 0.70f),
                layout = AwaraSpring(0.32f, 0.80f),
                fade = AwaraSpring(0.16f, 1f),
                lift = AwaraSpring(0.24f, 0.68f),
                pop = AwaraSpring(0.30f, 0.56f),
                shake = AwaraSpring(0.26f, 0.25f),
            ),
        press =
            AwaraPress(cardScale = 0.98f, controlScale = 0.96f, iconScale = 0.9f, dimAlpha = 0.68f),
        icons = AwaraIcons.MaterialSymbols,
    )

private val LightColors =
    AwaraColors(
        background = Color(0xFFF7F8FA),
        backgroundPlain = Color(0xFFF7F8FA),
        card = Color(0xFFFFFFFF),
        cardNested = Color(0xFFE1E5EB),
        elevated = Color(0xFFE1E5EB),
        lifted = Color(0xFFD8DDE5),
        bar = Color(0xFFE9ECF0),
        label = Color(0xFF15171C),
        labelSecondary = Color(0xFF464A53),
        labelTertiary = Color(0xFF737780),
        labelQuaternary = Color(0x2142464E),
        separator = Color(0x2142464E),
        fill = Color(0xFFD8DDE5),
        fillSecondary = Color(0xFFE1E5EB),
        fillTertiary = Color(0xFFE9ECF0),
        fillQuaternary = Color(0xFFF0F2F5),
        pressed = Color(0x1715171C),
        accent = Color(0xFF005FA8),
        accentSoft = Color(0xFFC6DCF8),
        onAccentSoft = Color(0xFF0C1F35),
        accentFill = Color(0xFF005FA8),
        onAccent = Color(0xFFFFFFFF),
        danger = Color(0xFFBA1A1A),
        dangerFill = Color(0xFFBA1A1A),
        onDanger = Color(0xFFFFFFFF),
        warning = Color(0xFF8A5000),
        success = Color(0xFF1B6738),
        highlight = Color(0xFF6C4A94),
        like = Color(0xFFB61C58),
        teal = Color(0xFF006879),
        neutral = Color(0xFF737780),
        scrim = Color(0x57000000),
    )

private val DarkColors =
    AwaraColors(
        background = Color(0xFF000000),
        backgroundPlain = Color(0xFF000000),
        card = Color(0xFF141416),
        cardNested = Color(0xFF232327),
        elevated = Color(0xFF232327),
        lifted = Color(0xFF2D2D32),
        bar = Color(0xFF1A1A1D),
        label = Color(0xFFF2F2F5),
        labelSecondary = Color(0xFFA1A1AA),
        labelTertiary = Color(0xFF71717A),
        labelQuaternary = Color(0x1CFFFFFF),
        separator = Color(0x1CFFFFFF),
        fill = Color(0xFF2D2D32),
        fillSecondary = Color(0xFF232327),
        fillTertiary = Color(0xFF1A1A1D),
        fillQuaternary = Color(0xFF141416),
        pressed = Color(0x17F2F2F5),
        accent = Color(0xFF7CC0FF),
        accentSoft = Color(0xFF364A63),
        onAccentSoft = Color(0xFFE2EAF4),
        accentFill = Color(0xFF7CC0FF),
        onAccent = Color(0xFF002E55),
        danger = Color(0xFFFFB4AB),
        dangerFill = Color(0xFFFFB4AB),
        onDanger = Color(0xFF690005),
        warning = Color(0xFFFFCD8C),
        success = Color(0xFF9EE2B6),
        highlight = Color(0xFFDFB8FF),
        like = Color(0xFFFF9DBB),
        teal = Color(0xFF7FD4E8),
        neutral = Color(0xFF71717A),
        scrim = Color(0x9E000000),
    )

private val MaterialTypography =
    AwaraTypography(
        largeTitle = textStyle(30.sp, 1.2f, FontWeight.Bold, (-0.02).em, AwaraFonts.Brand),
        title1 = textStyle(26.sp, 1.24f, FontWeight.Bold, (-0.02).em, AwaraFonts.Brand),
        title2 = textStyle(22.sp, 1.28f, FontWeight.SemiBold, (-0.015).em, AwaraFonts.Brand),
        title3 = textStyle(18.sp, 1.32f, FontWeight.SemiBold, (-0.01).em, AwaraFonts.Brand),
        headline = textStyle(16.sp, 1.4f, FontWeight.SemiBold),
        body = textStyle(16.sp, 1.48f),
        callout = textStyle(15.sp, 1.44f),
        subhead = textStyle(14.sp, 1.42f),
        footnote = textStyle(13.sp, 1.38f),
        caption = textStyle(12.sp, 1.34f, letterSpacing = 0.3.sp),
        caption2 = textStyle(11.sp, 1.35f, FontWeight.SemiBold, 0.4.sp),
    )

/** 两种风格共用的文字样式写法：行高按字号倍数算，文字在行内垂直居中。 */
internal fun textStyle(
    size: TextUnit,
    lineHeight: Float,
    weight: FontWeight = FontWeight.Normal,
    letterSpacing: TextUnit = 0.sp,
    family: FontFamily = AwaraFonts.Plain,
): TextStyle =
    TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size,
        lineHeight = lineHeight.em,
        letterSpacing = letterSpacing,
        lineHeightStyle =
            LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
    )
