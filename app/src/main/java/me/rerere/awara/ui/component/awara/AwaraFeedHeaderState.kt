package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.Awara

/** 标题从大收到紧凑要滚过的距离，取自原型的标签行高度。 */
private val TITLE_SHRINK_DISTANCE = 52.dp

/** 朝一个方向滚过这么多才收起或叫回工具行。手指抖动、重新按下去时带动的一点都不算。 */
private val TOOL_ROW_TURN_DISTANCE = 6.dp

private const val PROGRESS_THRESHOLD = 0.002f

/**
 * [AwaraFeedTopBar] 两段收起的进度，规则和原型 `nav.js` 的 `bindCollapsingHeader` 一致。
 *
 * - 往下滚时标题和工具行都跟着手指 1:1 收起，往上滚时工具行整条弹回来，标题保持紧凑；
 * - 离开头远时，工具行要等列表朝一个方向滚过一小段才动；
 * - 手指松开、惯性也停了以后，停在半截的工具行才自己走完：往下一共滚过半行高就收，不到就放回来，
 *   中间停顿也接着累计。手指还按着时不会自己动；
 * - 两段都不会超过列表离开头的距离，所以回到开头时一定完整露出。
 *
 * 用 [nestedScrollConnection] 接上列表的滚动，列表不是被手指滚走时用 [keepWithin]。
 */
@Stable
class AwaraFeedHeaderState
internal constructor(private val scope: CoroutineScope, titleShrink: Float, toolRowCollapse: Float) {
    private val title = Progress(titleShrink)
    private val toolRow = Progress(toolRowCollapse)

    /** 朝同一个方向连续滚过多少像素，往下为正，换了方向就重新算。 */
    private var travel = 0f

    private lateinit var spec: AnimationSpec<Float>
    private lateinit var density: Density

    /** 标题收小的进度，0 为大标题，1 为紧凑标题。 */
    val titleShrink: Float
        get() = title.value

    /** 工具行收起的进度，0 为完整露出，1 为完全收起。 */
    val toolRowCollapse: Float
        get() = toolRow.value

    internal fun update(spec: AnimationSpec<Float>, density: Density) {
        this.spec = spec
        this.density = density
    }

    internal fun save(): List<Float> = listOf(title.target, toolRow.target)

    /** 恢复大标题并叫回工具行，切换列表、点回顶时调用。 */
    fun show() {
        title.animateTo(0f)
        toolRow.animateTo(0f)
    }

    /**
     * 列表换了内容、或者被程序滚到开头附近时，把多收起的部分放出来。
     *
     * @param distance 列表现在离开头多少像素
     */
    fun keepWithin(distance: Float) {
        if (title.target > titleLimit(distance) || toolRow.target > toolRowLimit(distance)) show()
    }

    /**
     * 挂在列表外面一层，把列表滚过的距离换算成收起进度。
     *
     * @param isShown 是不是当前显示的列表。几个列表共用一条顶栏时，刚切走的那个可能还有惯性，不能再动顶栏
     * @param distanceFromStart 列表现在离开头多少像素，还不知道时为空
     */
    fun nestedScrollConnection(
        isShown: () -> Boolean,
        distanceFromStart: () -> Float?,
    ): NestedScrollConnection =
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed.y != 0f && isShown()) {
                    onListScrolled(-consumed.y, distanceFromStart() ?: Float.POSITIVE_INFINITY)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (isShown()) settle(distanceFromStart() ?: Float.POSITIVE_INFINITY)
                return Velocity.Zero
            }
        }

    private fun onListScrolled(delta: Float, distance: Float) {
        val titleLimit = titleLimit(distance)
        val toolRowLimit = toolRowLimit(distance)
        travel = if (travel * delta > 0f) travel + delta else delta
        val hasTurned = abs(travel) >= turnSpan
        if (delta > 0f) {
            title.set(minOf(titleLimit, title.value + delta / titleSpan))
            // 离开头不远时贴着内容收，从顶部往下滚才没有停顿；正在弹回来的不打断
            if (hasTurned || distance <= toolRowSpan && !toolRow.isRunning) {
                toolRow.set(minOf(toolRowLimit, toolRow.value + delta / toolRowSpan))
            }
        } else {
            if (title.value > titleLimit) title.set(titleLimit)
            if (hasTurned && toolRow.target != 0f) toolRow.animateTo(0f)
            else if (toolRow.value > toolRowLimit) toolRow.set(toolRowLimit)
        }
    }

    /** 列表停稳了，手指也不在上面：停在半截的工具行收完或者放完。 */
    private fun settle(distance: Float) {
        val isHalfway = toolRow.value > 0f && toolRow.value < 1f
        if (!isHalfway || toolRow.isRunning) return
        val collapses = travel >= toolRowSpan / 2 && distance > toolRowSpan
        toolRow.animateTo(if (collapses) 1f else 0f)
    }

    private val titleSpan
        get() = with(density) { TITLE_SHRINK_DISTANCE.toPx() }

    private val toolRowSpan
        get() = with(density) { TOOL_ROW_HEIGHT.toPx() }

    private val turnSpan
        get() = with(density) { TOOL_ROW_TURN_DISTANCE.toPx() }

    private fun titleLimit(distance: Float) = (distance / titleSpan).coerceIn(0f, 1f)

    private fun toolRowLimit(distance: Float) = (distance / toolRowSpan).coerceIn(0f, 1f)

    /** 跟手时直接改，松手后用弹簧走，随时能从当时的位置和速度改去别处。 */
    private inner class Progress(initial: Float) {
        var value by mutableFloatStateOf(initial)
            private set

        var target = initial
            private set

        private var velocity = 0f
        private var animation: Job? = null

        val isRunning: Boolean
            get() = animation?.isActive == true

        fun set(value: Float) {
            animation?.cancel()
            velocity = 0f
            target = value
            this.value = value
        }

        fun animateTo(target: Float) {
            animation?.cancel()
            this.target = target
            animation =
                scope.launch {
                    animate(value, target, velocity, spec) { value, velocity ->
                        this@Progress.value = value
                        this@Progress.velocity = velocity
                    }
                    velocity = 0f
                }
        }
    }
}

/** 创建并记住顶栏的收起进度，打开别的页面再返回时接着原来的样子。 */
@Composable
fun rememberAwaraFeedHeaderState(): AwaraFeedHeaderState {
    val scope = rememberCoroutineScope()
    val spec = Awara.motion.layout.spec(PROGRESS_THRESHOLD)
    val density = LocalDensity.current
    val state =
        rememberSaveable(
            saver =
                listSaver(
                    save = { it.save() },
                    restore = { (title, toolRow) -> AwaraFeedHeaderState(scope, title, toolRow) },
                )
        ) {
            AwaraFeedHeaderState(scope, titleShrink = 0f, toolRowCollapse = 0f)
        }
    SideEffect { state.update(spec, density) }
    return state
}
