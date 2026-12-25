package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlin.math.abs

/** 垂直拖动惯性投射时长（秒），等价于原型 `M.project(vy, 0.998)` 的 `0.998 / (1 - 0.998) / 1000`。 */
internal const val SHEET_MOMENTUM_SECONDS = 0.499f

/** 松手前静止超过该时长（毫秒）视为已停稳，不沿用停顿前的旧速度。 */
private const val VELOCITY_PAUSE_CUTOFF_MS = 45L

/** 速度估算回看窗口（毫秒），与原型 `motion.js` 的 100ms 采样窗口一致。 */
private const val VELOCITY_SAMPLE_WINDOW_MS = 100L

/** 判定发生有效位移的最小像素阈值，用于区分停顿静止帧与真实移动帧。 */
private const val VELOCITY_MOVE_EPSILON_PX = 0.5f

/**
 * 基于屏幕累计位移的 100ms 单调段线性测速器。
 *
 * - 同一时间戳多次更新只保留最新位置，避免二阶最小二乘在 2 帧快甩时奇异矩阵返回 0；
 * - 仅沿末尾最近一次同向运动段测速，避免拖过半屏后快速反向甩回时混入旧方向位移；
 * - 单独记录最近有效移动时刻，松手前短暂静止（> 45ms）时速度归零。
 */
internal class LinearVelocityTracker {
    private data class Sample(val uptimeMs: Long, val position: Float)

    private val samples = ArrayDeque<Sample>()
    private var lastMovedUptimeMs = Long.MIN_VALUE

    val sampleCount: Int
        get() = samples.size

    fun reset() {
        samples.clear()
        lastMovedUptimeMs = Long.MIN_VALUE
    }

    fun add(uptimeMs: Long, position: Float) {
        if (samples.isEmpty()) {
            samples.addLast(Sample(uptimeMs, position))
            return
        }
        val replacingSameTime = samples.last().uptimeMs == uptimeMs
        val referencePos =
            if (replacingSameTime && samples.size >= 2) samples[samples.lastIndex - 1].position
            else samples.last().position
        if (abs(position - referencePos) > VELOCITY_MOVE_EPSILON_PX) {
            lastMovedUptimeMs = uptimeMs
        }
        if (replacingSameTime) {
            samples[samples.lastIndex] = Sample(uptimeMs, position)
        } else {
            samples.addLast(Sample(uptimeMs, position))
        }
        while (samples.size > 2 && uptimeMs - samples.first().uptimeMs > VELOCITY_SAMPLE_WINDOW_MS) {
            samples.removeFirst()
        }
    }

    fun calculateVelocity(nowUptimeMs: Long): Float {
        if (samples.size < 2 || lastMovedUptimeMs == Long.MIN_VALUE) return 0f
        if (nowUptimeMs - lastMovedUptimeMs > VELOCITY_PAUSE_CUTOFF_MS) return 0f

        val last = samples.last()
        var dir = 0f
        var idx = samples.lastIndex
        while (idx > 0 && dir == 0f) {
            val step = samples[idx].position - samples[idx - 1].position
            if (abs(step) > VELOCITY_MOVE_EPSILON_PX) {
                dir = if (step > 0f) 1f else -1f
            }
            idx--
        }
        if (dir == 0f) return 0f

        var startIdx = samples.lastIndex
        for (i in samples.lastIndex downTo 1) {
            val curr = samples[i]
            val prev = samples[i - 1]
            if (last.uptimeMs - prev.uptimeMs > VELOCITY_SAMPLE_WINDOW_MS) break
            val step = curr.position - prev.position
            if (abs(step) > VELOCITY_MOVE_EPSILON_PX && (step > 0f) != (dir > 0f)) break
            if (
                abs(step) <= VELOCITY_MOVE_EPSILON_PX &&
                    curr.uptimeMs - prev.uptimeMs > VELOCITY_PAUSE_CUTOFF_MS
            ) {
                break
            }
            startIdx = i - 1
        }
        val start = samples[startIdx]
        val durationSec = (last.uptimeMs - start.uptimeMs) / 1000f
        if (durationSec <= 0.004f) return 0f
        return (last.position - start.position) / durationSec
    }
}

/**
 * 从 [down] 起监听一次垂直拖动，通过 [renderedTranslationY] 抵消容器自身 `graphicsLayer` 平移，
 * 持续在窗口坐标系采样移动帧、静止帧与抬手时刻，确保小距离快甩有真实速度、短暂停顿后速度归零、
 * 反向甩动不被旧方向污染，且抬手帧不会因容器位移出现虚假反向增量。
 *
 * @param down 初始按下事件
 * @param renderedTranslationY 读取宿主容器上一次已渲染的 `translationY`（像素），用于还原窗口坐标
 * @param accepts 超过触控阈值时决定是否接管本次垂直拖动
 * @param onStart 拖动正式开始时调用
 * @param onDrag 每次收到垂直位移增量时调用
 * @param onEnd 拖动结束时调用；正常抬手传像素/秒速度，取消或中断传 null
 */
internal suspend fun AwaitPointerEventScope.trackVerticalDrag(
    down: PointerInputChange,
    renderedTranslationY: () -> Float = { 0f },
    accepts: (Float) -> Boolean = { true },
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: (Float?) -> Unit,
) {
    val tracker = LinearVelocityTracker()
    var lastWindowY = down.position.y + renderedTranslationY()
    var cumulativeY = 0f
    tracker.add(down.uptimeMillis, 0f)
    awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
        if (accepts(overSlop)) {
            change.consume()
            val windowY = change.position.y + renderedTranslationY()
            val movedY = windowY - lastWindowY
            lastWindowY = windowY
            cumulativeY += movedY
            tracker.add(change.uptimeMillis, cumulativeY)
            onStart()
            onDrag(overSlop)
        }
    } ?: return
    var velocity: Float? = null
    try {
        while (true) {
            val finger = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (finger.isConsumed) break
            val windowY = finger.position.y + renderedTranslationY()
            val deltaY = if (finger.pressed) windowY - lastWindowY else 0f
            lastWindowY = windowY
            cumulativeY += deltaY
            // 停住时的静止帧与抬手时刻同样写入，否则停顿片刻再松手会沿用旧速度
            tracker.add(finger.uptimeMillis, cumulativeY)
            if (finger.pressed && deltaY != 0f) {
                onDrag(deltaY)
            }
            finger.consume()
            if (!finger.pressed) {
                velocity = tracker.calculateVelocity(finger.uptimeMillis)
                break
            }
        }
    } finally {
        onEnd(velocity)
    }
}
