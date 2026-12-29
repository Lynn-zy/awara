package me.rerere.awara.ui.component.iwara.comment

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.repo.CommentSource
import me.rerere.awara.data.source.Pager

/**
 * 假的评论网站，规矩和真的一样：只有两层，两层都是最早的在第 1 页。
 *
 * @param pageSize 一页几条
 */
class FakeCommentSite(private val pageSize: Int = 3) : CommentSource {
    private var nextId = 0

    /** 一级评论，最早的在前 */
    val roots = mutableListOf<Comment>()

    /** 每条一级评论下面的回复，最早的在前 */
    val replies = mutableMapOf<String, MutableList<Comment>>()

    /** 收到的请求，例如 `1`、`2/c1`（c1 的第 2 页回复）、`post c1`、`delete c1` */
    val calls = mutableListOf<String>()

    /** 断网时所有请求都失败 */
    var isOffline = false

    private var gate: CompletableDeferred<Unit>? = null

    /** 之后的请求都卡住，直到 [release]。结果在请求发出时就定了 */
    fun hold() {
        gate = CompletableDeferred()
    }

    fun release() {
        gate?.complete(Unit)
        gate = null
    }

    /** 已经卡住的继续卡着，之后的请求照常。返回放行它们的方法 */
    fun detach(): () -> Unit {
        val waiting = gate
        gate = null
        return { waiting?.complete(Unit) }
    }

    /** 发 [count] 条一级评论，编号接着往后，c1 是最早的 */
    fun seed(count: Int, replies: Int = 0) = repeat(count) {
        val root = comment("c${++nextId}")
        roots += root
        repeat(replies) { index -> reply(root.id, "${root.id}-r${index + 1}") }
    }

    fun reply(root: String, id: String) {
        replies.getOrPut(root) { mutableListOf() } += comment(id)
    }

    fun find(id: String): Comment = (roots + replies.values.flatten()).first { it.id == id }

    override suspend fun load(page: Int, parent: String?): Pager<Comment> = answer(
        if (parent == null) "$page" else "$page/$parent"
    ) {
        val all =
            if (parent == null) roots.map { it.copy(numReplies = replies[it.id].orEmpty().size) }
            else replies[parent].orEmpty()
        Pager(all.size, pageSize, page - 1, all.drop((page - 1) * pageSize).take(pageSize))
    }

    override suspend fun post(body: String, parent: String?): Comment =
        answer("post ${parent ?: "-"}") {
            comment("new${++nextId}", body).also {
                if (parent == null) roots += it
                else replies.getOrPut(parent) { mutableListOf() } += it
            }
        }

    override suspend fun edit(id: String, body: String) = answer("edit $id") {
        roots.replaceAll { if (it.id == id) it.copy(body = body) else it }
        replies.values.forEach { list ->
            list.replaceAll { if (it.id == id) it.copy(body = body) else it }
        }
    }

    override suspend fun delete(id: String) = answer("delete $id") {
        roots.removeAll { it.id == id }
        replies.remove(id)
        replies.values.forEach { list -> list.removeAll { it.id == id } }
    }

    private suspend fun <T> answer(call: String, result: () -> T): T {
        calls += call
        val answer = if (isOffline) Result.failure(IOException("断网")) else Result.success(result())
        gate?.await()
        return answer.getOrThrow()
    }

    private fun comment(id: String, body: String = "正文 $id") =
        Comment(body, Instant.EPOCH, Instant.EPOCH, id, 0, commentUser("author-$id"))
}

fun commentUser(id: String): User =
    User(
        id = id,
        username = id,
        name = "名字$id",
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        deletedAt = null,
        followedBy = false,
        following = false,
        friend = false,
        premium = false,
        role = "user",
        seenAt = null,
        avatar = null,
    )
