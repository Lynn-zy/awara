package me.rerere.awara.ui.component.iwara.comment

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.repo.CommentSource
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.component.iwara.WaterfallOptions

/** 评论操作的结果，在评论区里提示。 */
sealed interface CommentNotice {
    /** @property rootId 发的是回复时，挂在哪条一级评论下面 */
    data class Posted(val id: String, val rootId: String?) : CommentNotice

    data class PostFailed(val reason: UiText) : CommentNotice

    data class RefreshFailed(val reason: UiText) : CommentNotice
}

/**
 * 一处评论：一级评论的列表、每条下面的回复，以及正在写的那一条。
 *
 * 视频评论和作者主页的留言都用它。一级评论最新的在前，回复最早的在前。
 *
 * @param browseMode 全站共用的「瀑布 | 分页」
 * @param blocklist 瀑布接着加载时，完全隐藏的人的评论不算有内容
 * @param savedState 存草稿和改到一半的字，应用被系统回收后还在
 */
@Stable
class CommentThreads(
    private val scope: CoroutineScope,
    private val source: CommentSource,
    private val browseMode: BrowseModeStore,
    blocklist: UserBlocklist,
    private val savedState: SavedStateHandle,
) {
    /** 一级评论 */
    var feed by mutableStateOf(PagedFeedState<Comment>())
        private set

    /** 每条一级评论下面的回复，键是一级评论的 id，所以换页以后也不会接到别的评论下面 */
    var replies by mutableStateOf(emptyMap<String, CommentReplies>())
        private set

    private var currentDraft by mutableStateOf(savedState.readCommentDraft())

    /** 正在写的评论。发送途中不能改 */
    var draft: CommentDraft
        get() = currentDraft
        set(value) {
            if (!isSending) saveDraft(value)
        }

    var isSending by mutableStateOf(false)
        private set

    private var currentEdit by mutableStateOf(savedState.readCommentEdit())

    /** 正在改的评论，没有在改时为空 */
    var editing: CommentEdit?
        get() = currentEdit
        set(value) {
            currentEdit = value
            savedState.saveCommentEdit(value)
        }

    private val mutableNotices = MutableSharedFlow<CommentNotice>(extraBufferCapacity = 8)
    val notices: SharedFlow<CommentNotice> = mutableNotices.asSharedFlow()

    /** 一共多少条一级评论，还不知道时为空 */
    val count: Int?
        get() = feed.total.takeIf { it > 0 || feed.loadedPage != null }

    /** [feed] 里自己增减过几条，列表据此让其余的滑着让开或补位。换一批不算 */
    var changes by mutableIntStateOf(0)
        private set

    private val replyJobs = mutableMapOf<String, Job>()

    private val pages = NewestFirstPages(Comment::id) { page -> source.load(page, parent = null) }

    private val loader =
        PagedListLoader(
            scope = scope,
            getState = { feed },
            updateState = { feed = it },
            fetchPage = { page ->
                if (feed.mode == BrowseMode.Waterfall && page > 1) {
                    pages.loadOlderThan(feed.items.last(), feed.total)
                } else {
                    pages.load(page, knownTotal = feed.total.takeIf { it > 0 })
                }
            },
            onSuccess = { if (!isNextPage) reloadExpandedReplies() },
            onRefreshFailed = { mutableNotices.tryEmit(CommentNotice.RefreshFailed(it)) },
            waterfall =
                WaterfallOptions(
                    browseMode.mode,
                    keyOf = Comment::id,
                    isVisible = { !blocklist.hides(it.user?.id) },
                ),
        )

    /** 刚加载完的是瀑布接上的下一页，前面的都还在 */
    private val isNextPage: Boolean
        get() = feed.mode == BrowseMode.Waterfall && feed.page > 1

    /** 首次加载，或者失败后重试。 */
    fun load() {
        loader.load(force = true)
    }

    /** 还没有内容时才加载。 */
    fun loadIfMissing() {
        if (feed.loadedPage == null) load()
    }

    /** 下拉刷新。失败的原因从 [notices] 给出，这里不再重复。 */
    suspend fun refresh(): RefreshResult =
        when (loader.load(refresh = true)?.await()) {
            RefreshResult.Success -> RefreshResult.Success
            else -> RefreshResult.Ignored
        }

    /** 换成 [mode]，别的列表也一起换。 */
    fun selectBrowseMode(mode: BrowseMode) = browseMode.select(mode)

    /** 翻到第 [page] 页，从 1 开始。不用请求时返回空。 */
    fun jumpPage(page: Int): Deferred<RefreshResult>? = loader.jumpPage(page)

    /** 瀑布模式接着加载更早的。 */
    fun loadNext() {
        loader.loadNext()
    }

    /** 展开或收起 [root] 的回复。第一次展开时才加载，收起以后留着。 */
    fun toggleReplies(root: Comment) {
        val current = replies[root.id] ?: CommentReplies(root.numReplies, hasMore = true)
        setReplies(root.id, current.copy(isExpanded = !current.isExpanded))
        val needsFirstPage = current.pages == 0 && current.hasMore
        if (!current.isExpanded && needsFirstPage && current.load != ReplyLoad.Loading) {
            loadReplies(root.id)
        }
    }

    /** 加载 [rootId] 的下一页回复，失败后重试也用它。 */
    fun loadReplies(rootId: String) {
        val current = replies[rootId] ?: return
        requestReplies(rootId, page = current.pages + 1)
    }

    /** 换了一批一级评论：收着的忘掉，展开着的重新加载，新的到之前先显示旧的。 */
    private fun reloadExpandedReplies() {
        val shown = feed.items.mapTo(mutableSetOf()) { it.id }
        replyJobs.values.forEach(Job::cancel)
        replyJobs.clear()
        replies = replies.filter { (id, thread) -> thread.isExpanded && id in shown }
        replies.keys.forEach { requestReplies(it, page = 1) }
    }

    private fun requestReplies(rootId: String, page: Int) {
        val current = replies[rootId] ?: return
        // 已经有内容还要第 1 页，是刷新时悄悄换新的：不说正在加载，换不成就留着旧的
        val isSilent = page == 1 && current.pages > 0
        replyJobs.remove(rootId)?.cancel()
        setReplies(rootId, current.copy(load = if (isSilent) ReplyLoad.Idle else ReplyLoad.Loading))
        replyJobs[rootId] =
            scope.launch {
                val result = runAPICatching { source.load(page, rootId) }
                currentCoroutineContext().ensureActive()
                if (result !is APIResult.Success) {
                    val reason = result.reason()
                    if (!isSilent) {
                        updateReplies(rootId) { it.copy(load = ReplyLoad.Failed(reason)) }
                    }
                    return@launch
                }
                val pager = result.data
                updateReplies(rootId) {
                    val isFirst = page == 1
                    it.copy(
                        total = pager.count,
                        hasMore = page * pager.limit < pager.count,
                        loaded = if (isFirst) pager.results else it.loaded + pager.results,
                        pages = page,
                        load = ReplyLoad.Idle,
                    )
                }
                updateComment(rootId) { it.copy(numReplies = pager.count) }
            }
    }

    /**
     * 发出 [draft]。成功后清空草稿，新评论放到第 1 页最前面，新回复放到那一组的最后并展开；失败时草稿还在。
     *
     * @param me 现在的账号。网站返回的新评论可能不带作者
     */
    fun send(me: User?) {
        val sent = draft
        if (isSending || !sent.hasContent) return
        isSending = true
        scope.launch {
            val rootId = sent.replyTo?.rootId
            val result =
                try {
                    runAPICatching { source.post(sent.text.trim(), rootId) }
                } finally {
                    isSending = false
                }
            if (result !is APIResult.Success) {
                mutableNotices.tryEmit(CommentNotice.PostFailed(result.reason()))
                return@launch
            }
            val created = result.data.run { copy(user = user ?: me) }
            saveDraft(CommentDraft())
            if (rootId == null) addComment(created) else addReply(rootId, created)
            mutableNotices.tryEmit(CommentNotice.Posted(created.id, rootId))
        }
    }

    private fun addComment(created: Comment) {
        val showsNewest = feed.mode == BrowseMode.Waterfall || feed.loadedPage == 1
        if (isSettled && showsNewest) {
            feed =
                feed.copy(
                    items = listOf(created) + feed.items,
                    total = feed.total + 1,
                    uiState = UiState.Success,
                )
            changes++
        } else {
            loader.jumpPage(1) ?: loader.load(force = true)
        }
    }

    private fun addReply(rootId: String, created: Comment) {
        val known = feed.items.firstOrNull { it.id == rootId }?.numReplies ?: 0
        val current = replies[rootId] ?: CommentReplies(known, hasMore = known > 0)
        setReplies(
            rootId,
            current.copy(
                isExpanded = true,
                total = current.total + 1,
                posted = current.posted + created,
            ),
        )
        updateComment(rootId) { it.copy(numReplies = current.total + 1) }
        if (current.pages == 0 && current.hasMore) loadReplies(rootId)
    }

    /** 改完在原地更新。返回没改成的原因，成功时为空。离开页面也会改完。 */
    suspend fun edit(id: String, body: String): UiText? = write {
        source.edit(id, body)
        feed = feed.copy(items = feed.items.withBody(id, body))
        replies = replies.mapValues { (_, thread) -> thread.withBody(id, body) }
    }

    /** 删除后从原地去掉。返回没删成的原因，成功时为空。离开页面也会删完。 */
    suspend fun delete(id: String): UiText? = write {
        source.delete(id)
        val rootId = rootOf(id)
        if (rootId == null) removeComment(id) else removeReply(rootId, id)
    }

    private suspend fun write(request: suspend () -> Unit): UiText? =
        scope
            .async {
                val result = runAPICatching { request() }
                if (result is APIResult.Success) null else result.reason()
            }
            .await()

    /** 回复 [id] 挂在哪条一级评论下面。它不是回复时为空 */
    fun rootOf(id: String): String? =
        replies.entries.firstOrNull { (_, thread) -> thread.items.any { it.id == id } }?.key

    /** 已经加载的评论和回复里，[userId] 写的那些的 id。 */
    fun idsBy(userId: String): Set<String> =
        (feed.items + replies.values.flatMap { it.items })
            .filter { it.user?.id == userId }
            .mapTo(mutableSetOf()) { it.id }

    private fun removeReply(rootId: String, id: String) {
        updateReplies(rootId) { it.without(id) }
        updateComment(rootId) { it.copy(numReplies = (it.numReplies - 1).coerceAtLeast(0)) }
    }

    private fun removeComment(id: String) {
        val left = feed.items.filterNot { it.id == id }
        val wasSettled = isSettled
        feed = feed.copy(items = left, total = (feed.total - 1).coerceAtLeast(0))
        replies = replies - id
        changes++
        when {
            // 正在换的那一批里可能还有它
            !wasSettled -> loader.load(force = true)
            left.isNotEmpty() -> Unit
            feed.total == 0 -> feed = feed.copy(uiState = UiState.Empty)
            else -> {
                // 这一页删空了，别的页还有。先换成骨架屏，不能说成「没有评论」
                feed = feed.copy(page = (feed.page - 1).coerceAtLeast(1), loadedPage = null)
                loader.load(force = true)
            }
        }
    }

    /** 屏幕上是加载完的内容，没有在翻页、刷新，也没有失败 */
    private val isSettled: Boolean
        get() = feed.uiState == UiState.Success || feed.uiState == UiState.Empty

    private fun setReplies(rootId: String, thread: CommentReplies) {
        replies = replies + (rootId to thread)
    }

    private fun updateReplies(rootId: String, change: (CommentReplies) -> CommentReplies) {
        replies[rootId]?.let { setReplies(rootId, change(it)) }
    }

    private fun updateComment(id: String, change: (Comment) -> Comment) {
        feed = feed.copy(items = feed.items.map { if (it.id == id) change(it) else it })
    }

    private fun saveDraft(value: CommentDraft) {
        currentDraft = value
        savedState.saveCommentDraft(value)
    }
}

private fun APIResult<*>.reason(): UiText =
    when (this) {
        is APIResult.Error -> UiText.ApiError(this)
        is APIResult.Exception -> {
            if (exception is CancellationException) throw exception
            UiText.fromException(exception)
        }
        is APIResult.Success -> error("成功了没有原因")
    }
