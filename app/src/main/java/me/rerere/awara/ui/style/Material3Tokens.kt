package me.rerere.awara.ui.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import me.rerere.awara.ui.theme.AwaraFonts
import me.rerere.awara.ui.theme.WallpaperPalette
import me.rerere.awara.ui.theme.icon.AwaraIcons

/**
 * Material 3 风格的取值，来自 `docs/design/prototype`。
 *
 * @param darkTheme 是否为深色
 * @param wallpaper 是否开启跟随壁纸取色
 * @param wallpaperPalette Android 12+ 系统壁纸色板；开启壁纸取色且为 null 时使用原型参考壁纸色板
 */
internal fun material3Tokens(
    darkTheme: Boolean,
    wallpaper: Boolean = false,
    wallpaperPalette: WallpaperPalette? = null,
): AwaraTokens =
    AwaraTokens(
        style = AwaraStyle.Material3,
        colors =
            when {
                !wallpaper -> if (darkTheme) DarkColors else LightColors
                wallpaperPalette != null -> wallpaperMaterial3Colors(wallpaperPalette, darkTheme)
                else -> if (darkTheme) WallpaperDarkColors else WallpaperLightColors
            },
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

/**
 * 将 Android 12+ 系统壁纸色板映射为 Material 3 全部语义颜色角色。
 *
 * 所有成对的底色与前景色保持 HCT 明度差 >= 50，确保在任意壁纸色相下均满足 WCAG AA >= 4.5:1。
 */
internal fun wallpaperMaterial3Colors(palette: WallpaperPalette, darkTheme: Boolean): AwaraColors =
    if (darkTheme) {
        // Material 3 规定的明度：底 6，容器依次 10、12、17、22
        val surface = lerp(palette.neutral1_900, palette.neutral1_1000, 0.4f)
        val containerLow = palette.neutral1_900
        val container = lerp(palette.neutral1_900, palette.neutral1_800, 0.25f)
        val containerHigh = lerp(palette.neutral1_900, palette.neutral1_800, 0.6f)
        val containerHighest = palette.neutral1_800
        // 原型壁纸取色分隔线保持柔和半透明，避免深色下边框偏重
        val separator = palette.neutral2_200.copy(alpha = 0.14f)
        DarkColors.copy(
            background = surface,
            backgroundPlain = surface,
            card = container,
            cardNested = containerHigh,
            elevated = containerHigh,
            floating = containerHighest,
            lifted = containerHighest,
            bar = container,
            label = palette.neutral1_100,
            labelSecondary = palette.neutral2_200,
            labelTertiary = palette.neutral2_400,
            labelQuaternary = separator,
            separator = separator,
            outline = palette.neutral2_400,
            fill = containerHighest,
            fillSecondary = containerHigh,
            fillTertiary = container,
            fillQuaternary = containerLow,
            pressed = palette.neutral1_100.copy(alpha = 0.09f),
            accent = palette.accent1_200,
            accentMuted = palette.accent2_200,
            accentSoft = palette.accent2_700,
            onAccentSoft = palette.accent2_100,
            accentContainer = palette.accent1_700,
            onAccentContainer = palette.accent1_100,
            accentFill = palette.accent1_200,
            onAccent = palette.accent1_800,
            mediaAccent = palette.accent1_200,
            highlight = palette.accent3_200,
            highlightSoft = palette.accent3_700,
            onHighlightSoft = palette.accent3_100,
            neutral = palette.neutral2_400,
            snackbar = palette.neutral1_100,
            onSnackbar = palette.neutral1_800,
            snackbarAccent = palette.accent1_600,
        )
    } else {
        val surface = palette.neutral1_10
        val containerLowest = palette.neutral1_0
        val containerLow = lerp(palette.neutral1_10, palette.neutral1_50, 0.45f)
        val container = palette.neutral1_50
        val containerHigh = lerp(palette.neutral1_50, palette.neutral1_100, 0.35f)
        val containerHighest = palette.neutral1_100
        val separator = palette.neutral2_700.copy(alpha = 0.14f)
        // 混入少量主色高明度档，让偏灰壁纸下选中胶囊仍与中性槽底清晰分开
        val accentSoft = lerp(palette.accent2_100, palette.accent1_200, 0.25f)
        LightColors.copy(
            background = surface,
            backgroundPlain = surface,
            card = containerLowest,
            cardNested = containerHigh,
            elevated = containerLowest,
            floating = containerLowest,
            lifted = containerHighest,
            bar = container,
            label = palette.neutral1_900,
            labelSecondary = palette.neutral2_700,
            labelTertiary = palette.neutral2_500,
            labelQuaternary = separator,
            separator = separator,
            outline = palette.neutral2_500,
            fill = containerHighest,
            fillSecondary = containerHigh,
            fillTertiary = container,
            fillQuaternary = containerLow,
            pressed = palette.neutral1_900.copy(alpha = 0.09f),
            accent = palette.accent1_600,
            accentMuted = palette.accent2_600,
            accentSoft = accentSoft,
            onAccentSoft = palette.accent2_900,
            accentContainer = palette.accent1_100,
            onAccentContainer = palette.accent1_900,
            accentFill = palette.accent1_600,
            onAccent = palette.accent1_0,
            mediaAccent = palette.accent1_200,
            highlight = palette.accent3_600,
            highlightSoft = palette.accent3_100,
            onHighlightSoft = palette.accent3_900,
            neutral = palette.neutral2_500,
            snackbar = palette.neutral1_800,
            onSnackbar = palette.neutral1_50,
            snackbarAccent = palette.accent1_200,
        )
    }

private val LightColors =
    AwaraColors(
        background = Color(0xFFF7F8FA),
        backgroundPlain = Color(0xFFF7F8FA),
        card = Color(0xFFFFFFFF),
        cardNested = Color(0xFFE1E5EB),
        elevated = Color(0xFFFFFFFF),
        floating = Color(0xFFFFFFFF),
        lifted = Color(0xFFD8DDE5),
        bar = Color(0xFFE9ECF0),
        label = Color(0xFF15171C),
        labelSecondary = Color(0xFF464A53),
        labelTertiary = Color(0xFF737780),
        labelQuaternary = Color(0x2142464E),
        separator = Color(0x2142464E),
        outline = Color(0xFF737780),
        fill = Color(0xFFD8DDE5),
        fillSecondary = Color(0xFFE1E5EB),
        fillTertiary = Color(0xFFE9ECF0),
        fillQuaternary = Color(0xFFF0F2F5),
        pressed = Color(0x1715171C),
        accent = Color(0xFF005FA8),
        accentMuted = Color(0xFF4E5D70),
        accentSoft = Color(0xFFC6DCF8),
        onAccentSoft = Color(0xFF0C1F35),
        accentContainer = Color(0xFFD4E6FF),
        onAccentContainer = Color(0xFF001C38),
        accentFill = Color(0xFF005FA8),
        onAccent = Color(0xFFFFFFFF),
        mediaAccent = Color(0xFF7CC0FF),
        danger = Color(0xFFBA1A1A),
        dangerSoft = Color(0xFFFFDAD6),
        onDangerSoft = Color(0xFF410002),
        dangerFill = Color(0xFFBA1A1A),
        onDanger = Color(0xFFFFFFFF),
        warning = Color(0xFF8A5000),
        warningSoft = Color(0xFFFDE6C6),
        onWarningSoft = Color(0xFF5A3300),
        success = Color(0xFF1B6738),
        successSoft = Color(0xFFD3F0DE),
        onSuccessSoft = Color(0xFF0F4E2A),
        highlight = Color(0xFF6C4A94),
        highlightSoft = Color(0xFFEFE0FF),
        onHighlightSoft = Color(0xFF260A49),
        like = Color(0xFFB61C58),
        likeSoft = Color(0xFFFFE0EA),
        onLikeSoft = Color(0xFF9E1A48),
        roleAdminSoft = Color(0xFFFDE5D2),
        onRoleAdminSoft = Color(0xFF7A3B10),
        roleModeratorSoft = Color(0xFFEFE0FF),
        onRoleModeratorSoft = Color(0xFF4B2578),
        rolePremiumSoft = Color(0xFFFCE0F2),
        onRolePremiumSoft = Color(0xFF94156B),
        teal = Color(0xFF006879),
        neutral = Color(0xFF737780),
        snackbar = Color(0xFF292C32),
        onSnackbar = Color(0xFFF0F2F6),
        snackbarAccent = Color(0xFF7CC0FF),
        scrim = Color(0x57000000),
    )

private val DarkColors =
    AwaraColors(
        background = Color(0xFF131316),
        backgroundPlain = Color(0xFF131316),
        card = Color(0xFF1F1F23),
        cardNested = Color(0xFF2A2A2F),
        elevated = Color(0xFF2A2A2F),
        floating = Color(0xFF35353A),
        lifted = Color(0xFF35353A),
        bar = Color(0xFF1F1F23),
        label = Color(0xFFF2F2F5),
        labelSecondary = Color(0xFFA1A1AA),
        labelTertiary = Color(0xFF71717A),
        labelQuaternary = Color(0x1CFFFFFF),
        separator = Color(0x1CFFFFFF),
        outline = Color(0xFF71717A),
        fill = Color(0xFF35353A),
        fillSecondary = Color(0xFF2A2A2F),
        fillTertiary = Color(0xFF1F1F23),
        fillQuaternary = Color(0xFF1B1B1F),
        pressed = Color(0x17F2F2F5),
        accent = Color(0xFF7CC0FF),
        accentMuted = Color(0xFFB8C4D4),
        accentSoft = Color(0xFF364A63),
        onAccentSoft = Color(0xFFE2EAF4),
        accentContainer = Color(0xFF0D4476),
        onAccentContainer = Color(0xFFD6EAFF),
        accentFill = Color(0xFF7CC0FF),
        onAccent = Color(0xFF002E55),
        mediaAccent = Color(0xFF7CC0FF),
        danger = Color(0xFFFFB4AB),
        dangerSoft = Color(0xFF93000A),
        onDangerSoft = Color(0xFFFFDAD6),
        dangerFill = Color(0xFFFFB4AB),
        onDanger = Color(0xFF690005),
        warning = Color(0xFFFFCD8C),
        warningSoft = Color(0xFF4A300C),
        onWarningSoft = Color(0xFFFFCD8C),
        success = Color(0xFF9EE2B6),
        successSoft = Color(0xFF163626),
        onSuccessSoft = Color(0xFF9EE2B6),
        highlight = Color(0xFFDFB8FF),
        highlightSoft = Color(0xFF4E2D70),
        onHighlightSoft = Color(0xFFF3E0FF),
        like = Color(0xFFFF9DBB),
        likeSoft = Color(0xFF3D1826),
        onLikeSoft = Color(0xFFFF9DBB),
        roleAdminSoft = Color(0xFF4E2C15),
        onRoleAdminSoft = Color(0xFFF9C692),
        roleModeratorSoft = Color(0xFF3D2463),
        onRoleModeratorSoft = Color(0xFFE6D0FF),
        rolePremiumSoft = Color(0xFF541D44),
        onRolePremiumSoft = Color(0xFFFFA8E4),
        teal = Color(0xFF7FD4E8),
        neutral = Color(0xFF71717A),
        snackbar = Color(0xFFF2F2F5),
        onSnackbar = Color(0xFF1E1E22),
        snackbarAccent = Color(0xFF005FA8),
        scrim = Color(0x9E000000),
    )

// 原型壁纸取色参考色板（鼠尾草青 + 暖琥珀，Neutral Chroma 6），用于 Android 12 以下与无系统壁纸时的预览
private val WallpaperLightColors =
    LightColors.copy(
        background = Color(0xFFF6FBF9),
        backgroundPlain = Color(0xFFF6FBF9),
        card = Color(0xFFFFFFFF),
        cardNested = Color(0xFFDEE9E4),
        elevated = Color(0xFFFFFFFF),
        floating = Color(0xFFFFFFFF),
        lifted = Color(0xFFD4E2DC),
        bar = Color(0xFFE7F0EC),
        label = Color(0xFF151D1B),
        labelSecondary = Color(0xFF3E4946),
        labelTertiary = Color(0xFF6E7975),
        labelQuaternary = Color(0x213E4946),
        separator = Color(0x213E4946),
        outline = Color(0xFF6E7975),
        fill = Color(0xFFD4E2DC),
        fillSecondary = Color(0xFFDEE9E4),
        fillTertiary = Color(0xFFE7F0EC),
        fillQuaternary = Color(0xFFEFF6F3),
        pressed = Color(0x17151D1B),
        accent = Color(0xFF006A5E),
        accentMuted = Color(0xFF4A635E),
        accentSoft = Color(0xFFB5E3D8),
        onAccentSoft = Color(0xFF06201C),
        accentContainer = Color(0xFF9EF2E2),
        onAccentContainer = Color(0xFF00201C),
        accentFill = Color(0xFF006A5E),
        onAccent = Color(0xFFFFFFFF),
        mediaAccent = Color(0xFF7ED6C5),
        highlight = Color(0xFF875200),
        highlightSoft = Color(0xFFFFDCBC),
        onHighlightSoft = Color(0xFF2B1700),
        neutral = Color(0xFF6E7975),
        snackbar = Color(0xFF293230),
        onSnackbar = Color(0xFFECF3F0),
        snackbarAccent = Color(0xFF7ED6C5),
    )

private val WallpaperDarkColors =
    DarkColors.copy(
        background = Color(0xFF0E1513),
        backgroundPlain = Color(0xFF0E1513),
        card = Color(0xFF1A211F),
        cardNested = Color(0xFF252B29),
        elevated = Color(0xFF252B29),
        floating = Color(0xFF303634),
        lifted = Color(0xFF303634),
        bar = Color(0xFF1A211F),
        label = Color(0xFFE6ECEA),
        labelSecondary = Color(0xFFB4C0BC),
        labelTertiary = Color(0xFF828E8A),
        labelQuaternary = Color(0x1FD2E0DB),
        separator = Color(0x1FD2E0DB),
        outline = Color(0xFF828E8A),
        fill = Color(0xFF303634),
        fillSecondary = Color(0xFF252B29),
        fillTertiary = Color(0xFF1A211F),
        fillQuaternary = Color(0xFF161D1B),
        pressed = Color(0x17E6ECEA),
        accent = Color(0xFF7ED6C5),
        accentMuted = Color(0xFFB1CCC5),
        accentSoft = Color(0xFF2F4F48),
        onAccentSoft = Color(0xFFCCE8E1),
        accentContainer = Color(0xFF005047),
        onAccentContainer = Color(0xFF9EF2E2),
        accentFill = Color(0xFF7ED6C5),
        onAccent = Color(0xFF003730),
        mediaAccent = Color(0xFF7ED6C5),
        highlight = Color(0xFFFFB973),
        highlightSoft = Color(0xFF633B00),
        onHighlightSoft = Color(0xFFFFDCBC),
        neutral = Color(0xFF828E8A),
        snackbar = Color(0xFFE6ECEA),
        onSnackbar = Color(0xFF252D2B),
        snackbarAccent = Color(0xFF006A5E),
    )

private val MaterialTypography =
    AwaraTypography(
        largeTitle = textStyle(30.sp, 1.2f, FontWeight.Bold, (-0.02).em, AwaraFonts.Brand),
        title1 = textStyle(26.sp, 1.24f, FontWeight.Bold, (-0.02).em, AwaraFonts.Brand),
        title2 = textStyle(22.sp, 1.28f, FontWeight.SemiBold, (-0.015).em, AwaraFonts.Brand),
        title3 = textStyle(18.sp, 1.32f, FontWeight.SemiBold, (-0.01).em, AwaraFonts.Brand),
        barTitle = textStyle(20.sp, 1.3f, FontWeight.SemiBold, (-0.015).em, AwaraFonts.Brand),
        titleTab = textStyle(20.sp, 1.2f, FontWeight.Bold, (-0.02).em, AwaraFonts.Brand),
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
