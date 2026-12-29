package me.rerere.awara.ui.page.video

import android.content.ClipboardManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.runBlocking
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.layout.VIDEO_COMMENT_TAB
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.VideoPageState
import me.rerere.awara.ui.page.video.layout.VideoPageTabletLayout
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 弹簧到位时最多冲过去多少像素 */
private const val OVERSHOOT = 16f

/** 评论的「更多」菜单，编辑和删除自己的评论。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class VideoCommentEditTest : VideoPageTestBase() {
    private var isWide by mutableStateOf(false)

    private fun onComments(reducedMotion: Boolean = true, check: (OverlayTestScreen) -> Unit) {
        val vm = viewModel()
        vm.settled()
        lateinit var page: VideoPageState
        runOverlayCompose(
            content = {
                Themed(reducedMotion) {
                    page = rememberVideoPageState()
                    if (isWide) VideoPageTabletLayout(vm, page, PlayerState.VideoSize.UNKNOWN) {}
                    else VideoPagePhoneLayout(vm, page, PlayerState.VideoSize.UNKNOWN) {}
                }
            }
        ) { screen ->
            screen.settle()
            runBlocking { page.pager.scrollToPage(VIDEO_COMMENT_TAB) }
            screen.settle()
            check(screen)
        }
    }

    /** 打开从上往下第 [index] 条评论的「更多」 */
    private fun OverlayTestScreen.openMenu(index: Int) {
        allNodes()
            .filter {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("评论操作") == true
            }
            .sortedBy { it.boundsInRoot.top }[index]
            .config[SemanticsActions.OnClick]
            .action
            ?.invoke()
        settle()
    }

    private fun OverlayTestScreen.choose(text: String) {
        clickText(text)
        settle()
    }

    @Test
    fun othersCommentsCanOnlyBeCopied() {
        comments = listOf(comment("c1", "别人的"), comment("c2", "我的", author = "me"))
        logIn()
        onComments { screen ->
            screen.openMenu(1)
            assertNull(screen.findText("编辑评论"))
            assertNull(screen.findText("删除评论"))
            screen.choose("复制")
            val clipboard = app.getSystemService(ClipboardManager::class.java)
            assertEquals("别人的", clipboard.primaryClip?.getItemAt(0)?.text)
            assertNotNull(screen.findText("已复制评论"))
        }
    }

    @Test
    fun deletingAsksFirstAndSaysWhyWhenItFails() {
        comments = listOf(comment("c1", "别人的"), comment("c2", "我的", author = "me"))
        logIn()
        onComments { screen ->
            screen.openMenu(0)
            screen.choose("删除评论")
            assertNotNull(screen.findText("删除这条评论？"))
            failing += "deleteComment"
            screen.choose("删除")
            assertNotNull("原因写在弹窗里", screen.findText("断网"))
            assertNotNull("评论还在", screen.findText("我的"))
            assertEquals(listOf(HapticFeedbackType.Reject), haptics.vibrations)

            failing.clear()
            screen.choose("删除")
            assertNull(screen.findText("删除这条评论？"))
            assertNull(screen.findText("我的"))
            assertNotNull(screen.findText("已删除评论"))
            assertNotNull(screen.findText("1 条评论"))
        }
    }

    /** 删掉以后，下面的从原来的位置滑上来补位 */
    @Test
    fun othersCloseTheGapAfterDeleting() {
        comments =
            listOf(comment("c1", "更早的"), comment("c2", "别人的"), comment("c3", "我的", author = "me"))
        logIn()
        onComments(reducedMotion = false) { screen ->
            fun top(text: String) = requireNotNull(screen.findText(text)).boundsInRoot.top
            val before = top("别人的")
            val target = top("我的")
            screen.openMenu(0)
            screen.choose("删除评论")
            screen.clickText("删除")
            val path = List(40) { screen.frames(1).let { top("别人的") } }
            assertTrue("$before → $path", path.all { it in target - OVERSHOOT..before + 1f })
            assertTrue("$path", path.any { it > target + OVERSHOOT && it < before - OVERSHOOT })
            assertEquals(target, path.last(), OVERSHOOT)
        }
    }

    /** 手机转成横屏会换成宽屏布局，改到一半的字不能丢 */
    @Test
    fun rotatingWhileEditingKeepsWhatWasWritten() {
        comments = listOf(comment("c1", "我的", author = "me"))
        logIn()
        onComments { screen ->
            screen.openMenu(0)
            screen.choose("编辑评论")
            val field = requireNotNull(screen.findFocusedInput())
            field.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("改到一半"))
            isWide = true
            screen.settle()
            assertNotNull(screen.findText("改到一半"))
            screen.choose("保存")
            assertNull("弹窗关了", screen.findText("保存"))
            assertNotNull(screen.findText("改到一半"))
        }
    }

    /** 自己视频下面自己的评论标的是「作者」，也要能改 */
    @Test
    fun authorsCanEditTheirOwnComments() {
        val me = requireNotNull(onlineVideo().user).id
        comments = listOf(comment("c1", "我的", author = me))
        logIn(id = me)
        onComments { screen ->
            assertNotNull(screen.findText("作者"))
            screen.openMenu(0)
            screen.choose("编辑评论")
            val field = requireNotNull(screen.findFocusedInput()) { "打开就该能写" }
            assertEquals("我的", field.config[SemanticsProperties.EditableText].text)
            assertEquals("光标在末尾", TextRange(2), field.config[SemanticsProperties.TextSelectionRange])
            field.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("改过的"))
            screen.settle()
            screen.choose("保存")
            assertNotNull(screen.findText("改过的"))
            assertNull("弹窗关了", screen.findText("保存"))
            assertEquals(1, calls.count { it == "updateComment" })
            assertEquals("不重新加载", 1, calls.count { it == "getVideoComments" })
        }
    }
}
