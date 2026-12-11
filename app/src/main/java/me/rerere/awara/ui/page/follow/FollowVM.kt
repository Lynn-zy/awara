package me.rerere.awara.ui.page.follow

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Deferred
import me.rerere.awara.R
import me.rerere.awara.data.entity.Follower
import me.rerere.awara.data.entity.Following
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader

/**
 * 关注/粉丝列表页面的标签定义，统一管理路由 `tab` 查询参数与 `HorizontalPager` 页索引映射。
 *
 * @property routeParam 路由查询参数 `tab` 的规范值
 * @property pageIndex 对应分页容器的 0 基页索引
 */
enum class FollowTab(val routeParam: String, val pageIndex: Int) {
    FOLLOWING(routeParam = "following", pageIndex = 0),
    FOLLOWER(routeParam = "follower", pageIndex = 1);

    /**
     * 构造跳转到目标用户关注/粉丝页并默认定位到当前标签的路由地址。
     *
     * @param userId 目标用户 ID
     * @return 完整导航路由字符串
     */
    fun route(userId: String): String = "user/${Uri.encode(userId)}/follow?tab=$routeParam"

    companion object {
        /**
         * 根据路由查询参数解析初始标签；缺失或非法值默认回退至 [FOLLOWING]。
         *
         * @param raw 路由查询参数 `tab` 原始值
         * @return 对应的 [FollowTab] 枚举值
         */
        fun fromRouteParam(raw: String?): FollowTab =
            values().firstOrNull { it.routeParam.equals(raw, ignoreCase = true) } ?: FOLLOWING
    }
}

/** 关注与粉丝列表 ViewModel，使用共享分页加载器管理双栏分页。 */
class FollowVM(
    savedStateHandle: SavedStateHandle,
    private val userRepo: UserRepo,
) : ViewModel() {
    private val userId = checkNotNull(savedStateHandle.get<String>("userId"))

    /** 由路由查询参数 `tab` 决定的初始分页索引（`0` 为关注，`1` 为粉丝）。 */
    val initialTabIndex: Int = FollowTab.fromRouteParam(savedStateHandle.get<String>("tab")).pageIndex

    var state by mutableStateOf(FollowState())
        private set

    private val followingLoader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.following },
            updateState = { state = state.copy(following = it) },
            fetchPage = { page -> userRepo.getFollowing(userId, page - 1) },
        )

    private val followerLoader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.follower },
            updateState = { state = state.copy(follower = it) },
            fetchPage = { page -> userRepo.getFollowers(userId, page - 1) },
        )

    init {
        loadFollowing()
        loadFollower()
    }

    /** 跳转关注列表页码。 */
    fun jumpToFollowingPage(page: Int) = followingLoader.jumpPage(page)

    /** 加载关注用户分页。 */
    fun loadFollowing(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        followingLoader.load(force = force, refresh = refresh)

    /** 跳转粉丝列表页码。 */
    fun jumpToFollowerPage(page: Int) = followerLoader.jumpPage(page)

    /** 加载粉丝用户分页。 */
    fun loadFollower(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        followerLoader.load(force = force, refresh = refresh)

    data class FollowState(
        val following: PagedFeedState<Following> = PagedFeedState(),
        val follower: PagedFeedState<Follower> = PagedFeedState(),
    )
}
