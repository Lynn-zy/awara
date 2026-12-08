package me.rerere.awara.ui.page.video.pager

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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 播单底部抽屉的三个稳定停留档位。 */
internal enum class PlaylistSheetDetent {
    HIDDEN,
    HALF,
    FULL,
}

/** 播单抽屉内容槽位上下文，向业务层暴露当前滚动权限、列表嵌套滚动接入与关闭动作。 */
internal data class PlaylistSheetScope(
    val listScrollEnabled: Boolean,
    val listContainerModifier: Modifier,
    val listContentStretchModifier: Modifier,
    val dismiss: () -> Unit,
)

private val SHEET_MAX_WIDTH = 640.dp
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
 * 依据单次手势的起始档位、当前面板高度、下滑收起位移与松手速度，判定目标停留档位。
 *
 * 严格约束单次手势最多跨越一个阶段：
 * - 从 [PlaylistSheetDetent.HALF] 出发：上滑仅吸附到 [PlaylistSheetDetent.FULL]，下拉仅吸附到 [PlaylistSheetDetent.HIDDEN]
 * - 从 [PlaylistSheetDetent.FULL] 出发：下拉最多回到 [PlaylistSheetDetent.HALF]，绝不在同一次手势中直接关闭
 *
 * @param startDetent 本次手势开始时的稳定档位
 * @param currentHeightPx 松手时面板实时高度（px）
 * @param dismissTranslationPx 松手时面板向下滑出位移（px）
 * @param halfHeightPx 半屏档位高度（px）
 * @param fullHeightPx 铺满档位高度（px）
 * @param velocityYPxPerSec 松手时纵向速度（向下为正，px/s）
 * @param flingVelocityThresholdPx 触发快速甩动切档的速度阈值（px/s）
 * @param maxDismissDistanceThresholdPx 触发下拉收起的最大位移阈值（px）
 * @return 松手后应动画吸附的目标档位
 */
internal fun resolvePlaylistSheetSettleDetent(
    startDetent: PlaylistSheetDetent,
    currentHeightPx: Float,
    dismissTranslationPx: Float,
    halfHeightPx: Float,
    fullHeightPx: Float,
    velocityYPxPerSec: Float,
    flingVelocityThresholdPx: Float,
    maxDismissDistanceThresholdPx: Float,
): PlaylistSheetDetent {
    val safeHalf = halfHeightPx.coerceAtLeast(1f)
    val safeFull = fullHeightPx.coerceAtLeast(safeHalf)
    val expandSpan = (safeFull - safeHalf).coerceAtLeast(0f)

    return when (startDetent) {
        PlaylistSheetDetent.FULL -> {
            if (expandSpan <= 1f) {
                PlaylistSheetDetent.FULL
            } else {
                val collapsedRatio = ((safeFull - currentHeightPx) / expandSpan).coerceIn(0f, 1f)
                if (
                    velocityYPxPerSec > flingVelocityThresholdPx ||
                        (velocityYPxPerSec >= -flingVelocityThresholdPx &&
                            collapsedRatio >= COLLAPSE_SETTLE_FRACTION_THRESHOLD)
                ) {
                    PlaylistSheetDetent.HALF
                } else {
                    PlaylistSheetDetent.FULL
                }
            }
        }
        PlaylistSheetDetent.HALF -> {
            when {
                dismissTranslationPx > 0.5f -> {
                    val dismissThreshold =
                        minOf(
                            safeHalf * DISMISS_SETTLE_FRACTION_THRESHOLD,
                            maxDismissDistanceThresholdPx,
                        )
                    if (
                        velocityYPxPerSec > flingVelocityThresholdPx ||
                            (velocityYPxPerSec >= -flingVelocityThresholdPx &&
                                dismissTranslationPx >= dismissThreshold)
                    ) {
                        PlaylistSheetDetent.HIDDEN
                    } else {
                        PlaylistSheetDetent.HALF
                    }
                }
                expandSpan > 1f && currentHeightPx > safeHalf + 0.5f -> {
                    val expandedRatio = ((currentHeightPx - safeHalf) / expandSpan).coerceIn(0f, 1f)
                    if (
                        velocityYPxPerSec < -flingVelocityThresholdPx ||
                            (velocityYPxPerSec <= flingVelocityThresholdPx &&
                                expandedRatio >= EXPAND_SETTLE_FRACTION_THRESHOLD)
                    ) {
                        PlaylistSheetDetent.FULL
                    } else {
                        PlaylistSheetDetent.HALF
                    }
                }
                velocityYPxPerSec < -flingVelocityThresholdPx && expandSpan > 1f ->
                    PlaylistSheetDetent.FULL
                velocityYPxPerSec > flingVelocityThresholdPx -> PlaylistSheetDetent.HIDDEN
                else -> PlaylistSheetDetent.HALF
            }
        }
        PlaylistSheetDetent.HIDDEN -> PlaylistSheetDetent.HIDDEN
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
internal fun calculateBottomOverscrollScaleY(
    pullPx: Float,
    dampingPx: Float,
): Float {
    val safePull = pullPx.coerceAtLeast(0f)
    if (safePull <= 0f || dampingPx <= 0f) return 1f
    val normalized = 1f - exp((-safePull / dampingPx).toDouble()).toFloat()
    return 1f + BOTTOM_OVERSCROLL_MAX_EXTRA_SCALE * normalized.coerceIn(0f, 1f)
}

/**
 * 播单专用二段式底部抽屉容器（半屏 ↔ 铺满 ↔ 收起）。
 *
 * - 初始打开停留在半屏档位，此时列表锁定不可滚动，上滑先将面板铺满；铺满后再次上滑才滚动列表
 * - 铺满态列表触顶下拉（或拖动顶栏下拉）先回到半屏并锁死下限，再次下拉才收起关闭
 * - 列表触底上滑通过独立裁剪图层与底部锚定缩放呈现弹性拉伸动效，底层由实心 `Surface` 严密衬底不露空
 */
@Composable
internal fun PlaylistBottomSheetContainer(
    halfContentHeight: Dp,
    onDismissRequest: () -> Unit,
    content: @Composable (PlaylistSheetScope) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val containerColor = BottomSheetDefaults.ContainerColor
    val scrimColor = BottomSheetDefaults.ScrimColor

    var currentDetent by remember { mutableStateOf(PlaylistSheetDetent.HALF) }
    var gestureStartDetent by remember { mutableStateOf(PlaylistSheetDetent.HALF) }
    var dismissing by remember { mutableStateOf(false) }

    var sheetHeightPx by remember { mutableStateOf(0f) }
    var dismissTranslationPx by remember { mutableStateOf(0f) }
    var bottomOverscrollPullPx by remember { mutableStateOf(0f) }
    var initialized by remember { mutableStateOf(false) }

    var sheetAnimJob by remember { mutableStateOf<Job?>(null) }
    var overscrollAnimJob by remember { mutableStateOf<Job?>(null) }

    val flingThresholdPx = with(density) { SETTLE_FLING_VELOCITY_THRESHOLD_DP.dp.toPx() }
    val maxDismissThresholdPx = with(density) { MAX_DISMISS_THRESHOLD_DP.dp.toPx() }
    val overscrollDampingPx = with(density) { BOTTOM_OVERSCROLL_DAMPING_DP.dp.toPx() }
    val overscrollMaxPullPx = with(density) { BOTTOM_OVERSCROLL_MAX_PULL_DP.dp.toPx() }
    val overscrollAbsorbVelocityPx =
        with(density) { BOTTOM_OVERSCROLL_ABSORB_VELOCITY_THRESHOLD_DP.dp.toPx() }

    fun animateDismiss(exitDistancePx: Float) {
        if (dismissing) return
        dismissing = true
        currentDetent = PlaylistSheetDetent.HIDDEN
        overscrollAnimJob?.cancel()
        bottomOverscrollPullPx = 0f
        sheetAnimJob?.cancel()
        sheetAnimJob =
            scope.launch {
                val startTranslation = dismissTranslationPx
                val targetTranslation = exitDistancePx.coerceAtLeast(1f)
                animate(
                    initialValue = startTranslation,
                    targetValue = targetTranslation,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                ) { value, _ ->
                    dismissTranslationPx = value
                }
                onDismissRequest()
            }
    }

    Dialog(
        onDismissRequest = {
            val exitDistance =
                sheetHeightPx.takeIf { it > 0f } ?: with(density) { halfContentHeight.toPx() }
            animateDismiss(exitDistance)
        },
        properties =
            DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        // 关闭系统 Dialog 默认暗色层与窗口背景，完全由 Compose Scrim 同步面板位移做平滑淡入淡出。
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

        BoxWithConstraints(modifier = Modifier.fillMaxSize().imePadding()) {
            val containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
            val navBarBottomPx =
                WindowInsets.navigationBars.exclude(WindowInsets.ime).getBottom(density).toFloat()
            val dragHandleReservedPx = with(density) { 48.dp.toPx() }

            val fullHeightPx = (containerHeightPx - statusBarTopPx).coerceAtLeast(1f)
            val desiredHalfHeightPx =
                with(density) { halfContentHeight.toPx() } + dragHandleReservedPx + navBarBottomPx
            val maxHalfHeightPx = fullHeightPx * MAX_HALF_TO_FULL_HEIGHT_RATIO
            val halfHeightPx =
                desiredHalfHeightPx.coerceIn(
                    minimumValue = minOf(with(density) { 220.dp.toPx() }, fullHeightPx),
                    maximumValue = maxOf(minOf(maxHalfHeightPx, fullHeightPx), 1f),
                )

            // 首次展示从屏幕底部平滑滑入半屏；屏幕尺寸或软键盘高度变化时同步对齐当前档位高度。
            LaunchedEffect(halfHeightPx, fullHeightPx) {
                if (!initialized) {
                    initialized = true
                    sheetHeightPx = halfHeightPx
                    dismissTranslationPx = halfHeightPx
                    sheetAnimJob?.cancel()
                    sheetAnimJob =
                        scope.launch {
                            animate(
                                initialValue = halfHeightPx,
                                targetValue = 0f,
                                animationSpec =
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                            ) { value, _ ->
                                dismissTranslationPx = value
                            }
                        }
                } else if (!dismissing) {
                    sheetAnimJob?.cancel()
                    sheetHeightPx =
                        if (currentDetent == PlaylistSheetDetent.FULL) fullHeightPx else halfHeightPx
                    dismissTranslationPx = 0f
                }
            }

            fun applySheetDragDelta(deltaY: Float, startDetent: PlaylistSheetDetent) {
                if (dismissing || deltaY == 0f) return
                sheetAnimJob?.cancel()
                var remaining = deltaY
                var nextHeight = sheetHeightPx
                var nextDismiss = dismissTranslationPx

                when (startDetent) {
                    PlaylistSheetDetent.HALF -> {
                        if (remaining < 0f) {
                            if (nextDismiss > 0f) {
                                val updatedDismiss = (nextDismiss + remaining).coerceAtLeast(0f)
                                remaining += (nextDismiss - updatedDismiss)
                                nextDismiss = updatedDismiss
                            }
                            if (remaining < 0f) {
                                nextHeight = (nextHeight - remaining).coerceIn(halfHeightPx, fullHeightPx)
                            }
                        } else {
                            if (nextHeight > halfHeightPx) {
                                val updatedHeight = (nextHeight - remaining).coerceAtLeast(halfHeightPx)
                                remaining -= (nextHeight - updatedHeight)
                                nextHeight = updatedHeight
                            }
                            if (remaining > 0f) {
                                nextDismiss = (nextDismiss + remaining).coerceIn(0f, halfHeightPx)
                            }
                        }
                    }
                    PlaylistSheetDetent.FULL -> {
                        // 从铺满态下拉时高度下限严格卡死在半屏，绝不在同一次手势中进入关闭位移。
                        nextDismiss = 0f
                        nextHeight = (nextHeight - remaining).coerceIn(halfHeightPx, fullHeightPx)
                    }
                    PlaylistSheetDetent.HIDDEN -> return
                }

                sheetHeightPx = nextHeight
                dismissTranslationPx = nextDismiss
            }

            fun releaseBottomOverscroll() {
                if (bottomOverscrollPullPx <= 0f) return
                overscrollAnimJob?.cancel()
                overscrollAnimJob =
                    scope.launch {
                        animate(
                            initialValue = bottomOverscrollPullPx,
                            targetValue = 0f,
                            animationSpec =
                                spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                        ) { value, _ ->
                            bottomOverscrollPullPx = value
                        }
                    }
            }

            fun settleSheet(startDetent: PlaylistSheetDetent, velocityY: Float) {
                if (dismissing) return
                val target =
                    resolvePlaylistSheetSettleDetent(
                        startDetent = startDetent,
                        currentHeightPx = sheetHeightPx,
                        dismissTranslationPx = dismissTranslationPx,
                        halfHeightPx = halfHeightPx,
                        fullHeightPx = fullHeightPx,
                        velocityYPxPerSec = velocityY,
                        flingVelocityThresholdPx = flingThresholdPx,
                        maxDismissDistanceThresholdPx = maxDismissThresholdPx,
                    )
                when (target) {
                    PlaylistSheetDetent.HIDDEN -> animateDismiss(halfHeightPx)
                    PlaylistSheetDetent.HALF,
                    PlaylistSheetDetent.FULL -> {
                        currentDetent = target
                        if (target == PlaylistSheetDetent.HALF) {
                            releaseBottomOverscroll()
                        }
                        val targetHeight =
                            if (target == PlaylistSheetDetent.FULL) fullHeightPx else halfHeightPx
                        sheetAnimJob?.cancel()
                        sheetAnimJob =
                            scope.launch {
                                launch {
                                    animate(
                                        initialValue = dismissTranslationPx,
                                        targetValue = 0f,
                                        animationSpec =
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                    ) { value, _ ->
                                        dismissTranslationPx = value
                                    }
                                }
                                launch {
                                    animate(
                                        initialValue = sheetHeightPx,
                                        targetValue = targetHeight,
                                        animationSpec =
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                    ) { value, _ ->
                                        sheetHeightPx = value
                                    }
                                }
                            }
                    }
                }
            }

            val listNestedScrollConnection =
                remember(
                    halfHeightPx,
                    fullHeightPx,
                    overscrollMaxPullPx,
                    overscrollAbsorbVelocityPx,
                ) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(
                            available: Offset,
                            source: NestedScrollSource,
                        ): Offset {
                            if (dismissing || source != NestedScrollSource.Drag) return Offset.Zero
                            // 若当前处于触底拉伸状态且手指反向回拉，先平滑回收拉伸量再滚回列表。
                            if (available.y > 0f && bottomOverscrollPullPx > 0f) {
                                overscrollAnimJob?.cancel()
                                val consumedPull = minOf(available.y, bottomOverscrollPullPx)
                                bottomOverscrollPullPx =
                                    (bottomOverscrollPullPx - consumedPull).coerceAtLeast(0f)
                                return Offset(0f, consumedPull)
                            }
                            // 铺满态已开始下拉缩回半屏期间，由面板完整接管后续上下拖动，避免列表跟着抖动。
                            if (
                                currentDetent == PlaylistSheetDetent.FULL &&
                                    sheetHeightPx < fullHeightPx - 0.5f
                            ) {
                                applySheetDragDelta(available.y, PlaylistSheetDetent.FULL)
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
                                    currentDetent != PlaylistSheetDetent.FULL
                            ) {
                                return Offset.Zero
                            }
                            // 列表触顶后继续下拉：仅收缩到半屏档位，不直接收起。
                            if (available.y > 0f) {
                                applySheetDragDelta(available.y, PlaylistSheetDetent.FULL)
                                return Offset(0f, available.y)
                            }
                            // 列表触底后继续上滑：驱动底部锚定弹性拉伸，底层实心背景不露空。
                            if (available.y < 0f && sheetHeightPx >= fullHeightPx - 0.5f) {
                                overscrollAnimJob?.cancel()
                                bottomOverscrollPullPx =
                                    (bottomOverscrollPullPx - available.y).coerceIn(
                                        0f,
                                        overscrollMaxPullPx,
                                    )
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (dismissing) return Velocity.Zero
                            if (bottomOverscrollPullPx > 0f) {
                                releaseBottomOverscroll()
                                return Velocity(0f, available.y)
                            }
                            if (
                                currentDetent == PlaylistSheetDetent.FULL &&
                                    sheetHeightPx < fullHeightPx - 0.5f
                            ) {
                                settleSheet(PlaylistSheetDetent.FULL, available.y)
                                return Velocity(0f, available.y)
                            }
                            return Velocity.Zero
                        }

                        override suspend fun onPostFling(
                            consumed: Velocity,
                            available: Velocity,
                        ): Velocity {
                            if (dismissing) return Velocity.Zero
                            if (bottomOverscrollPullPx > 0f) {
                                releaseBottomOverscroll()
                                return Velocity(0f, available.y)
                            }
                            if (
                                currentDetent == PlaylistSheetDetent.FULL &&
                                    sheetHeightPx < fullHeightPx - 0.5f
                            ) {
                                settleSheet(PlaylistSheetDetent.FULL, available.y)
                                return Velocity(0f, available.y)
                            }
                            // 快速上甩撞底时追加轻柔的弹性冲量并立刻回弹。
                            if (
                                currentDetent == PlaylistSheetDetent.FULL &&
                                    sheetHeightPx >= fullHeightPx - 0.5f &&
                                    available.y < -overscrollAbsorbVelocityPx
                            ) {
                                val impulse =
                                    (abs(available.y) * 0.045f).coerceIn(
                                        0f,
                                        overscrollMaxPullPx * 0.45f,
                                    )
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
                                            animationSpec =
                                                spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow,
                                                ),
                                        ) { value, _ ->
                                            bottomOverscrollPullPx = value
                                        }
                                    }
                                return Velocity(0f, available.y)
                            }
                            return Velocity.Zero
                        }
                    }
                }

            val effectiveSheetHeightPx = if (initialized) sheetHeightPx else halfHeightPx
            val effectiveDismissTranslationPx =
                if (initialized) dismissTranslationPx else halfHeightPx
            val scrimFraction =
                (1f - (effectiveDismissTranslationPx / halfHeightPx).coerceIn(0f, 1f))
                    .coerceIn(0f, 1f)

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .background(scrimColor.copy(alpha = scrimColor.alpha * scrimFraction))
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    animateDismiss(
                                        effectiveSheetHeightPx.coerceAtLeast(halfHeightPx)
                                    )
                                }
                            }
                )

                val sheetHeightDp = with(density) { effectiveSheetHeightPx.coerceAtLeast(1f).toDp() }
                val draggableState =
                    rememberDraggableState { delta ->
                        applySheetDragDelta(delta, gestureStartDetent)
                    }

                Surface(
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .widthIn(max = SHEET_MAX_WIDTH)
                            .fillMaxWidth()
                            .height(sheetHeightDp)
                            .graphicsLayer { translationY = effectiveDismissTranslationPx }
                            .draggable(
                                state = draggableState,
                                orientation = Orientation.Vertical,
                                onDragStarted = {
                                    gestureStartDetent = currentDetent
                                    sheetAnimJob?.cancel()
                                },
                                onDragStopped = { velocity ->
                                    settleSheet(gestureStartDetent, velocity)
                                },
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

                        val overscrollScaleY =
                            calculateBottomOverscrollScaleY(
                                pullPx = bottomOverscrollPullPx,
                                dampingPx = overscrollDampingPx,
                            )
                        val sheetScope =
                            PlaylistSheetScope(
                                // 半屏态锁住列表滚动，确保首次上滑只展开面板；铺满后再开放列表滚动。
                                listScrollEnabled =
                                    currentDetent == PlaylistSheetDetent.FULL && !dismissing,
                                listContainerModifier =
                                    Modifier.clipToBounds()
                                        .nestedScroll(listNestedScrollConnection),
                                listContentStretchModifier =
                                    Modifier.graphicsLayer {
                                        scaleY = overscrollScaleY
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    },
                                dismiss = {
                                    animateDismiss(sheetHeightPx.coerceAtLeast(halfHeightPx))
                                },
                            )
                        content(sheetScope)
                    }
                }
            }
        }
    }
}
