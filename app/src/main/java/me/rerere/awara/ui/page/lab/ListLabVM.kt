package me.rerere.awara.ui.page.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader
import me.rerere.awara.ui.component.iwara.WaterfallOptions

private const val PAGE_SIZE = 12
private const val REQUEST_MILLIS = 900L
private const val NEWEST_WORK = 120
private val PROLIFIC_AUTHOR_WORKS = 25..84

/** 「上次看到这里」显示在这一件前面 */
internal const val LAB_LAST_SEEN_WORK = 113

private val SAMPLE_TITLES =
    listOf(
        "霓虹反射布光研究 · 夜景舞台",
        "【MMD】ヒバナ 4K 60fps 舞台灯光版，镜头和布料都重新做过一遍",
        "Rainy Street",
        "雨の日の帰り道",
        "Cloth simulation study in Blender, long take with volumetric fog",
    )

private val PROLIFIC_AUTHOR = labUser("作者甲")
private val OTHER_AUTHOR = labUser("名字特别特别长的作者乙_Official")

/** 实验页的一件作品；编号越大越新。既能当视频也能当图片显示。 */
data class LabWork(val id: Int, val author: User, val createdAt: Instant) {
    val video =
        Video(
            id = id.toString(),
            title = title,
            liked = false,
            numComments = 0,
            numLikes = id * 37,
            numViews = 0,
            body = null,
            createdAt = createdAt,
            updatedAt = createdAt,
            deletedAt = null,
            slug = null,
            user = author,
            tags = emptyList(),
            private = id % 9 == 0,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = null,
            fileUrl = null,
            thumbnail = 0,
            duration = id * 11,
        )

    val image =
        Image(
            id = id.toString(),
            title = title,
            liked = false,
            numComments = 0,
            numLikes = id * 37,
            numViews = 0,
            body = null,
            createdAt = createdAt,
            updatedAt = createdAt,
            deletedAt = null,
            slug = null,
            user = author,
            tags = emptyList(),
            numImages = id % 4 + 1,
            rating = "general",
            files = emptyList(),
            thumbnail =
                File(
                    id = "",
                    mime = "",
                    name = "",
                    path = "",
                    type = "",
                    width = 900,
                    height = 700 + id * 97 % 700,
                ),
        )

    private val title
        get() = "$id · ${SAMPLE_TITLES[id % SAMPLE_TITLES.size]}"
}

/** 列表加载实验页：用模拟的服务端数据驱动真实的加载器和列表。 */
class ListLabVM(private val browseMode: BrowseModeStore) : ViewModel() {
    private val now = Instant.now()
    val lastSeenAt: Instant = now - Duration.ofDays(1)

    // 作者甲连续发了 60 件，屏蔽后中间有好几页什么都不显示
    private var works =
        (NEWEST_WORK downTo 1).map { id ->
            work(id, if (id in PROLIFIC_AUTHOR_WORKS) PROLIFIC_AUTHOR else OTHER_AUTHOR)
        }

    /** 只在这一页用的黑名单，不碰用户自己的 */
    val blocklist = UserBlocklist(readText = { "" }, writeText = {})

    var feed by mutableStateOf(PagedFeedState<LabWork>(limit = PAGE_SIZE))
        private set

    var offline by mutableStateOf(false)
    var showsImages by mutableStateOf(false)
    var showsLastSeen by mutableStateOf(false)

    var oldestFirst by mutableStateOf(false)
        private set

    var requestCount by mutableIntStateOf(0)
        private set

    private val loader =
        PagedListLoader(
            scope = viewModelScope,
            getState = { feed },
            updateState = { feed = it },
            fetchPage = ::fetchPage,
            waterfall =
                WaterfallOptions(
                    mode = browseMode.mode,
                    keyOf = LabWork::id,
                    isVisible = { !blocklist.isBlocked(it.author.id) },
                ),
        )

    init {
        loader.load()
    }

    fun selectMode(mode: BrowseMode) = browseMode.select(mode)

    fun toggleBlock() {
        if (blocklist.isBlocked(PROLIFIC_AUTHOR.id)) blocklist.unblock(PROLIFIC_AUTHOR.id)
        else blocklist.block(PROLIFIC_AUTHOR)
    }

    fun retry() = loader.load(force = true)

    fun refresh(): Deferred<RefreshResult>? = loader.load(refresh = true)

    fun jumpPage(page: Int) = loader.jumpPage(page)

    fun loadNext() = loader.loadNext()

    /** 换排序，回到第 1 页重新加载。 */
    fun toggleSort() {
        oldestFirst = !oldestFirst
        loader.reloadFromFirstPage()
    }

    /** 服务端多了 3 件新作品，后面每一页都往后错 3 件；不主动刷新列表。 */
    fun publishNewWorks() {
        val newest = works.maxOf { it.id }
        works = (newest + 3 downTo newest + 1).map { work(it, OTHER_AUTHOR) } + works
    }

    /** 越旧的作品间隔越久，最早的一件在一年多以前 */
    private fun work(id: Int, author: User): LabWork {
        val age = (NEWEST_WORK - id).coerceAtLeast(0).toLong()
        return LabWork(id, author, createdAt = now - Duration.ofHours(age * age))
    }

    private suspend fun fetchPage(page: Int): Pager<LabWork> {
        requestCount++
        delay(REQUEST_MILLIS)
        if (offline) throw IOException("模拟断网")
        val sorted = if (oldestFirst) works.sortedBy { it.id } else works
        return Pager(
            count = sorted.size,
            limit = PAGE_SIZE,
            page = page - 1,
            results = sorted.drop((page - 1) * PAGE_SIZE).take(PAGE_SIZE),
        )
    }
}

internal fun labUser(name: String) =
    User(
        id = name,
        username = name,
        name = name,
        createdAt = Instant.EPOCH,
        deletedAt = null,
        followedBy = false,
        following = false,
        friend = false,
        premium = false,
        role = "user",
        seenAt = null,
        updatedAt = Instant.EPOCH,
        avatar = null,
    )
