package me.rerere.awara.data.lastseen

import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import me.rerere.awara.util.JsonInstance

/**
 * 单独记录上次看到哪里的一个列表。
 *
 * @param name 列表的名字，会写进保存用的键，定下以后不能改
 * @param accountId 内容因账号而异的列表填账号 id，每个账号各记各的；谁看都一样的列表不填
 */
data class LastSeenList(val name: String, val accountId: String? = null) {
    internal val storageKey = listOfNotNull("feed.last_seen", name, accountId).joinToString(".")

    companion object {
        val DiscoverVideos = LastSeenList("discover_videos")
        val DiscoverImages = LastSeenList("discover_images")

        fun subscribedVideos(accountId: String) = LastSeenList("subscribed_videos", accountId)

        fun subscribedImages(accountId: String) = LastSeenList("subscribed_images", accountId)
    }
}

/**
 * 各个列表上次看到哪里，只保存在本机。
 *
 * 记录随着看到的作品往前推，分隔线只在两种时候移到记录的位置：开始新的一次浏览，或者列表里来了新作品。
 * 这个对象随应用启动创建，重新启动应用就是新的一次浏览。只在主线程使用。
 *
 * @param readText 按键读取保存的内容，没有保存过时返回空字符串
 * @param writeText 按键保存
 */
class LastSeenStore(
    private val readText: (key: String) -> String,
    private val writeText: (key: String, text: String) -> Unit,
    private val now: () -> Instant = Instant::now,
) {
    /**
     * 一个列表在这次浏览里的情况。
     *
     * @property divider 见 [LastSeenStore.divider]
     * @property newestLoadedAt 加载过的作品里最新一部的发布时间，比它新的才是新来的
     * @property newPages 从第 1 页起已经知道有几页全是新作品，按筛选条件 [conditions] 数的
     */
    private class ListVisit(var divider: LastSeen?) {
        var newestLoadedAt: Instant? = null
        var conditions: Any? = null
        var newPages = 0
    }

    private val listVisits = mutableMapOf<LastSeenList, ListVisit>()
    private var leftAt: Instant? = null
    private val mutableVisit = MutableStateFlow(0)

    /** 第几次浏览。变了以后要重新读 [divider] 和 [boundary]。 */
    val visit: StateFlow<Int> = mutableVisit.asStateFlow()

    /** 分隔线标的是哪一次看到的；第一次使用、还没来过新作品时为空，不显示分隔线。 */
    fun divider(list: LastSeenList): LastSeen? = visitOf(list).divider

    /**
     * 列表换上了一批作品，里面有新来的就把分隔线移到它们下面。
     *
     * 要赶在 [markSeen] 记下这批作品之前调用。
     *
     * @param newestWorkAt 这批作品里最新一部的发布时间，完全隐藏的不算
     */
    fun onWorksLoaded(list: LastSeenList, newestWorkAt: Instant) {
        val visit = visitOf(list)
        val newestLoadedAt = visit.newestLoadedAt
        if (newestLoadedAt != null && newestWorkAt <= newestLoadedAt) return
        visit.newestLoadedAt = newestWorkAt
        val seen = read(list) ?: return
        // 位置没变就留着原来的时间：隔了很久回来刷新，要看的是离开的时间
        if (seen.newestWorkAt == visit.divider?.newestWorkAt) return
        visit.divider = seen.copy(seenAt = now())
        visit.newPages = 0
    }

    /**
     * 分隔线放在哪一部作品前面。
     *
     * @param works 正显示的一页，瀑布模式下是已经接上的全部
     * @param page [works] 是第几页，瀑布模式下是 1
     * @param conditions 筛选条件，变了以后页码对应的内容也变了
     * @return 没有分隔线，或分界不在这一页时为空
     */
    fun <T> boundary(
        list: LastSeenList,
        works: List<T>,
        page: Int,
        conditions: Any,
        publishedAt: (T) -> Instant,
    ): T? {
        val visit = visitOf(list)
        val lastSeen = visit.divider ?: return null
        if (visit.conditions != conditions) {
            visit.conditions = conditions
            visit.newPages = 0
        }
        visit.newPages = lastSeen.newPagesAfter(visit.newPages, works, page, publishedAt)
        return lastSeen.firstSeenWork(works, page, visit.newPages, publishedAt)
    }

    /**
     * 用户看到了一些作品，保存下来供下次浏览使用。
     *
     * @param newestWorkAt 屏幕上显示过的作品里最新一部的发布时间
     */
    fun markSeen(list: LastSeenList, newestWorkAt: Instant) {
        // 分隔线取的是浏览开始时的记录，下面写入以后就读不到了
        visitOf(list)
        val updated = read(list).afterSeeing(newestWorkAt, now())
        writeText(list.storageKey, JsonInstance.encodeToString(updated))
    }

    /** 重新打开应用时调用，开始新的一次浏览。 */
    fun startVisit() {
        leftAt = null
        listVisits.clear()
        mutableVisit.value++
    }

    /** 应用退到后台时调用。 */
    fun onAppLeft() {
        leftAt = now()
    }

    /** 应用回到前台时调用，离开得够久就开始新的一次浏览。 */
    fun onAppReturned() {
        val left = leftAt ?: return
        leftAt = null
        if (startsNewVisit(left, now())) startVisit()
    }

    private fun visitOf(list: LastSeenList) = listVisits.getOrPut(list) { ListVisit(read(list)) }

    /** 保存的内容读不懂时当作没有记录。 */
    private fun read(list: LastSeenList): LastSeen? =
        readText(list.storageKey)
            .takeIf { it.isNotEmpty() }
            ?.let { runCatching { JsonInstance.decodeFromString<LastSeen>(it) }.getOrNull() }
}
