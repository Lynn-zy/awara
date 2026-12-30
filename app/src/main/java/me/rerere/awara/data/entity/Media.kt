package me.rerere.awara.data.entity

import java.time.Instant
import kotlinx.serialization.Serializable
import me.rerere.awara.util.InstantSerializer
import me.rerere.awara.util.formatDurationSeconds
import me.rerere.awara.util.sha1
import me.rerere.awara.util.toHex
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed interface Media {
    val id: String
    val title: String
    val liked: Boolean
    val numComments: Int
    val numLikes: Int
    val numViews: Int
    val createdAt: Instant
    val updatedAt: Instant
    val deletedAt: Instant?
    val slug: String?
    val user: User?
    val body: String?
    val tags: List<Tag>
}

@Serializable
data class Video(
    override val id: String,
    override val title: String,
    override val liked: Boolean,
    override val numComments: Int,
    override val numLikes: Int,
    override val numViews: Int,
    override val body: String?,
    @Serializable(with = InstantSerializer::class) override val createdAt: Instant,
    @Serializable(with = InstantSerializer::class) override val updatedAt: Instant,
    @Serializable(with = InstantSerializer::class) override val deletedAt: Instant?,
    override val slug: String?,
    // 原版 1.1.3 的通知关联视频允许没有作者对象。
    override val user: User?,
    override val tags: List<Tag>,
    val private: Boolean,
    val rating: String,
    val status: String,
    val embedUrl: String?,
    val file: File?,
    val fileUrl: String?,
    val thumbnail: Int,
    val duration: Int? = null,
) : Media

@Serializable
data class Image(
    override val id: String,
    override val title: String,
    override val liked: Boolean,
    override val numComments: Int,
    override val numLikes: Int,
    override val numViews: Int,
    override val body: String?,
    @Serializable(with = InstantSerializer::class) override val createdAt: Instant,
    @Serializable(with = InstantSerializer::class) override val updatedAt: Instant,
    @Serializable(with = InstantSerializer::class) override val deletedAt: Instant?,
    override val slug: String?,
    override val user: User,
    override val tags: List<Tag>,
    val numImages: Int,
    val rating: String,
    val files: List<File>,
    val thumbnail: File,
) : Media

/** 自己喜欢或没喜欢时的点赞数。和现在的状态不一样时加减自己这一个。 */
fun Media.numLikesWhen(liked: Boolean): Int =
    when {
        liked == this.liked -> numLikes
        liked -> numLikes + 1
        else -> (numLikes - 1).coerceAtLeast(0)
    }

/** 喜欢或取消喜欢以后的样子，点赞数跟着加减。 */
fun Video.withLiked(liked: Boolean): Video =
    if (liked == this.liked) this else copy(liked = liked, numLikes = numLikesWhen(liked))

/** 喜欢或取消喜欢以后的样子，点赞数跟着加减。 */
fun Image.withLiked(liked: Boolean): Image =
    if (liked == this.liked) this else copy(liked = liked, numLikes = numLikesWhen(liked))

fun Media.thumbnailUrl(): String =
    when (this) {
        is Video ->
            if (embedUrl != null) {
                val url = embedUrl.toHttpUrlOrNull()
                val id = url?.queryParameter("v") ?: url?.pathSegments?.lastOrNull() ?: ""
                "https://i.iwara.tv/image/embed/thumbnail/youtube/$id"
            } else
                run {
                    val id = this.thumbnail.toString().padStart(2, '0')
                    "https://i.iwara.tv/image/thumbnail/${file?.id}/thumbnail-$id.jpg"
                }
        is Image -> "https://i.iwara.tv/image/thumbnail/${thumbnail.id}/${thumbnail.name}"
    }

val Video.signature: String
    get() {
        val url = fileUrl?.toHttpUrl() ?: return ""
        val id = url.pathSegments.lastOrNull() ?: return ""
        val expire = url.queryParameter("expires") ?: return ""
        return "${id}_${expire}_mSvL05GfEmeEmsEYfGCnVpEjYgTJraJN"
            .toByteArray()
            .sha1()
            .toHex()
            .lowercase()
    }

val Video.formattedDuration: String?
    get() = (duration ?: file?.duration)?.let { formatDurationSeconds(it.toLong()) }
