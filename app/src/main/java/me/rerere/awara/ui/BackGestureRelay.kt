package me.rerere.awara.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.HostDefaultKey
import androidx.compose.runtime.HostDefaultProvider
import androidx.compose.runtime.LocalHostDefaultProvider
import androidx.compose.runtime.remember
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationEventDispatcherOwnerHostDefaultKey
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner

/** 手指拖到底时，转场的时间线走到哪里 */
internal const val PREVIEW_TIMELINE_SHARE = 0.25f

/**
 * 把系统的返回手势转给 [content] 里的导航库，进度先按 [PREVIEW_TIMELINE_SHARE] 压小。
 *
 * 导航库让转场跟着进度走，松手后只播剩下的一段。照原样给的话，拖到九成再松手只剩一成时间，
 * 上一页几乎是直接跳出来的。压小以后，不管拖了多远，松手后都至少还有四分之三。
 *
 * 只有导航库用得到这一层，页面内容要放进 [SystemBackGestures]。
 */
@Composable
internal fun RelayedBackGestures(content: @Composable () -> Unit) {
    val systemOwner =
        checkNotNull(LocalNavigationEventDispatcherOwner.current) { "没有返回事件的分发器" }
    val relayOwner = rememberNavigationEventDispatcherOwner(parent = null)
    DisposableEffect(systemOwner, relayOwner) {
        val relay = BackGestureRelay()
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
    CompositionLocalProvider(LocalHostDefaultProvider provides relayDefaults, content = content)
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

private class BackGestureRelay : NavigationEventInput() {
    /** 接系统手势的一端，导航库没有上一页可退时不接 */
    val handler =
        object :
            NavigationEventHandler<NavigationEventInfo.None>(
                initialInfo = NavigationEventInfo.None,
                isBackEnabled = false,
            ) {
            override fun onBackStarted(event: NavigationEvent) =
                dispatchOnBackStarted(event.onTimeline())

            override fun onBackProgressed(event: NavigationEvent) =
                dispatchOnBackProgressed(event.onTimeline())

            override fun onBackCancelled() = dispatchOnBackCancelled()

            override fun onBackCompleted() = dispatchOnBackCompleted()
        }

    override fun onHasEnabledBackHandlersChanged(hasEnabledBackHandlers: Boolean) {
        handler.isBackEnabled = hasEnabledBackHandlers
    }
}

private fun NavigationEvent.onTimeline() =
    NavigationEvent(
        touchX = touchX,
        touchY = touchY,
        progress = progress * PREVIEW_TIMELINE_SHARE,
        swipeEdge = swipeEdge,
        frameTimeMillis = frameTimeMillis,
    )
