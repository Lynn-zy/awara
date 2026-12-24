package me.rerere.awara.ui.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import me.rerere.awara.ui.theme.icon.AwaraIcons

/** Apple 风格的取值，来自 `docs/design/prototype-apple`。 */
internal fun appleTokens(darkTheme: Boolean): AwaraTokens =
    AwaraTokens(
        style = AwaraStyle.Apple,
        colors = if (darkTheme) DarkColors else LightColors,
        typography = AppleTypography,
        shapes =
            AwaraShapes(
                extraSmall = 6.dp,
                small = 8.dp,
                medium = 10.dp,
                large = 12.dp,
                extraLarge = 14.dp,
                bubble = 18.dp,
                popup = 20.dp,
                sheet = 28.dp,
            ),
        spacing =
            AwaraSpacing(
                pageEdge = 16.dp,
                group = 24.dp,
                row = 0.dp,
                content = 12.dp,
                hairline = 0.5.dp,
            ),
        motion =
            AwaraMotion(
                page = AwaraSpring(0.4f, 1f),
                sheet = AwaraSpring(0.36f, 1f),
                popup = AwaraSpring(0.3f, 1f),
                popupOut = AwaraSpring(0.22f, 1f),
                control = AwaraSpring(0.32f, 1f),
                layout = AwaraSpring(0.34f, 1f),
                fade = AwaraSpring(0.24f, 1f),
                lift = AwaraSpring(0.3f, 0.8f),
                pop = AwaraSpring(0.4f, 0.5f),
                shake = AwaraSpring(0.3f, 0.25f),
            ),
        press =
            AwaraPress(cardScale = 0.97f, controlScale = 0.95f, iconScale = 0.88f, dimAlpha = 0.5f),
        icons = AwaraIcons.Phosphor,
    )

private val LightColors =
    AwaraColors(
        background = Color(0xFFF2F2F7),
        backgroundPlain = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        cardNested = Color(0xFFF2F2F7),
        elevated = Color(0xFFFFFFFF),
        lifted = Color(0xFFFFFFFF),
        bar = Color(0xFFF9F9FB),
        label = Color(0xFF000000),
        labelSecondary = Color(0xC23C3C43),
        labelTertiary = Color(0x523C3C43),
        labelQuaternary = Color(0x2E3C3C43),
        separator = Color(0x383C3C43),
        fill = Color(0x33787880),
        fillSecondary = Color(0x29787880),
        fillTertiary = Color(0x1F767680),
        fillQuaternary = Color(0x14747480),
        pressed = Color(0x12000000),
        accent = Color(0xFF0A6CD2),
        accentSoft = Color(0x1F0A6CD2),
        onAccentSoft = Color(0xFF085AAF),
        accentFill = Color(0xFF0A6CD2),
        onAccent = Color(0xFFFFFFFF),
        danger = Color(0xFFD70015),
        dangerFill = Color(0xFFD70015),
        onDanger = Color(0xFFFFFFFF),
        warning = Color(0xFFA85700),
        success = Color(0xFF217D38),
        highlight = Color(0xFF5856D6),
        like = Color(0xFFD30F45),
        teal = Color(0xFF30A2BD),
        neutral = Color(0xFF8E8E93),
        scrim = Color(0x52000000),
    )

private val DarkColors =
    AwaraColors(
        background = Color(0xFF000000),
        backgroundPlain = Color(0xFF000000),
        card = Color(0xFF1C1C1E),
        cardNested = Color(0xFF2C2C2E),
        elevated = Color(0xFF1C1C1E),
        lifted = Color(0xFF2C2C2E),
        bar = Color(0xFF1C1C1E),
        label = Color(0xFFFFFFFF),
        labelSecondary = Color(0xA8EBEBF5),
        labelTertiary = Color(0x52EBEBF5),
        labelQuaternary = Color(0x2EEBEBF5),
        separator = Color(0x9E545458),
        fill = Color(0x5C787880),
        fillSecondary = Color(0x52787880),
        fillTertiary = Color(0x3D767680),
        fillQuaternary = Color(0x2E767680),
        pressed = Color(0x1AFFFFFF),
        accent = Color(0xFF3D9CFF),
        accentSoft = Color(0x2E3D9CFF),
        onAccentSoft = Color(0xFF8BC4FF),
        accentFill = Color(0xFF0A6FD8),
        onAccent = Color(0xFFFFFFFF),
        danger = Color(0xFFFF453A),
        dangerFill = Color(0xFFD70015),
        onDanger = Color(0xFFFFFFFF),
        warning = Color(0xFFFF9F0A),
        success = Color(0xFF30D158),
        highlight = Color(0xFF8C89FF),
        like = Color(0xFFFF375F),
        teal = Color(0xFF40C8E0),
        neutral = Color(0xFF8E8E93),
        scrim = Color(0x80000000),
    )

// 西文字体暂用系统字体，Inter 在做 Apple 风格时加入
private val AppleTypography =
    AwaraTypography(
        largeTitle = textStyle(32.sp, 1.16f, FontWeight.Bold, (-0.024).em),
        title1 = textStyle(26.sp, 1.2f, FontWeight.Bold, (-0.021).em),
        title2 = textStyle(22.sp, 1.26f, FontWeight.Bold, (-0.018).em),
        title3 = textStyle(19.sp, 1.3f, FontWeight.SemiBold, (-0.014).em),
        headline = textStyle(16.5.sp, 1.36f, FontWeight.SemiBold, (-0.01).em),
        body = textStyle(16.sp, 1.47f, letterSpacing = (-0.006).em),
        callout = textStyle(15.sp, 1.45f, letterSpacing = (-0.004).em),
        subhead = textStyle(14.sp, 1.42f, letterSpacing = (-0.002).em),
        footnote = textStyle(13.sp, 1.38f),
        caption = textStyle(12.sp, 1.34f, letterSpacing = 0.008.em),
        caption2 = textStyle(11.sp, 1.3f, letterSpacing = 0.016.em),
    )
