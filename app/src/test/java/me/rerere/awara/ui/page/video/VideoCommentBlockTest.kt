package me.rerere.awara.ui.page.video

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import kotlinx.coroutines.runBlocking
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.iwara.comment.CommentDraft
import me.rerere.awara.ui.component.iwara.comment.ReplyTarget
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.layout.VIDEO_COMMENT_TAB
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.VideoPageState
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 从评论里拉黑一个人，以后他的评论收成一行，或者完全不显示。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class VideoCommentBlockTest : VideoPageTestBase() {
    @Before
    fun seed() {
        comments = listOf(comment("c1", "甲说的", author = "a"), comment("c2", "乙说的", author = "b"))
        replies["c2"] = listOf(comment("r1", "甲的回复", author = "a"), comment("r2", "丙的回复", author = "c"))
    }

    private fun onComments(vm: VideoVM = viewModel(), check: (OverlayTestScreen) -> Unit) {
        vm.settled()
        lateinit var page: VideoPageState
        runOverlayCompose(
            content = {
                Themed {
                    page = rememberVideoPageState()
                    VideoPagePhoneLayout(vm, page, PlayerState.VideoSize.UNKNOWN) {}
                }
            }
        ) { screen ->
            screen.settle()
            runBlocking { page.pager.scrollToPage(VIDEO_COMMENT_TAB) }
            screen.settle()
            check(screen)
        }
    }

    private fun OverlayTestScreen.choose(text: String) {
        clickText(text)
        settle()
    }

    private fun OverlayTestScreen.openReplies() {
        requireNotNull(findContentDescription("展开 2 条回复")).config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    /** 打开写着 [body] 的那条评论的「更多」 */
    private fun OverlayTestScreen.openMenuOf(body: String) {
        val top = requireNotNull(findText(body)) { "没有「$body」" }.boundsInRoot.top
        allNodes()
            .filter {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("评论操作") == true
            }
            .filter { !it.boundsInRoot.isEmpty }
            .minBy { kotlin.math.abs(it.boundsInRoot.top - top) }
            .config[SemanticsActions.OnClick]
            .action
            ?.invoke()
        settle()
    }

    /** 没登录也能拉黑，名单只在本机 */
    @Test
    fun blockingFoldsTheirCommentsUntilTapped() {
        blocklist.setHidesContent(false)
        onComments { screen ->
            screen.openMenuOf("甲说的")
            screen.choose("拉黑用户")
            assertFalse("要先问一句", blocklist.isBlocked("a"))
            screen.choose("拉黑用户")
            assertTrue(blocklist.isBlocked("a"))
            assertNotNull(screen.findText("已加入本地黑名单"))
            assertNull(screen.findText("甲说的"))
            assertNull("名字也不露", screen.findText("名字a"))

            screen.choose("已拉黑用户的评论")
            assertNotNull(screen.findText("甲说的"))
            screen.openMenuOf("甲说的")
            screen.choose("解除拉黑")
            screen.choose("解除拉黑")
            assertFalse(blocklist.isBlocked("a"))
            assertNull(screen.findText("已拉黑用户的评论"))
        }
    }

    /** 别人在下面的回复照样能看，他自己的回复也收起来 */
    @Test
    fun foldedThreadsStillOpen() {
        blocklist.setHidesContent(false)
        blocklist.block(requireNotNull(comments[1].user))
        blocklist.block(requireNotNull(comments[0].user))
        onComments { screen ->
            assertNull(screen.findText("乙说的"))
            screen.openReplies()
            assertNotNull(screen.findText("丙的回复"))
            assertNull(screen.findText("甲的回复"))
        }
    }

    @Test
    fun completelyHiddenCommentsLeaveNoTrace() {
        blocklist.block(requireNotNull(comments[0].user))
        onComments { screen ->
            assertNull(screen.findText("甲说的"))
            assertNull(screen.findText("已拉黑用户的评论"))
            screen.openReplies()
            assertNotNull(screen.findText("丙的回复"))
            assertNull(screen.findText("甲的回复"))

            screen.openMenuOf("乙说的")
            screen.choose("拉黑用户")
            screen.choose("拉黑用户")
            assertNotNull(screen.findText("这一页都是已拉黑用户的评论"))
        }
    }

    /** 关注过的先在本机拉黑，再去取消关注；没取消成要说明 */
    @Test
    fun blockingSomeoneIFollowAlsoUnfollows() {
        comments = listOf(comments[0].copy(user = comments[0].user?.copy(following = true)))
        failing += "unfollowUser"
        onComments { screen ->
            screen.openMenuOf("甲说的")
            screen.choose("拉黑用户")
            screen.choose("拉黑用户")
            assertEquals(1, calls.count { it == "unfollowUser" })
            assertTrue(blocklist.isBlocked("a"))
            assertNotNull(screen.findText("已本地拉黑，但取消关注失败，可在用户主页重试。"))
        }
    }

    /** 取消关注成功后，简介里的「已关注」也要跟着变 */
    @Test
    fun blockingTheAuthorUpdatesTheFollowButton() {
        val author = requireNotNull(onlineVideo().user).copy(following = true)
        video = { onlineVideo().copy(user = author) }
        comments = listOf(comment("c1", "作者说的").copy(user = author))
        logIn()
        val vm = viewModel()
        onComments(vm) { screen ->
            assertTrue(vm.state.isFollowing)
            screen.openMenuOf("作者说的")
            screen.choose("拉黑用户")
            screen.choose("拉黑用户")
            assertFalse(vm.state.isFollowing)
        }
    }

    /** 正在回复他，写到一半把他拉黑：字留着，不再回复他，否则发出去的落在看不到的那一组里 */
    @Test
    fun blockingWhoIAmAnsweringKeepsMyText() {
        logIn()
        val vm = viewModel()
        onComments(vm) { screen ->
            vm.comments.draft = CommentDraft("写到一半", ReplyTarget("c1", "c1", "名字a", mention = ""))
            screen.openMenuOf("甲说的")
            screen.choose("拉黑用户")
            screen.choose("拉黑用户")
            assertEquals(CommentDraft("写到一半"), vm.comments.draft)
        }
    }

    /** 点开看过再解除、又拉黑，还是要收起来 */
    @Test
    fun blockingAgainFoldsAgain() {
        blocklist.setHidesContent(false)
        blocklist.block(requireNotNull(comments[0].user))
        onComments { screen ->
            screen.choose("已拉黑用户的评论")
            repeat(2) { round ->
                val action = if (round == 0) "解除拉黑" else "拉黑用户"
                screen.openMenuOf("甲说的")
                screen.choose(action)
                screen.choose(action)
            }
            assertNull(screen.findText("甲说的"))
            assertNotNull(screen.findText("已拉黑用户的评论"))
        }
    }

    @Test
    fun iCannotBlockMyself() {
        comments = listOf(comment("c1", "我说的", author = "me"))
        logIn()
        onComments { screen ->
            screen.openMenuOf("我说的")
            assertNotNull(screen.findText("复制"))
            assertNull(screen.findText("拉黑用户"))
        }
    }
}
