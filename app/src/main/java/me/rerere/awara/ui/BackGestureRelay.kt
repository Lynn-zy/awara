package me.rerere.awara.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.HostDefaultKey
import androidx.compose.runtime.HostDefaultProvider
import androidx.compose.runtime.LocalHostDefaultProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.pointer.util.VelocityTracker1D
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationEventDispatcherOwnerHostDefaultKey
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner

/** 预览到底时，转场的时间线走到哪里 */
internal const val PREVIEW_TIMELINE_SHARE = 0.25f

/** 预览小于这个程度时肉眼看不出来 */
private const val VISIBLE_PREVIEW = 0.01f

/** 进度超过这么久没变，松手时就算手指已经停住 */
private const val STILL_MILLIS = 80

/** 离开页面的返回手势，正在进行或者刚刚松手。 */
@Stable
internal class BackGesture {
    var isDragging by mutableStateOf(false)
        private set

    /** 手指把页面拖到了预览的哪一步，0 是原样，1 是到底；松手后停在最后的位置 */
    var preview by mutableFloatStateOf(0f)
        private set

    /** 从哪一侧拖的，取值见 [NavigationEvent] */
    var swipeEdge by mutableIntStateOf(NavigationEvent.EDGE_NONE)
        private set

    /** 松手时往里拖的速度，每秒多少个屏宽 */
    var releaseVelocity by mutableFloatStateOf(0f)
        private set

    fun drag(preview: Float, swipeEdge: Int) {
        isDragging = true
        this.preview = preview
        this.swipeEdge = swipeEdge
    }

    fun release(velocity: Float) {
        isDragging = false
        releaseVelocity = velocity
    }
}

internal val LocalBackGesture = staticCompositionLocalOf<BackGesture> { error("不在页面容器里") }

/**
 * 把系统的返回手势转给 [content] 里的导航库，进度先按 [PREVIEW_TIMELINE_SHARE] 压小。
 *
 * 导航库让转场跟着进度走，松手后只播剩下的一段。照原样给的话，拖到九成再松手只剩一成时间，
 * 上一页几乎是直接跳出来的。压小以后，不管拖了多远，松手后都至少还有四分之三。
 *
 * 有的手机只报告手势的开始和结束，中间的进度一直是 0。没有预览的手势不转手势，只转最后那一下返回，
 * 导航库就按普通返回来播。
 *
 * 只有导航库用得到这一层，页面内容要放进 [SystemBackGestures]。画面按 [LocalBackGesture] 来画。
 */
@Composable
internal fun RelayedBackGestures(content: @Composable () -> Unit) {
    val systemOwner =
        checkNotNull(LocalNavigationEventDispatcherOwner.current) { "没有返回事件的分发器" }
    val relayOwner = rememberNavigationEventDispatcherOwner(parent = null)
    val gesture = remember { BackGesture() }
    DisposableEffect(systemOwner, relayOwner) {
        val relay = BackGestureRelay(gesture)
        relayOwner.navigationEventDispatcher.addInput(relay)
        systemOwner.navigationEventDispatcher.addHandler(relay.handler)
        onDispose {
            relay.handler.remove()
            relayOwner.navigationEventDispatcher.removeInput(relay)
        }
    }
    val systemDefaults = LocalHostDefaultProvider.current
    val relayDefaults =
        remember(systemDefaults, relayOwner) { RelayHostDefaults(systemDefaults, relayOwner) }
    CompositionLocalProvider(
        LocalHostDefaultProvider provides relayDefaults,
        LocalBackGesture provides gesture,
        content = content,
    )
}

/** 换回系统的返回手势，页面里自己跟着手指走的控件（例如侧边抽屉）才能拿到没有压小的进度。 */
@Composable
internal fun SystemBackGestures(content: @Composable () -> Unit) {
    val relayDefaults = LocalHostDefaultProvider.current as RelayHostDefaults
    CompositionLocalProvider(
        LocalHostDefaultProvider provides relayDefaults.systemDefaults,
        content = content,
    )
}

/**
 * 只把返回事件的分发器换成 [relayOwner]，其他默认值照旧。
 *
 * 不直接提供 `LocalNavigationEventDispatcherOwner`：那样会一直传进弹窗和抽屉，而它们要用自己窗口的分发器。
 */
private class RelayHostDefaults(
    val systemDefaults: HostDefaultProvider,
    private val relayOwner: NavigationEventDispatcherOwner,
) : HostDefaultProvider {
    @Suppress("UNCHECKED_CAST")
    override fun <T> getHostDefault(key: HostDefaultKey<T>): T =
        if (key == NavigationEventDispatcherOwnerHostDefaultKey) relayOwner as T
        else systemDefaults.getHostDefault(key)
}

private class BackGestureRelay(private val gesture: BackGesture) : NavigationEventInput() {
    private val tracker = VelocityTracker1D(isDataDifferential = false)
    private var lastMoved = 0L

    /** 接系统手势的一端，导航库没有上一页可退时不接 */
    val handler =
        object :
            NavigationEventHandler<NavigationEventInfo.None>(
                initialInfo = NavigationEventInfo.None,
                isBackEnabled = false,
            ) {
            override fun onBackStarted(event: NavigationEvent) {
                tracker.resetTracking()
                follow(event)
            }

            override fun onBackProgressed(event: NavigationEvent) = follow(event)

            override fun onBackCancelled() {
                if (!gesture.isDragging) return
                gesture.release(velocity = 0f)
                dispatchOnBackCancelled()
            }

            override fun onBackCompleted() {
                val isStill = SystemClock.uptimeMillis() - lastMoved > STILL_MILLIS
                val velocity = if (isStill) 0f else tracker.calculateVelocity()
                gesture.release(velocity.coerceAtLeast(0f))
                dispatchOnBackCompleted()
            }
        }

    override fun onHasEnabledBackHandlersChanged(hasEnabledBackHandlers: Boolean) {
        handler.isBackEnabled = hasEnabledBackHandlers
    }

    private fun follow(event: NavigationEvent) {
        lastMoved = SystemClock.uptimeMillis()
        tracker.addDataPoint(lastMoved, event.progress)
        val preview = previewOf(event.progress)
        if (!gesture.isDragging && preview < VISIBLE_PREVIEW) return

        val onTimeline =
            NavigationEvent(
                touchX = event.touchX,
                touchY = event.touchY,
                progress = preview * PREVIEW_TIMELINE_SHARE,
                swipeEdge = event.swipeEdge,
                frameTimeMillis = event.frameTimeMillis,
            )
        val isStarting = !gesture.isDragging
        gesture.drag(preview, event.swipeEdge)
        if (isStarting) dispatchOnBackStarted(onTimeline) else dispatchOnBackProgressed(onTimeline)
    }
}

/**
 * 系统的进度换成预览的程度：刚拖动时跟得紧，越往后越拖不动，和原型一致。
 *
 * 系统的进度 1 相当于拖过一屏宽，原型在大约七成屏宽处到底。
 */
private fun previewOf(progress: Float): Float =
    (2.5f * progress / (1f + 1.1f * progress)).coerceAtMost(1f)
