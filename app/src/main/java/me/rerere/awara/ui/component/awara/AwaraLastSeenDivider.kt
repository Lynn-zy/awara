package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/**
 * 作品列表里的「上次看到这里 · 今天 08:12」，占一整行，上面是上次浏览之后发布的作品。
 *
 * @param time 上次浏览的时间
 * @param inRows 列表是不是单列。单列的作品贴着屏幕边，分隔线要自己留出左右边距
 */
@Composable
fun AwaraLastSeenDivider(time: String, modifier: Modifier = Modifier, inRows: Boolean = false) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val typography = Awara.typography
    val style = if (isMaterial) typography.caption else typography.footnote
    val timeWeight = if (isMaterial) FontWeight.Bold else FontWeight.SemiBold
    val label = stringResource(R.string.feed_last_seen)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (inRows) AwaraMediaCardDefaults.RowHorizontalPadding else 4.dp,
                    vertical = if (inRows) 10.dp else if (isMaterial) 6.dp else 4.dp,
                ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Line()
        BasicText(
            text =
                buildAnnotatedString {
                    append("$label · ")
                    withStyle(SpanStyle(color = colors.label, fontWeight = timeWeight)) {
                        append(time)
                    }
                },
            style =
                style.copy(
                    color = colors.labelSecondary,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
        )
        Line()
    }
}

@Composable
private fun RowScope.Line() {
    HorizontalDivider(
        modifier = Modifier.weight(1f),
        thickness = Awara.spacing.hairline,
        color = Awara.colors.separator,
    )
}
