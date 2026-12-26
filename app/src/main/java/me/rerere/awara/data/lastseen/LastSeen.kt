package me.rerere.awara.data.lastseen

import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable
import me.rerere.awara.util.InstantSerializer

/** 离开应用超过这么久再回来，算新的一次浏览 */
private val VISIT_TIMEOUT = Duration.ofMinutes(30)

/**
 * 一个列表上次看到哪里。
 *
 * @property newestWorkAt 看到过的作品里最新一部的发布时间，新旧作品按它划分
 * @property seenAt 上次浏览的时间，显示在分隔线上
 */
@Serializable
data class LastSeen(
    @Serializable(with = InstantSerializer::class) val newestWorkAt: Instant,
    @Serializable(with = InstantSerializer::class) val seenAt: Instant,
)

/** 离开应用后再回来，算不算新的一次浏览。 */
fun startsNewVisit(leftAt: Instant, returnedAt: Instant): Boolean =
    Duration.between(leftAt, returnedAt) > VISIT_TIMEOUT

/**
 * 看到一些作品之后的记录。位置只往新的方向移动，翻看旧作品时只更新浏览时间。
 *
 * @receiver 原来的记录，第一次使用时为空
 * @param publishedAt 看到的作品各自的发布时间；一部都没有时记录不变
 */
fun LastSeen?.afterSeeing(publishedAt: List<Instant>, now: Instant): LastSeen? {
    val newest = publishedAt.maxOrNull() ?: return this
    return LastSeen(newestWorkAt = maxOf(newest, this?.newestWorkAt ?: newest), seenAt = now)
}

/**
 * 分界在哪一部作品前面，它上面都是上次浏览之后发布的。
 *
 * @param works 正显示的一页，从新到旧；瀑布模式下是已经接上的全部，算第 1 页
 * @param page [works] 是第几页，从 1 开始
 * @param newPages 已经知道有几页全是新作品，见 [newPagesAfter]
 * @return 分界不在这一页时为空
 */
fun <T> LastSeen.firstSeenWork(
    works: List<T>,
    page: Int,
    newPages: Int,
    publishedAt: (T) -> Instant,
): T? {
    val newWorks = countThroughLastNew(works, publishedAt)
    // 整页都看过时，分界在这一页最上面还是在更前面的页里，要看前一页是不是全是新作品
    if (newWorks == 0 && page - 1 > newPages) return null
    return works.getOrNull(newWorks)
}

/**
 * 看完一页之后，已经知道从第 1 页起连着有几页全是新作品。
 *
 * 换了筛选条件，页码对应的内容就变了，要从 0 重新数。
 *
 * @param known 看这一页之前的结果，开始时是 0
 */
fun <T> LastSeen.newPagesAfter(
    known: Int,
    works: List<T>,
    page: Int,
    publishedAt: (T) -> Instant,
): Int {
    val isAllNew = works.isNotEmpty() && countThroughLastNew(works, publishedAt) == works.size
    return if (isAllNew) maxOf(known, page) else known
}

/** 到最后一部新作品为止有几部。不从第一部旧作品断开，顺序和发布时间万一对不上，新作品也不会落到分隔线下面。 */
private fun <T> LastSeen.countThroughLastNew(works: List<T>, publishedAt: (T) -> Instant): Int =
    works.indexOfLast { publishedAt(it) > newestWorkAt } + 1
