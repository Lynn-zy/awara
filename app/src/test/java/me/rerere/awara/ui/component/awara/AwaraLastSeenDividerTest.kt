package me.rerere.awara.ui.component.awara

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.util.formatDayAndTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 「上次看到这里」分隔线的文字和排版。屏幕 800 × 1720 px（400 × 860 dp）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraLastSeenDividerTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(local: String): Instant = Instant.parse("${local}:00+08:00")

    @Composable
    private fun Localized(locale: Locale, content: @Composable () -> Unit) {
        val configuration = Configuration(LocalConfiguration.current).apply { setLocale(locale) }
        CompositionLocalProvider(
            LocalConfiguration provides configuration,
            LocalContext provides LocalContext.current.createConfigurationContext(configuration),
            content = content,
        )
    }

    @Composable
    private fun Styled(style: AwaraStyle, content: @Composable () -> Unit) = MaterialTheme {
        AwaraStyleProvider(style, darkTheme = false, reducedMotion = false, content = content)
    }

    private fun assertShown(expected: String, seenAt: String, now: String, locale: Locale) =
        runCompose({
            Styled(AwaraStyle.Material3) {
                Localized(locale) { AwaraLastSeenDivider(formatDayAndTime(at(seenAt), at(now), zone)) }
            }
        }) { screen ->
            assertNotNull("$locale：$seenAt 在 $now 看，应写成「$expected」", screen.findText(expected))
        }

    @Test
    fun theDayFollowsTheLocalCalendar() {
        val chinese = Locale.SIMPLIFIED_CHINESE
        assertShown("上次看到这里 · 今天 08:12", "2026-12-26T08:12", "2026-12-26T21:00", chinese)
        assertShown("上次看到这里 · 昨天 23:40", "2026-12-25T23:40", "2026-12-26T00:05", chinese)
        assertShown("上次看到这里 · 昨天 00:00", "2026-12-25T00:00", "2026-12-26T23:59", chinese)
        assertShown("上次看到这里 · 12-24 23:59", "2026-12-24T23:59", "2026-12-26T00:01", chinese)
        assertShown("上次看到这里 · 昨天 23:40", "2025-12-31T23:40", "2026-01-01T09:00", chinese)
        assertShown("上次看到这里 · 2025-12-30", "2025-12-30T23:40", "2026-01-01T09:00", chinese)
    }

    @Test
    fun allFourLanguagesSayTodayAndYesterday() {
        val texts =
            mapOf(
                Locale.ENGLISH to ("Last seen here · Today 08:12" to "Last seen here · Yesterday 23:40"),
                Locale.SIMPLIFIED_CHINESE to ("上次看到这里 · 今天 08:12" to "上次看到这里 · 昨天 23:40"),
                Locale.TRADITIONAL_CHINESE to ("上次看到這裡 · 今天 08:12" to "上次看到這裡 · 昨天 23:40"),
                Locale.JAPANESE to ("前回はここまで · 今日 08:12" to "前回はここまで · 昨日 23:40"),
            )
        for ((locale, expected) in texts) {
            assertShown(expected.first, "2026-12-26T08:12", "2026-12-26T21:00", locale)
            assertShown(expected.second, "2026-12-25T23:40", "2026-12-26T21:00", locale)
        }
    }

    /** 窄屏上最长的英文也只占一行，文字居中，两侧都留得出线 */
    @Test
    fun theTextStaysOnOneCenteredLineWithRoomForBothLines() {
        for (style in AwaraStyle.entries) {
            for (inRows in listOf(false, true)) {
                runCompose({
                    Styled(style) {
                        Localized(Locale.ENGLISH) {
                            Box {
                                AwaraLastSeenDivider(
                                    time = "Yesterday 23:40",
                                    modifier = Modifier.width(320.dp),
                                    inRows = inRows,
                                )
                            }
                        }
                    }
                }) { screen ->
                    val text = "Last seen here · Yesterday 23:40"
                    val bounds = screen.findText(text)!!.boundsInRoot
                    val name = "$style 单列=$inRows"
                    assertEquals(name, 1, screen.textLayout(text).lineCount)
                    assertEquals("$name 居中", 320f, bounds.center.x, 1f)
                    val edge = if (inRows) 32f else 8f
                    assertTrue("$name 每侧的线至少 20dp，文字从 ${bounds.left} 开始", bounds.left - edge - 20 >= 40)
                }
            }
        }
    }
}
