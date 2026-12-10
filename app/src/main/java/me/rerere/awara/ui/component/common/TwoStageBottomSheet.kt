package me.rerere.awara.ui.component.common

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 二段式底部抽屉的三个稳定停留档位。 */
enum class TwoStageSheetDetent {
    HIDDEN,
    HALF,
    FULL,
}

/** 二段式抽屉在当前视口下的半屏与铺满高度（px）。 */
data class TwoStageSheetDetentHeights(
    val halfHeightPx: Float,
    val fullHeightPx: Float,
)

/** 二段式抽屉吸附判定所需的几何与速度阈值参数包。 */
data class TwoStageSheetSettleConfig(
    val halfHeightPx: Float,
    val fullHeightPx: Float,
    val flingVelocityThresholdPx: Float,
    val maxDismissDistanceThresholdPx: Float,
)

/**
 * 二段式抽屉内容槽位上下文，向业务层暴露列表滚动权限、嵌套滚动修饰符、触底拉伸修饰符与档位控制动作。
 */
data class TwoStageSheetScope(
    val listScrollEnabled: Boolean,
    val listContainerModifier: Modifier,
    val listContentStretchModifier: Modifier,
    val expandToFull: () -> Unit,
    val dismiss: () -> Unit,
)

private val SHEET_MAX_WIDTH = 640.dp
private val SHEET_SETTLE_SPRING =
    spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
private const val EXPAND_SETTLE_FRACTION_THRESHOLD = 0.25f
private const val COLLAPSE_SETTLE_FRACTION_THRESHOLD = 0.22f
private const val DISMISS_SETTLE_FRACTION_THRESHOLD = 0.28f
private const val MAX_HALF_TO_FULL_HEIGHT_RATIO = 0.82f
private const val BOTTOM_OVERSCROLL_MAX_EXTRA_SCALE = 0.075f
private const val BOTTOM_OVERSCROLL_DAMPING_DP = 180f
private const val BOTTOM_OVERSCROLL_MAX_PULL_DP = 420f
private const val BOTTOM_OVERSCROLL_ABSORB_VELOCITY_THRESHOLD_DP = 320f
private const val SETTLE_FLING_VELOCITY_THRESHOLD_DP = 420f
private const val MAX_DISMISS_THRESHOLD_DP = 120f

/**
 * 计算当前视口下的半屏与铺满档位高度，严格保证在横屏、分屏或软键盘压缩时下界永不超过上界。
 *
 * @param containerHeightPx 对话框可用容器高度（px，已扣除 IME）
 * @param statusBarTopPx 顶部状态栏高度（px）
 * @param navBarBottomPx 底部导航栏高度（px，IME 弹出时为 0）
 * @param halfContentHeightPx 期望的半屏内容区高度（px）
 * @param dragHandleReservedPx 顶部拖把预留高度（px）
 * @param minHalfHeightPx 半屏最小保底高度（px）
 * @return 安全夹紧后的半屏与铺满高度
 */
fun calculateTwoStageSheetDetentHeightsPx(
    containerHeightPx: Float,
    statusBarTopPx: Float,
    navBarBottomPx: Float,
    halfContentHeightPx: Float,
    dragHandleReservedPx: Float,
    minHalfHeightPx: Float,
): TwoStageSheetDetentHeights {
    val fullHeightPx = (containerHeightPx - statusBarTopPx.coerceAtLeast(0f)).coerceAtLeast(1f)
    val maxHalfHeightPx = (fullHeightPx * MAX_HALF_TO_FULL_HEIGHT_RATIO).coerceIn(1f, fullHeightPx)
    val safeMinHalfPx = minOf(minHalfHeightPx.coerceAtLeast(1f), maxHalfHeightPx)
    val desiredHalfPx = halfContentHeightPx + dragHandleReservedPx + navBarBottomPx.coerceAtLeast(0f)
    val halfHeightPx = desiredHalfPx.coerceIn(safeMinHalfPx, maxHalfHeightPx)
    return TwoStageSheetDetentHeights(halfHeightPx = halfHeightPx, fullHeightPx = fullHeightPx)
}

private fun shouldCrossDetent(
    directionalVelocity: Float,
    flingThreshold: Float,
    reachedDistanceThreshold: Boolean,
): Boolean =
    directionalVelocity > flingThreshold ||
        (directionalVelocity >= -flingThreshold && reachedDistanceThreshold)

/**
 * 依据单次手势的起始档位、当前面板高度、下滑收起位移与松手速度，判定目标停留档位。
 *
 * 严格约束单次手势最多跨越一个阶段：
 * - 从 [TwoStageSheetDetent.HALF] 出发：上滑仅吸附到 [TwoStageSheetDetent.FULL]，下拉仅吸附到 [TwoStageSheetDetent.HIDDEN]
 * - 从 [TwoStageSheetDetent.FULL] 出发：下拉最多回到 [TwoStageSheetDetent.HALF]，绝不在同一次手势中直接关闭
 *
 * @param startDetent 本次手势开始时的稳定档位
 * @param currentHeightPx 松手时面板实时高度（px）
 * @param dismissTranslationPx 松手时面板向下滑出位移（px）
 * @param velocityYPxPerSec 松手时纵向速度（向下为正，px/s）
 * @param config 面板几何高度与切档阈值参数包
 * @return 松手后应动画吸附的目标档位
 */
fun resolveTwoStageSheetSettleDetent(
    startDetent: TwoStageSheetDetent,
    currentHeightPx: Float,
    dismissTranslationPx: Float,
    velocityYPxPerSec: Float,
    config: TwoStageSheetSettleConfig,
): TwoStageSheetDetent {
    val safeHalf = config.halfHeightPx.coerceAtLeast(1f)
    val safeFull = config.fullHeightPx.coerceAtLeast(safeHalf)
    val expandSpan = (safeFull - safeHalf).coerceAtLeast(0f)
    val fling = config.flingVelocityThresholdPx

    return when (startDetent) {
        TwoStageSheetDetent.FULL -> {
            if (expandSpan <= 1f) return TwoStageSheetDetent.FULL
            val collapsedRatio = ((safeFull - currentHeightPx) / expandSpan).coerceIn(0f, 1f)
            if (
                shouldCrossDetent(
                    directionalVelocity = velocityYPxPerSec,
                    flingThreshold = fling,
                    reachedDistanceThreshold = collapsedRatio >= COLLAPSE_SETTLE_FRACTION_THRESHOLD,
                )
            ) {
                TwoStageSheetDetent.HALF
            } else {
                TwoStageSheetDetent.FULL
            }
        }

        TwoStageSheetDetent.HALF -> {
            when {
                dismissTranslationPx > 0.5f -> {
                    val dismissThreshold =
                        minOf(
                            safeHalf * DISMISS_SETTLE_FRACTION_THRESHOLD,
                            config.maxDismissDistanceThresholdPx,
                        )
                    if (
                        shouldCrossDetent(
                            directionalVelocity = velocityYPxPerSec,
                            flingThreshold = fling,
                            reachedDistanceThreshold = dismissTranslationPx >= dismissThreshold,
                        )
                    ) {
                        TwoStageSheetDetent.HIDDEN
                    } else {
                        TwoStageSheetDetent.HALF
                    }
                }

                expandSpan > 1f && currentHeightPx > safeHalf + 0.5f -> {
                    val expandedRatio = ((currentHeightPx - safeHalf) / expandSpan).coerceIn(0f, 1f)
                    if (
                        shouldCrossDetent(
                            directionalVelocity = -velocityYPxPerSec,
                            flingThreshold = fling,
                            reachedDistanceThreshold = expandedRatio >= EXPAND_SETTLE_FRACTION_THRESHOLD,
                        )
                    ) {
                        TwoStageSheetDetent.FULL
                    } else {
                        TwoStageSheetDetent.HALF
                    }
                }

                velocityYPxPerSec < -fling && expandSpan > 1f -> TwoStageSheetDetent.FULL
                velocityYPxPerSec > fling -> TwoStageSheetDetent.HIDDEN
                else -> TwoStageSheetDetent.HALF
            }
        }

        TwoStageSheetDetent.HIDDEN -> TwoStageSheetDetent.HIDDEN
    }
}

/**
 * 将列表触底后继续上滑的原始拉动像素映射为平滑、有界的纵向拉伸倍率。
 *
 * 使用纯 Compose `scaleY` 替代透明窗口内的原生 `EdgeEffect` 拉伸，保留弹性触底反馈并杜绝背景镂空。
 *
 * @param pullPx 触底后累积上拉像素（非负）
 * @param dampingPx 阻尼特征像素，越大拉伸越克制
 * @return 位于 `[1f, 1f + BOTTOM_OVERSCROLL_MAX_EXTRA_SCALE]` 的纵向缩放倍率
 */
fun calculateBottomOverscrollScaleY(
    pullPx: Float,
    dampingPx: Float,
): Float {
    val safePull = pullPx.coerceAtLeast(0f)
    if (safePull <= 0f || dampingPx <= 0f) return 1f
    val normalized = 1f - exp((-safePull / dampingPx).toDouble()).toFloat()
    return 1f + BOTTOM_OVERSCROLL_MAX_EXTRA_SCALE * normalized.coerceIn(0f, 1f)
}

/**
 * 二段式抽屉的状态与手势控制器，负责管理半屏/铺满/收起状态机、动画协程取消及列表嵌套滚动。
 */
internal class TwoStageSheetController(
    private val scope: CoroutineScope,
    private val flingThresholdPx: Float,
    private val maxDismissThresholdPx: Float,
    private val overscrollDampingPx: Float,
    private val overscrollMaxPullPx: Float,
    private val overscrollAbsorbVelocityPx: Float,
    private val onDismissFinished: () -> Unit,
) {
    var currentDetent by mutableStateOf(TwoStageSheetDetent.HALF)
        private set
    var dismissing by mutableStateOf(false)
        private set
    var initialized by mutableStateOf(false)
        private set
    var sheetHeightPx by mutableStateOf(0f)
        private set
    var dismissTranslationPx by mutableStateOf(0f)
        private set
    var bottomOverscrollPullPx by mutableStateOf(0f)
        private set

    private var gestureStartDetent: TwoStageSheetDetent = TwoStageSheetDetent.HALF
    private var bounds = TwoStageSheetDetentHeights(halfHeightPx = 1f, fullHeightPx = 1f)
    private var sheetAnimJob: Job? = null
    private var overscrollAnimJob: Job? = null
    private var listConsumedDownwardInGesture = false

    val overscrollScaleY: Float
        get() = calculateBottomOverscrollScaleY(bottomOverscrollPullPx, overscrollDampingPx)

    /** 同步当前视口计算出的半屏/铺满高度，首次调用播放底部滑入动画。 */
    fun syncBounds(newBounds: TwoStageSheetDetentHeights) {
        bounds = newBounds
        if (!initialized) {
            initialized = true
            sheetHeightPx = newBounds.halfHeightPx
            dismissTranslationPx = newBounds.halfHeightPx
            launchSheetAnim {
                animate(
                    initialValue = newBounds.halfHeightPx,
                    targetValue = 0f,
                    animationSpec = SHEET_SETTLE_SPRING,
                ) { value, _ ->
                    dismissTranslationPx = value
                }
            }
        } else if (!dismissing) {
            sheetAnimJob?.cancel()
            sheetHeightPx =
                if (currentDetent == TwoStageSheetDetent.FULL) newBounds.fullHeightPx
                else newBounds.halfHeightPx
            dismissTranslationPx = 0f
        }
    }

    fun effectiveSheetHeightPx(fallbackHalfPx: Float): Float =
        if (initialized) sheetHeightPx else fallbackHalfPx

    fun effectiveDismissTranslationPx(fallbackHalfPx: Float): Float =
        if (initialized) dismissTranslationPx else fallbackHalfPx

    fun onOuterDragStart() {
        gestureStartDetent = currentDetent
        sheetAnimJob?.cancel()
    }

    fun onOuterDragDelta(deltaY: Float) {
        applyDragDelta(deltaY, gestureStartDetent)
    }

    fun onOuterDragStopped(velocityY: Float) {
        settle(gestureStartDetent, velocityY)
    }

    /** 从半屏平滑展开至全屏档位（例如输入关键词搜索候选列表时自动留出足够视野）。 */
    fun expandToFull() {
        if (dismissing || currentDetent != TwoStageSheetDetent.HALF) return
        animateToDetent(TwoStageSheetDetent.FULL)
    }

    fun dismissFromCurrentHeight() {
        val currentHeight = if (initialized) sheetHeightPx else bounds.halfHeightPx
        animateDismiss(currentHeight.coerceAtLeast(bounds.halfHeightPx))
    }

    fun createListNestedScrollConnection(): NestedScrollConnection =
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (dismissing || source != NestedScrollSource.Drag) return Offset.Zero
                if (available.y < 0f) {
                    listConsumedDownwardInGesture = false
                }
                if (available.y > 0f && bottomOverscrollPullPx > 0f) {
                    overscrollAnimJob?.cancel()
                    val consumedPull = minOf(available.y, bottomOverscrollPullPx)
                    bottomOverscrollPullPx = (bottomOverscrollPullPx - consumedPull).coerceAtLeast(0f)
                    return Offset(0f, consumedPull)
                }
                if (
                    currentDetent == TwoStageSheetDetent.FULL &&
                        sheetHeightPx < bounds.fullHeightPx - 0.5f
                ) {
                    applyDragDelta(available.y, TwoStageSheetDetent.FULL)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (
                    dismissing ||
                        source != NestedScrollSource.Drag ||
                        currentDetent != TwoStageSheetDetent.FULL
                ) {
                    return Offset.Zero
                }
                // 本次下拉手势内若列表实际向下滚动过（说明起手未触顶），触顶后停在顶部不顺带折回半屏。
                if (consumed.y > 0.5f) {
                    listConsumedDownwardInGesture = true
                }
                if (available.y > 0f && !listConsumedDownwardInGesture) {
                    applyDragDelta(available.y, TwoStageSheetDetent.FULL)
                    return Offset(0f, available.y)
                }
                if (available.y < 0f && sheetHeightPx >= bounds.fullHeightPx - 0.5f) {
                    overscrollAnimJob?.cancel()
                    bottomOverscrollPullPx =
                        (bottomOverscrollPullPx - available.y).coerceIn(0f, overscrollMaxPullPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dismissing) return Velocity.Zero
                return if (consumePendingFling(available.y)) {
                    listConsumedDownwardInGesture = false
                    Velocity(0f, available.y)
                } else {
                    Velocity.Zero
                }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                listConsumedDownwardInGesture = false
                if (dismissing) return Velocity.Zero
                if (consumePendingFling(available.y)) return Velocity(0f, available.y)
                if (
                    currentDetent == TwoStageSheetDetent.FULL &&
                        sheetHeightPx >= bounds.fullHeightPx - 0.5f &&
                        available.y < -overscrollAbsorbVelocityPx
                ) {
                    absorbBottomOverscrollImpulse(available.y)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }

    private fun applyDragDelta(deltaY: Float, startDetent: TwoStageSheetDetent) {
        if (dismissing || deltaY == 0f) return
        sheetAnimJob?.cancel()
        var remaining = deltaY
        var nextHeight = sheetHeightPx
        var nextDismiss = dismissTranslationPx

        when (startDetent) {
            TwoStageSheetDetent.HALF -> {
                if (remaining < 0f) {
                    if (nextDismiss > 0f) {
                        val updated = (nextDismiss + remaining).coerceAtLeast(0f)
                        remaining += (nextDismiss - updated)
                        nextDismiss = updated
                    }
                    if (remaining < 0f) {
                        nextHeight =
                            (nextHeight - remaining).coerceIn(bounds.halfHeightPx, bounds.fullHeightPx)
                    }
                } else {
                    if (nextHeight > bounds.halfHeightPx) {
                        val updated = (nextHeight - remaining).coerceAtLeast(bounds.halfHeightPx)
                        remaining -= (nextHeight - updated)
                        nextHeight = updated
                    }
                    if (remaining > 0f) {
                        nextDismiss = (nextDismiss + remaining).coerceIn(0f, bounds.halfHeightPx)
                    }
                }
            }

            TwoStageSheetDetent.FULL -> {
                // 从铺满态下拉时高度下限严格卡死在半屏，绝不在同一次手势中进入关闭位移。
                nextDismiss = 0f
                nextHeight =
                    (nextHeight - remaining).coerceIn(bounds.halfHeightPx, bounds.fullHeightPx)
            }

            TwoStageSheetDetent.HIDDEN -> return
        }

        sheetHeightPx = nextHeight
        dismissTranslationPx = nextDismiss
    }

    private fun settle(startDetent: TwoStageSheetDetent, velocityY: Float) {
        if (dismissing) return
        val target =
            resolveTwoStageSheetSettleDetent(
                startDetent = startDetent,
                currentHeightPx = sheetHeightPx,
                dismissTranslationPx = dismissTranslationPx,
                velocityYPxPerSec = velocityY,
                config =
                    TwoStageSheetSettleConfig(
                        halfHeightPx = bounds.halfHeightPx,
                        fullHeightPx = bounds.fullHeightPx,
                        flingVelocityThresholdPx = flingThresholdPx,
                        maxDismissDistanceThresholdPx = maxDismissThresholdPx,
                    ),
            )
        when (target) {
            TwoStageSheetDetent.HIDDEN -> animateDismiss(bounds.halfHeightPx)
            TwoStageSheetDetent.HALF,
            TwoStageSheetDetent.FULL -> animateToDetent(target)
        }
    }

    private fun animateToDetent(target: TwoStageSheetDetent) {
        currentDetent = target
        releaseBottomOverscroll()
        val targetHeight =
            if (target == TwoStageSheetDetent.FULL) bounds.fullHeightPx else bounds.halfHeightPx
        launchSheetAnim {
            launch {
                animate(
                    initialValue = dismissTranslationPx,
                    targetValue = 0f,
                    animationSpec = SHEET_SETTLE_SPRING,
                ) { value, _ ->
                    dismissTranslationPx = value
                }
            }
            launch {
                animate(
                    initialValue = sheetHeightPx,
                    targetValue = targetHeight,
                    animationSpec = SHEET_SETTLE_SPRING,
                ) { value, _ ->
                    sheetHeightPx = value
                }
            }
        }
    }

    private fun animateDismiss(exitDistancePx: Float) {
        if (dismissing) return
        dismissing = true
        currentDetent = TwoStageSheetDetent.HIDDEN
        overscrollAnimJob?.cancel()
        bottomOverscrollPullPx = 0f
        launchSheetAnim {
            animate(
                initialValue = dismissTranslationPx,
                targetValue = exitDistancePx.coerceAtLeast(1f),
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
            ) { value, _ ->
                dismissTranslationPx = value
            }
            onDismissFinished()
        }
    }

    private fun consumePendingFling(velocityY: Float): Boolean {
        if (bottomOverscrollPullPx > 0f) {
            releaseBottomOverscroll()
            return true
        }
        if (currentDetent == TwoStageSheetDetent.FULL && sheetHeightPx < bounds.fullHeightPx - 0.5f) {
            settle(TwoStageSheetDetent.FULL, velocityY)
            return true
        }
        return false
    }

    private fun releaseBottomOverscroll() {
        if (bottomOverscrollPullPx <= 0f) return
        overscrollAnimJob?.cancel()
        overscrollAnimJob =
            scope.launch {
                animate(
                    initialValue = bottomOverscrollPullPx,
                    targetValue = 0f,
                    animationSpec = SHEET_SETTLE_SPRING,
                ) { value, _ ->
                    bottomOverscrollPullPx = value
                }
            }
    }

    private fun absorbBottomOverscrollImpulse(velocityY: Float) {
        val impulse = (abs(velocityY) * 0.045f).coerceIn(0f, overscrollMaxPullPx * 0.45f)
        overscrollAnimJob?.cancel()
        overscrollAnimJob =
            scope.launch {
                animate(
                    initialValue = bottomOverscrollPullPx,
                    targetValue = impulse,
                    animationSpec = spring(stiffness = Spring.StiffnessHigh),
                ) { value, _ ->
                    bottomOverscrollPullPx = value
                }
                animate(
                    initialValue = bottomOverscrollPullPx,
                    targetValue = 0f,
                    animationSpec = SHEET_SETTLE_SPRING,
                ) { value, _ ->
                    bottomOverscrollPullPx = value
                }
            }
    }

    private fun launchSheetAnim(block: suspend CoroutineScope.() -> Unit) {
        sheetAnimJob?.cancel()
        sheetAnimJob = scope.launch(block = block)
    }
}

/**
 * 全站通用的二段式底部抽屉容器（半屏 ↔ 铺满 ↔ 收起）。
 *
 * 统一用于视频播单抽屉、点赞用户抽屉及首页视频/图片筛选抽屉，确保一致的吸附手势与触底弹性手感。
 *
 * @param halfContentHeight 期望的半屏内容区高度
 * @param isListAtTop 列表当前是否处于顶部（短列表或未滚动时触底拉伸锚定顶部，避免首项被裁切）
 * @param onDismissRequest 面板滑出关闭完成后的回调
 * @param content 面板内容槽位，接收滚动控制、展开全屏与关闭动作上下文
 */
@Composable
fun TwoStageBottomSheet(
    halfContentHeight: Dp,
    isListAtTop: () -> Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable (TwoStageSheetScope) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val containerColor = BottomSheetDefaults.ContainerColor
    val scrimColor = BottomSheetDefaults.ScrimColor

    val controller =
        remember(density, onDismissRequest) {
            TwoStageSheetController(
                scope = scope,
                flingThresholdPx = with(density) { SETTLE_FLING_VELOCITY_THRESHOLD_DP.dp.toPx() },
                maxDismissThresholdPx = with(density) { MAX_DISMISS_THRESHOLD_DP.dp.toPx() },
                overscrollDampingPx = with(density) { BOTTOM_OVERSCROLL_DAMPING_DP.dp.toPx() },
                overscrollMaxPullPx = with(density) { BOTTOM_OVERSCROLL_MAX_PULL_DP.dp.toPx() },
                overscrollAbsorbVelocityPx =
                    with(density) { BOTTOM_OVERSCROLL_ABSORB_VELOCITY_THRESHOLD_DP.dp.toPx() },
                onDismissFinished = onDismissRequest,
            )
        }
    val nestedScrollConnection = remember(controller) { controller.createListNestedScrollConnection() }

    Dialog(
        onDismissRequest = controller::dismissFromCurrentHeight,
        properties =
            DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        ConfigureTransparentDialogWindow()

        BoxWithConstraints(modifier = Modifier.fillMaxSize().imePadding()) {
            val detentHeights =
                calculateTwoStageSheetDetentHeightsPx(
                    containerHeightPx = constraints.maxHeight.toFloat(),
                    statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat(),
                    navBarBottomPx =
                        WindowInsets.navigationBars.exclude(WindowInsets.ime).getBottom(density).toFloat(),
                    halfContentHeightPx = with(density) { halfContentHeight.toPx() },
                    dragHandleReservedPx = with(density) { 48.dp.toPx() },
                    minHalfHeightPx = with(density) { 220.dp.toPx() },
                )

            LaunchedEffect(detentHeights) { controller.syncBounds(detentHeights) }

            val effectiveHeightPx = controller.effectiveSheetHeightPx(detentHeights.halfHeightPx)
            val effectiveDismissPx =
                controller.effectiveDismissTranslationPx(detentHeights.halfHeightPx)
            val scrimFraction =
                (1f - (effectiveDismissPx / detentHeights.halfHeightPx).coerceIn(0f, 1f))
                    .coerceIn(0f, 1f)
            val draggableState = rememberDraggableState(controller::onOuterDragDelta)

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .background(scrimColor.copy(alpha = scrimColor.alpha * scrimFraction))
                            .pointerInput(controller) {
                                detectTapGestures { controller.dismissFromCurrentHeight() }
                            }
                )

                Surface(
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .widthIn(max = SHEET_MAX_WIDTH)
                            .fillMaxWidth()
                            .height(with(density) { effectiveHeightPx.coerceAtLeast(1f).toDp() })
                            .graphicsLayer { translationY = effectiveDismissPx }
                            .draggable(
                                state = draggableState,
                                orientation = Orientation.Vertical,
                                onDragStarted = { controller.onOuterDragStart() },
                                onDragStopped = { controller.onOuterDragStopped(it) },
                            ),
                    shape = BottomSheetDefaults.ExpandedShape,
                    color = containerColor,
                    tonalElevation = BottomSheetDefaults.Elevation,
                ) {
                    Column(
                        modifier =
                            Modifier.fillMaxSize()
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars.exclude(WindowInsets.ime)
                                )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            BottomSheetDefaults.DragHandle()
                        }

                        // 短列表或列表未离顶时锚定顶部拉伸，防止首项被向上顶出裁剪区截断。
                        val stretchPivotY = if (isListAtTop()) 0f else 1f
                        val sheetScope =
                            TwoStageSheetScope(
                                listScrollEnabled =
                                    controller.currentDetent == TwoStageSheetDetent.FULL &&
                                        !controller.dismissing,
                                listContainerModifier =
                                    Modifier.clipToBounds().nestedScroll(nestedScrollConnection),
                                listContentStretchModifier =
                                    Modifier.graphicsLayer {
                                        scaleY = controller.overscrollScaleY
                                        transformOrigin = TransformOrigin(0.5f, stretchPivotY)
                                    },
                                expandToFull = controller::expandToFull,
                                dismiss = controller::dismissFromCurrentHeight,
                            )
                        content(sheetScope)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigureTransparentDialogWindow() {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.apply {
            setDimAmount(0f)
            setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            @Suppress("DEPRECATION")
            statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            navigationBarColor = AndroidColor.TRANSPARENT
        }
    }
}
