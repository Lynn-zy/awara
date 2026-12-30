package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.Awara

/** 登记位于 [AwaraPager] 内的横向滚动控件（如作品货架），供垂直列表惯性减速期间判断落指归属。 */
internal class NestedHorizontalRegionRegistry {
    private val regions = LinkedHashMap<Any, LayoutCoordinates>()

    fun update(key: Any, coordinates: LayoutCoordinates) {
        regions[key] = coordinates
    }

    fun remove(key: Any) {
        regions.remove(key)
    }

    fun containsRootPoint(rootOffset: Offset): Boolean =
        regions.values.any { coords -> coords.isAttached && coords.boundsInRoot().contains(rootOffset) }
}

internal val LocalNestedHorizontalRegions =
    staticCompositionLocalOf<NestedHorizontalRegionRegistry?> { null }

/**
 * 将页内横向滚动区域登记到最近的 [AwaraPager]，避免外层垂直列表减速时被分页器抢先拦截横向拖动。
 */
internal fun Modifier.registerNestedHorizontalScrollRegion(): Modifier = composed {
    val registry = LocalNestedHorizontalRegions.current ?: return@composed this
    val key = remember { Any() }
    DisposableEffect(registry, key) {
        onDispose { registry.remove(key) }
    }
    onGloballyPositioned { coordinates -> registry.update(key, coordinates) }
}

/**
 * 左右滑动的分页器。重做的页面都用它，不直接用 `HorizontalPager`。
 *
 * 每次手势先看方向：横着走归分页器，竖着走归页面里的列表，换页没停稳、列表还在滑时也一样。平台的分页器和列表在自己没停稳时
 * 一碰就把整个手势拿走，不看方向，另一个方向的第一下就没有反应，所以横向的手势由这里接。
 * 页内已登记的横向滚动控件（如 [AwaraWorkShelfRow]）在分页器停稳时优先自己滚动，滚到尽头继续拖动再转交分页器翻页；
 * 若分页器尚未停稳，落在货架上的横滑也会先接手打断当前翻页。
 * 松手后落在哪一页见 [pagerLandingPage]。
 *
 * @param state 记录当前在哪一页，可以和 [AwaraTabRow] 共用
 * @param isListMoving 当前这一页里的列表此刻是不是还在滑或越界回弹
 * @param preloadedPages 当前页两边各提前准备几页，内容要等网络、翻过去不能是空的时候用
 * @param contentPadding 两边留出多少，露出前后两页的边
 * @param pageSpacing 两页之间的空隙
 * @param pageContent 每一页的内容
 */
@Composable
fun AwaraPager(
    state: PagerState,
    isListMoving: () -> Boolean,
    modifier: Modifier = Modifier,
    preloadedPages: Int = 0,
    contentPadding: PaddingValues = PaddingValues(),
    pageSpacing: Dp = 0.dp,
    pageContent: @Composable PagerScope.(page: Int) -> Unit,
) {
    val overscroll = rememberOverscrollEffect()
    val nestedRegions = remember { NestedHorizontalRegionRegistry() }
    val nestedHorizontal = rememberNestedHorizontalPagerConnection(state, overscroll)
    CompositionLocalProvider(LocalNestedHorizontalRegions provides nestedRegions) {
        HorizontalPager(
            state = state,
            modifier =
                modifier
                    .nestedScroll(nestedHorizontal)
                    .turnsPages(state, overscroll, isListMoving, nestedRegions),
            contentPadding = contentPadding,
            pageSpacing = pageSpacing,
            beyondViewportPageCount = preloadedPages,
            userScrollEnabled = false,
            overscrollEffect = overscroll,
            pageContent = pageContent,
        )
    }
}

private suspend fun ScrollScope.settlePagerFling(
    pager: PagerState,
    startPage: Int,
    velocityX: Float,
    forward: Float,
    spec: AnimationSpec<Float>,
    haptics: HapticFeedback,
    overscroll: OverscrollEffect?,
) {
    val land: suspend (Velocity) -> Velocity = { finger ->
        val speed = forward * finger.x / pager.pageStride
        val target = pagerLandingPage(startPage, pager.position, speed, pager.pageCount - 1)
        if (target != startPage) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        if (pager.position == target.toFloat()) {
            // 滑到头了还往外甩，速度全留给拉伸效果
            Velocity.Zero
        } else {
            settlePager(pager, target, speed, spec)
            finger
        }
    }
    val lifted = Velocity(velocityX, 0f)
    overscroll?.applyToFling(lifted, land) ?: land(lifted)
}

private sealed interface NestedPagerDrag {
    data object Idle : NestedPagerDrag

    /** 由页内货架滚到尽头后继续拖出分页器，反方向拉回 [startPage] 时交还给货架。 */
    data class FromChildEnd(val startPage: Int) : NestedPagerDrag

    /** 分页器尚未停稳时直接接手打断旧翻页，全程由分页器控制直至松手落定。 */
    data class InterruptedSettle(val startPage: Int) : NestedPagerDrag
}

/**
 * 接收页内横向滚动控件滚到头后剩余的手指横向拖动，转交分页器翻页。
 *
 * 仅处理 [NestedScrollSource.UserInput] 拖动，忽略 [NestedScrollSource.SideEffect] 惯性，
 * 避免货架快速一甩撞边时顺手误翻页；反方向回拉时先归位分页器并归零亚像素残留，再把剩余拖动交还子列表。
 */
@Composable
private fun rememberNestedHorizontalPagerConnection(
    pager: PagerState,
    overscroll: OverscrollEffect?,
): NestedScrollConnection {
    val scope = rememberCoroutineScope()
    val spec = Awara.motion.page.spec(0.001f)
    val haptics = LocalHapticFeedback.current
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    return remember(pager, spec, haptics, overscroll, forward) {
        object : NestedScrollConnection {
            private var drag: NestedPagerDrag = NestedPagerDrag.Idle
            private var settleJob: Job? = null

            private fun stopRunningPagerScroll() {
                settleJob?.cancel()
                // 同步抢占同优先级的 MutatorMutex，立即取消 turnsPages、onPreFling 或切标签的未完动画
                settleJob =
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        pager.stopScroll(MutatePriority.UserInput)
                    }
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.x == 0f) {
                    return Offset.Zero
                }
                if (drag is NestedPagerDrag.Idle) {
                    // 分页器尚未停稳在整数页时直接接手，防止旧弹簧和手指对抗或把回拉位移交给货架
                    val pagerUnsettled =
                        pager.currentPageOffsetFraction != 0f || pager.isScrollInProgress
                    if (!pagerUnsettled) return Offset.Zero
                    stopRunningPagerScroll()
                    drag = NestedPagerDrag.InterruptedSettle(pager.currentPage)
                }
                val fromChildEnd = drag as? NestedPagerDrag.FromChildEnd
                if (fromChildEnd != null) {
                    val startPage = fromChildEnd.startPage
                    val offsetPx = (pager.position - startPage) * pager.pageStride
                    val requestPagePx = forward * available.x
                    // 反方向拉回起点整数页时裁剪至回退距离内，避免把本应交还货架的多余位移喂给边缘拉伸
                    if (offsetPx != 0f && sign(requestPagePx) != sign(offsetPx)) {
                        val maxBackFingerX = -offsetPx * forward
                        val clampedFingerX =
                            if (maxBackFingerX > 0f) available.x.coerceAtMost(maxBackFingerX)
                            else available.x.coerceAtLeast(maxBackFingerX)
                        val pullBack = { finger: Offset ->
                            val currentOffsetPx = (pager.position - startPage) * pager.pageStride
                            val reqPx = forward * finger.x
                            val backPagePx =
                                if (currentOffsetPx > 0f) reqPx.coerceAtLeast(-currentOffsetPx)
                                else reqPx.coerceAtMost(-currentOffsetPx)
                            val consumedPagePx = pager.dispatchRawDelta(backPagePx)
                            Offset(forward * consumedPagePx, 0f)
                        }
                        val finger = Offset(clampedFingerX, 0f)
                        val consumed =
                            overscroll?.applyToScroll(finger, source, pullBack) ?: pullBack(finger)
                        val residualPx = (startPage - pager.position) * pager.pageStride
                        if (abs(residualPx) < 0.5f) {
                            if (residualPx != 0f) pager.dispatchRawDelta(residualPx)
                            drag = NestedPagerDrag.Idle
                        }
                        return consumed
                    }
                }
                return Offset(dragPager(available.x, source), 0f)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput || available.x == 0f) {
                    return Offset.Zero
                }
                return Offset(dragPager(available.x, source), 0f)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val activeStartPage =
                    when (val current = drag) {
                        NestedPagerDrag.Idle -> return Velocity.Zero
                        is NestedPagerDrag.FromChildEnd -> current.startPage
                        is NestedPagerDrag.InterruptedSettle -> current.startPage
                    }
                drag = NestedPagerDrag.Idle
                settleJob?.cancel()
                settleJob =
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        pager.scroll(MutatePriority.UserInput) {
                            settlePagerFling(
                                pager = pager,
                                startPage = activeStartPage,
                                velocityX = available.x,
                                forward = forward,
                                spec = spec,
                                haptics = haptics,
                                overscroll = overscroll,
                            )
                        }
                    }
                return Velocity(available.x, 0f)
            }

            private fun dragPager(deltaX: Float, source: NestedScrollSource): Float {
                val pageDelta = forward * deltaX
                if (drag is NestedPagerDrag.Idle) {
                    val canMove =
                        (pageDelta > 0f && pager.position < pager.pageCount - 1f) ||
                            (pageDelta < 0f && pager.position > 0f)
                    if (!canMove) return 0f
                    stopRunningPagerScroll()
                    drag = NestedPagerDrag.FromChildEnd(pager.currentPage)
                }
                val turn = { finger: Offset ->
                    Offset(forward * pager.dispatchRawDelta(forward * finger.x), 0f)
                }
                val finger = Offset(deltaX, 0f)
                val consumed = overscroll?.applyToScroll(finger, source, turn) ?: turn(finger)
                return consumed.x
            }
        }
    }
}

@Composable
private fun Modifier.turnsPages(
    pager: PagerState,
    overscroll: OverscrollEffect?,
    isListMoving: () -> Boolean,
    nestedRegions: NestedHorizontalRegionRegistry,
): Modifier {
    val scope = rememberCoroutineScope()
    val spec = Awara.motion.page.spec(0.001f)
    val haptics = LocalHapticFeedback.current
    val currentIsListMoving by rememberUpdatedState(isListMoving)
    // 手指往左是往后翻，从右往左排的语言相反
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    val pagerCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return this.onGloballyPositioned { pagerCoordinates[0] = it }
        .pointerInput(pager, spec, haptics, overscroll, forward, nestedRegions) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val onNestedHorizontal =
                    pagerCoordinates[0]?.takeIf { it.isAttached }?.let { coords ->
                        nestedRegions.containsRootPoint(coords.localToRoot(down.position))
                    } == true
                // 滑动中的列表一碰就拿走手势，要抢在它前面看方向；但落在页内横向货架上时仍让货架先滚
                val pass =
                    if (currentIsListMoving() && !onNestedHorizontal) PointerEventPass.Initial
                    else PointerEventPass.Main
                val tracker = VelocityTracker()
                tracker.addPointerInputChange(down)
                var last = awaitSidewaysDrag(down, tracker, pass) ?: return@awaitEachGesture

                val moved = (last.position - down.position).x
                val drags = Channel<Float>(Channel.UNLIMITED)
                drags.trySend(moved - sign(moved) * viewConfiguration.touchSlop)
                val startPage = pager.currentPage
                var velocity = 0f
                scope.launch {
                    pager.scroll(MutatePriority.UserInput) {
                        val turn = { finger: Offset ->
                            Offset(forward * scrollBy(forward * finger.x), 0f)
                        }
                        for (drag in drags) {
                            val finger = Offset(drag, 0f)
                            overscroll?.applyToScroll(finger, NestedScrollSource.UserInput, turn)
                                ?: turn(finger)
                        }
                        settlePagerFling(
                            pager = pager,
                            startPage = startPage,
                            velocityX = velocity,
                            forward = forward,
                            spec = spec,
                            haptics = haptics,
                            overscroll = overscroll,
                        )
                    }
                }
                try {
                    while (last.pressed) {
                        last.consume()
                        last =
                            awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id }
                                ?: break
                        tracker.addPointerInputChange(last)
                        drags.trySend(last.positionChange().x)
                    }
                    // 系统半路收走手势（例如侧滑返回）时，抬手这一下是消费过的，不算甩
                    if (!last.isConsumed) velocity = tracker.calculateVelocity().x
                    last.consume()
                } finally {
                    drags.close()
                }
            }
        }
}

/**
 * 等手指横着走过触摸阈值，返回那一刻的位置。松手了，或者被页面里的控件拿走了，返回空。
 *
 * 平时（[PointerEventPass.Main]）和页面里横着滑的控件用同一个标准，只看横向走了多远，同时到阈值时让给它们。
 * 抢在列表前面看的时候（[PointerEventPass.Initial]）要自己判断方向，竖着走得更多就返回空。
 */
private suspend fun AwaitPointerEventScope.awaitSidewaysDrag(
    down: PointerInputChange,
    tracker: VelocityTracker,
    pass: PointerEventPass,
): PointerInputChange? {
    while (true) {
        val finger = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id }
        if (finger == null || !finger.pressed) return null
        // 按下的那一下会被卡片的点按消费，不算被拿走
        if (finger.isConsumed && finger.previousPressed) return null
        tracker.addPointerInputChange(finger)
        val sideways = abs(finger.position.x - down.position.x)
        val upright = abs(finger.position.y - down.position.y)
        val isEarly = pass == PointerEventPass.Initial
        if (isEarly && upright > viewConfiguration.touchSlop && upright >= sideways) return null
        if (sideways > viewConfiguration.touchSlop) return finger
    }
}
