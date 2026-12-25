package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DraggableValueTest {
    /** 上一段落定动画正好在松手的同一帧走完时，不能当成这一次已经停稳 */
    @Test
    fun settlesOnlyOnceItHasArrived() {
        for (releaseFrame in 6..14) {
            val value = DraggableValue(initial = 0f, visibilityThreshold = 0.001f)
            val settledAt = mutableListOf<Float>()
            var frame = 0
            runCompose(
                content = {
                    LaunchedEffect(Unit) {
                        while (true) {
                            withFrameNanos {
                                when (++frame) {
                                    3 -> {
                                        value.grab()
                                        value.dragTo(5f)
                                    }
                                    releaseFrame -> value.release(velocity = 0f)
                                }
                            }
                        }
                    }
                    value.SettleEffect(
                        spec = tween(durationMillis = 100, easing = LinearEasing),
                        onSettled = { settledAt += value.value },
                        target = { 1f },
                    )
                }
            ) {
                assertEquals("第 $releaseFrame 帧松手", listOf(1f), settledAt)
            }
        }
    }
}
