package me.rerere.awara.ui.component.awara

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntRect
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.fingerEvent
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/**
 * 支持多窗口（Activity + Dialog + Popup）的 Robolectric 浮层测试屏幕。
 *
 * 按真实 Android `WindowManagerGlobal` 的窗口 Z 序与窗口标志（`FLAG_NOT_FOCUSABLE` / `FLAG_NOT_TOUCHABLE`）
 * 驱动每帧测量/布局/绘制、触摸分发、软键盘 Insets 与系统返回，无需在生产代码里增加任何测试分支。
 */
internal class OverlayTestScreen(
    private val activity: ComponentActivity,
    private val composeView: ComposeView,
    private val clock: BroadcastFrameClock,
    var screenWidthPx: Int,
    var screenHeightPx: Int,
) {
    private var frameTimeNanos = 1_000_000_000L

    fun settle() = frames(60)

    fun frames(count: Int) {
        repeat(count) {
            Snapshot.sendApplyNotifications()
            frameTimeNanos += 16_666_667L
            clock.sendFrame(frameTimeNanos)
            shadowOf(Looper.getMainLooper()).idle()
            layoutAndDrawAllWindows()
        }
    }

    /** 在同一组合实例中动态调整窗口尺寸（用于模拟竖屏与横屏切换而不重建界面）。 */
    fun resize(widthPx: Int, heightPx: Int) {
        screenWidthPx = widthPx
        screenHeightPx = heightPx
        composeView.layoutParams?.let { params ->
            params.width = widthPx
            params.height = heightPx
            composeView.layoutParams = params
        }
        composeView.requestLayout()
        settle()
    }

    /** 模拟按下当前聚焦输入框的软键盘动作键（如「完成」）。 */
    fun performImeAction(matchingText: String? = null) {
        val node =
            allNodes().first { node ->
                SemanticsActions.OnImeAction in node.config &&
                    (matchingText == null ||
                        node.config.getOrNull(SemanticsProperties.Text)?.any {
                            matchingText in it.text
                        } == true)
            }
        node.config[SemanticsActions.OnImeAction].action?.invoke()
        settle()
    }

    /** 查找所有包含指定文字的合并语义节点（顶层优先）。 */
    fun findAllText(text: String): List<SemanticsNode> =
        allNodes().filter { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
                node.config.getOrNull(SemanticsProperties.EditableText)?.text == text
        }

    /** 查找当前处于聚焦状态的输入节点。 */
    fun findFocusedInput(): SemanticsNode? =
        allNodes().firstOrNull { node ->
            SemanticsActions.SetText in node.config &&
                node.config.getOrNull(SemanticsProperties.Focused) == true
        }

    /** 推进主线程时钟与协程延迟（用于验证 Snackbar 自动消失计时与拖动暂停）。 */
    fun advanceTime(millis: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))
        frames(4)
    }

    fun uptimeMillis(): Long = SystemClock.uptimeMillis()

    /** 读取当前进程中所有可见窗口的根视图（底→顶排序），包含 Activity、Dialog 与 Popup。 */
    internal fun windowRoots(): List<View> {
        val managerClass = Class.forName("android.view.WindowManagerGlobal")
        val instance = managerClass.getMethod("getInstance").invoke(null)
        val field = managerClass.getDeclaredField("mViews").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val views = (field.get(instance) as? List<View>).orEmpty()
        return views.filter { it.visibility == View.VISIBLE }
    }

    private fun showingDialogFor(root: View): ComponentDialog? =
        ShadowDialog.getShownDialogs()
            .filterIsInstance<ComponentDialog>()
            .lastOrNull { it.isShowing && it.window?.decorView === root }

    private fun windowFlags(root: View): Int {
        val dialogFlags = showingDialogFor(root)?.window?.attributes?.flags ?: 0
        val lpFlags = (root.layoutParams as? WindowManager.LayoutParams)?.flags ?: 0
        return dialogFlags or lpFlags
    }

    private fun layoutAndDrawAllWindows() {
        val widthSpec = View.MeasureSpec.makeMeasureSpec(screenWidthPx, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(screenHeightPx, View.MeasureSpec.EXACTLY)
        composeView.measure(widthSpec, heightSpec)
        composeView.layout(0, 0, screenWidthPx, screenHeightPx)
        composeView.draw(Canvas())

        val activityDecor = activity.window.decorView
        windowRoots()
            .filter { it !== activityDecor }
            .forEach { root ->
                val isPopup = root.javaClass.name.contains("Popup")
                val wSpec =
                    if (isPopup) View.MeasureSpec.makeMeasureSpec(screenWidthPx, View.MeasureSpec.AT_MOST)
                    else widthSpec
                val hSpec =
                    if (isPopup) View.MeasureSpec.makeMeasureSpec(screenHeightPx, View.MeasureSpec.AT_MOST)
                    else heightSpec
                root.measure(wSpec, hSpec)
                val w = if (isPopup) root.measuredWidth.coerceAtLeast(1) else screenWidthPx
                val h = if (isPopup) root.measuredHeight.coerceAtLeast(1) else screenHeightPx
                root.layout(0, 0, w, h)
                root.draw(Canvas())
            }
    }

    private fun collectRootsForTest(view: View): List<RootForTest> {
        val result = mutableListOf<RootForTest>()
        if (view is RootForTest) result += view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                result += collectRootsForTest(view.getChildAt(i))
            }
        }
        return result
    }

    /** 返回当前全部可见窗口的语义树根（顶层窗口排在前面）。 */
    private fun allRootsForTest(): List<RootForTest> {
        val fromWindows = windowRoots().asReversed().flatMap { collectRootsForTest(it) }
        val activityRoot = composeView.getChildAt(0) as? RootForTest
        return if (activityRoot != null && activityRoot !in fromWindows) {
            fromWindows + activityRoot
        } else {
            fromWindows
        }
    }

    private fun SemanticsNode.withDescendants(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.withDescendants() }

    /** 合并语义节点（顶层浮层窗口优先）。 */
    fun allNodes(): List<SemanticsNode> =
        allRootsForTest().flatMap { it.semanticsOwner.rootSemanticsNode.withDescendants() }

    /** 未合并语义节点（顶层浮层窗口优先）。 */
    fun allUnmergedNodes(): List<SemanticsNode> =
        allRootsForTest().flatMap { it.semanticsOwner.unmergedRootSemanticsNode.withDescendants() }

    fun findText(text: String): SemanticsNode? =
        allNodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true ||
                node.config.getOrNull(SemanticsProperties.EditableText)?.text == text
        }

    fun findContentDescription(description: String): SemanticsNode? =
        allNodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                it == description
            } == true
        }

    fun findUnmergedText(text: String): SemanticsNode? =
        allUnmergedNodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
        }

    fun findTag(tag: String): SemanticsNode? =
        allUnmergedNodes().firstOrNull { node ->
            node.config.getOrNull(SemanticsProperties.TestTag) == tag
        }

    /** 向指定测试标签（自身或其后代）或首个可编辑输入框写入文本并推进帧。 */
    fun setInputText(text: String, testTag: String? = null) {
        val node =
            requireNotNull(
                if (testTag == null) {
                    allNodes().firstOrNull { SemanticsActions.SetText in it.config }
                } else {
                    allNodes()
                        .firstOrNull { candidate ->
                            SemanticsActions.SetText in candidate.config &&
                                candidate.config.getOrNull(SemanticsProperties.TestTag) == testTag
                        }
                        ?: findTag(testTag)
                            ?.withDescendants()
                            ?.firstOrNull { SemanticsActions.SetText in it.config }
                }
            ) {
                "未找到可编辑输入框（testTag=$testTag）"
            }
        node.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text))
        settle()
    }

    /** 返回当前最顶层 Popup 窗口在屏幕坐标系中的边界（若无 Popup 则为 null）。 */
    fun topPopupWindowBounds(): IntRect? {
        val popupRoot =
            windowRoots().lastOrNull { it.javaClass.name.contains("Popup") } ?: return null
        val params = popupRoot.layoutParams as? WindowManager.LayoutParams ?: return null
        return IntRect(
            left = params.x,
            top = params.y,
            right = params.x + popupRoot.width,
            bottom = params.y + popupRoot.height,
        )
    }

    fun topPopupWindowY(): Int? = topPopupWindowBounds()?.top

    fun textLayout(text: String): TextLayoutResult {
        val node = requireNotNull(findUnmergedText(text)) { "未找到文字「$text」" }
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    fun clickText(text: String) {
        val node =
            requireNotNull(
                allNodes().firstOrNull { node ->
                    SemanticsActions.OnClick in node.config &&
                        node.config.getOrNull(SemanticsProperties.Text)?.any {
                            it.text == text
                        } == true
                }
            ) {
                "界面上没有可点的「$text」"
            }
        node.config[SemanticsActions.OnClick].action?.invoke()
    }

    /** 聚焦指定标签或占位文案对应的输入框。 */
    fun focusInput(matchingText: String? = null) {
        val node =
            allNodes().first { node ->
                SemanticsActions.SetText in node.config &&
                    (matchingText == null ||
                        node.config.getOrNull(SemanticsProperties.Text)?.any {
                            matchingText in it.text
                        } == true)
            }
        node.config.getOrNull(SemanticsActions.RequestFocus)?.action?.invoke()
        settle()
    }

    /** 当前窗口中可接收触摸的最顶层视图（跳过带 `FLAG_NOT_TOUCHABLE` 的退场窗口）。 */
    private fun topTouchTarget(): View {
        val activityDecor = activity.window.decorView
        val topTouchable =
            windowRoots().lastOrNull { root ->
                root === activityDecor ||
                    (windowFlags(root) and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) == 0
            }
        return if (topTouchable != null && topTouchable !== activityDecor) topTouchable else composeView
    }

    /** 模拟真实系统返回：按 Z 序路由到最顶层可聚焦窗口（跳过 `FLAG_NOT_FOCUSABLE` 退场窗口）。 */
    fun pressBack() {
        val activityDecor = activity.window.decorView
        val topFocusable =
            windowRoots().lastOrNull { root ->
                root === activityDecor ||
                    (windowFlags(root) and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
            }
        if (topFocusable != null && topFocusable !== activityDecor) {
            val topDialog = showingDialogFor(topFocusable)
            if (topDialog != null) {
                topDialog.onBackPressedDispatcher.onBackPressed()
                return
            }
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)
            topFocusable.dispatchKeyEvent(down)
            topFocusable.dispatchKeyEvent(up)
            return
        }
        activity.onBackPressedDispatcher.onBackPressed()
    }

    /** 模拟软键盘显隐，并向 Activity 与所有打开的 Dialog 窗口同步派发 IME Insets。 */
    fun showKeyboard(visible: Boolean, heightPx: Int = 600) {
        val imeHeightPx = if (visible) heightPx else 0
        val keyboard = WindowInsetsCompat.Type.ime()
        val insets =
            WindowInsetsCompat.Builder()
                .setInsets(keyboard, Insets.of(0, 0, 0, imeHeightPx))
                .setVisible(keyboard, visible)
                .build()
        ViewCompat.dispatchApplyWindowInsets(composeView, insets)
        val activityDecor = activity.window.decorView
        windowRoots()
            .filter { it !== activityDecor }
            .forEach { root -> ViewCompat.dispatchApplyWindowInsets(root, insets) }
        settle()
    }

    /** 模拟系统栏与屏幕刘海安全区，向当前页面视图同步派发 WindowInsets。 */
    fun setSystemInsets(
        systemBars: Insets = Insets.NONE,
        displayCutout: Insets = Insets.NONE,
    ) {
        val insets =
            WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), systemBars)
                .setInsets(WindowInsetsCompat.Type.displayCutout(), displayCutout)
                .build()
        ViewCompat.dispatchApplyWindowInsets(composeView, insets)
        settle()
    }

    /** 将当前渲染树绘制到离线位图，供像素级外观断言（如 Apple 按下底色）使用。 */
    fun captureBitmap(): Bitmap = capture(composeView)

    /** 只画最上层的窗口（菜单、弹窗、抽屉），坐标和它里面节点的 `boundsInRoot` 一致。 */
    fun captureTopWindow(): Bitmap = capture(topTouchTarget())

    private fun capture(view: View): Bitmap {
        val width = view.width.coerceAtLeast(1)
        val height = view.height.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    fun activeDialogCount(): Int =
        ShadowDialog.getShownDialogs().count { it.isShowing }

    fun density(): Float = activity.resources.displayMetrics.density

    /** 一根按在最顶层可触摸窗口上的手指，支持自定义步数、停顿与系统触摸取消。 */
    inner class Finger(
        private var x: Float,
        private var y: Float,
        private val target: View = topTouchTarget(),
    ) {
        private val downTime = SystemClock.uptimeMillis()

        init {
            touch(MotionEvent.ACTION_DOWN, advanceMillis = 16)
        }

        fun moveTo(
            toX: Float,
            toY: Float,
            steps: Int = 10,
            stepMillis: Long = 16,
            onStep: () -> Unit = {},
        ) {
            val fromX = x
            val fromY = y
            for (step in 1..steps) {
                x = fromX + (toX - fromX) * step / steps
                y = fromY + (toY - fromY) * step / steps
                touch(MotionEvent.ACTION_MOVE, advanceMillis = stepMillis)
                onStep()
            }
        }

        /** 按真实 `SystemClock.uptimeMillis()` 差值精确停住指定时长，避免帧调度把停顿时间放大一倍。 */
        fun hold(millis: Int) {
            val targetUptime = SystemClock.uptimeMillis() + millis
            while (SystemClock.uptimeMillis() < targetUptime) {
                val remaining = (targetUptime - SystemClock.uptimeMillis()).coerceAtLeast(1L)
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(remaining.coerceAtMost(12L)))
                val event = fingerEvent(downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, listOf(Offset(x, y)))
                target.dispatchTouchEvent(event)
                event.recycle()
                frames(1)
            }
        }

        /** 原地水平微抖（不改变 Y 坐标），验证停住时手抖不会导致组件漂移。 */
        fun jitterX(deltaX: Float, count: Int = 5) {
            val baseX = x
            repeat(count) { index ->
                x = if (index % 2 == 0) baseX + deltaX else baseX
                touch(MotionEvent.ACTION_MOVE, advanceMillis = 16)
            }
            x = baseX
        }

        fun lift(advanceMillis: Long = 16) = touch(MotionEvent.ACTION_UP, advanceMillis = advanceMillis)

        /** 模拟系统来电或边缘手势接管导致的 `ACTION_CANCEL`。 */
        fun cancel() = touch(MotionEvent.ACTION_CANCEL, advanceMillis = 16)

        private fun touch(action: Int, advanceMillis: Long) {
            val event = fingerEvent(downTime, SystemClock.uptimeMillis(), action, listOf(Offset(x, y)))
            target.dispatchTouchEvent(event)
            event.recycle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(advanceMillis))
            frames(1)
        }
    }

    fun press(x: Float, y: Float) = Finger(x, y)

    fun tap(x: Float, y: Float) {
        press(x, y).lift()
        settle()
    }

    companion object {
        const val SCREEN_WIDTH_PX = 800
        const val SCREEN_HEIGHT_PX = 1720
    }
}

internal fun runOverlayCompose(
    screenWidthPx: Int = OverlayTestScreen.SCREEN_WIDTH_PX,
    screenHeightPx: Int = OverlayTestScreen.SCREEN_HEIGHT_PX,
    content: @Composable () -> Unit,
    block: (OverlayTestScreen) -> Unit,
) {
    val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    val activity = controller.get()
    val clock = BroadcastFrameClock()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + clock)
    val recomposer = Recomposer(scope.coroutineContext)
    val composeView = ComposeView(activity)
    composeView.setParentCompositionContext(recomposer)
    composeView.setContent(content)
    activity.setContentView(
        composeView,
        ViewGroup.LayoutParams(screenWidthPx, screenHeightPx),
    )
    scope.launch { recomposer.runRecomposeAndApplyChanges() }
    val screen = OverlayTestScreen(activity, composeView, clock, screenWidthPx, screenHeightPx)
    try {
        screen.settle()
        block(screen)
    } finally {
        recomposer.cancel()
        scope.cancel()
        controller.pause().stop().destroy()
    }
}
