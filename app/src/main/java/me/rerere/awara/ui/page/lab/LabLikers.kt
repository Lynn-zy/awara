package me.rerere.awara.ui.page.lab

import me.rerere.awara.data.entity.WorkLike
import me.rerere.awara.data.source.Pager

/** 实验页里喜欢这个作品的人，一共两页。关注过谁会记着，名单重新加载后还在。 */
internal class LabLikers {
    private val users =
        List(26) { index ->
            labUser("liker_$index")
                .copy(
                    name =
                        when (index) {
                            0 -> "测试观众一号"
                            1 -> "站务管理员"
                            2 -> "非常非常长名字的高级版主用户测试省略"
                            else -> "喜欢者 ${index + 1}"
                        },
                    role =
                        when (index) {
                            1 -> "admin"
                            2 -> "officer"
                            else -> "user"
                        },
                    premium = index % 3 == 0,
                )
        }
    private val followed =
        users.indices.filter { it % 4 == 0 }.mapTo(mutableSetOf()) { users[it].id }

    fun follow(userId: String) {
        followed += userId
    }

    fun unfollow(userId: String) {
        followed -= userId
    }

    /** @param arguments 喜欢名单接口的参数：作品 id、从 0 开始的页码、每页几个 */
    fun page(arguments: Array<Any?>): Pager<WorkLike> {
        val page = arguments[1] as Int
        val limit = arguments[2] as Int
        val shown = users.drop(page * limit).take(limit)
        return Pager(
            count = users.size,
            limit = limit,
            page = page,
            results = shown.map { WorkLike(it.copy(following = it.id in followed)) },
        )
    }
}
