package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch

/**
 * 拖动时跟着手指走、松手后用弹簧停到目标上的数值。动到一半再按住，从当时的位置接着拖。
 *
 * 松手停到哪里由 [SettleEffect] 决定。
 *
 * @param initial 一开始停在哪
 * @param visibilityThreshold 离目标多近算停下
 */
@Stable
internal class DraggableValue(initial: Float, visibilityThreshold: Float) {
    private val resting = Animatable(initial, visibilityThreshold)
    private var dragged by mutableStateOf<Float?>(null)
    private var releaseVelocity = 0f

    /** 松手的次数。目标没变时也要重新落定一次 */
    private var releases by mutableIntStateOf(0)

    var isDragging by mutableStateOf(false)
        private set

    /** 没有拖着，正在往目标上停 */
    val isSettling: Boolean
        get() = !isDragging && resting.isRunning

    val value: Float
        get() = dragged ?: resting.value

    fun grab() {
        dragged = value
        isDragging = true
    }

    fun dragTo(value: Float) {
        dragged = value
    }

    /** 松手，[velocity] 是当时每秒变化多少。 */
    fun release(velocity: Float) {
        releaseVelocity = velocity
        isDragging = false
        releases++
    }

    /**
     * 没有拖着的时候让数值停到 [target] 上；目标变了就从当前的位置和速度接过去。
     *
     * @param onSettled 停稳后调用，中途又被拖走或者换了目标时不调用
     */
    @Composable
    fun SettleEffect(
        spec: FiniteAnimationSpec<Float>,
        onSettled: () -> Unit = {},
        target: () -> Float,
    ) {
        val currentTarget by rememberUpdatedState(target)
        val currentOnSettled by rememberUpdatedState(onSettled)
        LaunchedEffect(this, spec) {
            fun currentRest() = if (isDragging) null else currentTarget() to releases
            snapshotFlow { currentRest() }
                .collect { rest ->
                    // 不等上一段动画取消，新的一段才能接上它的速度
                    if (rest != null) {
                        launch {
                            settle(rest.first, spec)
                            // 刚松手或者刚换目标的那一帧，走完的可能是上一段
                            if (rest == currentRest()) currentOnSettled()
                        }
                    }
                }
        }
    }

    private suspend fun settle(target: Float, spec: FiniteAnimationSpec<Float>) {
        var velocity = resting.velocity
        dragged?.let {
            resting.snapTo(it)
            dragged = null
            velocity = releaseVelocity
        }
        resting.animateTo(target, spec, velocity)
    }
}

/**
 * 橡皮筋：拖出边界 [distance] 时实际移动的距离，越往外越拖不动，最多接近 [limit]。
 *
 * 两个参数用同一种单位，都不小于 0。
 */
internal fun rubberBand(distance: Float, limit: Float): Float =
    distance * limit * 0.55f / (limit + 0.55f * distance)
