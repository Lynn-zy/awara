package me.rerere.awara.ui.page.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import java.io.IOException
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.component.awara.AwaraFoldableTextTest
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.layout.VIDEO_COMMENT_TAB
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.VideoPageState
import me.rerere.awara.ui.page.video.layout.VideoPageTabletLayout
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 屏幕高 860dp，单位是像素 */
private const val SCREEN_HEIGHT = 1720f

/** [ComposeTestScreen.showKeyboard] 弹出的键盘有多高，像素 */
private const val KEYBOARD_HEIGHT = 600f

/** 视频详情页的「评论」：看、发，以及和键盘怎么配合。编辑和删除见 [VideoCommentEditTest]。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class VideoCommentPageTest : VideoPageTestBase() {
    private lateinit var page: VideoPageState
    private var size by mutableStateOf(PlayerState.VideoSize.UNKNOWN)

    @Composable
    private fun Page(vm: VideoVM, reducedMotion: Boolean) = Themed(reducedMotion) {
        page = rememberVideoPageState()
        VideoPagePhoneLayout(vm, page, size) {}
    }

    /** 打开视频，翻到「评论」 */
    private fun onComments(reducedMotion: Boolean = true, check: (ComposeTestScreen) -> Unit) {
        val vm = viewModel()
        vm.settled()
        runCompose(content = { Page(vm, reducedMotion) }) { screen ->
            screen.settle()
            runBlocking { page.pager.scrollToPage(VIDEO_COMMENT_TAB) }
            screen.settle()
            check(screen)
        }
    }

    private fun ComposeTestScreen.field(): SemanticsNode =
        accessibilityFocusNodes().first { SemanticsProperties.EditableText in it.config }

    private fun ComposeTestScreen.isTyping(): Boolean =
        field().config.getOrNull(SemanticsProperties.Focused) == true

    private fun ComposeTestScreen.startTyping() {
        val field = field().boundsInRoot
        tap(field.center.x, field.center.y)
    }

    private fun ComposeTestScreen.write(text: String) {
        field().config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text))
        settle()
    }

    private fun ComposeTestScreen.send() {
        clickContentDescription("发送评论")
        settle()
    }

    private fun ComposeTestScreen.canSend() =
        SemanticsProperties.Disabled !in requireNotNull(findContentDescription("发送评论")).config

    /** 屏幕上看得见的。被裁掉的也在节点里，坐标是零 */
    private fun ComposeTestScreen.all(description: String) =
        accessibilityFocusNodes().filter {
            !it.boundsInRoot.isEmpty &&
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
        }

    /** 从上往下第 [index] 个 */
    private fun ComposeTestScreen.tapNth(description: String, index: Int) {
        val bounds = all(description).sortedBy { it.boundsInRoot.top }[index].boundsInRoot
        tap(bounds.center.x, bounds.center.y)
    }

    private fun ComposeTestScreen.bounds(text: String) =
        requireNotNull(findText(text)) { "没有「$text」" }.boundsInRoot

    private fun seed(count: Int) {
        comments = List(count) { comment("c${it + 1}", "评论 c${it + 1}", author = "c${it + 1}") }
    }

    // ---- 看 ----

    @Test
    fun theCountComesFromTheCommentsNotTheVideoInfo() {
        seed(5)
        video = { onlineVideo().copy(numComments = 9) }
        logIn()
        onComments { screen ->
            assertNotNull("标签上", screen.findText("评论 5"))
            assertNotNull("列表上面", screen.findText("5 条评论"))
            screen.write("再来一条")
            screen.send()
            assertNotNull(screen.findText("评论 6"))
        }

        failing += "getVideoComments"
        onComments { screen ->
            assertNotNull("没加载出来时先用视频信息里的", screen.findText("评论 9"))
            assertNotNull(screen.findText("加载失败"))
            failing.clear()
            screen.clickText("重试")
            screen.settle()
            assertNotNull(screen.findText("评论 c5"))
        }
    }

    @Test
    fun repliesOpenAndCloseInPlace() {
        seed(2)
        replies["c2"] = listOf(comment("r1", "第一条回复"), comment("r2", "第二条回复"))
        onComments { screen ->
            val next = screen.bounds("评论 c1").top
            screen.clickContentDescription("展开 2 条回复")
            screen.settle()
            assertTrue(screen.bounds("第一条回复").top < screen.bounds("第二条回复").top)
            assertTrue("下面的让开", screen.bounds("评论 c1").top > screen.bounds("第二条回复").bottom)

            screen.clickContentDescription("收起回复")
            screen.settle()
            assertNull(screen.findText("第一条回复"))
            assertEquals(next, screen.bounds("评论 c1").top, 1f)
        }
    }

    /** 展开途中，下面那条要一直贴着，不能慢半拍才跟上 */
    @Test
    fun theNextCommentKeepsUpWhileRepliesOpen() {
        seed(2)
        replies["c2"] = listOf(comment("r1", "第一条回复"), comment("r2", "第二条回复"))
        onComments(reducedMotion = false) { screen ->
            fun lag() =
                screen.bounds("评论 c1").top - page.comments.rows.layoutInfo.visibleItemsInfo[1].offset
            val still = lag()
            val before = screen.bounds("评论 c1").top
            screen.clickContentDescription("展开 2 条回复")
            repeat(40) {
                screen.frames(1)
                assertEquals("第 $it 帧", still, lag(), 1f)
            }
            assertTrue(screen.bounds("评论 c1").top > before)
        }
    }

    /** 工具行跟着列表滚走，翻页以后回到开头 */
    @Test
    fun turningThePageStartsFromTheTop() {
        seed(40)
        onComments { screen ->
            val top = screen.bounds("40 条评论").top
            screen.dragVertically(1300f, 700f)
            assertFalse(page.comments.isAtStart)
            assertTrue("滚走了", screen.findText("40 条评论").let { it == null || it.boundsInRoot.top < top })

            screen.clickContentDescription("下一页")
            screen.settle()
            assertNotNull(screen.findText("评论 c8"))
            assertNull(screen.findText("评论 c40"))
            assertEquals(top, screen.bounds("40 条评论").top, 1f)
        }
    }

    @Test
    fun anEmptyListSaysSo() = onComments { screen ->
        assertNotNull(screen.findText("还没有评论，来说点什么"))
        assertNotNull(screen.findText("0 条评论"))
    }

    // ---- 发 ----

    @Test
    fun aNewCommentShowsUpOnTopAndTheKeyboardStays() {
        seed(40)
        logIn()
        onComments { screen ->
            screen.startTyping()
            assertFalse("空的不能发", screen.canSend())
            screen.write("很棒")
            screen.send()
            assertNotNull(screen.findText("很棒"))
            assertTrue(screen.bounds("很棒").top < screen.bounds("评论 c40").top)
            assertTrue(page.comments.isAtStart)
            assertNotNull("网站没给作者，用自己的", screen.findText("在线作者名"))
            assertEquals(listOf(HapticFeedbackType.Confirm), haptics.vibrations)
            assertTrue("还能接着写", screen.isTyping())
            assertEquals("", screen.inputText())
        }
    }

    /** 新评论出现时，下面的滑着让开，不是一下跳下去 */
    @Test
    fun othersSlideAsideForANewComment() {
        seed(5)
        logIn()
        onComments(reducedMotion = false) { screen ->
            val before = screen.bounds("评论 c5").top
            screen.write("很棒")
            screen.clickContentDescription("发送评论")
            screen.frames(6)
            val halfway = screen.bounds("评论 c5").top
            screen.settle()
            val after = screen.bounds("评论 c5").top
            assertTrue("$before → $halfway → $after", halfway in before..after)
            assertTrue("$before → $after", before < after)
        }
    }

    @Test
    fun aFailedPostSaysWhyAndKeepsTheText() {
        seed(1)
        logIn()
        failing += "postVideoComment"
        onComments { screen ->
            screen.startTyping()
            screen.showKeyboard(true)
            screen.write("很棒")
            screen.send()
            assertEquals("很棒", screen.inputText())
            val gap = screen.field().boundsInRoot.top - screen.bounds("评论失败: 断网").bottom
            assertTrue("紧挨在输入栏上面，隔着 $gap", gap in 0f..80f)
            assertEquals(listOf(HapticFeedbackType.Reject), haptics.vibrations)
        }
    }

    /** 用返回键收起键盘后光标还在输入框里，这时页码条露出来了，提示条要让开它 */
    @Test
    fun noticesStayAboveThePageBarOnceTheKeyboardIsGone() {
        seed(40)
        logIn()
        failing += "postVideoComment"
        onComments { screen ->
            screen.startTyping()
            screen.showKeyboard(true)
            screen.write("很棒")
            screen.showKeyboard(false)
            screen.send()
            val bar = requireNotNull(screen.findContentDescription("下一页")).boundsInRoot
            assertTrue(screen.bounds("评论失败: 断网").bottom <= bar.top)
        }
    }

    /** 回复别人的回复：开头填好 @对方，看得见，也能删；发到同一组里 */
    @Test
    fun answeringAReplySaysWhom() {
        seed(1)
        replies["c1"] = listOf(comment("r1", "第一条回复", author = "a"))
        logIn()
        onComments { screen ->
            screen.clickContentDescription("展开 1 条回复")
            screen.settle()
            screen.tapNth("回复", 1)
            assertEquals("@名字a ", screen.inputText())
            assertTrue(screen.isTyping())
            assertFalse("只有 @ 不能发", screen.canSend())
            assertNotNull(screen.findText("回复 名字a"))

            screen.write("@名字a 哪个版本？")
            screen.send()
            assertEquals("@名字a 哪个版本？", replies.getValue("c1").last().body)
            assertNotNull(screen.findText("@名字a 哪个版本？"))
            assertNull("发完就不再是回复了", screen.findText("回复 名字a"))
        }
    }

    private fun ComposeTestScreen.tapBody(text: String) {
        val bounds = requireNotNull(findUnmergedText(text)) { "没有「$text」" }.boundsInRoot
        tap(bounds.left + 20f, bounds.center.y)
    }

    /** 不用瞄准「回复」两个字，点评论的文字就能回复 */
    @Test
    fun tappingACommentAnswersIt() {
        seed(2)
        replies["c2"] = listOf(comment("r1", "第一条回复", author = "a"))
        logIn()
        onComments { screen ->
            screen.tapBody("评论 c1")
            assertEquals("回复 名字c1", screen.replyBanner())
            assertTrue(screen.isTyping())

            screen.clickContentDescription("展开 1 条回复")
            screen.settle()
            screen.tapBody("第一条回复")
            assertEquals("回复 名字a", screen.replyBanner())
            assertEquals("@名字a ", screen.inputText())
        }
    }

    /** 键盘开着时点列表是想收起它，不能顺手把回复对象换了 */
    @Test
    fun tappingACommentWhileTypingOnlyClosesTheKeyboard() {
        seed(2)
        logIn()
        onComments { screen ->
            screen.tapBody("评论 c2")
            screen.showKeyboard(true)
            screen.write("写到一半")
            screen.tapBody("评论 c1")
            assertFalse(screen.isTyping())
            assertEquals("回复 名字c2", screen.replyBanner())
            assertEquals("写到一半", screen.inputText())
        }
    }

    /** 没登录时随手一点不该跳走，想回复可以点「回复」 */
    @Test
    fun tappingACommentAsAGuestDoesNothing() {
        seed(1)
        onComments { screen ->
            screen.tapBody("评论 c1")
            assertEquals("home", destination().first)
            assertNull(screen.replyBanner())
        }
    }

    @Test
    @Config(shadows = [AwaraFoldableTextTest.NoOpMagnifierDismissShadow::class])
    fun linksAndSelectingTextAreNotAnswers() {
        comments = listOf(comment("c1", "https://example.com/a"), comment("c2", "可以选的字"))
        logIn()
        onComments { screen ->
            // 网址显示成图标加网站名
            val shown =
                screen.accessibilityFocusNodes()
                    .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                    .first { "example" in it.text }
            screen.tapBody(shown.text)
            assertNull("点网址", screen.replyBanner())

            val text = requireNotNull(screen.findUnmergedText("可以选的字")).boundsInRoot
            screen.press(text.left + 20f, text.center.y).run {
                hold(800)
                lift()
            }
            screen.settle()
            assertNull("长按选字", screen.replyBanner())
            screen.tapBody("可以选的字")
            assertNull("再点一下是取消选字", screen.replyBanner())
            // 隔开一会儿，免得两下被当成双击
            screen.waitFor(1000)
            screen.tapBody("可以选的字")
            assertEquals("回复 名字someone", screen.replyBanner())
        }
    }

    @Test
    fun answeringACommentDirectlyNeedsNoMention() {
        seed(1)
        logIn()
        onComments { screen ->
            screen.tapNth("回复", 0)
            assertEquals("", screen.inputText())
            screen.write("同意")
            screen.clickContentDescription("取消回复")
            screen.settle()
            assertEquals("取消回复，写的字还在", "同意", screen.inputText())
        }
    }

    @Test
    fun guestsAreSentToLogin() {
        seed(1)
        onComments { screen ->
            screen.clickText("登录后发表评论")
            assertEquals("login", destination().first)
            router.popBackStack()
            screen.settle()
            screen.tapNth("回复", 0)
            assertEquals("login", destination().first)
        }
    }

    /** 站上的视频信息没拿到时不能写，要说明为什么 */
    @Test
    fun withoutTheVideoInfoCommentsAreReadOnly() {
        seed(1)
        downloaded()
        video = { throw IOException("断网") }
        logIn()
        onComments { screen ->
            assertNotNull("还能看", screen.findText("评论 c1"))
            assertNotNull(screen.findText("视频信息没加载出来，暂时不能评论"))
            assertTrue(screen.all("回复").isEmpty())
        }
    }

    /** 写到一半切到简介再回来，应用被系统回收后回来，字都还在 */
    @Test
    fun theTextIsStillThereAfterLeaving() {
        seed(1)
        logIn()
        onComments { screen ->
            screen.startTyping()
            screen.write("写到一半")
            runBlocking { page.pager.scrollToPage(0) }
            screen.settle()
            runBlocking { page.pager.scrollToPage(VIDEO_COMMENT_TAB) }
            screen.settle()
            assertEquals("写到一半", screen.inputText())
            assertFalse("离开时键盘收了，回来不能自己弹", screen.isTyping())
        }
    }

    // ---- 键盘 ----

    @Test
    fun tappingBlankSpaceOrScrollingStopsTyping() {
        seed(40)
        logIn()
        onComments { screen ->
            screen.startTyping()
            assertTrue(screen.isTyping())
            val row = screen.bounds("40 条评论")
            screen.tap(row.left / 2, row.center.y)
            assertFalse("点空白处", screen.isTyping())

            screen.startTyping()
            screen.press(400f, 1200f).run {
                moveTo(400f, 1100f)
                lift()
            }
            screen.settle()
            assertFalse("手指滚动列表", screen.isTyping())
        }
    }

    /** 键盘弹起来会盖住正在回复的那条，要把它顶到输入栏上面；本来就看得见的不动 */
    @Test
    fun theCommentBeingAnsweredStaysAboveTheInputBar() {
        seed(10)
        logIn()
        onComments { screen ->
            val visible = screen.all("回复").map { it.boundsInRoot }.filter { it.bottom < 1450f }
            val lowest = visible.maxBy { it.top }
            screen.tap(lowest.center.x, lowest.center.y)
            screen.showKeyboard(true)
            val composer = screen.field().boundsInRoot
            assertTrue("输入栏贴着键盘", composer.bottom in 1000f..SCREEN_HEIGHT - KEYBOARD_HEIGHT)
            val name = requireNotNull(screen.replyBanner())
            val row = screen.bounds("评论 ${name.removePrefix("回复 名字")}")
            assertTrue("$row 被 $composer 盖住了", row.bottom < composer.top)
            assertFalse(page.comments.isAtStart)
        }

        onComments { screen ->
            screen.tapNth("回复", 0)
            assertEquals("回复 名字c10", screen.replyBanner())
            screen.showKeyboard(true)
            assertTrue("第一条本来就看得见", page.comments.isAtStart)
        }
    }

    /** 页码条在输入栏上方。键盘弹起来时留在原地被盖住，不跟上去挡评论 */
    @Test
    fun thePageBarStaysPutWhenTheKeyboardOpens() {
        seed(40)
        logIn()
        onComments { screen ->
            fun bar() = requireNotNull(screen.findContentDescription("下一页")).boundsInRoot
            val before = bar()
            val gap = screen.field().boundsInRoot.top - before.bottom
            assertTrue("隔着 $gap", gap in 24f..60f)
            screen.startTyping()
            screen.showKeyboard(true)
            assertEquals(before, bar())
        }
    }

    /** 刚发的回复在屏幕下面时，要滚到看得见 */
    @Test
    fun aPostedReplyIsBroughtIntoView() {
        seed(10)
        replies["c10"] = List(20) { comment("r$it", "回复 r$it") }
        logIn()
        onComments { screen ->
            screen.tapNth("回复", 0)
            assertEquals("回复 名字c10", screen.replyBanner())
            screen.write("排在最后")
            screen.send()
            screen.settle()
            val row = screen.bounds("排在最后")
            assertTrue("$row", row.bottom < screen.field().boundsInRoot.top && row.top > 0f)
        }
    }

    /** 旧回复比新回复晚到，会插在它上面，这时也不能把它推到看不见的地方 */
    @Test
    fun aPostedReplyStaysInViewWhenOlderOnesArriveLate() {
        seed(10)
        replies["c10"] = List(20) { comment("r$it", "回复 r$it") }
        logIn()
        onComments(reducedMotion = false) { screen ->
            screen.tapNth("回复", 0)
            screen.showKeyboard(true)
            screen.write("排在最后")
            held += "getVideoComments"
            screen.send()
            screen.settle()
            val all = replies.getValue("c10")
            answer("getVideoComments", Pager(all.size, 32, 0, all))
            screen.settle()
            assertNotNull(screen.findText("回复 r19"))
            val row = screen.bounds("排在最后")
            assertTrue("$row", row.bottom < screen.field().boundsInRoot.top && row.top > 0f)
        }
    }

    /** 宽屏上评论在右边，收起左边的播放器也让不出地方 */
    @Test
    fun typingOnAWideScreenLeavesThePlayerAlone() {
        size = PlayerState.VideoSize(1080, 1920)
        seed(3)
        logIn()
        val vm = viewModel()
        vm.settled()
        val content =
            @Composable {
                Themed {
                    page = rememberVideoPageState()
                    VideoPageTabletLayout(vm, page, size) {}
                }
            }
        runCompose(content) { screen ->
            screen.startTyping()
            assertTrue(screen.isTyping())
            assertEquals(0f, page.collapse.collapsed)
        }
    }

    /** 竖屏视频的播放器很高，写评论时先收起来，给评论让地方 */
    @Test
    fun typingCollapsesATallPlayer() {
        size = PlayerState.VideoSize(1080, 1920)
        seed(3)
        logIn()
        onComments { screen ->
            assertEquals(0f, page.collapse.collapsed)
            screen.startTyping()
            assertEquals(1f, page.collapse.collapsed)
            assertNotNull("开头还在", screen.findText("3 条评论"))
        }
    }

    private fun ComposeTestScreen.replyBanner(): String? =
        accessibilityFocusNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }
            .firstOrNull { it.startsWith("回复 名字") }
}
