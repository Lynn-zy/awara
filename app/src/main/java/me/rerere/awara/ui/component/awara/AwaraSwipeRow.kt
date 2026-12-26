package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val ACTION_WIDTH = 88.dp

/** 松手时滑过行宽的这个比例，直接执行 */
private const val SWEEP_FRACTION = 0.55f

/** 滑到行宽的这个比例以后带阻力 */
private const val RESISTANCE_FRACTION = 0.62f
private const val SWIPE_MOMENTUM_SECONDS = 0.1f

/** 一个列表的左滑状态，同一时间只有一行露出按钮。 */
@Stable
class SwipeRowsState {
    internal var openRow by mutableStateOf<OpenRow?>(null)

    /** 这次按下落在哪一行，交给 [closesSwipeOnTouchOutside] 判断 */
    internal var touchedKey: Any? = null

    /** 收回露出的按钮。整行滑走以后，操作完成或者取消都要调用它，取消时这一行会滑回来。 */
    fun close() {
        openRow = null
    }
}

internal data class OpenRow(val key: Any, val isSweptAway: Boolean)

/** 加在列表上：手指按到别的地方时收回露出的按钮。 */
fun Modifier.closesSwipeOnTouchOutside(rows: SwipeRowsState): Modifier =
    pointerInput(rows) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            // 行比列表先收到按下
            if (rows.touchedKey != rows.openRow?.key) rows.close()
            rows.touchedKey = null
        }
    }

/**
 * 可以左滑露出一个危险操作的列表行，滑过大半直接执行。
 *
 * 读屏时不用滑，操作会出现在这一行的操作菜单里。往右滑交给外层，所以放在分页器里照样能翻页。
 *
 * @param rows 整个列表共用的状态
 * @param key 这一行的唯一标识
 * @param actionLabel 按钮文字，例如「删除」
 * @param onAction 点按钮或者滑过大半时调用；确认框也由它弹出，结束后调用 [SwipeRowsState.close]
 * @param enabled 多选时传 `false`
 * @param content 行内容；传入的 Modifier 要加在可以点按的那一层上
 */
@Composable
fun AwaraSwipeRow(
    rows: SwipeRowsState,
    key: Any,
    actionLabel: String,
    actionIcon: ImageVector,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (Modifier) -> Unit,
) {
    val offset = remember { DraggableValue(initial = 0f, visibilityThreshold = 0.5f) }
    var rowWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val actionWidth = with(density) { ACTION_WIDTH.toPx() }
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val haptics = LocalHapticFeedback.current
    val currentOnAction by rememberUpdatedState(onAction)
    val openRow = rows.openRow?.takeIf { it.key == key }
    val isRevealed by remember { derivedStateOf { offset.value < 0f } }

    // 进入多选时真正收回，退出多选后才不会又自己滑开
    LaunchedEffect(enabled) { if (!enabled && rows.openRow?.key == key) rows.close() }

    offset.SettleEffect(Awara.motion.control.spec(0.5f)) {
        when {
            openRow == null -> 0f
            openRow.isSweptAway -> -rowWidth.toFloat()
            else -> -actionWidth
        }
    }

    fun isPastSweepLine() = offset.value < -rowWidth * SWEEP_FRACTION

    fun release(velocity: Float?) {
        if (velocity == null) {
            rows.close()
            offset.release(velocity = 0f)
            return
        }
        val sweepsAway = isPastSweepLine()
        val landing = offset.value + velocity * SWIPE_MOMENTUM_SECONDS
        when {
            sweepsAway -> rows.openRow = OpenRow(key, isSweptAway = true)
            landing < -actionWidth / 2 -> rows.openRow = OpenRow(key, isSweptAway = false)
            else -> rows.close()
        }
        offset.release(velocity)
        if (sweepsAway) currentOnAction()
    }

    val swipe =
        Modifier.pointerInput(rows, key, enabled, forward) {
            val rightPullLimit = 200.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                rows.touchedKey = key
                if (!enabled) return@awaitEachGesture

                var finger = 0f
                fun moveTo(target: Float) {
                    finger = target
                    val wasPastSweepLine = isPastSweepLine()
                    val resistanceStart = -size.width * RESISTANCE_FRACTION
                    offset.dragTo(
                        when {
                            finger > 0f -> rubberBand(finger, rightPullLimit) / 2
                            finger < resistanceStart ->
                                resistanceStart -
                                    rubberBand(resistanceStart - finger, size.width.toFloat())
                            else -> finger
                        }
                    )
                    // 滑过这条线松手就会执行，退回去再滑过来又震一次
                    if (!wasPastSweepLine && isPastSweepLine()) {
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    }
                }
                trackHorizontalDrag(
                    down = down,
                    // 按钮没露出来时往右滑不归这一行管
                    accepts = { forward * it < 0 || offset.value < 0f },
                    onStart = {
                        if (rows.openRow?.key != key) rows.close()
                        offset.grab()
                        finger = offset.value
                    },
                    onDrag = { moveTo(finger + forward * it) },
                    onEnd = { velocity -> release(velocity?.let { forward * it }) },
                )
            }
        }

    Box(modifier.fillMaxWidth().clipToBounds().onSizeChanged { rowWidth = it.width }.then(swipe)) {
        if (isRevealed) {
            RevealedAction(
                label = actionLabel,
                icon = actionIcon,
                revealed = { (-offset.value / actionWidth).coerceIn(0f, 1f) },
                onClick = onAction,
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }
                .fillMaxWidth()
                .background(Awara.colors.background)
        ) {
            content(
                if (!enabled) Modifier
                else
                    Modifier.semantics {
                        customActions =
                            listOf(
                                CustomAccessibilityAction(actionLabel) {
                                    currentOnAction()
                                    true
                                }
                            )
                    }
            )
            // 按钮露着的时候，点这一行只是收回去
            if (openRow != null) {
                Box(Modifier.matchParentSize().pointerInput(rows) { detectTapGestures { rows.close() } })
            }
        }
    }
}

/** 行后面的红底和操作按钮，按钮贴在末端。 */
@Composable
private fun RevealedAction(
    label: String,
    icon: ImageVector,
    revealed: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    Box(modifier.background(colors.dangerFill), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier =
                Modifier.width(ACTION_WIDTH)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = null,
                        indication =
                            if (Awara.style == AwaraStyle.Material3) ripple(color = colors.onDanger)
                            else null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier =
                    Modifier.size(22.dp).graphicsLayer {
                        val scale = 0.6f + 0.4f * revealed()
                        scaleX = scale
                        scaleY = scale
                    },
                tint = colors.onDanger,
            )
            AwaraText(
                text = label,
                style = Awara.typography.caption,
                color = colors.onDanger,
                maxLines = 1,
            )
        }
    }
}
