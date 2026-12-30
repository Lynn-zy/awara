package me.rerere.awara.ui.page.index

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.rerere.awara.BuildConfig
import me.rerere.awara.R
import me.rerere.awara.data.dto.NotificationCounts
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.AppUpdateCheckResult
import me.rerere.awara.data.source.AppUpdateInfo
import me.rerere.awara.data.source.AppUpdatePreferences
import me.rerere.awara.data.source.UpdateAPI
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.DefaultWorkSortItems
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.component.iwara.PagedListLoader
import me.rerere.awara.ui.component.iwara.WaterfallOptions
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.normalizedFilters
import me.rerere.awara.ui.component.iwara.param.toParams

private const val TAG = "IndexVM"
private const val INDEX_PAGE_LIMIT = 24

/** 首页 ViewModel：通过三个独立 `PagedListLoader` 复用共享分页加载与下拉刷新状态机，同时托管计数与更新检测。 */
class IndexVM(
    private val userRepo: UserRepo,
    private val mediaRepo: MediaRepo,
    private val updateChecker: UpdateAPI,
    private val updatePreferences: AppUpdatePreferences,
    private val browseMode: BrowseModeStore,
    blocklist: UserBlocklist,
) : ViewModel() {
    var state by mutableStateOf(IndexState())
        private set

    private var countsJob: Job? = null

    private val waterfall =
        WaterfallOptions<Media>(
            mode = browseMode.mode,
            keyOf = { it.id },
            isVisible = { !blocklist.hides(it.user?.id) },
        )

    var videoSort: String by mutableStateOf(DefaultWorkSortItems.first().apiValue)
    val videoFilters: MutableList<FilterValue> = mutableStateListOf()

    var imageSort: String by mutableStateOf(DefaultWorkSortItems.first().apiValue)
    val imageFilters: MutableList<FilterValue> = mutableStateListOf()

    private val subscriptionLoader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.subscriptions },
            updateState = { state = state.copy(subscriptions = it) },
            fetchPage = { page ->
                val param =
                    mapOf(
                        "subscribed" to "true",
                        "limit" to INDEX_PAGE_LIMIT.toString(),
                        "page" to (page - 1).toString(),
                    )
                when (state.subscriptionType) {
                    SubscriptionType.VIDEO -> mediaRepo.getVideoList(param)
                    SubscriptionType.IMAGE -> mediaRepo.getImageList(param)
                }
            },
            waterfall = waterfall,
        )

    private val videoLoader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.videos },
            updateState = { state = state.copy(videos = it) },
            fetchPage = { page ->
                mediaRepo.getVideoList(
                    mapOf(
                        "limit" to INDEX_PAGE_LIMIT.toString(),
                        "page" to (page - 1).toString(),
                        "sort" to videoSort,
                    ) + videoFilters.toParams()
                )
            },
            waterfall = waterfall,
        )

    private val imageLoader =
        PagedListLoader(
            scope = viewModelScope,
            fallbackErrorResId = R.string.load_failed,
            getState = { state.images },
            updateState = { state = state.copy(images = it) },
            fetchPage = { page ->
                mediaRepo.getImageList(
                    mapOf(
                        "limit" to INDEX_PAGE_LIMIT.toString(),
                        "page" to (page - 1).toString(),
                        "sort" to imageSort,
                    ) + imageFilters.toParams()
                )
            },
            waterfall = waterfall,
        )

    init {
        loadVideoList()
        loadImageList()
        checkUpdate()
    }

    /**
     * 启动时按自动更新偏好异步查询 GitHub Releases 最新正式版本。
     *
     * 自动检查关闭时不发起网络请求；已忽略该版本（或更高版本）时不弹窗提醒。
     */
    internal fun checkUpdate(currentVersion: String = BuildConfig.VERSION_NAME) {
        if (!updatePreferences.isAutoCheckEnabled()) return
        viewModelScope.launch {
            when (val result = updateChecker.checkLatestUpdate(currentVersion)) {
                is AppUpdateCheckResult.Available -> {
                    val updateInfo = result.updateInfo
                    if (updatePreferences.shouldAutoPrompt(updateInfo)) {
                        state = state.copy(availableUpdate = updateInfo)
                        Log.i(TAG, "checkUpdate: new version found ${updateInfo.version}")
                    }
                }

                AppUpdateCheckResult.UpToDate -> Unit
                is AppUpdateCheckResult.Failed -> Log.w(TAG, "checkUpdate: ", result.cause)
            }
        }
    }

    /** 临时关闭当前更新弹窗，不写入版本忽略状态。 */
    fun dismissUpdateDialog() {
        if (state.availableUpdate != null) {
            state = state.copy(availableUpdate = null)
        }
    }

    /**
     * 忽略当前展示的新版本并关闭弹窗，返回被忽略的版本号供界面提示。
     */
    fun ignoreAvailableUpdate(): String? {
        val version = state.availableUpdate?.version ?: return null
        updatePreferences.ignoreVersion(version)
        state = state.copy(availableUpdate = null)
        return version
    }

    /** 切换「瀑布 | 分页」。这是全站共用的设置，别的列表也会跟着变。 */
    fun selectBrowseMode(mode: BrowseMode) = browseMode.select(mode)

    /** 加载当前页订阅流。 */
    fun loadSubscriptions(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        subscriptionLoader.load(force = force, refresh = refresh)

    /**
     * 首页显示时调用：账号换了就放弃上一个账号的请求和内容、加载新账号的订阅，没换只更新计数。
     *
     * @param userId 当前登录的账号，没登录时为空
     */
    fun syncAccount(userId: String?) {
        val switched = userId != state.accountId
        if (switched) {
            subscriptionLoader.cancel()
            state = state.forAccount(userId)
            if (userId != null) subscriptionLoader.reloadFromFirstPage()
        }
        countsJob?.cancel()
        countsJob = userId?.let { viewModelScope.launch { fetchCounts(it) } }
    }

    /**
     * 下拉刷新当前登录账号的关注、粉丝、好友与未读计数，仅原地更新数字不清空已有内容。
     *
     * 未登录、刷新中途切换/退出账号或被更新的一轮刷新取代时返回 [RefreshResult.Ignored]；
     * 部分或全部请求失败时保留已有数字并返回失败提示。
     */
    suspend fun refreshAccountCounts(): RefreshResult {
        val userId = state.accountId ?: return RefreshResult.Ignored
        countsJob?.cancel()
        val job = viewModelScope.async { fetchCounts(userId) }
        countsJob = job
        return try {
            job.await()
        } catch (cancel: CancellationException) {
            // 仅当调用方协程仍活跃、是内部任务被切号或新刷新取消时安静返回 Ignored；否则向调用方重抛取消
            currentCoroutineContext().ensureActive()
            RefreshResult.Ignored
        }
    }

    private suspend fun fetchCounts(userId: String): RefreshResult {
        return coroutineScope {
            suspend fun <T : Any> fetchOne(
                request: suspend () -> T,
                apply: IndexState.(T) -> IndexState,
            ): Boolean {
                val result = runAPICatching { request() }
                // 换了账号或又刷新了一次，这一轮就已经取消，迟到的结果不能再写回去
                currentCoroutineContext().ensureActive()
                if (result is APIResult.Success) state = state.apply(result.data)
                else Log.i(TAG, "fetchCounts: $result")
                return result is APIResult.Success
            }

            val followingOk = async {
                fetchOne({ userRepo.getFollowingCount(userId = userId) }) { copy(followingCount = it) }
            }
            val followerOk = async {
                fetchOne({ userRepo.getFollowerCount(userId = userId) }) { copy(followerCount = it) }
            }
            val friendsOk = async {
                fetchOne({ userRepo.getFriendCount(userId = userId) }) { copy(friendsCount = it) }
            }
            val unreadOk = async {
                fetchOne({ userRepo.getNotificationCounts() }) { copy(notificationCounts = it) }
            }

            val allSucceeded =
                awaitAll(followingOk, followerOk, friendsOk, unreadOk).all { it }
            if (allSucceeded) RefreshResult.Success
            else RefreshResult.Failure { AwaraText(stringResource(R.string.load_failed)) }
        }
    }

    /** 跳转订阅分页页码。 */
    fun jumpToSubscriptionPage(page: Int) = subscriptionLoader.jumpPage(page)

    /** 瀑布模式下接上订阅的下一页。 */
    fun loadNextSubscriptions() = subscriptionLoader.loadNext()

    /** 切换订阅流媒体类型，清掉另一种作品并从第 1 页重新加载。 */
    fun changeSubscriptionType(type: SubscriptionType) {
        if (type == state.subscriptionType) return
        state =
            state.copy(
                subscriptionType = type,
                subscriptions = state.subscriptions.copy(items = emptyList()),
            )
        subscriptionLoader.reloadFromFirstPage()
    }

    /** 加载首页视频列表。 */
    fun loadVideoList(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        videoLoader.load(force = force, refresh = refresh)

    /** 瀑布模式下接上视频的下一页。 */
    fun loadNextVideos() = videoLoader.loadNext()

    /** 加载首页图片列表。 */
    fun loadImageList(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? =
        imageLoader.load(force = force, refresh = refresh)

    /** 瀑布模式下接上图片的下一页。 */
    fun loadNextImages() = imageLoader.loadNext()

    /** 更新视频排序方式并回到第 1 页重新加载。 */
    fun updateVideoSort(sort: String) {
        videoSort = sort
        videoLoader.reloadFromFirstPage()
    }

    /** 跳转视频列表页码。 */
    fun updateVideoPage(page: Int) = videoLoader.jumpPage(page)

    /**
     * 原子应用新的视频筛选条件（自动去重并替换单值键），重置回第 1 页并强制重新加载。
     *
     * @param filters 抽屉确认提交的筛选条件列表
     * @return 请求协程句柄
     */
    fun applyVideoFilters(filters: List<FilterValue>): Deferred<RefreshResult>? {
        val normalized = filters.normalizedFilters()
        videoFilters.clear()
        videoFilters.addAll(normalized)
        return videoLoader.reloadFromFirstPage()
    }

    /** 更新图片排序方式并回到第 1 页重新加载。 */
    fun updateImageSort(sort: String) {
        imageSort = sort
        imageLoader.reloadFromFirstPage()
    }

    /** 跳转图片列表页码。 */
    fun updateImagePage(page: Int) = imageLoader.jumpPage(page)

    /**
     * 原子应用新的图片筛选条件（自动去重并替换单值键），重置回第 1 页并强制重新加载。
     *
     * @param filters 抽屉确认提交的筛选条件列表
     * @return 请求协程句柄
     */
    fun applyImageFilters(filters: List<FilterValue>): Deferred<RefreshResult>? {
        val normalized = filters.normalizedFilters()
        imageFilters.clear()
        imageFilters.addAll(normalized)
        return imageLoader.reloadFromFirstPage()
    }

    /** @property accountId 订阅和计数属于哪个账号，没登录时为空 */
    data class IndexState(
        val accountId: String? = null,
        val subscriptions: PagedFeedState<Media> = emptySubscriptions(BrowseMode.Paged),
        val subscriptionType: SubscriptionType = SubscriptionType.VIDEO,
        val videos: PagedFeedState<Video> =
            PagedFeedState(limit = INDEX_PAGE_LIMIT, allowProbeBeyondMaxPage = true),
        val images: PagedFeedState<Image> =
            PagedFeedState(limit = INDEX_PAGE_LIMIT, allowProbeBeyondMaxPage = true),
        val followingCount: Int? = null,
        val followerCount: Int? = null,
        val friendsCount: Int? = null,
        val notificationCounts: NotificationCounts = NotificationCounts(),
        val availableUpdate: AppUpdateInfo? = null,
    ) {
        /** [userId] 能看到的内容：账号不同时，只留下和账号无关的，上一个账号喜欢过哪些作品也不留。 */
        fun forAccount(userId: String?): IndexState =
            if (userId == accountId) {
                this
            } else {
                // 启动时先拿到列表、后认出账号，那时的列表就是这个账号的
                val hadAccount = accountId != null
                IndexState(
                    accountId = userId,
                    subscriptions = emptySubscriptions(subscriptions.mode),
                    videos =
                        if (hadAccount) videos.mapItems { it.copy(liked = false) } else videos,
                    images =
                        if (hadAccount) images.mapItems { it.copy(liked = false) } else images,
                    availableUpdate = availableUpdate,
                )
            }

        private companion object {
            fun <T> PagedFeedState<T>.mapItems(change: (T) -> T) = copy(items = items.map(change))

            fun emptySubscriptions(mode: BrowseMode) =
                PagedFeedState<Media>(
                    limit = INDEX_PAGE_LIMIT,
                    allowProbeBeyondMaxPage = true,
                    mode = mode,
                )
        }
    }

    enum class SubscriptionType(val id: Int) {
        VIDEO(R.string.video),
        IMAGE(R.string.image),
    }
}
