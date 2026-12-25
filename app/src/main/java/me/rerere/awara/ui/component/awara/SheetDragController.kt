package me.rerere.awara.ui.component.awara

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs

/** 投射位移超过抽屉高度的该比例时松手即关闭。 */
internal const val SHEET_DISMISS_FRACTION = 0.45f

/** 底部抽屉向上越界橡皮筋的柔和系数，匹配原型 `rubberband(-y, H, 0.3)` 手感。 */
private const val SHEET_UPWARD_ELASTIC_SCALE = 0.5f

/**
 * 抽屉与全屏表单共用的垂直拖拽状态机：统一驱动打开、关闭、跟手拖动、橡皮筋与速度投射。
 *
 * `openProgress` 以 `0f` 表示完全收起、`1f` 表示静止展开、`> 1f` 表示底部抽屉向上微拉橡皮筋。
 * 把手拖动直接信任硬件 `MotionEvent` 时间戳速度，嵌套滚动单独维护子列表滚动守卫与屏幕位移测速，
 * 避免双测速器冲突以及从非顶部滚回顶边时误甩关闭。
 */
@Stable
internal class SheetDragController(
    private val allowUpwardRubberBand: Boolean,
    private val minFlickVelocityPx: Float,
    private val onDismiss: () -> Unit,
) {
    val openProgress = DraggableValue(initial = 0f, visibilityThreshold = OVERLAY_PROGRESS_THRESHOLD)
    var heightPx by mutableIntStateOf(0)
    /** 记录 `graphicsLayer` 上一次实际生效的垂直偏移，供子节点 `pointerInput` 还原真实窗口坐标。 */
    var renderedTranslationY = 0f
    private var rawOffsetPx = 0f
    private var childConsumedThisGesture = false
    private val nestedVelocityTracker = LinearVelocityTracker()

    val offsetPx: Float
        get() = (1f - openProgress.value) * safeHeight()

    private fun safeHeight(): Float = heightPx.coerceAtLeast(1).toFloat()

    fun onHandleDragStart() {
        childConsumedThisGesture = false
        nestedVelocityTracker.reset()
        beginDrag()
    }

    fun onHandleDragDelta(deltaY: Float) {
        applyDragDelta(deltaY, trackNestedVelocity = false)
    }

    fun onHandleDragEnd(velocityYPx: Float?) {
        finishDrag(velocityYPx)
    }

    private fun beginDrag() {
        openProgress.grab()
        val currentOffset = offsetPx
        rawOffsetPx =
            if (!allowUpwardRubberBand) currentOffset.coerceAtLeast(0f) else currentOffset
    }

    private fun applyDragDelta(deltaY: Float, trackNestedVelocity: Boolean) {
        if (!openProgress.isDragging) {
            beginDrag()
            if (trackNestedVelocity) {
                nestedVelocityTracker.reset()
            }
        }
        val height = safeHeight()
        rawOffsetPx += deltaY
        val visualOffset =
            when {
                rawOffsetPx >= 0f -> rawOffsetPx
                allowUpwardRubberBand ->
                    -rubberBand(-rawOffsetPx, height) * SHEET_UPWARD_ELASTIC_SCALE
                else -> {
                    rawOffsetPx = 0f
                    0f
                }
            }
        if (trackNestedVelocity) {
            nestedVelocityTracker.add(SystemClock.uptimeMillis(), rawOffsetPx)
        }
        openProgress.dragTo(1f - visualOffset / height)
    }

    private fun finishDrag(velocityYPx: Float?) {
        if (!openProgress.isDragging && offsetPx <= 0f) return
        val height = safeHeight()
        if (velocityYPx == null) {
            openProgress.release(0f)
            return
        }
        val currentOffset = offsetPx
        val projectedOffset = currentOffset + velocityYPx * SHEET_MOMENTUM_SECONDS
        val isFastDownwardFlick = currentOffset > 0f && velocityYPx >= minFlickVelocityPx
        val shouldDismiss =
            isFastDownwardFlick ||
                (currentOffset > 0f && projectedOffset > height * SHEET_DISMISS_FRACTION)
        openProgress.release(-velocityYPx / height)
        if (shouldDismiss) {
            onDismiss()
        }
    }

    val nestedScrollConnection =
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // 抽屉已被往下拉出一段时，反向往上拖先收拢抽屉，回到顶边后释放拖拽并交还列表滚动
                if (available.y < 0f && offsetPx > 0f) {
                    val consumedY = available.y.coerceAtLeast(-offsetPx)
                    applyDragDelta(consumedY, trackNestedVelocity = true)
                    if (offsetPx <= 0.5f) {
                        rawOffsetPx = 0f
                        openProgress.dragTo(1f)
                        openProgress.release(0f)
                        nestedVelocityTracker.reset()
                        childConsumedThisGesture = true
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // 非顶部开始滚动的手势不接管溢出下滑，避免用户快速滚回表单顶部时把浮层甩关
                if (offsetPx <= 0f && abs(consumed.y) > 0.5f) {
                    childConsumedThisGesture = true
                    return Offset.Zero
                }
                if (!childConsumedThisGesture && available.y > 0f) {
                    applyDragDelta(available.y, trackNestedVelocity = true)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                childConsumedThisGesture = false
                if (offsetPx > 0f) {
                    val velocityY =
                        if (nestedVelocityTracker.sampleCount >= 2) {
                            nestedVelocityTracker.calculateVelocity(SystemClock.uptimeMillis())
                        } else {
                            available.y
                        }
                    nestedVelocityTracker.reset()
                    finishDrag(velocityY)
                    return Velocity(0f, available.y)
                }
                if (openProgress.isDragging) {
                    openProgress.release(0f)
                }
                nestedVelocityTracker.reset()
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                childConsumedThisGesture = false
                return Velocity.Zero
            }
        }
}

/**
 * 监听拖拽把手、标题栏或底栏上的垂直拖动，常规点击继续传递给内部按钮。
 *
 * @param controller 垂直拖拽状态控制器
 * @param enabled 为 false 时不拦截任何手势
 * @param acceptsDownwardOnly 是否只响应向下拖动（全屏表单贴顶时使用）
 */
internal fun Modifier.sheetVerticalDragHandle(
    controller: SheetDragController,
    enabled: Boolean = true,
    acceptsDownwardOnly: Boolean = false,
): Modifier =
    pointerInput(controller, enabled, acceptsDownwardOnly) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            trackVerticalDrag(
                down = down,
                renderedTranslationY = { controller.renderedTranslationY },
                accepts = { deltaY -> !acceptsDownwardOnly || deltaY > 0f || controller.offsetPx > 0f },
                onStart = { controller.onHandleDragStart() },
                onDrag = { deltaY -> controller.onHandleDragDelta(deltaY) },
                onEnd = { velocityY -> controller.onHandleDragEnd(velocityY) },
            )
        }
    }
