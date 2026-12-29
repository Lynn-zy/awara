package me.rerere.awara.ui.component.awara

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import me.rerere.awara.ui.component.iwara.RichTextTheme
import me.rerere.awara.ui.style.Awara

/** 按当前 [Awara] 主题构建富文本标题与链接样式，供折叠简介与评论正文共用。 */
@Composable
internal fun rememberAwaraRichTextTheme(): RichTextTheme {
    val accent = Awara.colors.accent
    val typography = Awara.typography
    return remember(accent, typography) {
        RichTextTheme(
            title1 = typography.title3.toSpanStyle(),
            title2 = typography.headline.toSpanStyle(),
            title3 = typography.callout.copy(fontWeight = FontWeight.SemiBold).toSpanStyle(),
            link = SpanStyle(color = accent, fontWeight = FontWeight.SemiBold),
        )
    }
}
