package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 一行放三个，每个 100 × 40 dp，间隔 10dp。屏幕是 2 倍密度。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AnimatedFlowTest {
    private var items by mutableStateOf(listOf("甲", "乙", "丙", "丁"))

    private fun onFlow(reducedMotion: Boolean = false, block: (ComposeTestScreen) -> Unit) =
        runCompose(
            {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion) {
                        Column(Modifier.width(320.dp)) {
                            AnimatedFlow(items, 10.dp, 10.dp, bottomSpacing = 10.dp) { item ->
                                Box(Modifier.size(100.dp, 40.dp).clickable { items = items - item }) {
                                    AwaraText(item)
                                }
                            }
                            AwaraText("下面")
                        }
                    }
                }
            },
            block,
        )

    private fun ComposeTestScreen.place(text: String) =
        requireNotNull(findUnmergedText(text)) { text }.positionInRoot

    @Test
    fun removingOneSlidesTheRestIntoItsPlace() = onFlow { screen ->
        assertEquals("第一次出现直接到位", 200f, screen.place("下面").y, 0f)
        screen.tap(50f, 40f, settles = false)
        assertNull("点掉的马上读不到了", screen.findText("甲"))
        val xs = mutableListOf(220f)
        val below = mutableListOf(200f)
        repeat(40) {
            xs += screen.place("乙").x
            below += screen.place("下面").y
            screen.frames(1)
        }
        assertEquals("乙补到最前面", 0f, xs.last(), 1f)
        assertEquals("少了一行，下面的跟上来", 100f, below.last(), 1f)
        for (path in listOf(xs, below)) {
            val biggestStep = path.zipWithNext { a, b -> abs(b - a) }.max()
            assertTrue("一步步过去，不是一下跳到：$path", biggestStep < abs(path.first() - path.last()) / 2)
        }
        assertEquals("丁从第二行回到第一行", 440f, screen.place("丁").x, 1f)
    }

    @Test
    fun removingAnotherMidwayContinuesFromThere() = onFlow { screen ->
        items = items - "甲"
        screen.frames(5)
        val before = screen.place("丙").x
        assertTrue("还在半路 $before", before in 230f..430f)
        items = items - "乙"
        screen.frames(1)
        assertEquals("从当时的位置接着走", before, screen.place("丙").x, 60f)
        screen.settle()
        assertEquals(0f, screen.place("丙").x, 1f)
    }

    @Test
    fun aLeavingItemCannotBeTappedAgain() = onFlow { screen ->
        screen.tap(50f, 40f, settles = false)
        screen.tap(50f, 40f, settles = false)
        screen.settle()
        assertEquals("连点两下只去掉一个", listOf("乙", "丙", "丁"), items)
    }

    @Test
    fun removingAllClosesTheGap() = onFlow { screen ->
        items = emptyList()
        screen.settle()
        assertEquals(0f, screen.place("下面").y, 0f)
        items = listOf("戊")
        screen.settle()
        assertEquals(100f, screen.place("下面").y, 0f)
    }

    @Test
    fun reducedMotionJumpsStraightThere() = onFlow(reducedMotion = true) { screen ->
        items = items - "甲"
        screen.frames(2)
        assertEquals(0f, screen.place("乙").x, 0f)
        assertEquals(100f, screen.place("下面").y, 0f)
    }

    private fun ComposeTestScreen.tap(x: Float, y: Float, settles: Boolean) {
        press(x, y).lift()
        if (settles) settle()
    }
}
