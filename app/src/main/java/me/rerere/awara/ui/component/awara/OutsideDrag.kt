package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch

/**
 * 从列表外面的一块区域滚动列表，配合 [dragsList] 使用。
 *
 * 和列表共用同一把锁，所以从这里甩出去的惯性，按住列表也能停。
 */
@Stable
class OutsideDragState internal constructor(private val list: () -> ScrollableState) :
    ScrollableState {
    private val nothingToScroll = ScrollableState { 0f }

    /** 第一次加载就失败时列表从没显示过，直接用它会一直等到它出现。 */
    private val target: ScrollableState
        get() = list().takeIf { it.canScrollForward || it.canScrollBackward } ?: nothingToScroll

    internal var isPressed by mutableStateOf(false)
    private var runningScrolls by mutableIntStateOf(0)

    /** 从这里开始的手势还没结束：手指还按着，或者松手后的惯性还在走。 */
    val isActive: Boolean
        get() = isPressed || runningScrolls > 0

    /** 不报告正在滚动，否则惯性没停时点标签或按钮，第一下会被当成按住列表。 */
    override val isScrollInProgress: Boolean
        get() = false

    override suspend fun scroll(
        scrollPriority: MutatePriority,
        block: suspend ScrollScope.() -> Unit,
    ) {
        runningScrolls++
        try {
            target.scroll(scrollPriority, block)
        } finally {
            runningScrolls--
        }
    }

    override fun dispatchRawDelta(delta: Float): Float = target.dispatchRawDelta(delta)

    /** 停住列表的惯性和回顶。另一根手指正拖着列表时停不掉它，优先级比拖动低。 */
    internal suspend fun stopList() {
        val current = list()
        if (current.isScrollInProgress) current.stopScroll()
        if (nothingToScroll.isScrollInProgress) nothingToScroll.stopScroll()
    }
}

/** 创建拖动 [listState] 的状态。列表换了也不用重建，正在进行的手势不会断。 */
@Composable
fun rememberOutsideDragState(listState: ScrollableState): OutsideDragState {
    val currentList by rememberUpdatedState(listState)
    return remember { OutsideDragState { currentList } }
}

/**
 * 在列表外面的区域上下拖动时带动列表，列表到头后剩下的位移交给外层，下拉刷新因此也能触发。
 *
 * 手指按在这里也会停住列表的惯性和回顶，但不吃掉点按，上面的标签和按钮一点就响应。
 *
 * @param drag 要带动的列表和手势的进展
 * @param handOverTo 这块区域不在列表的下拉刷新里面时传入，并用 [takesOverDrags] 挂在列表外面一层，
 *   剩下的位移从那里往外交，和直接拖列表一样
 */
@Composable
fun Modifier.dragsList(
    drag: OutsideDragState,
    handOverTo: NestedScrollDispatcher? = null,
): Modifier {
    val dispatcher by rememberUpdatedState(handOverTo)
    val handOver = remember { HandOverConnection { dispatcher } }
    val scope = rememberCoroutineScope()
    return nestedScroll(handOver)
        .pointerInput(drag) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                scope.launch { drag.stopList() }
                drag.isPressed = true
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                } finally {
                    drag.isPressed = false
                }
            }
        }
        .scrollable(
            state = drag,
            orientation = Orientation.Vertical,
            reverseDirection =
                ScrollableDefaults.reverseDirection(
                    layoutDirection = LocalLayoutDirection.current,
                    orientation = Orientation.Vertical,
                    reverseScrolling = false,
                ),
        )
}

/** 接手 [dragsList] 从列表外面交过来的拖动，放在列表外面、下拉刷新里面。 */
fun Modifier.takesOverDrags(from: NestedScrollDispatcher): Modifier =
    nestedScroll(PassThroughConnection, from)

private object PassThroughConnection : NestedScrollConnection

/** 把收到的滚动原样转给另一处的外层。 */
private class HandOverConnection(private val target: () -> NestedScrollDispatcher?) :
    NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        target()?.dispatchPreScroll(available, source) ?: Offset.Zero

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = target()?.dispatchPostScroll(consumed, available, source) ?: Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity =
        target()?.dispatchPreFling(available) ?: Velocity.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        target()?.dispatchPostFling(consumed, available) ?: Velocity.Zero
}
