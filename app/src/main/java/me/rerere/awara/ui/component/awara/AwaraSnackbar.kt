package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import kotlinx.coroutines.delay
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val SNACKBAR_BOTTOM_GAP = 12.dp
private val SNACKBAR_HORIZONTAL_MARGIN = 16.dp
private val SNACKBAR_MAX_WIDTH = 560.dp
private val SNACKBAR_MIN_HEIGHT = 48.dp
private val SNACKBAR_ICON_SIZE = 20.dp
private val SNACKBAR_ACTION_MIN_TOUCH = 48.dp
private val SNACKBAR_ACTION_VISUAL_HEIGHT = 36.dp
private val SNACKBAR_ENTER_OFFSET = 90.dp
private val SNACKBAR_DISMISS_OFFSET = 40.dp
private val SNACKBAR_UPWARD_LIMIT = 200.dp
private const val SNACKBAR_UPWARD_ELASTIC = 0.4f
private const val SNACKBAR_ENTER_SCALE_START = 0.96f
private const val SNACKBAR_MAX_CONCURRENT_SLOTS = 3

// 停留时间按内容自动选，两种风格相同，取值理由见 docs/design/prototype-apple/README.md
private const val SNACKBAR_ONE_LINE_STAY_MILLIS = 3_000L
private const val SNACKBAR_TWO_LINES_STAY_MILLIS = 3_800L
private const val SNACKBAR_WITH_ACTION_STAY_MILLIS = 4_400L

/**
 * [AwaraPage] 向下传递的底部基准避让高度（含底部导航栏与悬浮页码条高度）。
 *
 * 未被 [AwaraPage] 包裹时为 null，由 [AwaraSnackbarHost] 自动读取系统导航栏 Insets 兜底。
 */
internal val LocalAwaraSnackbarBaseClearance = compositionLocalOf<Dp?> { null }

/**
 * 单条 Snackbar 提示数据；类型层面约束最多携带一个操作按钮。
 *
 * @property id 每次调用生成的唯一标识，用于区分文案相同的连续提示
 * @property message 提示文案，最多两行
 * @property actionLabel 可选单一操作按钮文案
 * @property onAction 可选操作按钮回调；触发后自动收起提示条
 * @property icon 可选前置语义图标
 * @property persistent 是否常驻，直到用户下滑、点操作或被新提示替换；否则按内容多少自动收起
 */
@Immutable
data class AwaraSnackbarMessage(
    val id: Long,
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val icon: ImageVector? = null,
    val persistent: Boolean = false,
) {
    /** 是否显示操作按钮：文案和回调都给了才显示。 */
    internal val hasAction: Boolean
        get() = !actionLabel.isNullOrBlank() && onAction != null
}

/**
 * Snackbar 宿主状态：同一时间最多显示一条提示，新提示到来时立即替换旧提示。
 */
@Stable
class AwaraSnackbarState {
    private var nextId = 0L

    /** 当前正在显示的提示；为 null 表示已请求关闭或空闲。 */
    var current by mutableStateOf<AwaraSnackbarMessage?>(null)
        private set

    /**
     * 显示一条新的 Snackbar；若有旧提示正在显示则立即替换。
     *
     * @param message 提示文案
     * @param actionLabel 可选单一操作按钮文案（需同时传入 [onAction] 才会显示）
     * @param onAction 可选操作按钮回调
     * @param icon 可选前置图标
     * @param persistent 是否常驻，见 [AwaraSnackbarMessage.persistent]
     * @return 这条提示的标识，[update] 要用
     */
    fun show(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        icon: ImageVector? = null,
        persistent: Boolean = false,
    ): Long {
        current =
            AwaraSnackbarMessage(
                id = ++nextId,
                message = message,
                actionLabel = actionLabel,
                onAction = onAction,
                icon = icon,
                persistent = persistent,
            )
        return nextId
    }

    /** 原地换掉 [id] 这条提示的文案，例如显示进度。它已经收起或者被替换了就什么也不做。 */
    fun update(id: Long, message: String) {
        current = current?.let { if (it.id == id) it.copy(message = message) else it }
    }

    /** 关闭当前提示。 */
    fun dismiss() {
        current = null
    }
}

/** 创建并记住页面级 [AwaraSnackbarState]。 */
@Composable
fun rememberAwaraSnackbarState(): AwaraSnackbarState = remember { AwaraSnackbarState() }

/**
 * Snackbar 宿主容器：自动避让底部导航栏、悬浮页码条与软键盘，支持向下拖动跟手关闭与减动效淡入淡出。
 *
 * 放在 [AwaraPage] 的 `snackbarHost` 槽位时自动对齐底栏与悬浮页码条之上；
 * 若页面自行在内容区叠加额外底部控件，可通过 [extraBottomPadding] 补充避让高度。
 *
 * @param state 由 [rememberAwaraSnackbarState] 创建的状态对象
 * @param extraBottomPadding 额外底部避让高度（默认 0dp）
 */
@Composable
fun AwaraSnackbarHost(
    state: AwaraSnackbarState,
    modifier: Modifier = Modifier,
    extraBottomPadding: Dp = 0.dp,
) {
    val active = state.current
    val entries = remember { mutableStateListOf<AwaraSnackbarMessage>() }
    val shownAt = entries.indexOfFirst { it.id == active?.id }
    if (active != null && shownAt >= 0 && entries[shownAt] != active) entries[shownAt] = active
    if (active != null && shownAt < 0) {
        entries.add(active)
        while (entries.size > SNACKBAR_MAX_CONCURRENT_SLOTS) {
            val oldestExiting = entries.indexOfFirst { it.id != active.id }
            if (oldestExiting >= 0) entries.removeAt(oldestExiting) else break
        }
    }
    if (entries.isEmpty()) return

    val baseClearance =
        LocalAwaraSnackbarBaseClearance.current
            ?: WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    // 软键盘抬起时会盖住底部导航和页码条（baseClearance），但页面自行叠加在键盘上的输入栏（extraBottomPadding）需继续避让
    val bottomPadding = max(baseClearance, imeBottom) + extraBottomPadding + SNACKBAR_BOTTOM_GAP

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = SNACKBAR_HORIZONTAL_MARGIN,
                    end = SNACKBAR_HORIZONTAL_MARGIN,
                    bottom = bottomPadding,
                ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        entries.forEach { entry ->
            key(entry.id) {
                SnackbarSlot(
                    entry = entry,
                    isActive = active?.id == entry.id,
                    onDismiss = {
                        if (state.current?.id == entry.id) {
                            state.dismiss()
                        }
                    },
                    onExited = { entries.removeAll { it.id == entry.id } },
                )
            }
        }
    }
}

@Composable
private fun SnackbarSlot(
    entry: AwaraSnackbarMessage,
    isActive: Boolean,
    onDismiss: () -> Unit,
    onExited: () -> Unit,
) {
    val density = LocalDensity.current
    val accessibilityManager = LocalAccessibilityManager.current
    val enterOffsetPx = with(density) { SNACKBAR_ENTER_OFFSET.toPx() }
    val dismissOffsetPx = with(density) { SNACKBAR_DISMISS_OFFSET.toPx() }
    val upwardLimitPx = with(density) { SNACKBAR_UPWARD_LIMIT.toPx() }

    val offsetY = remember { DraggableValue(initial = enterOffsetPx, visibilityThreshold = 0.5f) }
    var isPressed by remember { mutableStateOf(false) }
    // 0 表示还没排版，不知道几行时先不计时
    var lineCount by remember { mutableIntStateOf(0) }
    val stayMillis =
        when {
            entry.persistent || lineCount == 0 -> null
            entry.hasAction -> SNACKBAR_WITH_ACTION_STAY_MILLIS
            lineCount > 1 -> SNACKBAR_TWO_LINES_STAY_MILLIS
            else -> SNACKBAR_ONE_LINE_STAY_MILLIS
        }
    val motion = Awara.motion
    val reduced = motion.reduced
    val settleSpec =
        remember(motion.popup, motion.popupOut, motion.fade, isActive, reduced) {
            when {
                reduced -> motion.fade.spec(0.5f)
                isActive -> motion.popup.spec(0.5f)
                else -> motion.popupOut.spec(0.5f)
            }
        }

    offsetY.SettleEffect(
        spec = settleSpec,
        onSettled = { if (!isActive) onExited() },
    ) {
        if (isActive) 0f else enterOffsetPx * 1.2f
    }

    LaunchedEffect(stayMillis, isActive, isPressed, accessibilityManager) {
        if (stayMillis == null || !isActive || isPressed) return@LaunchedEffect
        val timeoutMillis =
            accessibilityManager?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = stayMillis,
                containsIcons = entry.icon != null,
                containsText = true,
                containsControls = entry.hasAction,
            ) ?: stayMillis
        delay(timeoutMillis)
        onDismiss()
    }

    // 单独监听按下到全部抬起：没拖动、横向移动或按在按钮上时，swipeDismiss 都不会接管手势
    val pauseWhilePressed =
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                try {
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                } finally {
                    isPressed = false
                }
            }
        }

    // swipeDismiss 位于 graphicsLayer 之外，触摸坐标不随 translationY 变化，不能额外补偿 renderedTranslationY
    val swipeDismiss =
        Modifier.pointerInput(entry.id, enterOffsetPx, dismissOffsetPx, upwardLimitPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var rawOffset = 0f
                trackVerticalDrag(
                    down = down,
                    accepts = { true },
                    onStart = {
                        offsetY.grab()
                        rawOffset = offsetY.value
                    },
                    onDrag = { deltaY ->
                        rawOffset += deltaY
                        val visual =
                            if (rawOffset < 0f) {
                                -rubberBand(-rawOffset, upwardLimitPx) * SNACKBAR_UPWARD_ELASTIC
                            } else {
                                rawOffset
                            }
                        offsetY.dragTo(visual)
                    },
                    onEnd = { velocityY ->
                        if (velocityY == null) {
                            offsetY.release(0f)
                            return@trackVerticalDrag
                        }
                        val projected = offsetY.value + velocityY * DRAG_MOMENTUM_SECONDS
                        offsetY.release(velocityY)
                        if (projected > dismissOffsetPx) onDismiss()
                    },
                )
            }
        }

    fun shownFraction() = (1f - offsetY.value / enterOffsetPx).coerceIn(0f, 1f)
    val isMaterial = Awara.style == AwaraStyle.Material3
    val shape = if (isMaterial) RoundedCornerShape(Awara.shapes.medium) else CircleShape
    val animatedModifier =
        Modifier.widthIn(max = SNACKBAR_MAX_WIDTH)
            .fillMaxWidth()
            .then(if (isActive) pauseWhilePressed.then(swipeDismiss) else Modifier)
            .overlayCard(shape = shape, elevation = 6.dp, opacity = ::shownFraction) {
                if (!reduced) {
                    translationY = offsetY.value
                    scaleX =
                        SNACKBAR_ENTER_SCALE_START +
                            (1f - SNACKBAR_ENTER_SCALE_START) * shownFraction()
                    scaleY = scaleX
                }
            }
            .semantics(mergeDescendants = true) {
                if (isActive) {
                    liveRegion = LiveRegionMode.Polite
                    dismiss {
                        onDismiss()
                        true
                    }
                }
            }

    SnackbarCard(
        message = entry,
        interactive = isActive,
        onLineCountChange = { lineCount = it },
        onActionClick = {
            if (isActive) {
                onDismiss()
                entry.onAction?.invoke()
            }
        },
        modifier = animatedModifier,
    )
}

@Composable
private fun SnackbarCard(
    message: AwaraSnackbarMessage,
    interactive: Boolean,
    onLineCountChange: (Int) -> Unit,
    onActionClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val actionLabel = message.actionLabel?.takeIf { message.hasAction }

    Row(
        modifier =
            modifier
                .heightIn(min = SNACKBAR_MIN_HEIGHT)
                .background(colors.snackbar)
                .padding(
                    start = if (isMaterial) 16.dp else 18.dp,
                    end = if (actionLabel != null) 8.dp else 16.dp,
                    top = 4.dp,
                    bottom = 4.dp,
                ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (message.icon != null) {
            Icon(
                imageVector = message.icon,
                contentDescription = null,
                modifier = Modifier.size(SNACKBAR_ICON_SIZE),
                tint = colors.snackbarAccent,
            )
        }
        AwaraText(
            text = message.message,
            style =
                Awara.typography.subhead.copy(
                    fontWeight = if (isMaterial) FontWeight.Normal else FontWeight.Medium
                ),
            color = colors.onSnackbar,
            maxLines = 2,
            onTextLayout = { onLineCountChange(it.lineCount) },
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (actionLabel != null) {
            val interactionSource = remember { MutableInteractionSource() }
            Box(
                modifier =
                    Modifier.defaultMinSize(
                            minWidth = SNACKBAR_ACTION_MIN_TOUCH,
                            minHeight = SNACKBAR_ACTION_MIN_TOUCH,
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = interactive,
                            role = Role.Button,
                            onClick = onActionClick,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier.height(SNACKBAR_ACTION_VISUAL_HEIGHT)
                            .clip(CircleShape)
                            .then(
                                if (isMaterial) {
                                    Modifier.indication(
                                        interactionSource = interactionSource,
                                        indication =
                                            ripple(bounded = true, color = colors.snackbarAccent),
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraText(
                        text = actionLabel,
                        style =
                            Awara.typography.subhead.copy(
                                fontWeight = if (isMaterial) FontWeight.Bold else FontWeight.SemiBold
                            ),
                        color = colors.snackbarAccent,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
