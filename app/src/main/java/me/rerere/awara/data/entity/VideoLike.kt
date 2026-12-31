package me.rerere.awara.data.entity

import kotlinx.serialization.Serializable

/** 点赞记录实体，对应 `/video/{id}/likes` 和 `/image/{id}/likes` 分页接口的单条返回项。 */
@Serializable
data class VideoLike(
    val user: User,
)
