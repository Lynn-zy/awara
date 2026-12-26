package me.rerere.awara.ui.component.awara

import android.graphics.Bitmap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 开关的点按、拖动和震动，以及列表行按下时的底色。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraSwitchTest {
    private var checked by mutableStateOf(false)
    private var accepts = true
    private val changes = mutableListOf<Boolean>()
    private val vibrations = mutableListOf<HapticFeedbackType>()

    private fun change(on: Boolean) {
        changes += on
        if (accepts) checked = on
    }

    private val haptics =
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                vibrations += hapticFeedbackType
            }
        }

    private fun inBothStyles(
        content: @Composable () -> Unit,
        block: (AwaraStyle, ComposeTestScreen) -> Unit,
    ) {
        for (style in AwaraStyle.entries) {
            checked = false
            accepts = true
            changes.clear()
            vibrations.clear()
            runCompose({
                MaterialTheme {
                    AwaraStyleProvider(style, darkTheme = false, reducedMotion = false) {
                        CompositionLocalProvider(LocalHapticFeedback provides haptics, content)
                    }
                }
            }) { screen ->
                block(style, screen)
            }
        }
    }

    private fun ComposeTestScreen.center(tag: String): Offset =
        requireNotNull(findTestTag(tag)).boundsInRoot.center

    /** 单独的开关，和列表里带开关的一行 */
    @Composable
    private fun Switches() {
        Column {
            AwaraSwitch(checked, ::change, Modifier.testTag("switch"))
            AwaraListGroup { switchItem("自动播放", checked, ::change) }
        }
    }

    /** 列表行里的开关画在行尾 */
    private fun ComposeTestScreen.switchInRow(): Offset {
        val row = requireNotNull(findText("自动播放")).boundsInRoot
        return Offset(row.right - 84f, row.center.y)
    }

    @Test
    fun draggingPastTheMiddleSwitchesOnRelease() =
        inBothStyles({ Switches() }) { style, screen ->
            for ((place, center) in
                listOf("单独的" to screen.center("switch"), "行里的" to screen.switchInRow())) {
                val finger = screen.press(center.x, center.y)
                finger.moveTo(center.x + 60f, center.y)
                assertEquals("$style $place 松手前不切换", emptyList<Boolean>(), changes)
                finger.lift()
                screen.settle()
                assertEquals("$style $place 往右拖打开", listOf(true), changes)

                val back = screen.press(center.x, center.y)
                back.moveTo(center.x - 60f, center.y)
                back.lift()
                screen.settle()
                assertEquals("$style $place 往左拖关上", listOf(true, false), changes)
                assertEquals(
                    "$style $place 每次切换震一下",
                    listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff),
                    vibrations,
                )
                changes.clear()
                vibrations.clear()
            }
        }

    @Test
    fun aShortDragOrARefusedChangeSpringsBack() =
        inBothStyles({ Switches() }) { style, screen ->
            val center = screen.center("switch")
            val resting = screen.around(center)
            val finger = screen.press(center.x, center.y)
            // 触摸阈值之外再走 8dp，不到 20dp 行程的一半
            finger.moveTo(center.x + 32f, center.y)
            finger.lift()
            screen.settle()
            assertEquals("$style 没过半不切换", emptyList<Boolean>(), changes)
            assertTrue("$style 滑块回到原处", resting.sameAs(screen.around(center)))

            accepts = false
            val refused = screen.press(center.x, center.y)
            refused.moveTo(center.x + 60f, center.y)
            refused.lift()
            screen.settle()
            assertEquals("$style 问过一次", listOf(true), changes)
            assertTrue("$style 页面不接受就弹回来", resting.sameAs(screen.around(center)))
        }

    @Test
    fun tappingStillWorksEverywhere() =
        inBothStyles({ Switches() }) { style, screen ->
            val center = screen.center("switch")
            screen.tap(center.x, center.y)
            val inRow = screen.switchInRow()
            screen.tap(inRow.x, inRow.y)
            screen.clickText("自动播放")
            assertEquals("$style 开关、行里的开关、整行都能点", listOf(true, false, true), changes)
        }

    /** 从开关上竖着拖是在滚动页面。 */
    @Test
    fun draggingVerticallyScrollsThePage() {
        lateinit var scroll: ScrollState
        inBothStyles({
            scroll = rememberScrollState()
            Column(Modifier.verticalScroll(scroll)) {
                AwaraSwitch(checked, ::change, Modifier.testTag("switch"))
                Column(Modifier.fillMaxWidth().height(2_000.dp)) {}
            }
        }) { style, screen ->
            val center = screen.center("switch")
            val finger = screen.press(center.x, center.y)
            finger.moveTo(center.x + 10f, center.y - 200f)
            finger.lift()
            screen.settle()
            assertTrue("$style 页面滚了 ${scroll.value}", scroll.value > 100)
            assertEquals("$style 开关没动", emptyList<Boolean>(), changes)
        }
    }

    /** Material 3 用水波纹；Apple 没有水波纹，按下时整行垫一层底色，松手褪掉。 */
    @Test
    fun pressingAnAppleListRowHighlightsIt() {
        var clicks = 0
        inBothStyles({
            Column {
                AwaraListGroup {
                    item("已下载") { clicks++ }
                    switchItem("自动播放", checked, ::change)
                }
            }
        }) { style, screen ->
            if (style != AwaraStyle.Apple) return@inBothStyles
            for (title in listOf("已下载", "自动播放")) {
                val row = requireNotNull(screen.findText(title)).boundsInRoot
                val spot = Offset(row.center.x, row.center.y)
                val resting = screen.renderToBitmap().getPixel(spot.x.toInt(), spot.y.toInt())
                val finger = screen.press(spot.x, spot.y)
                finger.hold(200)
                val pressed = screen.renderToBitmap().getPixel(spot.x.toInt(), spot.y.toInt())
                assertTrue("$title 按下时变了颜色", pressed != resting)
                finger.lift()
                screen.settle()
                val released = screen.renderToBitmap().getPixel(spot.x.toInt(), spot.y.toInt())
                assertEquals("$title 松手褪掉", resting, released)
            }
            assertEquals(1, clicks)
        }
    }

    private fun ComposeTestScreen.around(center: Offset): Bitmap =
        Bitmap.createBitmap(renderToBitmap(), 0, (center.y - 32).toInt(), 130, 64)
}
