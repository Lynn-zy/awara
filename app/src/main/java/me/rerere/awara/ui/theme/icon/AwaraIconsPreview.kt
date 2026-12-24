package me.rerere.awara.ui.theme.icon

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.awara.ui.theme.AwaraFonts

private data class PreviewPalette(
    val background: Color,
    val cardBackground: Color,
    val border: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val accent: Color,
)

private val LightPreviewPalette =
    PreviewPalette(
        background = Color(0xFFF7F8FA),
        cardBackground = Color(0xFFFFFFFF),
        border = Color(0x1A15171C),
        onSurface = Color(0xFF15171C),
        onSurfaceVariant = Color(0xFF464A53),
        accent = Color(0xFF005FA8),
    )

private val DarkPreviewPalette =
    PreviewPalette(
        background = Color(0xFF000000),
        cardBackground = Color(0xFF141416),
        border = Color(0x1FF2F2F5),
        onSurface = Color(0xFFF2F2F5),
        onSurfaceVariant = Color(0xFFA1A1AA),
        accent = Color(0xFF7CC0FF),
    )

private val CatalogByCategory = AwaraIconCatalog.entries.groupBy { it.category }

private val FilledIconCount = AwaraIconCatalog.entries.count { it.hasFilled }

private val BrandWeightSamples =
    listOf(
        "400 Regular" to FontWeight.Normal,
        "500 Medium" to FontWeight.Medium,
        "600 SemiBold" to FontWeight.SemiBold,
        "700 Bold" to FontWeight.Bold,
        "800 ExtraBold" to FontWeight.ExtraBold,
    )

/**
 * 全量图标与标题字体预览画廊。
 *
 * 一次平铺展示 [AwaraIconCatalog.entries] 中的全部语义图标，每一项同时并排对照
 * Material Symbols（描边 / 实心）与 Phosphor（描边 / 实心），并在顶部展示
 * [AwaraFonts.Brand]（Plus Jakarta Sans）各字重及中日文系统字体混排效果。
 *
 * @param darkTheme 是否使用深色主题预览配色
 * @param modifier 外部修饰符
 * @param columns 每行展示的图标卡片列数
 */
@Composable
internal fun AwaraIconsPreviewGallery(
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    columns: Int = 2,
) {
    require(columns > 0) { "columns must be positive" }
    val palette = if (darkTheme) DarkPreviewPalette else LightPreviewPalette
    val materialIcons = AwaraIcons.MaterialSymbols
    val phosphorIcons = AwaraIcons.Phosphor

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = palette.background,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FontSpecimenCard(palette = palette, darkTheme = darkTheme)

            CatalogByCategory.forEach { (category, entries) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${category.label} (${entries.size})",
                        style =
                            TextStyle(
                                fontFamily = AwaraFonts.Brand,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                color = palette.accent,
                            ),
                    )
                    entries.chunked(columns).forEach { rowEntries ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowEntries.forEach { entry ->
                                IconComparisonTile(
                                    entry = entry,
                                    materialIcons = materialIcons,
                                    phosphorIcons = phosphorIcons,
                                    palette = palette,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(columns - rowEntries.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FontSpecimenCard(
    palette: PreviewPalette,
    darkTheme: Boolean,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.cardBackground, RoundedCornerShape(16.dp))
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Awara Icons & Typography (${if (darkTheme) "Dark" else "Light"})",
            style =
                TextStyle(
                    fontFamily = AwaraFonts.Brand,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    color = palette.onSurface,
                ),
        )
        Text(
            text = "共 ${AwaraIconCatalog.entries.size} 个语义用途 · 其中 $FilledIconCount 个含实心变体 · Material Symbols + Phosphor 双套",
            style =
                TextStyle(
                    fontFamily = AwaraFonts.Plain,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = palette.onSurfaceVariant,
                ),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BrandWeightSamples.forEach { (label, weight) ->
                Text(
                    text = label,
                    style =
                        TextStyle(
                            fontFamily = AwaraFonts.Brand,
                            fontWeight = weight,
                            fontSize = 12.sp,
                            color = palette.onSurface,
                        ),
                )
            }
        }
        Text(
            text = "Plus Jakarta Sans 0123456789 · 简体中文系统回退 · 日本語システムフォント",
            style =
                TextStyle(
                    fontFamily = AwaraFonts.Brand,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = palette.onSurfaceVariant,
                ),
        )
    }
}

@Composable
private fun IconComparisonTile(
    entry: AwaraIconEntry,
    materialIcons: AwaraIconSet,
    phosphorIcons: AwaraIconSet,
    palette: PreviewPalette,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .background(palette.cardBackground, RoundedCornerShape(12.dp))
                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabeledGlyph(
                tag = "M3",
                icon = entry.resolve(materialIcons),
                tint = palette.onSurface,
                tagColor = palette.onSurfaceVariant,
            )
            entry.resolveFilled?.let { resolveFilled ->
                LabeledGlyph(
                    tag = "M3●",
                    icon = resolveFilled(materialIcons),
                    tint = palette.accent,
                    tagColor = palette.accent,
                )
            }
            LabeledGlyph(
                tag = "PH",
                icon = entry.resolve(phosphorIcons),
                tint = palette.onSurface,
                tagColor = palette.onSurfaceVariant,
            )
            entry.resolveFilled?.let { resolveFilled ->
                LabeledGlyph(
                    tag = "PH●",
                    icon = resolveFilled(phosphorIcons),
                    tint = palette.accent,
                    tagColor = palette.accent,
                )
            }
        }
        Text(
            text = entry.name,
            style =
                TextStyle(
                    fontFamily = AwaraFonts.Brand,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = palette.onSurface,
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = entry.label,
            style =
                TextStyle(
                    fontFamily = AwaraFonts.Plain,
                    fontWeight = FontWeight.Normal,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    color = palette.onSurfaceVariant,
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LabeledGlyph(
    tag: String,
    icon: ImageVector,
    tint: Color,
    tagColor: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = tag,
            style =
                TextStyle(
                    fontFamily = AwaraFonts.Mono,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    color = tagColor,
                ),
        )
    }
}

@Preview(
    name = "Awara Icons Gallery - Light",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
    widthDp = 1200,
    heightDp = 3400,
)
@Composable
private fun AwaraIconsGalleryLightPreview() {
    AwaraIconsPreviewGallery(darkTheme = false, columns = 6)
}

@Preview(
    name = "Awara Icons Gallery - Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    widthDp = 1200,
    heightDp = 3400,
)
@Composable
private fun AwaraIconsGalleryDarkPreview() {
    AwaraIconsPreviewGallery(darkTheme = true, columns = 6)
}
