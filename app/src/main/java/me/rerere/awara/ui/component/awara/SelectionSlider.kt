package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.Awara

/** 松手后按当时的速度再滑多久（秒），决定落到哪一格 */
private const val MOMENTUM_SECONDS = 0.1f

/** 底栏的格子多，惯性要小一些，免得一甩跳过好几格 */
private const val ELASTIC_MOMENTUM_SECONDS = 0.03f

/** 拖过两端时最多能拉出多少格 */
private const val ELASTIC_LIMIT = 1.6f

/** 一排等宽格子里选中底色的位置。点按、按住拖动和跟着分页器滑动都经过它，控件只按 [position] 画。 */
@Stable
internal interface SelectionSlider {
    /** 选中底色此刻的位置，以格为单位，可以是小数 */
    val position: Float

    /** 此刻显示成选中的那一格，拖动时是离底色最近的一格 */
    val shownIndex: Int

    /** 点了第 [index] 格 */
    fun tap(index: Int)

    /** 按住选中的那一格拖了起来 */
    fun startDrag()

    /** 拖动了 [slots] 格 */
    fun dragBy(slots: Float)

    /** 松手，[velocity] 以格每秒为单位；手势被打断时传 `null`，回到原来的选中项 */
    fun drop(velocity: Float?)
}

/**
 * 选中项由页面持有的 [SelectionSlider]。
 *
 * 底色总是停到页面给的选中项上：松手后页面没有接受新的选中项，它就回到原处。
 */
@Stable
internal class ThumbSlider(
    private val selectedIndex: () -> Int,
    private val lastIndex: () -> Int,
    private val isEnabled: (Int) -> Boolean,
    private val onSelect: (Int) -> Unit,
    private val haptics: HapticFeedback,
    private val elastic: Boolean,
) : SelectionSlider {
    private val thumb = DraggableValue(selectedIndex().toFloat(), visibilityThreshold = 0.001f)

    /** 手指拖到的位置，可能在两端之外 */
    private var fingerPosition = 0f

    /** 底色正被拖着走，或者松手后还没落定 */
    var isFloating by mutableStateOf(false)
        private set

    override val position: Float
        get() = thumb.value

    override val shownIndex by derivedStateOf {
        if (thumb.isDragging) position.roundToInt().coerceIn(0, lastIndex()) else selectedIndex()
    }

    override fun tap(index: Int) {
        if (index != selectedIndex()) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onSelect(index)
    }

    override fun startDrag() {
        fingerPosition = position
        isFloating = true
        thumb.grab()
    }

    override fun dragBy(slots: Float) {
        fingerPosition += slots
        thumb.dragTo(withinReach(fingerPosition))
    }

    override fun drop(velocity: Float?) {
        if (velocity == null) {
            thumb.release(velocity = 0f)
            return
        }
        val momentum = if (elastic) ELASTIC_MOMENTUM_SECONDS else MOMENTUM_SECONDS
        val landing = position + velocity * momentum
        val target = (0..lastIndex()).filter(isEnabled).minByOrNull { abs(it - landing) }
        thumb.release(velocity)
        // 拖一圈放回原处只归位，不算再点一次
        if (target != null && target != selectedIndex()) tap(target)
    }

    @Composable
    fun SettleEffect() {
        thumb.SettleEffect(
            spec = Awara.motion.control.spec(0.001f),
            onSettled = { isFloating = false },
            target = { selectedIndex().toFloat() },
        )
    }

    private fun withinReach(finger: Float): Float {
        val inside = finger.coerceIn(0f, lastIndex().toFloat())
        val beyond = finger - inside
        return if (elastic) inside + sign(beyond) * rubberBand(abs(beyond), ELASTIC_LIMIT) else inside
    }
}

/**
 * 选中项由页面持有时用的滑块。
 *
 * @param count 一共几格
 * @param isEnabled 某一格能不能选，松手时跳过不能选的
 * @param elastic 底栏用：拖过两端时带阻力跟手，惯性也小一些；不传时到头就停
 */
@Composable
internal fun rememberThumbSlider(
    selectedIndex: Int,
    count: Int,
    onSelect: (Int) -> Unit,
    isEnabled: (Int) -> Boolean = { true },
    elastic: Boolean = false,
): ThumbSlider {
    val currentIndex by rememberUpdatedState(selectedIndex)
    val currentCount by rememberUpdatedState(count)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentIsEnabled by rememberUpdatedState(isEnabled)
    val haptics = LocalHapticFeedback.current
    val slider =
        remember(haptics, elastic) {
            ThumbSlider(
                selectedIndex = { currentIndex },
                lastIndex = { currentCount - 1 },
                isEnabled = { currentIsEnabled(it) },
                onSelect = { currentOnSelect(it) },
                haptics = haptics,
                elastic = elastic,
            )
        }
    slider.SettleEffect()
    return slider
}

/** 和分页器是同一件事的 [SelectionSlider]：滑动内容、点标签、按住选中的标签拖动，走的都是分页器的位置。 */
@Stable
private class PagerSlider(
    private val pager: PagerState,
    private val scope: CoroutineScope,
    private val spec: FiniteAnimationSpec<Float>,
    private val haptics: HapticFeedback,
) : SelectionSlider {
    /** 手指拖到的位置，可能在两端之外 */
    private var fingerPosition = 0f
    private var targets: Channel<Float>? = null
    private var startPage = 0
    private var releaseVelocity: Float? = 0f

    override val position: Float
        get() = pager.currentPage + pager.currentPageOffsetFraction

    override val shownIndex: Int
        get() = pager.currentPage

    private val pageStride: Int
        get() = pager.layoutInfo.run { pageSize + pageSpacing }

    override fun tap(index: Int) {
        if (index != pager.currentPage) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        scope.launch { pager.animateScrollToPage(index, animationSpec = spec) }
    }

    override fun startDrag() {
        val incoming = Channel<Float>(Channel.CONFLATED)
        targets = incoming
        fingerPosition = position
        startPage = pager.currentPage
        scope.launch {
            pager.scroll(MutatePriority.UserInput) {
                for (page in incoming) scrollBy((page - position) * pageStride)
                val velocity = releaseVelocity
                val target =
                    if (velocity == null) startPage
                    else
                        (position + velocity * MOMENTUM_SECONDS)
                            .roundToInt()
                            .coerceIn(0, pager.pageCount - 1)
                if (target != startPage) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                with(pager) { updateTargetPage(target) }
                animate(position, target.toFloat(), velocity ?: 0f, spec) { value, _ ->
                    scrollBy((value - position) * pageStride)
                }
            }
        }
    }

    override fun dragBy(slots: Float) {
        fingerPosition += slots
        targets?.trySend(fingerPosition.coerceIn(0f, pager.pageCount - 1f))
    }

    override fun drop(velocity: Float?) {
        releaseVelocity = velocity
        targets?.close()
        targets = null
    }
}

/** 接在 [pager] 上的滑块。 */
@Composable
internal fun rememberPagerSlider(pager: PagerState): SelectionSlider {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val spec = Awara.motion.page.spec(0.001f)
    return remember(pager, scope, spec, haptics) { PagerSlider(pager, scope, spec, haptics) }
}

/**
 * 按住选中的那一格横着拖，底色 1:1 跟手。
 *
 * 从别的格子起手或者竖着拖都不接，交给外层，所以从这些控件上往下拉照样能滚动和刷新。
 *
 * @param count 一共几格；这个修饰符所在的宽度要正好是全部格子
 */
@Composable
internal fun Modifier.dragsSelection(slider: SelectionSlider, count: Int): Modifier {
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return pointerInput(slider, count, forward) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slotWidth = size.width / count.toFloat()
            val pressed = (down.position.x / slotWidth).toInt()
            val pressedSlot = if (forward == 1) pressed else count - 1 - pressed
            if (pressedSlot != slider.shownIndex) return@awaitEachGesture

            trackHorizontalDrag(
                down = down,
                onStart = slider::startDrag,
                onDrag = { slider.dragBy(forward * it / slotWidth) },
                onEnd = { velocity -> slider.drop(velocity?.let { forward * it / slotWidth }) },
            )
        }
    }
}
