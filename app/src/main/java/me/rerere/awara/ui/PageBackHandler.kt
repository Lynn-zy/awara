package me.rerere.awara.ui

import android.os.SystemClock
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo

/** 预览小于这个程度时肉眼看不出来 */
private const val VISIBLE_PREVIEW = 0.01f

/** 进度超过这么久没变，松手时就算手指已经停住 */
private const val STILL_MILLIS = 80

/**
 * 系统的返回手势：拖动时让 [stage] 画预览，松手后返回上一页。
 *
 * 有的手机只报告手势的开始和结束，中间的进度一直是 0。没有预览过的就和按返回按钮一样。
 *
 * @param canGoBack 当前页下面还有没有页面
 * @param goBack 从返回栈里去掉当前页
 */
internal class PageBackHandler(
    private val stage: PageStage,
    private val canGoBack: () -> Boolean,
    private val goBack: () -> Unit,
) :
    NavigationEventHandler<NavigationEventInfo.None>(
        initialInfo = NavigationEventInfo.None,
        isBackEnabled = false,
    ) {
    private val tracker = VelocityTracker1D(isDataDifferential = false)
    private var lastMoved = 0L
    private var isPreviewing = false

    override fun onBackStarted(event: NavigationEvent) {
        // 刚按过返回键就接着拖时，画面可能还没来得及跟上返回栈
        stage.sync()
        tracker.resetTracking()
        follow(event)
    }

    override fun onBackProgressed(event: NavigationEvent) = follow(event)

    override fun onBackCancelled() {
        if (isPreviewing) stage.cancelDrag()
        isPreviewing = false
    }

    override fun onBackCompleted() {
        // 连着来两次返回时，第二次可能赶在停用之前，不能把首页也关掉
        if (!canGoBack()) return onBackCancelled()
        if (isPreviewing) {
            val isStill = SystemClock.uptimeMillis() - lastMoved > STILL_MILLIS
            val velocity = if (isStill) 0f else tracker.calculateVelocity()
            stage.release(velocity.coerceAtLeast(0f))
        }
        isPreviewing = false
        goBack()
    }

    private fun follow(event: NavigationEvent) {
        lastMoved = SystemClock.uptimeMillis()
        tracker.addDataPoint(lastMoved, event.progress)
        val preview = previewOf(event.progress)
        if (!isPreviewing && preview < VISIBLE_PREVIEW) return
        isPreviewing = true
        stage.drag(preview, event.swipeEdge)
    }
}

/**
 * 系统的进度换成预览的程度：刚拖动时跟得紧，越往后越拖不动，和原型一致。
 *
 * 系统的进度 1 相当于拖过一屏宽，原型在大约七成屏宽处到底。
 */
private fun previewOf(progress: Float): Float =
    (2.5f * progress / (1f + 1.1f * progress)).coerceAtMost(1f)
