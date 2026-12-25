package me.rerere.awara.ui.component.awara

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import java.io.File
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 返回的先后顺序，系统返回和顶栏按钮各走一遍。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class PageBackTest {
    private val done = mutableListOf<String>()
    private lateinit var pressTopBarBack: () -> Unit
    private var overlay by mutableStateOf(true)
    private var fullscreen by mutableStateOf(true)
    private var selecting by mutableStateOf(true)
    private var searching by mutableStateOf(true)

    private val keyboard =
        object : SoftwareKeyboardController {
            override fun show() = Unit

            override fun hide() {
                done += "收键盘"
            }
        }

    @Composable
    private fun Page() {
        // 站在导航容器的位置：页面自己没有要处理的步骤时才轮到它
        BackHandler { done += "离开" }
        CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
            pressTopBarBack =
                rememberPageBack(
                    leave = { done += "离开" },
                    closeOverlay = step(overlay, "关浮层") { overlay = false },
                    exitFullscreen = step(fullscreen, "退出全屏") { fullscreen = false },
                    exitSelection = step(selecting, "退出多选") { selecting = false },
                    closeSearch = step(searching, "关搜索") { searching = false },
                )
        }
    }

    private fun step(active: Boolean, name: String, action: () -> Unit): (() -> Unit)? =
        if (!active) null
        else {
            {
                done += name
                action()
            }
        }

    private fun assertBackOrder(pressBack: (ComposeTestScreen) -> Unit) =
        runCompose(content = { Page() }) { screen ->
            screen.showKeyboard(true)
            val expected = listOf("收键盘", "关浮层", "退出全屏", "退出多选", "关搜索", "离开")
            expected.forEachIndexed { index, _ ->
                pressBack(screen)
                screen.settle()
                assertEquals("第 ${index + 1} 次返回只做一步", expected.take(index + 1), done)
                if (index == 0) screen.showKeyboard(false)
            }
        }

    @Test
    fun systemBackDoesOneStepAtATime() = assertBackOrder {
        it.activity.onBackPressedDispatcher.onBackPressed()
    }

    @Test fun topBarButtonFollowsTheSameOrder() = assertBackOrder { pressTopBarBack() }

    /** 直接用 `BackHandler` 的页面，露在下面时会抢走当前页的返回 */
    @Test
    fun pagesOnlyInterceptBackThroughHandlePageBack() {
        val direct = Regex("androidx\\.activity\\.compose\\.(Predictive)?BackHandler")
        assertEquals(
            listOf("PageBack.kt"),
            File("src/main/java")
                .walk()
                .filter { it.extension == "kt" && direct.containsMatchIn(it.readText()) }
                .map { it.name }
                .toList(),
        )
    }
}
