package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TITLE = "抽屉标题"

/** 手指按在底部抽屉的内容上：什么时候抽屉跟着走，什么时候停住。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class SheetGripTest {
    private var visible by mutableStateOf(true)

    /** 抽屉里放 [rows] 行，每行 56dp。点一行记进 [tapped] */
    private fun onSheet(rows: Int, check: (OverlayTestScreen) -> Unit) =
        runOverlayCompose(
            content = {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                    AwaraBottomSheet(visible, onDismissRequest = { visible = false }, title = TITLE) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            repeat(rows) { AwaraText("选项 $it", Modifier.height(56.dp)) }
                        }
                    }
                }
            },
            block = check,
        )

    private val OverlayTestScreen.sheetTop: Float
        get() = requireNotNull(findUnmergedText(TITLE)).boundsInRoot.top

    /** 从 [y] 往下拖一点又推回去，手指没松开，再往下拖还能关掉 */
    private fun pushBackAndPullDown(rows: Int, y: Float) =
        onSheet(rows) { screen ->
            screen.settle()
            val rest = screen.sheetTop
            screen.press(200f, y).apply {
                moveTo(200f, y + 120f)
                assertTrue("跟着往下", screen.sheetTop > rest + 60f)
                moveTo(200f, y)
                assertEquals("推回去了", rest, screen.sheetTop, 1f)
                moveTo(200f, y + 300f)
                assertTrue("又跟着往下", screen.sheetTop > rest + 200f)
                moveTo(200f, 1700f)
                lift()
            }
            screen.settle()
            assertNull(screen.findUnmergedText(TITLE))
        }

    @Test fun aSheetPushedBackCanBePulledDownAgain() = pushBackAndPullDown(rows = 6, y = 1300f)

    /** 推回去时内容会跟着滚一点，也不能因此关不掉 */
    @Test
    fun aScrollingSheetPushedBackCanBePulledDownAgain() = pushBackAndPullDown(rows = 30, y = 500f)

    /** 打开到一半时按在内容上。没拖动就松手，接着打开 */
    @Test
    fun anOpeningSheetStopsUnderTheFinger() {
        visible = false
        onSheet(rows = 6) { screen ->
            visible = true
            screen.frames(5)
            val halfway = screen.sheetTop
            screen.press(200f, 1650f).apply {
                hold(160)
                assertEquals("按住就停", halfway, screen.sheetTop, 1f)
                lift()
            }
            screen.settle()
            assertTrue("松手后接着打开", screen.sheetTop < halfway - 100f)
            assertNotNull(screen.findUnmergedText(TITLE))
        }
    }
}
