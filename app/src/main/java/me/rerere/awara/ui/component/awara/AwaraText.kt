package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import me.rerere.awara.ui.style.Awara

/**
 * 页面里的文字。
 *
 * @param style 从 [Awara.typography] 里取
 * @param color 从 [Awara.colors] 里取，不传时是正文颜色
 */
@Composable
fun AwaraText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Awara.typography.body,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color.takeOrElse { Awara.colors.label }),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
