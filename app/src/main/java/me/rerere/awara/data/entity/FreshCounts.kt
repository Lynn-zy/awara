package me.rerere.awara.data.entity

/**
 * 从别的接口拿到的计数，比作品详情里的新。
 *
 * 详情接口的 `numLikes` 和 `numViews` 是缓存，能旧几个小时：刚发布的作品已经有几十个喜欢、几百次播放，
 * 详情里还是 0 和 1。
 *
 * @property otherLikes 除了自己还有多少人喜欢，没拿到时为空
 * @property views 播放或浏览次数，没拿到时为空
 */
data class FreshCounts(val otherLikes: Int? = null, val views: Int? = null) {
    /** [total] 个喜欢里 [includesMine] 有自己一个。来自喜欢名单，总是最新的。 */
    fun withLikes(total: Int, includesMine: Boolean) =
        copy(otherLikes = (total - if (includesMine) 1 else 0).coerceAtLeast(0))

    /** 作品列表里的 [listed]。它的喜欢数会晚几分钟，有喜欢名单的就不用它的。 */
    fun withListed(listed: Media): FreshCounts {
        val counts = if (otherLikes == null) withLikes(listed.numLikes, listed.liked) else this
        return counts.copy(views = listed.numViews)
    }

    internal fun likesOf(media: Media): Int =
        otherLikes?.let { it + if (media.liked) 1 else 0 } ?: media.numLikes

    /** 播放数只会变多，哪个大就是哪个新。 */
    internal fun viewsOf(media: Media): Int = maxOf(media.numViews, views ?: 0)
}

/** 换上更新的计数，喜欢数里算不算自己按 [Video.liked]。 */
fun Video.withCounts(counts: FreshCounts): Video =
    copy(numLikes = counts.likesOf(this), numViews = counts.viewsOf(this))

/** 换上更新的计数，喜欢数里算不算自己按 [Image.liked]。 */
fun Image.withCounts(counts: FreshCounts): Image =
    copy(numLikes = counts.likesOf(this), numViews = counts.viewsOf(this))
