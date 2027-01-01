package me.rerere.awara.ui.page.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Deferred
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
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

private const val FAVORITES_VIDEO_PAGE_KEY = "favorites.video_page"
private const val FAVORITES_IMAGE_PAGE_KEY = "favorites.image_page"

/**
 * 最爱页 ViewModel：分别维护视频与图片两份独立列表，共用全站「瀑布 | 分页」设置，
 * 并在 [SavedStateHandle] 中各自记住当前页码，系统回收后可回到原处。
 */
class FavoritesVM(
    private val savedStateHandle: SavedStateHandle,
    private val mediaRepo: MediaRepo,
    private val browseMode: BrowseModeStore,
    blocklist: UserBlocklist,
) : ViewModel() {
    var state by mutableStateOf(FavoritesState())
        private set

    private val videoLoader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.videos },
            updateState = { feed ->
                state = state.copy(videos = feed)
                savePage(FAVORITES_VIDEO_PAGE_KEY, feed)
            },
            fetchPage = { page ->
                val pager = mediaRepo.getFavoriteVideos(page - 1)
                // 收藏接口返回的嵌套作品可能未填 liked=true，规范化为已喜欢使卡片心形显示粉红并在取消后实时变白
                Pager(
                    count = pager.count,
                    limit = pager.limit,
                    page = pager.page,
                    results = pager.results.map { it.video.copy(liked = true) },
                )
            },
            waterfall =
                WaterfallOptions(
                    mode = browseMode.mode,
                    keyOf = { it.id },
                    isVisible = { !blocklist.hides(it.user?.id) },
                ),
        )

    private val imageLoader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.images },
            updateState = { feed ->
                state = state.copy(images = feed)
                savePage(FAVORITES_IMAGE_PAGE_KEY, feed)
            },
            fetchPage = { page ->
                val pager = mediaRepo.getFavoriteImages(page - 1)
                Pager(
                    count = pager.count,
                    limit = pager.limit,
                    page = pager.page,
                    results = pager.results.map { it.image.copy(liked = true) },
                )
            },
            waterfall =
                WaterfallOptions(
                    mode = browseMode.mode,
                    keyOf = { it.id },
                    isVisible = { !blocklist.hides(it.user.id) },
                ),
        )

    init {
        videoLoader.resume(savedStateHandle[FAVORITES_VIDEO_PAGE_KEY] ?: 1)
        imageLoader.resume(savedStateHandle[FAVORITES_IMAGE_PAGE_KEY] ?: 1)
    }

    /** 第一批未返回时不覆盖已保存页码，避免恢复途中再次被回收时丢失原页码。 */
    private fun savePage(key: String, feed: PagedFeedState<*>) {
        if (feed.loadedPage != null) savedStateHandle[key] = feed.page
    }

    /**
     * 切换全站共用的「瀑布 | 分页」浏览方式。
     *
     * @param mode 目标浏览方式，同步写入全局存储
     */
    fun selectBrowseMode(mode: BrowseMode) = browseMode.select(mode)

    /**
     * 跳转最爱视频页码。
     *
     * @param page 从 1 开始的目标页码
     * @return 请求句柄；页码无效、与当前目标页一致或处于瀑布模式时返回 `null`
     */
    fun jumpToVideoPage(page: Int) = videoLoader.jumpPage(page)

    /**
     * 跳转最爱图片页码。
     *
     * @param page 从 1 开始的目标页码
     * @return 请求句柄；页码无效、与当前目标页一致或处于瀑布模式时返回 `null`
     */
    fun jumpToImagePage(page: Int) = imageLoader.jumpPage(page)

    /**
     * 瀑布模式接载下一页最爱视频。
     *
     * @return 请求句柄；无更多页、正在加载或处于分页模式时返回 `null`
     */
    fun loadNextVideos(): Deferred<RefreshResult>? = videoLoader.loadNext()

    /**
     * 瀑布模式接载下一页最爱图片。
     *
     * @return 请求句柄；无更多页、正在加载或处于分页模式时返回 `null`
     */
    fun loadNextImages(): Deferred<RefreshResult>? = imageLoader.loadNext()

    /**
     * 加载最爱视频。
     *
     * @param force 为 `true` 时取消进行中的旧请求并重新加载
     * @param refresh 为 `true` 时按手势下拉刷新处理，失败回滚旧列表并通过返回值报告错误
     * @return 请求句柄；已有请求运行且未强制重入时返回 `null`
     */
    fun loadVideo(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        videoLoader.load(force = force, refresh = refresh)

    /**
     * 加载最爱图片。
     *
     * @param force 为 `true` 时取消进行中的旧请求并重新加载
     * @param refresh 为 `true` 时按手势下拉刷新处理，失败回滚旧列表并通过返回值报告错误
     * @return 请求句柄；已有请求运行且未强制重入时返回 `null`
     */
    fun loadImages(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        imageLoader.load(force = force, refresh = refresh)

    data class FavoritesState(
        val videos: PagedFeedState<Video> = PagedFeedState(),
        val images: PagedFeedState<Image> = PagedFeedState(),
    )
}
