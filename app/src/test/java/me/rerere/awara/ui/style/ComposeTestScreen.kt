package me.rerere.awara.ui.style

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** 一块 800 × 1720 px 的测试屏幕，按文字和语义查找界面上的内容。 */
internal class ComposeTestScreen(
    val activity: ComponentActivity,
    private val composeView: ComposeView,
    private val clock: BroadcastFrameClock,
) {
    private var frameTimeNanos = 1_000_000_000L

    /** 推进到动画结束 */
    fun settle() {
        repeat(60) {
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

    /** 手指从 [fromY] 竖着拖到 [toY]，停一下再松开；坐标以像素为单位。 */
    fun dragVertically(fromY: Float, toY: Float) {
        val downTime = SystemClock.uptimeMillis()
        fun touch(action: Int, y: Float) {
            val event =
                MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, 400f, y, 0)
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

/** 显示 [content]，等界面稳定后运行 [block]。 */
internal fun runCompose(content: @Composable () -> Unit, block: (ComposeTestScreen) -> Unit) {
    val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    val activity = controller.get()
    val clock = BroadcastFrameClock()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + clock)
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
