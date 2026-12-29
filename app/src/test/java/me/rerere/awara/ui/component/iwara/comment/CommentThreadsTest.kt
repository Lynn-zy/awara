package me.rerere.awara.ui.component.iwara.comment

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.FeedTail
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 评论的翻页、展开回复、发表、编辑和删除，以及它们互相打断。 */
class CommentThreadsTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val site = FakeCommentSite()
    private val mode = BrowseModeStore(readValue = { BrowseMode.Paged.value }, writeValue = {})
    private val blocklist = UserBlocklist(readText = { "" }, writeText = {})
    private val saved = SavedStateHandle()
    private val notices = mutableListOf<CommentNotice>()
    private val me = commentUser("me")

    @After fun stop() = scope.cancel()

    private fun open(handle: SavedStateHandle = saved): CommentThreads =
        CommentThreads(scope, site, mode, blocklist, handle).also { threads ->
            scope.launch(start = CoroutineStart.UNDISPATCHED) { threads.notices.collect(notices::add) }
            threads.load()
            site.calls.clear()
        }

    private val CommentThreads.shown: List<String>
        get() = feed.items.map { it.id }

    private fun CommentThreads.root(id: String) = feed.items.first { it.id == id }

    private fun CommentThreads.repliesOf(id: String) = replies[id]?.items.orEmpty().map { it.id }

    private fun CommentThreads.write(text: String) {
        draft = draft.copy(text = text)
        send(me)
    }

    private fun replyTo(root: String, target: String = root) =
        ReplyTarget(target, root, "对方", mention = if (target == root) "" else "@对方 ")

    // ---- 一级评论 ----

    /** 网站把最早的放在第 1 页，这里要反过来，而且每页都是满的 */
    @Test
    fun theNewestCommentsComeFirstAndEveryPageIsFull() {
        site.seed(7)
        val threads = open()
        assertEquals(listOf("c7", "c6", "c5"), threads.shown)
        assertEquals(7, threads.count)
        assertEquals(3, threads.feed.maxPage)

        threads.jumpPage(2)
        assertEquals(listOf("c4", "c3", "c2"), threads.shown)
        threads.jumpPage(3)
        assertEquals(listOf("c1"), threads.shown)
    }

    /** 大多数视频的评论不满一页，这时不能多请求 */
    @Test
    fun aSinglePageOfCommentsTakesOneRequest() {
        site.seed(3)
        CommentThreads(scope, site, mode, blocklist, saved).load()
        assertEquals(listOf("1"), site.calls)
    }

    @Test
    fun theWaterfallGoesAllTheWayToTheOldestComment() {
        mode.select(BrowseMode.Waterfall)
        site.seed(7)
        val threads = open()
        threads.loadNext()
        threads.loadNext()
        assertEquals((7 downTo 1).map { "c$it" }, threads.shown)
        assertEquals(FeedTail.End, threads.feed.tail)
    }

    /** 往下滑的途中别人发了、自己发了、自己删了，后面的都不能漏掉或者重复 */
    @Test
    fun theWaterfallMissesNothingWhenCommentsComeAndGo() {
        mode.select(BrowseMode.Waterfall)
        site.seed(9)
        val threads = open()
        threads.write("我也来一条")
        runBlocking { assertNull(threads.delete("c8")) }
        threads.loadNext()
        site.seed(1)
        threads.loadNext()
        assertEquals(listOf("new10", "c9", "c7", "c6", "c5", "c4", "c3", "c2", "c1"), threads.shown)
    }

    /** 瀑布滑到深处，切到分页只留第 1 页，再切回来要从第 1 页后面接着加载 */
    @Test
    fun theWaterfallResumesRightAfterWhatIsShown() {
        mode.select(BrowseMode.Waterfall)
        site.seed(9)
        val threads = open()
        threads.loadNext()
        threads.write("我也来一条")
        mode.select(BrowseMode.Paged)
        mode.select(BrowseMode.Waterfall)
        repeat(3) { threads.loadNext() }
        assertEquals(listOf("new10") + (9 downTo 1).map { "c$it" }, threads.shown)
    }

    @Test
    fun aRefreshPicksUpNewCommentsAndKeepsTheOldOnesWhenItFails() {
        site.seed(4)
        val threads = open()
        site.seed(1)
        assertEquals(RefreshResult.Success, runBlocking { threads.refresh() })
        assertEquals(listOf("c5", "c4", "c3"), threads.shown)
        assertEquals(5, threads.count)

        site.isOffline = true
        assertEquals("原因自己提示，不让外面再提示一次", RefreshResult.Ignored, runBlocking { threads.refresh() })
        assertEquals(listOf("c5", "c4", "c3"), threads.shown)
        assertTrue("$notices", notices.single() is CommentNotice.RefreshFailed)
    }

    // ---- 回复 ----

    @Test
    fun repliesLoadOnceAndStayAfterCollapsing() {
        site.seed(2, replies = 2)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        assertEquals(listOf("c1-r1", "c1-r2"), threads.repliesOf("c1"))
        assertEquals(listOf("1/c1"), site.calls)

        threads.toggleReplies(threads.root("c1"))
        assertFalse(threads.replies.getValue("c1").isExpanded)
        threads.toggleReplies(threads.root("c1"))
        assertTrue(threads.replies.getValue("c1").isExpanded)
        assertEquals("再展开不重新加载", listOf("1/c1"), site.calls)
    }

    @Test
    fun longThreadsLoadMoreRepliesAndRetryOnTheirOwn() {
        site.seed(1, replies = 4)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        val first = threads.replies.getValue("c1")
        assertTrue(first.hasMore)
        assertEquals(1, first.remaining)

        site.isOffline = true
        threads.loadReplies("c1")
        assertTrue(threads.replies.getValue("c1").load is ReplyLoad.Failed)
        assertEquals("已经有的还在", 3, threads.repliesOf("c1").size)
        assertEquals("别的评论不受影响", UiState.Success, threads.feed.uiState)

        site.isOffline = false
        threads.loadReplies("c1")
        assertEquals((1..4).map { "c1-r$it" }, threads.repliesOf("c1"))
        assertFalse(threads.replies.getValue("c1").hasMore)
    }

    /** 翻页以后，上一页还没回来的回复不能接到新的一页上 */
    @Test
    fun repliesOfThePreviousPageAreDroppedAfterTurning() {
        site.seed(6, replies = 1)
        val threads = open()
        threads.toggleReplies(threads.root("c6"))
        site.hold()
        threads.toggleReplies(threads.root("c5"))
        threads.jumpPage(2)
        site.release()
        assertEquals(listOf("c3", "c2", "c1"), threads.shown)
        assertEquals(emptyMap<String, CommentReplies>(), threads.replies)
    }

    /** 刷新后展开着的还展开着，换成新的回复；收着的下次展开重新加载 */
    @Test
    fun aRefreshReloadsWhatIsExpandedAndForgetsTheRest() {
        site.seed(2, replies = 1)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        threads.toggleReplies(threads.root("c2"))
        threads.toggleReplies(threads.root("c2"))
        site.reply("c1", "c1-r2")
        site.reply("c2", "c2-r2")

        runBlocking { threads.refresh() }
        assertEquals(listOf("c1-r1", "c1-r2"), threads.repliesOf("c1"))
        assertEquals(2, threads.root("c1").numReplies)
        assertNull(threads.replies["c2"])
        threads.toggleReplies(threads.root("c2"))
        assertEquals(listOf("c2-r1", "c2-r2"), threads.repliesOf("c2"))
    }

    /** 展开着的在刷新时不能先闪成「加载中」，换不成也留着旧的 */
    @Test
    fun expandedRepliesStayPutWhileTheyAreRefreshed() {
        site.seed(1, replies = 2)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        val before = threads.replies.getValue("c1")
        site.hold()
        threads.load()
        site.releaseOnlyThePage { assertEquals(before, threads.replies.getValue("c1")) }
        assertEquals(before.items, threads.replies.getValue("c1").items)
    }

    /** 刷新跟着换新第 1 页回复，它还没到时用户点了「更多回复」，到了也不能把后面的冲掉 */
    @Test
    fun aSlowRefreshDoesNotUndoLoadingMoreReplies() {
        site.seed(1, replies = 6)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        site.hold()
        threads.load()
        val page = site.detach()
        site.hold()
        page()
        val slow = site.detach()
        threads.loadReplies("c1")
        val all = (1..6).map { "c1-r$it" }
        assertEquals(all, threads.repliesOf("c1"))
        slow()
        assertEquals(all, threads.repliesOf("c1"))
    }

    /** 放行一级评论，让跟着重新加载的回复卡住，看一眼，再让它失败。 */
    private fun FakeCommentSite.releaseOnlyThePage(check: () -> Unit) {
        val page = detach()
        hold()
        isOffline = true
        page()
        check()
        release()
        isOffline = false
    }

    // ---- 发表 ----

    @Test
    fun aNewCommentGoesOnTopWithoutReloading() {
        site.seed(4)
        val threads = open()
        threads.write("  很棒  ")
        assertEquals(listOf("new5", "c4", "c3", "c2"), threads.shown)
        assertEquals("前后的空白去掉", "很棒", threads.root("new5").body)
        assertEquals(5, threads.count)
        assertEquals(CommentDraft(), threads.draft)
        assertEquals(listOf(CommentNotice.Posted("new5", null)), notices)
        assertEquals(listOf("post -"), site.calls)
    }

    @Test
    fun aNewCommentWrittenOnALaterPageReturnsToTheFirst() {
        site.seed(5)
        val threads = open()
        threads.jumpPage(2)
        threads.write("很棒")
        assertEquals(1, threads.feed.page)
        assertEquals(listOf("new6", "c5", "c4"), threads.shown)
    }

    /** 刷新的结果是发之前的样子，不能把刚发的盖掉 */
    @Test
    fun aRefreshThatStartedBeforePostingDoesNotHideTheNewComment() {
        site.seed(2)
        val threads = open()
        site.hold()
        val refresh = scope.async(start = CoroutineStart.UNDISPATCHED) { threads.refresh() }
        val stale = site.calls.toList()
        site.releaseLater { threads.write("很棒") }
        assertEquals(listOf("1"), stale)
        assertTrue(refresh.isCompleted)
        assertEquals("new3", threads.shown.first())
    }

    /** 让已经卡住的请求继续卡着，先做完 [action]，再放行。 */
    private fun FakeCommentSite.releaseLater(action: () -> Unit) {
        val waiting = detach()
        action()
        waiting()
    }

    @Test
    fun aReplyStaysOnItsPageAndOpensTheThread() {
        site.seed(6, replies = 2)
        val threads = open()
        threads.jumpPage(2)
        threads.draft = threads.draft.replyingTo(replyTo("c2"))
        threads.write("同意")
        assertEquals(2, threads.feed.page)
        assertEquals(listOf("c2-r1", "c2-r2", "new7"), threads.repliesOf("c2"))
        assertTrue(threads.replies.getValue("c2").isExpanded)
        assertEquals(3, threads.root("c2").numReplies)
        assertEquals("回复不算一级评论", 6, threads.count)
        assertEquals(CommentNotice.Posted("new7", "c2"), notices.single())
    }

    /** 网站只有两层，回复别人的回复也要挂在一级评论下面，否则谁都看不到 */
    @Test
    fun replyingToAReplyGoesUnderTheSameComment() {
        site.seed(1, replies = 1)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        site.calls.clear()
        threads.draft = threads.draft.replyingTo(replyTo("c1", target = "c1-r1"))
        assertEquals("@对方 ", threads.draft.text)
        threads.send(me)
        assertEquals("只有替他填的 @，不能发", emptyList<String>(), site.calls)

        threads.write("@对方 哪个版本？")
        assertEquals(listOf("post c1"), site.calls)
        assertEquals("@对方 哪个版本？", site.replies.getValue("c1").last().body)
    }

    /** 回复很多、新回复在后面几页时，也要马上看得到，接着加载时不重复 */
    @Test
    fun aReplyToALongThreadShowsUpAtOnce() {
        site.seed(1, replies = 4)
        val threads = open()
        threads.draft = threads.draft.replyingTo(replyTo("c1"))
        threads.write("第五条")
        assertEquals(listOf("c1-r1", "c1-r2", "c1-r3", "new2"), threads.repliesOf("c1"))
        assertEquals(1, threads.replies.getValue("c1").remaining)
        threads.loadReplies("c1")
        assertEquals(listOf("c1-r1", "c1-r2", "c1-r3", "c1-r4", "new2"), threads.repliesOf("c1"))
    }

    @Test
    fun aFailedPostKeepsTheTextAndSaysWhy() {
        site.seed(1)
        val threads = open()
        site.isOffline = true
        threads.write("很棒")
        assertEquals("很棒", threads.draft.text)
        assertFalse(threads.isSending)
        assertTrue(notices.single() is CommentNotice.PostFailed)
        assertEquals(1, threads.count)
    }

    @Test
    fun nothingIsSentTwiceWhileWaiting() {
        site.seed(1)
        val threads = open()
        site.hold()
        threads.write("很棒")
        threads.send(me)
        threads.draft = CommentDraft("改掉")
        assertEquals("发送途中不能改", "很棒", threads.draft.text)
        site.release()
        assertEquals(listOf("post -"), site.calls)
        assertEquals("", threads.draft.text)
    }

    // ---- 草稿 ----

    @Test
    fun theDraftSurvivesTheProcessBeingKilled() {
        site.seed(1, replies = 1)
        val threads = open()
        threads.draft = threads.draft.replyingTo(replyTo("c1", target = "c1-r1"))
        threads.draft = threads.draft.copy(text = "@对方 写到一半")
        val values = saved.keys().associateWith { saved.get<Any?>(it) }
        assertEquals(threads.draft, open(SavedStateHandle(values)).draft)
    }

    /** 换一个人回复、取消回复时，写好的字都要留着 */
    @Test
    fun changingWhomToAnswerKeepsWhatWasWritten() {
        val toReply = CommentDraft("写到一半").replyingTo(replyTo("c1", target = "c1-r1"))
        assertEquals("@对方 写到一半", toReply.text)
        assertEquals("写到一半", toReply.replyingTo(replyTo("c1")).text)
        assertEquals(CommentDraft("写到一半"), toReply.replyingTo(null))
    }

    // ---- 编辑和删除 ----

    @Test
    fun editingChangesTheTextInPlace() {
        site.seed(2, replies = 1)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        site.calls.clear()
        runBlocking {
            assertNull(threads.edit("c2", "改过的"))
            assertNull(threads.edit("c1-r1", "改过的回复"))
        }
        assertEquals("改过的", threads.root("c2").body)
        assertEquals("改过的回复", threads.replies.getValue("c1").items.single().body)
        assertEquals("不重新加载", listOf("edit c2", "edit c1-r1"), site.calls)

        site.isOffline = true
        runBlocking { assertNotNull("要有原因", threads.edit("c2", "没改成")) }
        assertEquals("改过的", threads.root("c2").body)
    }

    @Test
    fun deletingTakesTheCommentAndItsRepliesAway() {
        site.seed(3, replies = 1)
        val threads = open()
        threads.toggleReplies(threads.root("c2"))
        runBlocking { assertNull(threads.delete("c2")) }
        assertEquals(listOf("c3", "c1"), threads.shown)
        assertEquals(2, threads.count)
        assertNull(threads.replies["c2"])
    }

    /** 刷新的请求发出去时它还在，结果到的时候已经删了 */
    @Test
    fun aDeletedCommentDoesNotComeBackWithASlowRefresh() {
        site.seed(3)
        val threads = open()
        site.hold()
        threads.load()
        val slow = site.detach()
        runBlocking { assertNull(threads.delete("c2")) }
        slow()
        assertEquals(listOf("c3", "c1"), threads.feed.items.map { it.id })
    }

    @Test
    fun deletingAReplyOnlyTouchesItsThread() {
        site.seed(1, replies = 2)
        val threads = open()
        threads.toggleReplies(threads.root("c1"))
        runBlocking { assertNull(threads.delete("c1-r1")) }
        assertEquals(listOf("c1-r2"), threads.repliesOf("c1"))
        assertEquals(1, threads.root("c1").numReplies)
        assertEquals(1, threads.count)
    }

    @Test
    fun deletingTheLastCommentOfAPageGoesBackOnePage() {
        site.seed(4)
        val threads = open()
        threads.jumpPage(2)
        assertEquals(listOf("c1"), threads.shown)
        runBlocking { assertNull(threads.delete("c1")) }
        assertEquals(1, threads.feed.page)
        assertEquals(listOf("c4", "c3", "c2"), threads.shown)
    }

    @Test
    fun deletingTheOnlyCommentLeavesAnEmptyList() {
        site.seed(1)
        val threads = open()
        runBlocking { assertNull(threads.delete("c1")) }
        assertEquals(UiState.Empty, threads.feed.uiState)
        assertEquals(0, threads.count)
    }

    @Test
    fun switchingTheBrowseModeKeepsRepliesWithTheirComments() {
        site.seed(4, replies = 1)
        val threads = open()
        threads.toggleReplies(threads.root("c4"))
        mode.select(BrowseMode.Waterfall)
        threads.loadNext()
        assertEquals(listOf("c4", "c3", "c2", "c1"), threads.shown)
        assertEquals(listOf("c4-r1"), threads.repliesOf("c4"))
        assertEquals(setOf("c4"), threads.replies.keys)
    }
}
