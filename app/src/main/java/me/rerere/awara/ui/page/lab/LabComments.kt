package me.rerere.awara.ui.page.lab

import java.io.IOException
import java.time.Instant
import java.util.UUID
import me.rerere.awara.data.dto.CommentCreationDto
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.source.Pager
import retrofit2.Response

private const val PAGE_SIZE = 32
private const val ROOT_COUNT = 90
private val NEWEST: Instant = Instant.parse("2026-12-28T08:00:00Z")

/**
 * 实验页的假评论。和真的网站一样只有两层，都是最早的在第 1 页。
 *
 * @param isFlaky 每个操作第一次都失败
 */
internal class LabComments(private val isFlaky: Boolean) {
    private val failed = mutableSetOf<String>()

    /** 最早的在前，编号越大越新 */
    private val roots = MutableList(ROOT_COUNT) { index -> comment("c$index", ROOT_COUNT - index) }

    private val replies =
        roots
            .filterIndexed { index, _ -> index % 4 == 1 }
            .associateTo(mutableMapOf()) { root ->
                val count = if (root.id == "c85") 40 else 3
                root.id to MutableList(count) { comment("${root.id}-r$it", count - it) }
            }

    fun page(query: Map<*, *>): Pager<Comment> {
        val parent = query["parent"]?.toString()
        if (parent != null) failOnce("replies")
        val page = query["page"].toString().toInt()
        val all =
            if (parent != null) replies[parent].orEmpty()
            else roots.map { it.copy(numReplies = replies[it.id].orEmpty().size) }
        return Pager(all.size, PAGE_SIZE, page, all.drop(page * PAGE_SIZE).take(PAGE_SIZE))
    }

    fun post(dto: CommentCreationDto): Comment {
        failOnce("post")
        val now = Instant.now()
        // 不带作者，应用要自己补上
        val created = Comment(dto.body, now, now, UUID.randomUUID().toString(), 0, user = null)
        val parent = dto.parentId
        if (parent == null) roots += created else replies.getOrPut(parent) { mutableListOf() } += created
        return created
    }

    fun edit(id: String, body: String): Response<Unit> {
        failOnce("edit")
        lists().forEach { list -> list.replaceAll { if (it.id == id) it.copy(body = body) else it } }
        return Response.success(Unit)
    }

    fun delete(id: String): Response<Unit> {
        failOnce("delete")
        lists().forEach { list -> list.removeAll { it.id == id } }
        return Response.success(Unit)
    }

    private fun lists(): List<MutableList<Comment>> = listOf(roots) + replies.values

    private fun failOnce(call: String) {
        if (isFlaky && failed.add(call)) throw IOException("连接超时")
    }

    private fun comment(id: String, hoursAgo: Int): Comment {
        val number = id.filter(Char::isDigit).toInt()
        val time = NEWEST.minusSeconds(hoursAgo * 3600L)
        val body =
            when (number % 6) {
                0 -> "雪夜布光好绝，镜头推进到副歌那一下很舒服！请问是哪个版本的 Ray-MMD？"
                1 -> "用的是 **Ray-MMD 1.5.2**，天空盒和雪花粒子是自己调的，材质在这里：https://www.iwara.tv/video/lab"
                2 -> "好看"
                3 -> "对比图：\n![网站的默认头图](https://iwara.tv/images/default-background.jpg)"
                4 -> "第一行\n第二行，写长一点看看换行：布料也比上一版自然，转身的时候裙摆没有穿模。\n第三行"
                else -> "已经循环播放一下午了"
            }
        val name = if (number % 7 == 3) "名字特别特别长、一行根本放不下的评论者 $id" else "评论的人 $id"
        return Comment(body, time, time, id, 0, labUser(name).takeIf { number % 11 != 4 })
    }
}
