package me.rerere.awara.ui.page.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.filterBlockedWorks
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader
import me.rerere.awara.ui.component.iwara.WaterfallOptions

private const val PAGE_SIZE = 12
private const val REQUEST_MILLIS = 900L
private const val BLOCKED_AUTHOR = "作者甲"
private val PROLIFIC_AUTHOR_WORKS = 25..84

/** 实验页的一件作品；编号越大越新。 */
data class LabWork(val id: Int, val author: String)

/** 列表加载实验页：用模拟的服务端数据驱动真实的加载器。 */
class ListLabVM(private val browseMode: BrowseModeStore) : ViewModel() {
    // 作者甲连续发了 60 件，屏蔽后中间有好几页什么都不显示
    private var works =
        (120 downTo 1).map { id ->
            LabWork(id, if (id in PROLIFIC_AUTHOR_WORKS) BLOCKED_AUTHOR else "作者乙")
        }

    var feed by mutableStateOf(PagedFeedState<LabWork>(limit = PAGE_SIZE))
        private set

    var offline by mutableStateOf(false)
    var blocksAuthor by mutableStateOf(false)

    var oldestFirst by mutableStateOf(false)
        private set

    var requestCount by mutableIntStateOf(0)
        private set

    val visibleWorks: List<LabWork>
        get() = filterBlockedWorks(feed.items, blockedAuthors, LabWork::author)

    private val blockedAuthors: Set<String>
        get() = if (blocksAuthor) setOf(BLOCKED_AUTHOR) else emptySet()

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
                    isVisible = { it.author !in blockedAuthors },
                ),
        )

    init {
        loader.load()
    }

    fun selectMode(mode: BrowseMode) = browseMode.select(mode)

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
        works = (newest + 3 downTo newest + 1).map { LabWork(it, "作者乙") } + works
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
