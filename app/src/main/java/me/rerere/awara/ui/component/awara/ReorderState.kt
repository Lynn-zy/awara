package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

private const val LIFTED_SCALE = 1.03f
private val LIFTED_ELEVATION = 6.dp

/** 手指离列表上下边缘多近开始自动滚动 */
private val AUTO_SCROLL_EDGE = 64.dp

/** 手指贴着边缘时每秒滚多远 */
private val AUTO_SCROLL_SPEED = 540.dp

/**
 * 长按拖动排序。
 *
 * 列表用 [items] 显示，它在拖动中是临时顺序。每一行加 [reorderableItem]，列表本身加 [reordersOnLongPress]。
 */
@Stable
class ReorderState<T>
internal constructor(
    private val listState: LazyListState,
    private val source: () -> List<T>,
    private val keyOf: (T) -> Any,
    private val haptics: HapticFeedback,
    private val onReorder: (List<T>) -> Unit,
) {
    /** 拖动中的临时顺序，不在拖动时是 `null` */
    private var draftOrder by mutableStateOf<List<Any>?>(null)

    /** 被拿起来的那一行 */
    internal var liftedKey by mutableStateOf<Any?>(null)
        private set

    private var fingerY by mutableFloatStateOf(0f)

    /** 手指按在那一行里离上沿多远 */
    private var grabOffset = 0f
    private var liftedAt = 0f

    /** 那一行原来的位置，跟着自动滚动一起移动 */
    private var homeOffset = 0f

    /** 松手后被拿起的行离自己的位置还有多远 */
    internal val landing = DraggableValue(initial = 0f, visibilityThreshold = 0.5f)

    internal val isDragging: Boolean
        get() = landing.isDragging

    /** 被拿起的行要画在离自己的位置多远的地方。拖动时按最新的布局算，换位的那一帧才不会跳 */
    internal val liftedTranslation: Float
        get() {
            if (!isDragging) return landing.value
            val row = visibleRows.firstOrNull { it.key == liftedKey } ?: return 0f
            return fingerY - grabOffset - row.offset
        }

    /** 按当前顺序排好的内容 */
    val items: List<T>
        get() {
            val source = source()
            val order = draftOrder ?: return source
            val byKey = source.associateBy(keyOf)
            // 拖动途中新加进来的排在最后
            return order.mapNotNull(byKey::get) + source.filter { keyOf(it) !in order }
        }

    private val visibleRows: List<LazyListItemInfo>
        get() {
            val keys = draftOrder ?: source().map(keyOf)
            return listState.layoutInfo.visibleItemsInfo.filter { it.key in keys }
        }

    /** @return 手指下面有没有可以拿起来的行 */
    internal fun lift(y: Float): Boolean {
        val contentY = y + listState.layoutInfo.viewportStartOffset
        val row =
            visibleRows.firstOrNull { contentY >= it.offset && contentY < it.offset + it.size }
        if (row == null || source().size < 2) return false
        grabOffset = contentY - row.offset
        fingerY = contentY
        liftedAt = contentY
        homeOffset = row.offset.toFloat()
        draftOrder = source().map(keyOf)
        liftedKey = row.key
        landing.grab()
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        return true
    }

    internal fun moveFingerTo(y: Float) {
        fingerY = y + listState.layoutInfo.viewportStartOffset
    }

    /** 松手：顺序立即交给页面，画面上再落到位。 */
    internal fun drop() {
        if (draftOrder == null) return
        val reordered = items
        letGo(from = liftedTranslation)
        if (reordered.map(keyOf) != source().map(keyOf)) onReorder(reordered)
    }

    /** 被系统打断：顺序不变，拿起的那一行滑回原处。 */
    internal fun cancel() {
        if (draftOrder == null) return
        // 顺序变回去时列表会跟着第一条可见的行走，要钉住现在的滚动位置
        listState.requestScrollToItem(
            listState.firstVisibleItemIndex,
            listState.firstVisibleItemScrollOffset,
        )
        letGo(from = fingerY - grabOffset - homeOffset)
    }

    private fun letGo(from: Float) {
        landing.dragTo(from)
        landing.release(velocity = 0f)
        draftOrder = null
    }

    /** 落稳了，不再浮在其他行上面 */
    internal fun onLanded() {
        if (draftOrder == null) liftedKey = null
    }

    /** 每一帧：靠近边缘时滚动列表，再看越过了哪几行。 */
    internal fun onFrame(elapsedSeconds: Float, edge: Float, speed: Float) {
        // 拖着的那一行可能已经被删掉了
        if (draftOrder == null || source().none { keyOf(it) == liftedKey }) return
        val layout = listState.layoutInfo
        val top = layout.viewportStartOffset + layout.beforeContentPadding
        val bottom = layout.viewportEndOffset - layout.afterContentPadding
        val pull =
            when {
                fingerY == liftedAt -> 0f
                fingerY < top + edge -> (fingerY - top) / edge - 1f
                fingerY > bottom - edge -> 1f - (bottom - fingerY) / edge
                else -> 0f
            }
        if (pull != 0f) {
            homeOffset -=
                listState.dispatchRawDelta(pull.coerceIn(-1f, 1f) * speed * elapsedSeconds)
        }
        swapPassedRows()
    }

    private fun swapPassedRows() {
        val order = draftOrder ?: return
        val rows = visibleRows
        val lifted = rows.firstOrNull { it.key == liftedKey } ?: return
        val center = fingerY - grabOffset + lifted.size / 2f
        val passed =
            rows.lastOrNull { it.index > lifted.index && it.offset + it.size / 2f < center }
                ?: rows.firstOrNull { it.index < lifted.index && it.offset + it.size / 2f > center }
                ?: return
        // 列表会跟着第一条可见的行走，换的正好是它时要钉住现在的滚动位置
        val first = listState.firstVisibleItemIndex
        if (first in minOf(lifted.index, passed.index)..maxOf(lifted.index, passed.index)) {
            listState.requestScrollToItem(first, listState.firstVisibleItemScrollOffset)
        }
        draftOrder =
            order.toMutableList().apply {
                remove(lifted.key)
                add(order.indexOf(passed.key), lifted.key)
            }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    /** 把 [key] 往前或往后挪一位，给读屏的操作菜单用。 */
    internal fun move(key: Any, step: Int): Boolean {
        if (!canMove(key, step)) return false
        val from = source().indexOfFirst { keyOf(it) == key }
        onReorder(source().toMutableList().apply { add(from + step, removeAt(from)) })
        return true
    }

    internal fun canMove(key: Any, step: Int): Boolean {
        val from = source().indexOfFirst { keyOf(it) == key }
        return from >= 0 && from + step in source().indices
    }
}

/**
 * 长按拖动排序的状态。
 *
 * @param items 现在的顺序
 * @param key 每一项的唯一标识，要和列表里的 key 一致
 * @param onReorder 顺序变了时调用，参数是新顺序；要立刻更新 [items]，再去保存，否则松手后会先跳回原处
 */
@Composable
fun <T> rememberReorderState(
    items: List<T>,
    listState: LazyListState,
    key: (T) -> Any,
    onReorder: (List<T>) -> Unit,
): ReorderState<T> {
    val currentItems by rememberUpdatedState(items)
    val currentOnReorder by rememberUpdatedState(onReorder)
    val haptics = LocalHapticFeedback.current
    val state =
        remember(listState, haptics) {
            ReorderState(listState, { currentItems }, key, haptics) { currentOnReorder(it) }
        }

    val density = LocalDensity.current
    val isDragging = state.isDragging
    LaunchedEffect(state, isDragging) {
        if (!isDragging) return@LaunchedEffect
        val edge = with(density) { AUTO_SCROLL_EDGE.toPx() }
        val speed = with(density) { AUTO_SCROLL_SPEED.toPx() }
        var lastFrame = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                state.onFrame((now - lastFrame) / 1_000_000_000f, edge, speed)
                lastFrame = now
            }
        }
    }
    state.landing.SettleEffect(
        spec = Awara.motion.layout.spec(0.5f),
        onSettled = state::onLanded,
        target = { 0f },
    )
    return state
}

/** 加在列表上：长按一行拿起来，拖动换位置，拖到上下边缘时自动滚动。 */
fun Modifier.reordersOnLongPress(state: ReorderState<*>): Modifier =
    pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!awaitStillLongPress(down) || !state.lift(down.position.y)) return@awaitEachGesture
            var isDropped = false
            try {
                while (!isDropped) {
                    // 抢在行自己的点按和列表滚动之前拿走事件，松手时才不会又算一次点按
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val finger = event.changes.firstOrNull { it.id == down.id }
                    // 被系统打断时也会收到一次抬手，但它已经被拿走了
                    if (finger == null || finger.isConsumed) break
                    event.changes.forEach { it.consume() }
                    if (finger.pressed) state.moveFingerTo(finger.position.y) else isDropped = true
                }
            } finally {
                if (isDropped) state.drop() else state.cancel()
            }
        }
    }

/** 按住不动满长按的时间才返回 `true`；移动、松手或者被别的手势拿走都不算。 */
private suspend fun AwaitPointerEventScope.awaitStillLongPress(down: PointerInputChange): Boolean =
    try {
        withTimeout(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                // 从按下之后的事件看起：按下那一下会被行的点按拿走，不算数
                awaitPointerEvent()
                val event = awaitPointerEvent(PointerEventPass.Final)
                val finger = event.changes.firstOrNull { it.id == down.id }
                val moved = finger?.let { (it.position - down.position).getDistance() }
                if (
                    moved == null ||
                        !finger.pressed ||
                        finger.isConsumed ||
                        moved > viewConfiguration.touchSlop
                ) {
                    break
                }
            }
            false
        }
    } catch (_: PointerEventTimeoutCancellationException) {
        true
    }

/**
 * 可以拖动排序的一行：拿起来时浮在其他行上面，其他行给它让位。加在可以点按的那一层上，行本身不要画底色。
 *
 * 读屏时不用拖，操作菜单里有「上移」和「下移」。
 */
@Composable
fun LazyItemScope.reorderableItem(state: ReorderState<*>, key: Any): Modifier {
    val isLifted = state.liftedKey == key
    val isDragging = isLifted && state.isDragging
    val lift by
        animateFloatAsState(
            targetValue = if (isDragging) 1f else 0f,
            animationSpec = Awara.motion.lift.spec(0.001f),
            label = "reorder_lift",
        )
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)
    val shape = RoundedCornerShape(Awara.shapes.extraLarge)
    val placement =
        if (isLifted) {
            Modifier.zIndex(1f)
                .graphicsLayer {
                    translationY = state.liftedTranslation
                    scaleX = 1f + (LIFTED_SCALE - 1f) * lift
                    scaleY = scaleX
                    shadowElevation = LIFTED_ELEVATION.toPx() * lift.coerceAtLeast(0f)
                    this.shape = shape
                }
                .background(Awara.colors.lifted, shape)
        } else {
            Modifier.animateItem(
                fadeInSpec = null,
                placementSpec = Awara.motion.layout.spec(),
                fadeOutSpec = null,
            )
        }
    return placement.semantics {
        customActions =
            listOfNotNull(
                CustomAccessibilityAction(moveUp) { state.move(key, -1) }
                    .takeIf { state.canMove(key, -1) },
                CustomAccessibilityAction(moveDown) { state.move(key, 1) }
                    .takeIf { state.canMove(key, 1) },
            )
    }
}
