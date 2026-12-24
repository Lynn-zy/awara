package me.rerere.awara.ui.style

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTopBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 共享组件在两种风格下都要遵守的约定。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w400dp-h860dp-xhdpi")
class AwaraComponentsTest {
    @Test
    fun textWithoutColorFollowsItsContainer() = inBothStyles { style ->
        lateinit var colors: AwaraColors
        runCompose(
            content = {
                Styled(style) {
                    colors = Awara.colors
                    AwaraPage(topBar = { AwaraTopBar("顶栏标题") }) {
                        Column {
                            AwaraText("正文")
                            AwaraText("样式自带", style = Awara.typography.body.copy(color = Color.Red))
                            Button(
                                onClick = {},
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = colors.accentFill,
                                        contentColor = colors.onAccent,
                                    ),
                            ) {
                                AwaraText("按钮")
                                AwaraText("指定颜色", color = Color.Green)
                            }
                        }
                    }
                }
            }
        ) { screen ->
            fun colorOf(text: String) = screen.textLayout(text).layoutInput.style.color
            assertEquals("$style 顶栏标题", colors.label, colorOf("顶栏标题"))
            assertEquals("$style 正文", colors.label, colorOf("正文"))
            assertEquals("$style 样式自带", Color.Red, colorOf("样式自带"))
            assertEquals("$style 按钮", colors.onAccent, colorOf("按钮"))
            assertEquals("$style 指定颜色", Color.Green, colorOf("指定颜色"))
        }
    }

    @Test
    fun segmentedControlFitsItsTextUnlessToldToFill() = inBothStyles { style ->
        var compactWidth = 0
        var fullWidth = 0
        runCompose(
            content = {
                Styled(style) {
                    Column {
                        AwaraSegmentedControl(
                            options = listOf("瀑布", "分页显示"),
                            selectedIndex = 0,
                            onSelect = {},
                            modifier = Modifier.onSizeChanged { compactWidth = it.width },
                        )
                        AwaraSegmentedControl(
                            options = listOf("视频", "图片"),
                            selectedIndex = 0,
                            onSelect = {},
                            modifier =
                                Modifier.onSizeChanged { fullWidth = it.width }.fillMaxWidth(),
                        )
                    }
                }
            }
        ) { screen ->
            // 屏幕宽 800 px；两格各按 4 个字加左右边距算，不到 500 px
            assertTrue("$style 紧凑宽度是 $compactWidth px", compactWidth in 1..500)
            assertEquals("$style 占满一行", 800, fullWidth)
            for (text in listOf("瀑布", "分页显示")) {
                assertFalse("$style「$text」被截断", screen.textLayout(text).isLineEllipsized(0))
            }
        }
    }

    @Composable
    private fun Styled(style: AwaraStyle, content: @Composable () -> Unit) {
        MaterialTheme {
            AwaraStyleProvider(style, darkTheme = false, reducedMotion = false, content = content)
        }
    }

    private fun inBothStyles(check: (AwaraStyle) -> Unit) = AwaraStyle.entries.forEach(check)
}
