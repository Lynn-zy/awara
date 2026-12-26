package me.rerere.awara.ui.component.awara

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 搜索框的占位提示、清除按钮和键盘上的搜索键。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraSearchFieldTest {
    @Test
    fun hintGivesWayToTheQueryWhichCanBeSearchedAndCleared() {
        for (style in AwaraStyle.entries) {
            var query by mutableStateOf("")
            var searches by mutableIntStateOf(0)
            runOverlayCompose(content = {
                MaterialTheme {
                    AwaraStyleProvider(style, darkTheme = false, reducedMotion = false) {
                        AwaraSearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "搜索标签",
                            onSearch = { searches++ },
                        )
                    }
                }
            }) { screen ->
                assertNotNull("$style 没输入时提示能搜什么", screen.findText("搜索标签"))
                assertNull("$style 没输入时没有清除按钮", screen.findContentDescription("清除输入"))

                screen.setInputText("初音")
                assertEquals("初音", query)
                assertNull("$style 有输入时不显示提示", screen.findText("搜索标签"))
                screen.performImeAction()
                assertEquals("$style 按键盘上的搜索键", 1, searches)

                val clear = requireNotNull(screen.findContentDescription("清除输入")).boundsInRoot.center
                screen.tap(clear.x, clear.y)
                assertEquals("$style 点清除按钮", "", query)
                assertNotNull(screen.findText("搜索标签"))
            }
        }
    }
}
