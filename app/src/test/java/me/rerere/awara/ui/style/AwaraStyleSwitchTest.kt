package me.rerere.awara.ui.style

import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.rerere.awara.ui.component.awara.AwaraBottomBar
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.page.lab.StyleLabPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 切换界面风格后，页面持有的状态和导航栈都要原样保留。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w400dp-h860dp-xhdpi")
class AwaraStyleSwitchTest {
    private var style by mutableStateOf(AwaraStyle.Material3)
    private var renderedStyle: AwaraStyle? = null
    private lateinit var navController: NavHostController
    private var topListState: LazyListState? = null

    @Test
    fun switchingStyleKeepsPageStateAndBackStack() =
        runCompose(content = { LabNavHost() }) { screen ->
            navController.navigate("lab/2")
            screen.settle()
            screen.clickText("库")
            screen.typeText("不要丢")
            screen.settle()
            val listState = requireNotNull(topListState)
            val entryBefore = requireNotNull(navController.currentBackStackEntry)

            for (next in listOf(AwaraStyle.Apple, AwaraStyle.Material3)) {
                listState.requestScrollToItem(index = 20, scrollOffset = 30)
                screen.settle()
                val scrollBefore =
                    listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                assertEquals(20 to 30, scrollBefore)

                style = next
                screen.settle()

                assertEquals("风格没有真的切换", next, renderedStyle)
                assertSame("列表状态被重建", listState, topListState)
                assertEquals(
                    "滚动位置变了",
                    scrollBefore,
                    listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset,
                )
                assertSame("导航栈顶层被重建", entryBefore, navController.currentBackStackEntry)
                assertNotNull(screen.findText("风格框架 · 第 2 层"))

                listState.requestScrollToItem(0)
                screen.settle()
                assertEquals("输入内容丢了", "不要丢", screen.inputText())
                assertNotNull("选中的标签丢了", screen.findText("当前标签：库"))
            }

            navController.popBackStack()
            screen.settle()
            assertNotNull("返回后不是上一层", screen.findText("风格框架 · 第 1 层"))
            assertNull(screen.findText("风格框架 · 第 2 层"))
        }

    /** 页面内容里自己记住的状态，不放到页面外面也不能丢。 */
    @Test
    fun switchingStyleKeepsStateRememberedInsidePageContent() {
        val remembered = mutableSetOf<Any>()
        runCompose(
            content = {
                AwaraStyleProvider(style = style, darkTheme = false, reducedMotion = false) {
                    renderedStyle = Awara.style
                    AwaraPage(
                        topBar = { AwaraTopBar("标题") },
                        bottomBar = { AwaraBottomBar(emptyList(), 0, {}) },
                    ) {
                        remembered += remember { Any() }
                    }
                }
            }
        ) { screen ->
            style = AwaraStyle.Apple
            screen.settle()
            assertEquals(AwaraStyle.Apple, renderedStyle)
            assertEquals("页面内容被重建了", 1, remembered.size)
        }
    }

    @Test
    fun choosingStyleInLabReportsSelection() =
        runCompose(content = { LabNavHost() }) { screen ->
            screen.clickText("Apple")
            screen.settle()
            assertEquals(AwaraStyle.Apple, renderedStyle)

            screen.clickText("Material3")
            screen.settle()
            assertEquals(AwaraStyle.Material3, renderedStyle)
        }

    @Test
    fun systemRemoveAnimationsIsReadAndObserved() {
        var removed: Boolean? = null
        runCompose(content = { removed = rememberSystemAnimationsRemoved() }) { screen ->
            assertEquals(false, removed)

            val resolver = screen.activity.contentResolver
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            resolver.notifyChange(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                null,
            )
            screen.settle()
            assertEquals(true, removed)
        }
    }

    @Composable
    private fun LabNavHost() {
        MaterialTheme {
            AwaraStyleProvider(style = style, darkTheme = false, reducedMotion = false) {
                renderedStyle = Awara.style
                navController = rememberNavController()
                NavHost(navController, startDestination = "lab/{depth}") {
                    composable(
                        "lab/{depth}",
                        arguments =
                            listOf(
                                navArgument("depth") {
                                    type = NavType.IntType
                                    defaultValue = 1
                                }
                            ),
                    ) { entry ->
                        val listState = rememberLazyListState()
                        topListState = listState
                        StyleLabPage(
                            style = style,
                            onStyleChange = { style = it },
                            depth = requireNotNull(entry.arguments).getInt("depth"),
                            onPush = {},
                            onBack = {},
                            listState = listState,
                        )
                    }
                }
            }
        }
    }

    private class Screen(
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

        private fun nodes(): List<SemanticsNode> {
            val root = composeView.getChildAt(0) as RootForTest
            fun walk(node: SemanticsNode): List<SemanticsNode> =
                listOf(node) + node.children.flatMap(::walk)
            return walk(root.semanticsOwner.rootSemanticsNode)
        }

        fun findText(text: String): SemanticsNode? =
            nodes().firstOrNull { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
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

        private fun inputNode() = nodes().first { SemanticsActions.SetText in it.config }

        fun typeText(text: String) {
            inputNode().config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text))
        }

        fun inputText(): String? =
            inputNode().config.getOrNull(SemanticsProperties.EditableText)?.text
    }

    private fun runCompose(content: @Composable () -> Unit, block: (Screen) -> Unit) {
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
        val screen = Screen(activity, composeView, clock)
        try {
            screen.settle()
            block(screen)
        } finally {
            recomposer.cancel()
            scope.cancel()
            controller.pause().stop().destroy()
        }
    }
}
