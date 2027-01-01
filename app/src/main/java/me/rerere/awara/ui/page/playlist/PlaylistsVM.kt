package me.rerere.awara.ui.page.playlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Deferred
import me.rerere.awara.R
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.LocalizedException
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader
import me.rerere.awara.ui.component.iwara.WaterfallOptions

private const val PLAYLISTS_PAGE_KEY = "playlists.page"
private const val RESOLVED_USER_ID_KEY = "playlists.resolved_user_id"

/**
 * 播单列表 ViewModel：同时支持 `playlists/{userId}` 与 `user/{username}/playlists` 两种路由，
 * 跟随全站浏览模式并在 [SavedStateHandle] 中保留当前页码与解析后的用户 ID。
 */
class PlaylistsVM(
    private val savedStateHandle: SavedStateHandle,
    private val mediaRepo: MediaRepo,
    private val userRepo: UserRepo,
    browseMode: BrowseModeStore,
) : ViewModel() {
    private val username = savedStateHandle.get<String>("username")
    private var resolvedUserId =
        savedStateHandle.get<String>("userId") ?: savedStateHandle.get<String>(RESOLVED_USER_ID_KEY)

    var state by mutableStateOf(PlaylistsState())
        private set

    private val loader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.feed },
            updateState = { feed ->
                state = state.copy(feed = feed)
                if (feed.loadedPage != null) savedStateHandle[PLAYLISTS_PAGE_KEY] = feed.page
            },
            fetchPage = { page ->
                val userId = resolveUserId()
                mediaRepo.getPlaylists(userId = userId, page = page - 1)
            },
            waterfall = WaterfallOptions(mode = browseMode.mode, keyOf = { it.id }),
        )

    init {
        loader.resume(savedStateHandle[PLAYLISTS_PAGE_KEY] ?: 1)
    }

    /** 按直传 ID 或用户名解析目标用户 ID 并缓存，系统回收后直接复用。 */
    private suspend fun resolveUserId(): String {
        resolvedUserId?.takeIf { it.isNotBlank() }?.let { return it }
        val targetUsername =
            username?.takeIf { it.isNotBlank() }
                ?: throw LocalizedException(R.string.user_not_found)
        val profile = userRepo.getProfile(targetUsername)
        val userId = profile.user?.id ?: throw LocalizedException(R.string.user_not_found)
        resolvedUserId = userId
        savedStateHandle[RESOLVED_USER_ID_KEY] = userId
        return userId
    }

    /**
     * 跳转播单列表页码。
     *
     * @param page 从 1 开始的目标页码
     * @return 请求句柄；页码无效、与当前目标页一致或处于瀑布模式时返回 `null`
     */
    fun jumpToPage(page: Int) = loader.jumpPage(page)

    /**
     * 瀑布模式接载下一页播单。
     *
     * @return 请求句柄；无更多页、正在加载或处于分页模式时返回 `null`
     */
    fun loadNext(): Deferred<RefreshResult>? = loader.loadNext()

    /**
     * 重新加载播单列表。
     *
     * @param force 为 `true` 时取消进行中的旧请求并重新加载
     * @param refresh 为 `true` 时按手势下拉刷新处理，失败回滚旧列表并通过返回值报告错误
     * @return 请求句柄；已有请求运行且未强制重入时返回 `null`
     */
    fun loadPlaylist(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        loader.load(force = force, refresh = refresh)

    data class PlaylistsState(val feed: PagedFeedState<Playlist> = PagedFeedState())
}
