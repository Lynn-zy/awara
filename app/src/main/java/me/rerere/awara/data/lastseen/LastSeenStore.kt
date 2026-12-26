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
    }
}

/**
 * 各个列表上次看到哪里，只保存在本机。
 *
 * 一次浏览期间，记录随着看到的作品往前推，[atVisitStart] 不变，所以分隔线不会动。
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
    private val startOfVisit = mutableMapOf<LastSeenList, LastSeen?>()
    private var leftAt: Instant? = null
    private val mutableVisit = MutableStateFlow(0)

    /** 第几次浏览。变了以后要重新读 [atVisitStart]。 */
    val visit: StateFlow<Int> = mutableVisit.asStateFlow()

    /** 这次浏览开始时的记录，分隔线按它显示；第一次使用时为空，整次浏览都不显示。 */
    fun atVisitStart(list: LastSeenList): LastSeen? {
        // 空记录也要记住，否则第一次浏览到一半会冒出分隔线
        if (list !in startOfVisit) startOfVisit[list] = read(list)
        return startOfVisit[list]
    }

    /**
     * 用户看到了这些作品，保存下来供下次浏览使用。
     *
     * @param publishedAt 屏幕上这一批作品各自的发布时间
     */
    fun markSeen(list: LastSeenList, publishedAt: List<Instant>) {
        // 先留住浏览开始时的记录，下面写入以后就读不到了
        atVisitStart(list)
        val updated = read(list).afterSeeing(publishedAt, now()) ?: return
        writeText(list.storageKey, JsonInstance.encodeToString(updated))
    }

    /** 应用退到后台时调用。 */
    fun onAppLeft() {
        leftAt = now()
    }

    /** 应用回到前台时调用，离开得够久就开始新的一次浏览。 */
    fun onAppReturned() {
        val left = leftAt ?: return
        leftAt = null
        if (!startsNewVisit(left, now())) return
        startOfVisit.clear()
        mutableVisit.value++
    }

    /** 保存的内容读不懂时当作没有记录。 */
    private fun read(list: LastSeenList): LastSeen? =
        readText(list.storageKey)
            .takeIf { it.isNotEmpty() }
            ?.let { runCatching { JsonInstance.decodeFromString<LastSeen>(it) }.getOrNull() }
}
