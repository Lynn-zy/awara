package me.rerere.awara.ui.component.iwara.comment

import me.rerere.awara.data.entity.Comment
import me.rerere.awara.ui.component.iwara.UiText

/** 正在加载回复，或者没加载出来。 */
sealed interface ReplyLoad {
    data object Idle : ReplyLoad

    data object Loading : ReplyLoad

    data class Failed(val reason: UiText) : ReplyLoad
}

/**
 * 一条一级评论下面的回复，最早的在前。
 *
 * @property loaded 已经从网站拿到的，从第 1 页接着往后
 * @property posted 刚发出去、[loaded] 里还没有的
 * @property pages 拿到了第几页，还没拿过时为 0
 * @property hasMore 网站上还有没拿到的
 * @property total 一共有多少条
 */
data class CommentReplies(
    val total: Int,
    val hasMore: Boolean,
    val isExpanded: Boolean = false,
    val loaded: List<Comment> = emptyList(),
    val posted: List<Comment> = emptyList(),
    val pages: Int = 0,
    val load: ReplyLoad = ReplyLoad.Idle,
) {
    val items: List<Comment> = (loaded + posted).distinctBy { it.id }

    /** 还有多少条没显示 */
    val remaining: Int
        get() = (total - items.size).coerceAtLeast(0)

    /** 去掉 [id] 这一条。 */
    fun without(id: String): CommentReplies =
        copy(
            total = (total - 1).coerceAtLeast(0),
            loaded = loaded.filterNot { it.id == id },
            posted = posted.filterNot { it.id == id },
        )

    /** 把 [id] 这一条的正文换成 [body]。 */
    fun withBody(id: String, body: String): CommentReplies =
        copy(loaded = loaded.withBody(id, body), posted = posted.withBody(id, body))
}

/** 把 [id] 这一条的正文换成 [body]，没有它时不变。 */
internal fun List<Comment>.withBody(id: String, body: String): List<Comment> = map {
    if (it.id == id) it.copy(body = body) else it
}
