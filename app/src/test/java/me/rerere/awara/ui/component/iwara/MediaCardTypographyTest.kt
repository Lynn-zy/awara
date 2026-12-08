package me.rerere.awara.ui.component.iwara

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

/** 验证瀑布流卡片文本统一行高样式配置，确保不同语种相同行数高度一致。 */
class MediaCardTypographyTest {

    @Test
    fun uniformLineHeightStyleDisablesFontPaddingAndLocksLineHeight() {
        val style = TextStyle(fontSize = 14.sp).withUniformLineHeight(MEDIA_CARD_TITLE_LINE_HEIGHT)
        assertEquals(MEDIA_CARD_TITLE_LINE_HEIGHT, style.lineHeight)
        @Suppress("DEPRECATION")
        assertEquals(false, style.platformStyle?.paragraphStyle?.includeFontPadding)
        assertEquals(LineHeightStyle.Alignment.Center, style.lineHeightStyle?.alignment)
        assertEquals(LineHeightStyle.Trim.None, style.lineHeightStyle?.trim)
    }
}
