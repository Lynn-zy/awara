package me.rerere.awara.ui.component.iwara.comment

import androidx.lifecycle.SavedStateHandle

private const val TEXT_KEY = "comment_draft_text"
private const val REPLY_KEY = "comment_draft_reply"
private const val EDIT_KEY = "comment_edit"

/**
 * 正在回复谁。
 *
 * @property commentId 被回复的那条，可能是一级评论，也可能是别人的回复
 * @property rootId 挂在哪条一级评论下面。网站只有两层，回复别人的回复也挂在同一条下面
 * @property name 显示在输入栏上方
 * @property mention 替用户填在开头的「@对方 」，用来说明回的是谁。直接回复一级评论时不用，为空
 */
data class ReplyTarget(
    val commentId: String,
    val rootId: String,
    val name: String,
    val mention: String,
)

/** 还没发出去的评论。[text] 里包含替用户填好的「@对方 」。 */
data class CommentDraft(val text: String = "", val replyTo: ReplyTarget? = null) {
    /** 除了替用户填的「@对方 」还写了别的，才能发 */
    val hasContent: Boolean
        get() = text.removePrefix(replyTo?.mention.orEmpty().trimEnd()).isNotBlank()

    /** 改成回复 [target]，为空时改成发一级评论。用户写的字留着，只换开头的「@对方 」。 */
    fun replyingTo(target: ReplyTarget?): CommentDraft {
        val written = text.removePrefix(replyTo?.mention.orEmpty())
        return CommentDraft(target?.mention.orEmpty() + written, target)
    }
}

/** 正在改的评论 [id]，[text] 是改到现在的样子。 */
data class CommentEdit(val id: String, val text: String)

/** 应用被系统回收后还能找回来。 */
internal fun SavedStateHandle.readCommentDraft(): CommentDraft {
    val reply = get<ArrayList<String>>(REPLY_KEY)
    return CommentDraft(
        text = get<String>(TEXT_KEY).orEmpty(),
        replyTo = reply?.let { (id, root, name, mention) -> ReplyTarget(id, root, name, mention) },
    )
}

internal fun SavedStateHandle.saveCommentDraft(draft: CommentDraft) {
    set(TEXT_KEY, draft.text)
    set(REPLY_KEY, draft.replyTo?.run { arrayListOf(commentId, rootId, name, mention) })
}

internal fun SavedStateHandle.readCommentEdit(): CommentEdit? =
    get<ArrayList<String>>(EDIT_KEY)?.let { (id, text) -> CommentEdit(id, text) }

internal fun SavedStateHandle.saveCommentEdit(edit: CommentEdit?) {
    set(EDIT_KEY, edit?.run { arrayListOf(id, text) })
}
