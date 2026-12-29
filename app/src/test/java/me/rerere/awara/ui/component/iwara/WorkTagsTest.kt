package me.rerere.awara.ui.component.iwara

import android.content.ClipboardManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.page.video.VideoPageTestBase
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class WorkTagsTest : VideoPageTestBase() {
    private fun onTags(vararg ids: String, check: (OverlayTestScreen) -> Unit) =
        runOverlayCompose(
            content = { Themed { WorkTags(ids.map { Tag(it, "general") }) } }
        ) { screen ->
            screen.settle()
            check(screen)
        }

    private fun OverlayTestScreen.hold(tag: String) {
        requireNotNull(findText(tag)) { "没有「$tag」" }
            .config[SemanticsActions.OnLongClick]
            .action
            ?.invoke()
        settle()
    }

    private fun OverlayTestScreen.choose(text: String) {
        clickText(text)
        settle()
    }

    /** 正显示着「已复制」的那几行的内容 */
    private fun OverlayTestScreen.rowsMarkedCopied() =
        allNodes()
            .filter { it.config.getOrNull(SemanticsProperties.StateDescription) == "已复制到剪贴板" }
            .map { it.config[SemanticsProperties.Text].first().text }

    private fun copied(): String {
        val clipboard = app.getSystemService(ClipboardManager::class.java)
        return requireNotNull(clipboard.primaryClip).getItemAt(0).text.toString()
    }

    @Test
    fun holdingATagShowsItsNamesAndCopiesEachOne() {
        onTags("1_girl") { screen ->
            screen.hold("1个女孩")
            assertNotNull(screen.findText("标签信息"))
            mapOf("译名" to "1个女孩", "英文" to "1 Girl", "原始标签" to "1_girl").forEach { (label, value) ->
                screen.choose(label)
                assertEquals(value, copied())
                assertEquals("告诉用户复制了", listOf(value), screen.rowsMarkedCopied())
            }
            screen.choose("搜索此标签")
            assertEquals("search?tag={tag}" to "1_girl", destination())
        }
    }

    /** 词库里没有的标签没有译名，不把同一个名字写两遍 */
    @Test
    fun aTagWithoutATranslationShowsOneName() {
        onTags("tag_two") { screen ->
            screen.hold("tag two")
            assertNull(screen.findText("译名"))
            assertNotNull(screen.findText("英文"))
            assertNotNull(screen.findText("原始标签"))
        }
    }
}
