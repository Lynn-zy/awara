package me.rerere.awara.data.repo

import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.source.Pager

/**
 * 一处评论的读写：一个视频下面的评论，或者一位作者主页的留言。
 *
 * 网站只有两层：一级评论，和挂在一级评论下面的回复。两层都把最早的放在第 1 页。
 */
interface CommentSource {
    /**
     * @param page 从 1 开始
     * @param parent 要哪条一级评论的回复，为空时要一级评论
     */
    suspend fun load(page: Int, parent: String?): Pager<Comment>

    /** @param parent 回复哪条一级评论，为空时发一级评论 */
    suspend fun post(body: String, parent: String?): Comment

    /** 把自己的评论 [id] 改成 [body]，失败时抛出异常。 */
    suspend fun edit(id: String, body: String)

    /** 删除自己的评论 [id]，失败时抛出异常。 */
    suspend fun delete(id: String)
}

/** 视频 [id] 下面的评论。 */
class VideoComments(private val repo: CommentRepo, private val id: String) : CommentSource {
    override suspend fun load(page: Int, parent: String?): Pager<Comment> =
        if (parent == null) repo.getVideoComments(id, page - 1)
        else repo.getVideoCommentReplies(id, page - 1, parent)

    override suspend fun post(body: String, parent: String?): Comment =
        repo.postVideoComment(id, body, parent)

    override suspend fun edit(id: String, body: String) = repo.updateComment(id, body)

    override suspend fun delete(id: String) = repo.deleteComment(id)
}

/**
 * 作者主页的留言。
 *
 * @param userId 主页是谁的。资料加载完才知道，所以每次请求时再取
 */
class ProfileComments(private val repo: CommentRepo, private val userId: () -> String) :
    CommentSource {
    override suspend fun load(page: Int, parent: String?): Pager<Comment> =
        repo.getProfileComments(userId(), page - 1, parent)

    override suspend fun post(body: String, parent: String?): Comment =
        repo.postProfileComment(userId(), body, parent)

    override suspend fun edit(id: String, body: String) = repo.updateComment(id, body)

    override suspend fun delete(id: String) = repo.deleteComment(id)
}
