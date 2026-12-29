package me.rerere.awara.ui.component.iwara.comment

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import me.rerere.awara.data.source.Pager

/** 数总数的时候又有人发评论，最多重新数几次 */
private const val MAX_RECOUNTS = 3

/**
 * 把「最早的在第 1 页」的接口，翻成「最新的在第 1 页」。
 *
 * 从最后一条往前数，每页照样是满的。跨着网站两页的时候两页一起拿。
 *
 * @param keyOf 用来认出同一条
 * @param fetch 请求网站的某一页，页码从 1 开始
 */
internal class NewestFirstPages<T>(
    private val keyOf: (T) -> Any,
    private val fetch: suspend (page: Int) -> Pager<T>,
) {
    /** 网站一页有几条，请求过一次才知道 */
    private var limit = 0

    /** 拿到过的每一条在网站上排第几，从 0 数，0 是最早的 */
    private val positions = mutableMapOf<Any, Int>()

    /**
     * 请求第 [page] 页，1 是最新的。
     *
     * @param knownTotal 现在知道一共有多少条。和网站对不上时按网站的重新数；不知道时先请求一次
     */
    suspend fun load(page: Int, knownTotal: Int?): Pager<T> {
        var total = knownTotal.takeIf { limit > 0 }
        repeat(MAX_RECOUNTS) {
            val probe = if (total == null) fetch(1) else null
            if (probe != null) limit = probe.limit
            val counted = total ?: requireNotNull(probe).count
            val until = counted - (page - 1) * limit
            val from = (until - limit).coerceAtLeast(0)
            val found = slice(from, until, counted, probe)
            if (found.count == counted || it == MAX_RECOUNTS - 1) return found
            total = found.count
        }
        error("上面最后一次一定会返回")
    }

    /**
     * 接着 [last] 往更早的方向拿一页。
     *
     * 按它的位置接着数，不按页码：中间发了新评论、删了几条、切换过浏览方式，都不会漏掉。
     *
     * @param last 现在显示着的最旧一条
     */
    suspend fun loadOlderThan(last: T, knownTotal: Int): Pager<T> {
        // 刚发的不是从网站拿的，没有位置。剩下的都是刚发的，就从最新的重新拿，重复的由列表去掉
        val until = positions[keyOf(last)] ?: knownTotal
        return slice((until - limit).coerceAtLeast(0), until, knownTotal, probe = null)
    }

    /** 网站上从 [from] 到 [until]（不含）的这一段，新的在前。 */
    private suspend fun slice(from: Int, until: Int, total: Int, probe: Pager<T>?): Pager<T> {
        if (until <= from) return Pager(total, limit, 0, emptyList())
        val pages = from / limit + 1..(until - 1) / limit + 1
        val loaded = coroutineScope {
            pages
                .map { page -> async { if (page == 1 && probe != null) probe else fetch(page) } }
                .awaitAll()
        }
        val items =
            pages.zip(loaded).flatMap { (page, pager) ->
                val start = (page - 1) * limit
                pager.results
                    .onEachIndexed { index, item -> positions[keyOf(item)] = start + index }
                    .filterIndexed { index, _ -> start + index in from until until }
            }
        return Pager(loaded.last().count, limit, 0, items.asReversed())
    }
}
