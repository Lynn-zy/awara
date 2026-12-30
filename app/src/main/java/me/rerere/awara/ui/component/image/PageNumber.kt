package me.rerere.awara.ui.component.image

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara

/**
 * 顶栏中间的「2 / 5」。只有一张时空着，位置照样占着，旁边的按钮不挪动。
 *
 * @param number 第几张，从 1 数起
 */
@Composable
internal fun PageNumber(
    number: Int,
    count: Int,
    modifier: Modifier = Modifier,
    color: Color = Awara.colors.label,
) {
    if (count <= 1) {
        Spacer(modifier)
        return
    }
    AwaraText(
        text = "$number / $count",
        modifier = modifier,
        style =
            Awara.typography.headline.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                textAlign = TextAlign.Center,
            ),
        color = color,
        maxLines = 1,
    )
}
