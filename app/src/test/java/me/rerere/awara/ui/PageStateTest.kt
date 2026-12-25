package me.rerere.awara.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.style.saveCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 页面容器对页面状态、ViewModel 和生命周期的管理。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class PageStateTest {
    class PageModel : ViewModel() {
        var isCleared = false

        override fun onCleared() {
            isCleared = true
        }
    }

    private lateinit var navController: NavHostController
    private val models = mutableMapOf<String, PageModel>()
    private val lifecycles = mutableMapOf<String, LifecycleOwner>()

    @Composable
    private fun CounterPage(name: String) {
        var count by rememberSaveable { mutableIntStateOf(0) }
        models[name] = viewModel()
        lifecycles[name] = LocalLifecycleOwner.current
        Box(
            Modifier.fillMaxSize().background(Color.White).clickable { count++ },
        ) {
            Text("$name 点了 $count 次")
        }
    }

    @Composable
    private fun Pages(registry: SaveableStateRegistry) {
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
            MaterialTheme {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                    navController = rememberNavController()
                    PageNavHost(navController, startRoute = "home", Modifier.fillMaxSize()) {
                        page("home") { CounterPage("首页") }
                        page(
                            "video/{id}",
                            listOf(navArgument("id") { type = NavType.StringType }),
                        ) { entry ->
                            CounterPage("视频 ${entry.arguments?.getString("id")}")
                        }
                    }
                }
            }
        }
    }

    private fun onPages(
        saved: Map<String, List<Any?>>? = null,
        block: (ComposeTestScreen, SaveableStateRegistry) -> Unit,
    ) {
        val registry = SaveableStateRegistry(saved) { true }
        runCompose(content = { Pages(registry) }) { screen -> block(screen, registry) }
    }

    private fun state(page: String) = lifecycles.getValue(page).lifecycle.currentState

    @Test
    fun aCoveredPageKeepsItsStateAndAClosedOneIsDestroyed() = onPages { screen, _ ->
        screen.tap(400f, 860f)
        val home = models.getValue("首页")
        assertEquals(Lifecycle.State.RESUMED, state("首页"))

        navController.navigate("video/A")
        screen.settle()
        assertNull("被盖住的页面不显示", screen.findText("首页 点了 1 次"))
        assertEquals(Lifecycle.State.RESUMED, state("视频 A"))
        assertEquals(Lifecycle.State.CREATED, state("首页"))
        val video = models.getValue("视频 A")
        val videoLifecycle = lifecycles.getValue("视频 A").lifecycle

        navController.popBackStack()
        screen.settle()
        assertNotNull("回来时还是原来的状态", screen.findText("首页 点了 1 次"))
        assertSame(home, models.getValue("首页"))
        assertEquals(Lifecycle.State.RESUMED, state("首页"))
        assertEquals("关掉的页面要销毁", Lifecycle.State.DESTROYED, videoLifecycle.currentState)
        assertEquals(true, video.isCleared)
        assertEquals(false, home.isCleared)
    }

    /** 取消时系统会先把进度收回到 0，再通知取消 */
    @Test
    fun cancellingTheGestureGivesControlBackToThePage() = onPages { screen, _ ->
        val gesture = DirectNavigationEventInput()
        screen.activity.navigationEventDispatcher.addInput(gesture)
        navController.navigate("video/A")
        screen.settle()

        gesture.backStarted(NavigationEvent())
        for (progress in listOf(0.1f, 0.3f)) {
            gesture.backProgressed(NavigationEvent(progress = progress))
            screen.frames(1)
        }
        assertEquals("拖动时露出上一页", Lifecycle.State.STARTED, state("首页"))
        for (progress in listOf(0.1f, 0f)) {
            gesture.backProgressed(NavigationEvent(progress = progress))
            screen.frames(1)
        }
        gesture.backCancelled()
        screen.settle()
        assertEquals("当前页恢复操作", Lifecycle.State.RESUMED, state("视频 A"))
        assertEquals("上一页重新收起来", Lifecycle.State.CREATED, state("首页"))
    }

    @Test
    fun theSamePageWithAnotherArgumentIsANewPage() = onPages { screen, _ ->
        navController.navigate("video/A")
        screen.settle()
        screen.tap(400f, 860f)
        navController.navigate("video/B")
        screen.settle()
        assertNotNull(screen.findText("视频 B 点了 0 次"))
        navController.popBackStack()
        screen.settle()
        assertNotNull(screen.findText("视频 A 点了 1 次"))
    }

    @Test
    fun pagesComeBackAfterTheAppWasReclaimed() {
        lateinit var saved: Map<String, List<Any?>>
        onPages { screen, registry ->
            screen.tap(400f, 860f)
            navController.navigate("video/A")
            screen.settle()
            repeat(2) { screen.tap(400f, 860f) }
            screen.settle()
            saved = registry.saveCopy()
        }
        lifecycles.clear()
        onPages(saved) { screen, _ ->
            assertEquals("还停在离开时的页面", Lifecycle.State.RESUMED, state("视频 A"))
            assertNull("下面那一页不用显示", lifecycles["首页"])
            assertNotNull("页面里的状态也要回来", screen.findText("视频 A 点了 2 次"))
            navController.popBackStack()
            screen.settle()
            assertEquals("能返回到它下面那一页", Lifecycle.State.RESUMED, state("首页"))
            assertNotNull("下面那一页的状态也要回来", screen.findText("首页 点了 1 次"))
        }
    }

    @Test
    fun reopeningTheSameRouteWithSingleTopDoesNotStackUp() = onPages { screen, _ ->
        navController.navigate("video/A")
        screen.settle()
        screen.tap(400f, 860f)
        navController.navigate("video/A") { launchSingleTop = true }
        screen.settle()
        assertNotNull(screen.findText("视频 A 点了 1 次"))
        navController.popBackStack()
        screen.settle()
        assertNotNull(screen.findText("首页 点了 0 次"))
    }
}
