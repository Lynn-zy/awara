package me.rerere.awara.ui.style

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

private const val ACTION_SECOND_DOWN =
    MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
private const val ACTION_SECOND_UP =
    MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

/**
 * 手指的触摸事件，坐标以像素为单位。
 *
 * 必须写明是手指：Compose 只对手指把太小的可点区域扩到 48dp，`MotionEvent.obtain` 的简写造出来的是未知工具，量到的会偏小。
 */
internal fun fingerEvent(
    downTime: Long,
    eventTime: Long,
    action: Int,
    fingers: List<Offset>,
): MotionEvent {
    val ids =
        Array(fingers.size) { index ->
            MotionEvent.PointerProperties().apply {
                id = index
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
    val places =
        Array(fingers.size) { index ->
            MotionEvent.PointerCoords().apply {
                x = fingers[index].x
                y = fingers[index].y
                pressure = 1f
                size = 1f
            }
        }
    return MotionEvent.obtain(
        downTime, eventTime, action, fingers.size, ids, places,
        0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
    )
}

/** 一块 800 × 1720 px 的测试屏幕，按文字和语义查找界面上的内容。 */
internal class ComposeTestScreen(
    val activity: ComponentActivity,
    private val composeView: ComposeView,
    private val clock: BroadcastFrameClock,
) {
    private var frameTimeNanos = 1_000_000_000L

    /** 推进到动画结束 */
    fun settle() = frames(60)

    /** 真的过去 [millis] 毫秒，等双击、延时这类按时间走的事情。[frames] 只推进动画 */
    fun waitFor(millis: Int) {
        repeat(millis / 16) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            frames(1)
        }
    }

    /** 推进 [count] 帧 */
    fun frames(count: Int) {
        repeat(count) {
            Snapshot.sendApplyNotifications()
            frameTimeNanos += 16_666_667L
            clock.sendFrame(frameTimeNanos)
            shadowOf(Looper.getMainLooper()).idle()
            composeView.measure(
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1720, View.MeasureSpec.EXACTLY),
            )
            composeView.layout(0, 0, 800, 1720)
            // 内容变了以后，Compose 在绘制时才重新测量和布局
            composeView.draw(Canvas())
        }
    }

    private val semantics
        get() = (composeView.getChildAt(0) as RootForTest).semanticsOwner

    private fun SemanticsNode.withDescendants(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.withDescendants() }

    private fun nodes(): List<SemanticsNode> = semantics.rootSemanticsNode.withDescendants()

    fun findText(text: String): SemanticsNode? =
        nodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
        }

    fun findTextStartingWith(start: String): SemanticsNode? =
        nodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(start) } == true
        }

    fun findTextContaining(part: String): SemanticsNode? =
        nodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { part in it.text } == true
        }

    /** 按未合并语义树查找指定文字节点，用于断言单个文本的独立边界位置。 */
    fun findUnmergedText(text: String): SemanticsNode? =
        semantics.unmergedRootSemanticsNode.withDescendants().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
        }

    /** 按未合并语义树查找指定 `testTag` 节点。 */
    fun findTestTag(tag: String): SemanticsNode? =
        semantics.unmergedRootSemanticsNode.withDescendants().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.TestTag) == tag
        }

    /** 按未合并语义树查找指定无障碍描述节点，用于断言单个元素的独立边界位置。 */
    fun findUnmergedContentDescription(description: String): SemanticsNode? =
        semantics.unmergedRootSemanticsNode.withDescendants().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                it == description
            } == true
        }

    /** 返回合并语义树中带文本、描述或点击行为的读屏焦点节点，用于验证单焦点合并结果。 */
    fun accessibilityFocusNodes(): List<SemanticsNode> =
        nodes().filter { node ->
            node.parent != null &&
                (SemanticsProperties.Text in node.config ||
                    SemanticsProperties.ContentDescription in node.config ||
                    SemanticsActions.OnClick in node.config)
        }

    /** 推进单帧重组、测量与布局，并仅执行一次绘制输出该帧位图，用于验证缓存命中时首帧无闪烁。 */
    fun renderNextFrame(width: Int = 800, height: Int = 1720): Bitmap {
        Snapshot.sendApplyNotifications()
        frameTimeNanos += 16_666_667L
        clock.sendFrame(frameTimeNanos)
        shadowOf(Looper.getMainLooper()).idle()
        composeView.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1720, View.MeasureSpec.EXACTLY),
        )
        composeView.layout(0, 0, 800, 1720)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            composeView.draw(Canvas(bitmap))
        }
    }

    fun findContentDescription(description: String): SemanticsNode? =
        nodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                it == description
            } == true
        }

    fun clickableNodes(): List<SemanticsNode> =
        nodes().filter { node ->
            SemanticsActions.OnClick in node.config &&
                SemanticsProperties.Disabled !in node.config
        }

    fun progressRangeInfos(): List<androidx.compose.ui.semantics.ProgressBarRangeInfo> =
        nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) }

    /** 界面上 [text] 这段文字实际画出来的样子：颜色、大小和有没有被截断。 */
    fun textLayout(text: String): TextLayoutResult {
        val node =
            semantics.unmergedRootSemanticsNode.withDescendants().first {
                it.config.getOrNull(SemanticsProperties.Text)?.any { shown ->
                    shown.text == text
                } == true
            }
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    fun clickText(text: String) {
        val node =
            requireNotNull(
                nodes().firstOrNull { node ->
                    SemanticsActions.OnClick in node.config &&
                        node.config.getOrNull(SemanticsProperties.Text)?.any {
                            it.text == text
                        } == true
                }
            ) {
                "界面上没有可点的「$text」，现有文字：${nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text) }}"
            }
        node.config[SemanticsActions.OnClick].action?.invoke()
    }

    fun clickContentDescription(description: String) {
        val node =
            requireNotNull(findContentDescription(description)) {
                "界面上没有描述为「$description」的节点"
            }
        node.config[SemanticsActions.OnClick].action?.invoke()
    }

    fun density(): Float = activity.resources.displayMetrics.density

    /** 将当前画面渲染到位图，供像素级动效或视觉不变性测试比对。 */
    fun renderToBitmap(width: Int = 800, height: Int = 1720): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            composeView.draw(Canvas(bitmap))
        }

    /** 一根按在屏幕上的手指，每动一步推进一帧；坐标以像素为单位。 */
    inner class Finger(private var x: Float, private var y: Float) {
        private val downTime = SystemClock.uptimeMillis()

        /** 触摸事件自己的时间，每一步正好 16 毫秒。推进一帧会让系统时钟多走十几毫秒，用它测出来的速度只有一半 */
        private var eventTime = downTime

        init {
            touch(MotionEvent.ACTION_DOWN)
        }

        /** 分 [steps] 步匀速移过去，每一步之后运行 [onStep] */
        fun moveTo(toX: Float, toY: Float, steps: Int = 10, onStep: () -> Unit = {}) {
            val fromX = x
            val fromY = y
            for (step in 1..steps) {
                x = fromX + (toX - fromX) * step / steps
                y = fromY + (toY - fromY) * step / steps
                touch(MotionEvent.ACTION_MOVE)
                onStep()
            }
        }

        /** 停住 [millis] 毫秒，松手时就没有速度了 */
        fun hold(millis: Int) = repeat(millis / 16) { touch(MotionEvent.ACTION_MOVE) }

        /** 松开，动画还没开始走 */
        fun lift() = touch(MotionEvent.ACTION_UP)

        /** 手还在动就松开：移到这里的同时抬手。[lift] 会先在原地停一帧，速度测出来偏小甚至是 0 */
        fun liftAt(toX: Float, toY: Float) {
            x = toX
            y = toY
            touch(MotionEvent.ACTION_UP)
        }

        /** 系统打断了这次触摸 */
        fun cancel() = touch(MotionEvent.ACTION_CANCEL)

        private fun touch(action: Int) {
            val event = fingerEvent(downTime, eventTime, action, listOf(Offset(x, y)))
            eventTime += 16
            composeView.dispatchTouchEvent(event)
            event.recycle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            frames(1)
        }
    }

    /** 按下手指 */
    fun press(x: Float, y: Float) = Finger(x, y)

    /** 先后按下的两根手指，每动一步推进一帧；坐标以像素为单位。 */
    inner class TwoFingers(private var first: Offset, private var second: Offset) {
        private val downTime = SystemClock.uptimeMillis()
        private var eventTime = downTime

        init {
            touch(MotionEvent.ACTION_DOWN, listOf(first))
            touch(ACTION_SECOND_DOWN, listOf(first, second))
        }

        /** 分 [steps] 步匀速移过去，每一步之后运行 [onStep] */
        fun moveTo(toFirst: Offset, toSecond: Offset, steps: Int = 10, onStep: () -> Unit = {}) {
            val fromFirst = first
            val fromSecond = second
            for (step in 1..steps) {
                first = lerp(fromFirst, toFirst, step.toFloat() / steps)
                second = lerp(fromSecond, toSecond, step.toFloat() / steps)
                touch(MotionEvent.ACTION_MOVE, listOf(first, second))
                onStep()
            }
        }

        /** 抬起后按下的那根，返回后第一根还按着 */
        fun liftSecond() = touch(ACTION_SECOND_UP, listOf(first, second))

        /** 第二根抬起以后，剩下的那根移过去 */
        fun moveFirstTo(to: Offset, steps: Int = 10, onStep: () -> Unit = {}) {
            val from = first
            for (step in 1..steps) {
                first = lerp(from, to, step.toFloat() / steps)
                touch(MotionEvent.ACTION_MOVE, listOf(first))
                onStep()
            }
        }

        fun liftFirst() = touch(MotionEvent.ACTION_UP, listOf(first))

        /** 两根都抬起 */
        fun lift() {
            liftSecond()
            liftFirst()
        }

        private fun touch(action: Int, fingers: List<Offset>) {
            val event = fingerEvent(downTime, eventTime, action, fingers)
            eventTime += 16
            composeView.dispatchTouchEvent(event)
            event.recycle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            frames(1)
        }
    }

    /** 点一下 */
    fun tap(x: Float, y: Float) {
        press(x, y).lift()
        settle()
    }

    /** 系统现在的输入法状态 */
    fun showKeyboard(visible: Boolean) {
        val keyboard = WindowInsetsCompat.Type.ime()
        val height = if (visible) 600 else 0
        ViewCompat.dispatchApplyWindowInsets(
            composeView,
            WindowInsetsCompat.Builder()
                .setInsets(keyboard, Insets.of(0, 0, 0, height))
                .setVisible(keyboard, visible)
                .build(),
        )
        settle()
    }

    /** 屏幕左右两侧被刘海占掉的像素 */
    fun showDisplayCutout(left: Int = 0, right: Int = 0) {
        ViewCompat.dispatchApplyWindowInsets(
            composeView,
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(left, 0, right, 0))
                .build(),
        )
        settle()
    }

    /** 手指从 [fromY] 竖着拖到 [toY]，停一下再松开；坐标以像素为单位。 */
    fun dragVertically(fromY: Float, toY: Float) {
        val downTime = SystemClock.uptimeMillis()
        fun touch(action: Int, y: Float) {
            val event =
                fingerEvent(downTime, SystemClock.uptimeMillis(), action, listOf(Offset(400f, y)))
            composeView.dispatchTouchEvent(event)
            event.recycle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
        touch(MotionEvent.ACTION_DOWN, fromY)
        for (step in 1..20) touch(MotionEvent.ACTION_MOVE, fromY + (toY - fromY) * step / 20)
        repeat(10) { touch(MotionEvent.ACTION_MOVE, toY) }
        touch(MotionEvent.ACTION_UP, toY)
        settle()
    }
    private fun inputNode() = nodes().first { SemanticsActions.SetText in it.config }

    fun typeText(text: String) {
        inputNode().config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text))
    }

    fun inputText(): String? =
        inputNode().config.getOrNull(SemanticsProperties.EditableText)?.text
}

/**
 * 存下界面状态，供下一次 [runCompose] 恢复，模拟应用被系统回收后重新打开。
 *
 * 系统存的是序列化后的副本。这里也要拷贝一份，否则销毁界面时会把里面的内容一起清掉。
 */
internal fun SaveableStateRegistry.saveCopy(): Map<String, List<Any?>> {
    fun copy(value: Any?): Any? =
        when (value) {
            is Map<*, *> -> value.entries.associate { it.key to copy(it.value) }
            is List<*> -> value.map(::copy)
            else -> value
        }
    return performSave().mapValues { (_, values) -> values.map(::copy) }
}

/** 显示 [content]，等界面稳定后运行 [block]。 */
internal fun runCompose(content: @Composable () -> Unit, block: (ComposeTestScreen) -> Unit) =
    runCompose(content, Dispatchers.Main.immediate, block)

/**
 * 同上，但可以指定界面里的协程在哪里运行。
 *
 * @param dispatcher 默认一启动就执行；真机上要等当前事件处理完才轮到。
 *   测「按下时停住惯性」这类和先后有关的行为，传 [Dispatchers.Main]
 */
internal fun runCompose(
    content: @Composable () -> Unit,
    dispatcher: CoroutineDispatcher,
    block: (ComposeTestScreen) -> Unit,
) {
    val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    val activity = controller.get()
    val clock = BroadcastFrameClock()
    val scope = CoroutineScope(SupervisorJob() + dispatcher + clock)
    val recomposer = Recomposer(scope.coroutineContext)
    val composeView = ComposeView(activity)
    composeView.setParentCompositionContext(recomposer)
    composeView.setContent(content)
    activity.setContentView(composeView, ViewGroup.LayoutParams(800, 1720))
    scope.launch { recomposer.runRecomposeAndApplyChanges() }
    val screen = ComposeTestScreen(activity, composeView, clock)
    try {
        screen.settle()
        block(screen)
    } finally {
        recomposer.cancel()
        scope.cancel()
        controller.pause().stop().destroy()
    }
}
