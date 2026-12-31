package me.rerere.awara.data.entity

import kotlinx.serialization.Serializable

/** 喜欢名单里的一条，对应 `/video/{id}/likes` 和 `/image/{id}/likes` 分页接口的单条返回项。 */
@Serializable
data class WorkLike(
    val user: User,
)
