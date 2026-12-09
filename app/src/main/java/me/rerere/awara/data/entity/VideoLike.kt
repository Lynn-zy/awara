package me.rerere.awara.data.entity

import kotlinx.serialization.Serializable

/** 视频点赞记录实体，对应 `/video/{id}/likes` 分页接口的单条返回项。 */
@Serializable
data class VideoLike(
    val user: User,
)
