package me.rerere.awara.ui.component.awara

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlin.math.abs
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

/** 垂直拖动惯性投射时长（秒），等价于原型 `M.project(vy, 0.998)` 的 `0.998 / (1 - 0.998) / 1000`。 */
internal const val SHEET_MOMENTUM_SECONDS = 0.499f

/** 投射位移超过抽屉高度的该比例时松手即关闭。 */
internal const val SHEET_DISMISS_FRACTION = 0.45f

/** 小距离快速向下甩动的最小速度阈值（dp/s），保证全屏表单短距快甩同样干脆关闭。 */
private val SHEET_MIN_FLICK_VELOCITY = 650.dp

/** 底部抽屉向上越界橡皮筋的柔和系数，匹配原型 `rubberband(-y, H, 0.3)` 手感。 */
private const val SHEET_UPWARD_ELASTIC_SCALE = 0.5f

/** 底部抽屉向下延伸的背景余量，防止弹簧轻微回弹或向上轻拉时露底缝。 */
private val SHEET_BOTTOM_SKIRT_HEIGHT = 64.dp

/** 进度类动画收敛阈值。 */
internal const val OVERLAY_PROGRESS_THRESHOLD = 0.002f

/**
 * 确认弹窗向内部 [AwaraTextField] 暴露的首选确认动作；
 * 单行输入框按软键盘「完成」键时可直接触发，确保横屏按钮让位时仍可确认提交。
 */
internal val LocalAwaraDialogConfirmAction = compositionLocalOf<(() -> Unit)?> { null }

/** 抽屉与全屏表单在紧凑高度下至少要留给正文输入行的可见高度。 */
internal val SHEET_MIN_VISIBLE_BODY_HEIGHT = 104.dp

/** 阴影四周留白与阴影高度的比值；屏幕底部的阴影最长，实测约为高度的 3 倍。 */
private const val SHADOW_ROOM_PER_ELEVATION = 4

/** 浮层外边距自动收紧的视口高度门槛（覆盖横屏弹出软键盘场景）。 */
internal val COMPACT_OVERLAY_HEIGHT_THRESHOLD = 220.dp

private enum class OverlaySlot {
    Header,
    Body,
    Footer,
}

/**
 * 在可用高度充足时应用 [normal] 竖向间距，高度低于 [threshold]（如横屏弹出软键盘）时自动收紧为 [compact]。
 * 仅在 Layout 阶段生效，不会切换组合树或导致输入框丢失焦点。
 */
internal fun Modifier.compactAdaptiveVerticalPadding(
    normal: Dp,
    compact: Dp,
    threshold: Dp = COMPACT_OVERLAY_HEIGHT_THRESHOLD,
    topOnly: Boolean = false,
): Modifier =
    layout { measurable, constraints ->
        val maxH = constraints.maxHeight
        val isCompact = maxH != Constraints.Infinity && maxH < threshold.roundToPx()
        val padPx = (if (isCompact) compact else normal).roundToPx()
        val totalVerticalPad = if (topOnly) padPx else padPx * 2
        val childConstraints = constraints.offset(vertical = -totalVerticalPad)
        val placeable = measurable.measure(childConstraints)
        val width = constraints.constrainWidth(placeable.width)
        val height = constraints.constrainHeight(placeable.height + totalVerticalPad)
        layout(width, height) { placeable.placeRelative(0, padPx) }
    }

/**
 * 浮层共用的三段式（顶栏/标题 + 主体 + 底栏/按钮）优先布局。
 *
 * 未弹出软键盘时，顶栏与底栏始终显示、主体在剩余空间内滚动，避免小屏横屏藏掉弹窗操作按钮；
 * 仅当软键盘弹出且剩余高度小于 [minBodyHeight] 时，按「先底栏、再顶栏」顺序跳过摆放，
 * 把可视空间优先让给主体输入行。全程保持同一组合树结构，避免输入框重建丢焦点。
 */
@Composable
internal fun OverlayHeaderBodyFooterLayout(
    minBodyHeight: Dp,
    fillBodyHeight: Boolean,
    modifier: Modifier = Modifier,
    topPaddingWhenHeaderHidden: Dp = 0.dp,
    bottomPaddingWhenFooterHidden: Dp = 0.dp,
    header: (@Composable () -> Unit)?,
    body: (@Composable () -> Unit)?,
    footer: (@Composable () -> Unit)?,
) {
    val imeInsets = WindowInsets.ime
    Layout(
        modifier = modifier,
        content = {
            if (header != null) {
                Box(Modifier.layoutId(OverlaySlot.Header)) { header() }
            }
            if (body != null) {
                Box(Modifier.layoutId(OverlaySlot.Body)) { body() }
            }
            if (footer != null) {
                Box(Modifier.layoutId(OverlaySlot.Footer)) { footer() }
            }
        },
    ) { measurables, constraints ->
        val headerMeasurable = measurables.firstOrNull { it.layoutId == OverlaySlot.Header }
        val bodyMeasurable = measurables.firstOrNull { it.layoutId == OverlaySlot.Body }
        val footerMeasurable = measurables.firstOrNull { it.layoutId == OverlaySlot.Footer }
        val looseConstraints = constraints.copy(minHeight = 0)
        val maxH = constraints.maxHeight

        if (bodyMeasurable == null) {
            val headerPlaceable = headerMeasurable?.measure(looseConstraints)
            val remAfterHeader =
                if (maxH == Constraints.Infinity) Constraints.Infinity
                else (maxH - (headerPlaceable?.height ?: 0)).coerceAtLeast(0)
            val footerPlaceable =
                footerMeasurable?.measure(looseConstraints.copy(maxHeight = remAfterHeader))
            val totalH =
                ((headerPlaceable?.height ?: 0) + (footerPlaceable?.height ?: 0))
                    .coerceIn(constraints.minHeight, maxH)
            val width =
                maxOf(
                        constraints.minWidth,
                        headerPlaceable?.width ?: 0,
                        footerPlaceable?.width ?: 0,
                    )
                    .coerceAtMost(constraints.maxWidth)
            return@Layout layout(width, totalH) {
                headerPlaceable?.placeRelative(0, 0)
                footerPlaceable?.placeRelative(0, totalH - footerPlaceable.height)
            }
        }

        val headerPlaceable = headerMeasurable?.measure(looseConstraints)
        val footerPlaceable = footerMeasurable?.measure(looseConstraints)
        val headerH = headerPlaceable?.height ?: 0
        val footerH = footerPlaceable?.height ?: 0
        val topFallbackPx = if (headerMeasurable != null) topPaddingWhenHeaderHidden.roundToPx() else 0
        val bottomFallbackPx =
            if (footerMeasurable != null) bottomPaddingWhenFooterHidden.roundToPx() else 0
        val minBodyPx =
            if (maxH == Constraints.Infinity) minBodyHeight.roundToPx()
            else
                minBodyHeight
                    .roundToPx()
                    .coerceAtMost((maxH - topFallbackPx - bottomFallbackPx).coerceAtLeast(0))

        val imeVisible = imeInsets.getBottom(this) > 0
        val showHeader: Boolean
        val showFooter: Boolean
        if (!imeVisible || maxH == Constraints.Infinity || maxH - headerH - footerH >= minBodyPx) {
            showHeader = headerPlaceable != null
            showFooter = footerPlaceable != null
        } else if (maxH - headerH - bottomFallbackPx >= minBodyPx) {
            showHeader = headerPlaceable != null
            showFooter = false
        } else {
            showHeader = false
            showFooter = false
        }

        val activeHeader = if (showHeader) headerPlaceable else null
        val activeFooter = if (showFooter) footerPlaceable else null
        val topSpace = activeHeader?.height ?: topFallbackPx
        val bottomSpace = activeFooter?.height ?: bottomFallbackPx
        val bodyMaxH =
            if (maxH == Constraints.Infinity) Constraints.Infinity
            else (maxH - topSpace - bottomSpace).coerceAtLeast(0)
        val bodyMinH = if (fillBodyHeight && bodyMaxH != Constraints.Infinity) bodyMaxH else 0
        val bodyPlaceable =
            bodyMeasurable.measure(looseConstraints.copy(minHeight = bodyMinH, maxHeight = bodyMaxH))

        val totalH = (topSpace + bodyPlaceable.height + bottomSpace).coerceIn(constraints.minHeight, maxH)
        val width =
            maxOf(
                    constraints.minWidth,
                    activeHeader?.width ?: 0,
                    bodyPlaceable.width,
                    activeFooter?.width ?: 0,
                )
                .coerceAtMost(constraints.maxWidth)

        layout(width, totalH) {
            activeHeader?.placeRelative(0, 0)
            bodyPlaceable.placeRelative(0, topSpace)
            activeFooter?.placeRelative(0, totalH - activeFooter.height)
        }
    }
}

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
 * 拦截容器空白区域的命中测试，避免点按弹窗卡片或抽屉内容空白处时穿透到背后遮罩误关浮层。
 * 不消费子节点的点击、滚动或拖拽事件。
 */
internal fun Modifier.blockBackgroundTap(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent()
            }
        }
    }

/**
 * 浮层卡片的外形、阴影和进退场动画。
 *
 * 半透明的图层会先画进一块与自身等大的缓冲区，伸出去的阴影会被切成直角灰底。
 * 这里让负责透明度的图层比卡片大一圈，把阴影也装进缓冲区，对外仍按卡片大小参与布局。
 *
 * 阴影不能移到这层外面：卡片半透明时会透出下面的阴影，看起来多一圈灰框。
 *
 * @param shape 卡片外形，同时决定裁剪与阴影轮廓
 * @param elevation 阴影高度
 * @param opacity 当前透明度（0–1），在绘制阶段读取
 * @param transform 位移与缩放，在绘制阶段读取
 */
internal fun Modifier.overlayCard(
    shape: Shape,
    elevation: Dp,
    opacity: () -> Float,
    transform: GraphicsLayerScope.() -> Unit,
): Modifier {
    val shadowRoom = elevation * SHADOW_ROOM_PER_ELEVATION
    return graphicsLayer(transform)
        .layout { measurable, constraints ->
            val room = shadowRoom.roundToPx()
            val placeable = measurable.measure(constraints.offset(room * 2, room * 2))
            layout(placeable.width - room * 2, placeable.height - room * 2) {
                placeable.place(-room, -room)
            }
        }
        .graphicsLayer { alpha = opacity() }
        .padding(shadowRoom)
        .shadow(elevation, shape, clip = true)
}

/**
 * 在浮层退场动画期间拦截本层指针事件，防止重复点击退场中的控件。
 */
internal fun Modifier.ignoreOverlayTouches(active: Boolean): Modifier =
    if (!active) this
    else
        pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }

/**
 * 统一的 edge-to-edge 独立窗口浮层载体。
 *
 * 禁用系统默认窗口暗幕和切换动画，全部交由组件自身可打断弹簧控制；启用 `ADJUST_RESIZE`
 * 让软键盘 Insets 在浮层窗口内实时更新；不覆盖 `LocalNavigationEventDispatcherOwner`，
 * 退场期间将窗口标记为不可聚焦且不拦截触摸，确保连按返回或操作下层界面不被退场窗口吞掉。
 *
 * @param interactive 浮层是否处于可见可交互状态；为 false（退场动画期间）时窗口释放焦点与触摸
 * @param onDismissRequest 系统返回请求关闭回调
 * @param dismissOnBackPress 是否允许系统返回触发关闭
 * @param content 窗口内浮层内容
 */
@Composable
internal fun AwaraOverlayDialog(
    interactive: Boolean,
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                dismissOnBackPress = dismissOnBackPress && interactive,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        ConfigureOverlayDialogWindow(interactive = interactive)
        content()
    }
}

@Composable
private fun ConfigureOverlayDialogWindow(interactive: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val lightBars = Awara.colors.background.luminance() > 0.5f

    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            window.setDimAmount(0f)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.setWindowAnimations(0)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            @Suppress("DEPRECATION")
            window.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attrs = window.attributes
                attrs.layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                window.attributes = attrs
            }
            @Suppress("DEPRECATION")
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
        }
        onDispose {}
    }

    DisposableEffect(view, lightBars) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
        onDispose {}
    }

    DisposableEffect(view, interactive) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            val passthroughFlags =
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (interactive) {
                window.clearFlags(passthroughFlags)
            } else {
                window.addFlags(passthroughFlags)
            }
        }
        onDispose {}
    }
}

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

/**
 * 抽屉与全屏表单外壳的物理行为与表面形态配置。
 */
@Immutable
internal data class SheetWindowConfig(
    val allowUpwardRubberBand: Boolean,
    val dismissOnScrimTap: Boolean,
    val dismissOnBackPress: Boolean,
    val clampTopOvershoot: Boolean,
    val containerColor: Color,
    val topCornerRadius: Dp,
    val liftedContainerColor: Color = containerColor,
    val liftedTopCornerRadius: Dp = topCornerRadius,
    val liftRange: Dp = 56.dp,
    val drawBottomSkirt: Boolean = false,
)

/**
 * 底部抽屉与全屏表单共用的浮层外壳：管理挂载生命周期、暗幕联动、弹簧开合、拖拽打断与减动效淡入淡出。
 *
 * @param visible 是否展示浮层
 * @param onDismissRequest 请求关闭浮层的回调
 * @param config 抽屉表面形态与拖拽物理配置
 * @param viewportInsetsModifier 应用于抽屉可视区域的系统栏与软键盘 Insets 修饰符
 * @param sheetModifier 应用于抽屉面板容器的修饰符（宽度、语义等）
 * @param snackbarHost 可选叠加在抽屉窗口顶层的提示条槽位
 * @param content 抽屉内部布局，提供拖拽控制器与统一关闭回调
 */
@Composable
internal fun AwaraSheetWindowHost(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    config: SheetWindowConfig,
    viewportInsetsModifier: Modifier = Modifier,
    sheetModifier: Modifier = Modifier,
    snackbarHost: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(controller: SheetDragController, close: () -> Unit) -> Unit,
) {
    var isRendered by remember { mutableStateOf(visible) }
    if (visible) isRendered = true
    if (!isRendered) return

    val currentKeyboardController by rememberUpdatedState(LocalSoftwareKeyboardController.current)
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentVisible by rememberUpdatedState(visible)
    // 所有关闭入口（拖拽松手、点遮罩、系统返回、无障碍操作）共享可见态守卫，防止并发重复回调
    val closeWithKeyboardHide = remember {
        {
            if (currentVisible) {
                currentKeyboardController?.hide()
                currentOnDismiss()
            }
        }
    }

    val density = LocalDensity.current
    val minFlickVelocityPx = with(density) { SHEET_MIN_FLICK_VELOCITY.toPx() }
    val liftRangePx = with(density) { config.liftRange.toPx() }.coerceAtLeast(1f)
    val skirtHeightPx = with(density) { SHEET_BOTTOM_SKIRT_HEIGHT.toPx() }

    val controller =
        remember(config.allowUpwardRubberBand, minFlickVelocityPx) {
            SheetDragController(
                allowUpwardRubberBand = config.allowUpwardRubberBand,
                minFlickVelocityPx = minFlickVelocityPx,
                onDismiss = closeWithKeyboardHide,
            )
        }

    val motion = Awara.motion
    val reduced = motion.reduced
    val settleSpec =
        remember(motion.sheet, motion.fade, reduced) {
            if (reduced) motion.fade.spec(OVERLAY_PROGRESS_THRESHOLD)
            else motion.sheet.spec(OVERLAY_PROGRESS_THRESHOLD)
        }

    controller.openProgress.SettleEffect(
        spec = settleSpec,
        onSettled = { if (!visible) isRendered = false },
    ) {
        if (visible) 1f else 0f
    }

    LaunchedEffect(visible) {
        if (!visible) currentKeyboardController?.hide()
    }

    val closeDescription = stringResource(R.string.close_sheet)

    AwaraOverlayDialog(
        interactive = visible,
        onDismissRequest = {
            if (config.dismissOnBackPress) closeWithKeyboardHide()
        },
        dismissOnBackPress = config.dismissOnBackPress,
    ) {
        Box(modifier = Modifier.fillMaxSize().ignoreOverlayTouches(!visible)) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = controller.openProgress.value.coerceIn(0f, 1f) }
                        .background(Awara.colors.scrim)
                        .then(
                            if (config.dismissOnScrimTap) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures { closeWithKeyboardHide() }
                                }
                            } else {
                                Modifier
                            }
                        )
            )
            Box(modifier = Modifier.fillMaxSize().then(viewportInsetsModifier)) {
                SheetSurfaceWrapper(
                    controller = controller,
                    reduced = reduced,
                    config = config,
                    liftRangePx = liftRangePx,
                    skirtHeightPx = skirtHeightPx,
                    modifier =
                        sheetModifier
                            .align(Alignment.BottomCenter)
                            .semantics {
                                dismiss(label = closeDescription) {
                                    closeWithKeyboardHide()
                                    true
                                }
                            },
                ) {
                    content(controller, closeWithKeyboardHide)
                }
            }
            if (snackbarHost != null) {
                // 抽屉拥有独立窗口，重置页面级底栏避让基准，由提示条自身对齐系统导航栏与软键盘
                CompositionLocalProvider(LocalAwaraSnackbarBaseClearance provides null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        snackbarHost()
                    }
                }
            }
        }
    }
}

/**
 * 底部抽屉与全屏表单共用的三段式内容排布（顶栏 + 可滚主体 + 可选底部操作栏）。
 *
 * 高度紧缩（如横屏弹出软键盘）时优先保证主体输入行可见，底栏与顶栏依次让位且不重建主体子树。
 *
 * @param controller 垂直拖拽控制器，用于串联内部嵌套滚动与底栏拖拽关闭
 * @param scrollable 内容区是否由外壳提供纵向滚动；内部已含 `LazyColumn` 等滚动容器时传 false
 * @param fillBodyHeight 内容区是否撑满剩余视口高度（全屏表单为 true，底部抽屉自适应为 false）
 * @param noFooterBottomPadding 无底栏时的底部内边距
 * @param topPaddingWhenHeaderHidden 顶栏在紧凑高度让位隐藏时主体顶部保留的安全距离
 * @param footerDownwardOnlyDrag 底栏拖拽是否仅接受向下方向
 * @param header 顶栏或抓手标题区
 * @param footer 可选固定底部操作栏；软键盘弹出时紧贴键盘上沿
 * @param content 抽屉或表单主体内容
 */
@Composable
internal fun AwaraSheetScaffoldContent(
    controller: SheetDragController,
    scrollable: Boolean,
    fillBodyHeight: Boolean,
    noFooterBottomPadding: Dp,
    topPaddingWhenHeaderHidden: Dp,
    footerDownwardOnlyDrag: Boolean,
    header: @Composable () -> Unit,
    footer: (@Composable RowScope.() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = Awara.spacing
    val scrollState = rememberScrollState()
    OverlayHeaderBodyFooterLayout(
        minBodyHeight = SHEET_MIN_VISIBLE_BODY_HEIGHT,
        fillBodyHeight = fillBodyHeight,
        modifier = if (fillBodyHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        topPaddingWhenHeaderHidden = topPaddingWhenHeaderHidden,
        bottomPaddingWhenFooterHidden = 8.dp,
        header = header,
        body = {
            val bodyModifier =
                Modifier.fillMaxWidth()
                    .nestedScroll(controller.nestedScrollConnection)
                    .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                    .then(
                        if (footer == null) {
                            Modifier.windowInsetsPadding(
                                    WindowInsets.navigationBars.exclude(WindowInsets.ime)
                                )
                                .padding(bottom = noFooterBottomPadding)
                        } else {
                            Modifier
                        }
                    )
            Column(modifier = bodyModifier, content = content)
        },
        footer =
            footer?.let { footerContent ->
                {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .sheetVerticalDragHandle(
                                    controller = controller,
                                    acceptsDownwardOnly = footerDownwardOnlyDrag,
                                )
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars.exclude(WindowInsets.ime)
                                )
                                .padding(horizontal = spacing.pageEdge, vertical = spacing.content),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = footerContent,
                    )
                }
            },
    )
}

@Composable
private fun BoxScope.SheetSurfaceWrapper(
    controller: SheetDragController,
    reduced: Boolean,
    config: SheetWindowConfig,
    liftRangePx: Float,
    skirtHeightPx: Float,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hasDynamicLift =
        !reduced &&
            (config.liftedContainerColor != config.containerColor ||
                config.liftedTopCornerRadius != config.topCornerRadius)
    val restShape =
        remember(config.topCornerRadius) {
            RoundedCornerShape(
                topStart = config.topCornerRadius.coerceAtLeast(0.dp),
                topEnd = config.topCornerRadius.coerceAtLeast(0.dp),
            )
        }
    val liftedShape =
        remember(config.liftedTopCornerRadius) {
            RoundedCornerShape(
                topStart = config.liftedTopCornerRadius.coerceAtLeast(0.dp),
                topEnd = config.liftedTopCornerRadius.coerceAtLeast(0.dp),
            )
        }

    fun currentLift(): Float =
        if (hasDynamicLift) (controller.offsetPx / liftRangePx).coerceIn(0f, 1f) else 0f

    fun currentSurfaceColor(lift: Float): Color =
        if (lift == 0f) config.containerColor
        else lerp(config.containerColor, config.liftedContainerColor, lift)

    // 位置、圆角与抬升底色全部在 graphicsLayer / drawBehind 绘制阶段读取，拖拽与弹簧期间零重组
    Column(
        modifier =
            modifier
                .onSizeChanged { controller.heightPx = it.height }
                .graphicsLayer {
                    val progress = controller.openProgress.value
                    if (reduced) {
                        translationY = 0f
                        alpha = progress.coerceIn(0f, 1f)
                    } else {
                        val rawFraction = 1f - progress
                        val fraction =
                            if (config.clampTopOvershoot) rawFraction.coerceAtLeast(0f) else rawFraction
                        translationY = fraction * size.height
                        alpha = 1f
                    }
                    controller.renderedTranslationY = translationY
                }
                .then(
                    if (config.drawBottomSkirt) {
                        Modifier.drawBehind {
                            drawRect(
                                color = currentSurfaceColor(currentLift()),
                                topLeft = Offset(0f, size.height - 1f),
                                size = Size(size.width, skirtHeightPx + 1f),
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    val lift = currentLift()
                    shape =
                        when {
                            lift <= 0f -> restShape
                            lift >= 1f -> liftedShape
                            else -> {
                                val radius =
                                    (config.topCornerRadius +
                                            (config.liftedTopCornerRadius - config.topCornerRadius) *
                                                lift)
                                        .coerceAtLeast(0.dp)
                                RoundedCornerShape(topStart = radius, topEnd = radius)
                            }
                        }
                    clip = true
                }
                .drawBehind { drawRect(color = currentSurfaceColor(currentLift())) }
                .blockBackgroundTap(),
        content = content,
    )
}
