package me.rerere.awara.ui.page.playlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Deferred
import me.rerere.awara.R
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader
import me.rerere.awara.ui.component.iwara.WaterfallOptions

private const val PLAYLIST_DETAIL_PAGE_KEY = "playlist.page"

/** 头部拼图保留的前排候选视频数，前几条被本地黑名单跳过时可顺延补满四格。 */
private const val MOSAIC_CANDIDATE_LIMIT = 12

/**
 * 播单详情 ViewModel：使用共享分页加载器同步维护播单信息、拼图封面候选与视频列表，
 * 跟随全站「瀑布 | 分页」设置并在 [SavedStateHandle] 中记住当前页码。
 */
class PlaylistDetailVM(
    private val savedStateHandle: SavedStateHandle,
    private val mediaRepo: MediaRepo,
    private val browseMode: BrowseModeStore,
    blocklist: UserBlocklist,
) : ViewModel() {
    val id = checkNotNull(savedStateHandle.get<String>("id"))

    var state by mutableStateOf(PlaylistDetailState())
        private set

    // 按请求页码暂存接口随页返回的播单摘要，避免并发恢复多页或旧请求取消前互相覆盖
    private val fetchedPlaylists = ConcurrentHashMap<Int, Playlist>()

    private val loader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.feed },
            updateState = { feed ->
                state = state.copy(feed = feed)
                if (feed.loadedPage != null) savedStateHandle[PLAYLIST_DETAIL_PAGE_KEY] = feed.page
            },
            fetchPage = { page ->
                val detail = mediaRepo.getPlaylistContent(id, page - 1)
                fetchedPlaylists[detail.page + 1] = detail.playlist
                Pager(
                    count = detail.count,
                    limit = detail.limit,
                    page = detail.page,
                    results = detail.results,
                )
            },
            onSuccess = { pager ->
                val resolvedPlaylist = fetchedPlaylists.remove(pager.page + 1) ?: state.playlist
                fetchedPlaylists.clear()
                // 仅在加载第 1 页时更新拼图候选；瀑布模式恢复后页时会把第 1～N 页合成一批返回，开头就是第 1 页
                val updatesHead =
                    pager.page == 0 ||
                        (state.feed.mode == BrowseMode.Waterfall && state.headVideos.isEmpty())
                state =
                    state.copy(
                        playlist = resolvedPlaylist,
                        headVideos =
                            if (updatesHead) pager.results.take(MOSAIC_CANDIDATE_LIMIT)
                            else state.headVideos,
                    )
            },
            waterfall =
                WaterfallOptions(
                    mode = browseMode.mode,
                    keyOf = { it.id },
                    isVisible = { !blocklist.hides(it.user?.id) },
                ),
        )

    init {
        loader.resume(savedStateHandle[PLAYLIST_DETAIL_PAGE_KEY] ?: 1)
    }

    /**
     * 切换全站共用的「瀑布 | 分页」浏览方式。
     *
     * @param mode 目标浏览方式，同步写入全局存储
     */
    fun selectBrowseMode(mode: BrowseMode) = browseMode.select(mode)

    /**
     * 跳转播单详情页码。
     *
     * @param page 从 1 开始的目标页码
     * @return 请求句柄；页码无效、与当前目标页一致或处于瀑布模式时返回 `null`
     */
    fun jumpToPage(page: Int) = loader.jumpPage(page)

    /**
     * 瀑布模式加载下一页视频。
     *
     * @return 请求句柄；无更多页、正在加载或处于分页模式时返回 `null`
     */
    fun loadNext(): Deferred<RefreshResult>? = loader.loadNext()

    /**
     * 加载播单详情与分页视频。
     *
     * @param force 为 `true` 时取消进行中的旧请求并重新加载
     * @param refresh 为 `true` 时按手势下拉刷新处理，失败回滚旧列表并通过返回值报告错误
     * @return 请求句柄；已有请求运行且未强制重入时返回 `null`
     */
    fun loadPlaylistDetail(
        force: Boolean = false,
        refresh: Boolean = false,
    ): Deferred<RefreshResult>? = loader.load(force = force, refresh = refresh)

    data class PlaylistDetailState(
        val playlist: Playlist? = null,
        val headVideos: List<Video> = emptyList(),
        val feed: PagedFeedState<Video> = PagedFeedState(),
    )
}
