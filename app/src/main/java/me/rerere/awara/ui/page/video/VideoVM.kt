package me.rerere.awara.ui.page.video

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.download.VideoDownloadStatus
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.FreshCounts
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.withCounts
import me.rerere.awara.data.entity.withLiked
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.repo.VideoComments
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.component.iwara.comment.CommentThreads
import me.rerere.awara.ui.component.player.PlayerState

class VideoVM(
    savedStateHandle: SavedStateHandle,
    internal val mediaRepo: MediaRepo,
    userRepo: UserRepo,
    commentRepo: CommentRepo,
    appDatabase: AppDatabase,
    private val downloadStorage: DownloadStorage,
    private val downloadManager: DownloadManager,
    browseMode: BrowseModeStore,
    userBlocker: UserBlocker,
) : ViewModel() {
    val id = checkNotNull(savedStateHandle.get<String>("id"))

    /** 打开页面时带过来的视频宽高，没有带就是未知 */
    internal val initialSize =
        PlayerState.VideoSize(
            width = savedStateHandle.get<Int>("width") ?: 0,
            height = savedStateHandle.get<Int>("height") ?: 0,
        )

    var state by mutableStateOf(VideoState())
        private set

    val events = MutableSharedFlow<VideoEvent>()

    /** 点赞列表抽屉内关注/取关失败通知，由抽屉自带的提示条展示。 */
    internal val likesFollowFailures = MutableSharedFlow<LikesFollowFailure>(extraBufferCapacity = 4)

    /** 点赞列表翻页失败的一次性通知，避免关闭重开时误弹旧错。 */
    internal val likesPageFailures = MutableSharedFlow<LikesPageFailure>(extraBufferCapacity = 2)

    /** 视频下面的评论 */
    val comments =
        CommentThreads(
            scope = viewModelScope,
            source = VideoComments(commentRepo, id),
            browseMode = browseMode,
            blocklist = userBlocker.blocklist,
            savedState = savedStateHandle,
        )

    /** 标签上的评论数。以评论接口的总数为准，视频信息里的可能过时；两边都还没到时为空 */
    val commentCount: Int?
        get() = comments.count ?: state.details.displayVideo?.numComments?.coerceAtLeast(0)

    /** 简介已经显示过。进出全屏、切标签时页面会重新组合，要记在这里才不会丢 */
    internal var isIntroShown by mutableStateOf(false)

    /** 页面显示期间有过没登录的时候，登录完成后要把内容换成这个账号的 */
    private var needsAccountRefresh = false

    private val historyRecorder = VideoHistoryRecorder(appDatabase)

    private val playbackSession =
        VideoPlaybackSessionHandler(
            videoId = id,
            mediaRepo = mediaRepo,
            userRepo = userRepo,
            appDatabase = appDatabase,
            downloadStorage = downloadStorage,
            readDetails = { state.details },
            updateDetails = { transform ->
                state = state.copy(details = transform(state.details))
            },
        )

    private val socialActions: VideoSocialActionDelegate =
        VideoSocialActionDelegate(
            videoId = id,
            mediaRepo = mediaRepo,
            userRepo = userRepo,
            scope = viewModelScope,
            readState = { state },
            updateState = { transform -> state = transform(state) },
            onLikesFollowFailed = { failure -> likesFollowFailures.emit(failure) },
            onLikesPageFailed = { failure -> likesPageFailures.emit(failure) },
        )

    private val reactions: VideoReactionDelegate =
        VideoReactionDelegate(
            videoId = id,
            mediaRepo = mediaRepo,
            userRepo = userRepo,
            scope = viewModelScope,
            readState = { state },
            updateState = { transform -> state = transform(state) },
            emitEvent = { event -> events.emit(event) },
        )

    private val around =
        VideoAroundDelegate(
            videoId = id,
            mediaRepo = mediaRepo,
            userRepo = userRepo,
            scope = viewModelScope,
            readState = { state },
            updateState = { transform -> state = transform(state) },
        )

    init {
        viewModelScope.launch {
            userBlocker.unfollowed.collect { userId ->
                reactions.onUnfollowed(userId)
                socialActions.syncUserFollowing(userId, following = false, clearPending = true)
            }
        }
        viewModelScope.launch {
            downloadManager.observeVideoStatus(id).collect { state = state.copy(download = it) }
        }
        getVideo()
        comments.load()
        loadPlaylistForVideo()
    }

    /** 加载视频本地/在线播放决策与远端元数据，并同步拉取相关推荐视频。 */
    fun getVideo() {
        val started =
            playbackSession.loadVideo(
                scope = viewModelScope,
                onOnlineMetadataReady = {
                    around.loadAuthor()
                    around.loadLikeCount()
                },
                onRecordHistory = {
                    historyRecorder.recordAsync(viewModelScope, id) { state.details }
                },
            )
        if (started) around.loadRelated()
    }

    /** 加载失败后重试。本地文件照常播放，只重新去拿站上的信息。断网时一起失败的播单和评论也补上。 */
    fun retryDetails() {
        if (state.details is VideoDetailsState.Local) {
            playbackSession.reloadOnlineMetadata(viewModelScope) { loadAroundVideo() }
        } else {
            getVideo()
            loadPlaylistForVideo()
        }
        comments.loadIfMissing()
    }

    /** 下拉刷新简介：视频信息、作者的其他视频、类似视频和所在播单都换新的，没加载出来的评论也补上，播放不中断。 */
    suspend fun refreshDetails(): RefreshResult {
        val result = reactions.keepDuring(playbackSession::refreshDetails)
        if (result == RefreshResult.Success) {
            loadAroundVideo()
            comments.loadIfMissing()
        }
        return result
    }

    private fun loadAroundVideo() {
        around.loadAuthor()
        around.loadLikeCount()
        around.loadRelated()
        socialActions.loadPlaylistForVideo()
    }

    /** 重新加载作者的其他视频和粉丝数。 */
    fun loadAuthor() = around.loadAuthor()

    /** 重新加载类似视频。 */
    fun loadRelatedVideos() = around.loadRelated()

    /**
     * 页面显示时和登录状态变了时调用。登录完成得比页面晚时，喜欢、关注和播单要换成这个账号的：
     * 在这个页面上点「喜欢」去登录再回来，或者应用被系统回收后回来、登录还在恢复。
     *
     * @param isLoggedIn 登录已经完成，请求会带上账号。正在恢复登录时还不算
     */
    fun syncLogin(isLoggedIn: Boolean) {
        if (!isLoggedIn) {
            needsAccountRefresh = true
            return
        }
        if (!needsAccountRefresh) return
        needsAccountRefresh = false
        viewModelScope.launch {
            // 登录恢复得比视频快时，正在加载的还是没带账号的请求，等它完了再换
            snapshotFlow { state.details.isLoading }.first { !it }
            when (state.details) {
                // 私享视频登录后可能就能看了
                is VideoDetailsState.Online.Private,
                is VideoDetailsState.Online.Failed -> retryDetails()
                else -> refreshDetails()
            }
        }
    }

    /** 抽屉内保存或新建播单后同步最新播单归属，及时更新详情页「播单」按钮状态。 */
    fun onPlaylistsUpdated(playlists: List<Playlist>) = socialActions.onPlaylistsUpdated(playlists)

    /** 加载当前视频所属的轻量播放列表信息。 */
    fun loadPlaylistForVideo() = socialActions.loadPlaylistForVideo()

    /** 喜欢或取消喜欢，[VideoState.shownVideo] 立刻变。 */
    fun likeOrUnlike() = reactions.likeOrUnlike()

    /** 打开点赞列表抽屉时从第 1 页刷新，若上次停在后面页则先复位避免闪烁旧页。 */
    fun openVideoLikes() = socialActions.openVideoLikes()

    /** 分页加载点赞当前视频的用户列表。 */
    fun loadVideoLikes(page: Int = 1, force: Boolean = false) =
        socialActions.loadVideoLikes(page = page, force = force)

    /**
     * 在点赞列表抽屉中切换指定用户的关注状态。
     * 若该用户即当前视频作者，复用作者唯一的 [OptimisticSwitch]，避免点赞列表与作者卡片并发竞态。
     */
    fun toggleLikedUserFollow(user: User) {
        if (user.id == state.details.followableAuthor?.id) {
            reactions.followOrUnfollow()
        } else {
            socialActions.toggleLikedUserFollow(user)
        }
    }

    /** 点赞列表中指定用户当前应显示的关注态（若是当前视频作者则直接共享作者实时状态）。 */
    internal fun isLikedUserFollowing(user: User): Boolean =
        if (user.id == state.details.followableAuthor?.id) {
            state.isFollowing
        } else {
            state.videoLikes.isFollowing(user)
        }

    /** 关注或取消关注作者，[VideoState.isFollowing] 立刻变。 */
    fun followOrUnfollow() = reactions.followOrUnfollow()

    /** 传输层鉴权失败时只刷新相同文件和画质，不更新 urls 以免重建媒体、丢失已有缓冲。 */
    internal suspend fun refreshPlaybackSource(oldUrl: String): String? =
        playbackSession.refreshPlaybackSource(oldUrl)

    /**
     * 按需拉取在线清晰度地址；若当前缓存的视频 `fileUrl` 已失效或为空，则先刷新视频详情再重试解析。
     *
     * @param announcesFailure 没拿到时发 [VideoEvent.SourceFailed]。自己会显示原因的地方不用
     */
    fun requestOnlineUrls(announcesFailure: Boolean = false) {
        // 第一次没拿到播放地址时还没进历史，补拿到以后要接上
        val isFirstSource = state.details is VideoDetailsState.Online.PartialSourceError
        playbackSession.requestOnlineUrls(
            scope = viewModelScope,
            onSuccess = {
                if (isFirstSource) historyRecorder.recordAsync(viewModelScope, id) { state.details }
            },
            onFailure = { reason ->
                if (announcesFailure) events.emit(VideoEvent.SourceFailed(reason.orEmpty()))
            },
        )
    }

    /**
     * 把 [video] 的 [file] 这一档加入下载任务。
     *
     * @return 没加进去的原因，加进去了为空
     */
    suspend fun download(video: Video, file: VideoFile): UiText? =
        try {
            downloadManager.enqueue(video, file, downloadStorage.directoryUri())
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            UiText.fromException(failure)
        }

    /** 在存在本地下载记录时切换到在线播放模式。 */
    fun selectOnlinePlayback() = playbackSession.selectPlaybackMode(useLocal = false)

    /** 在存在本地下载记录时切回本地文件播放模式。 */
    fun selectLocalPlayback() = playbackSession.selectPlaybackMode(useLocal = true)

    /** 在线清晰度地址解析或刷新状态。 */
    sealed interface OnlineUrlsState {
        val urls: List<VideoFile>

        val isLoading: Boolean
            get() = this is Loading

        val errorOrNull: String?
            get() = (this as? Failed)?.reason

        data object Idle : OnlineUrlsState {
            override val urls: List<VideoFile> = emptyList()
        }

        data class Loading(override val urls: List<VideoFile> = emptyList()) : OnlineUrlsState

        data class Loaded(override val urls: List<VideoFile>) : OnlineUrlsState

        data class Failed(
            val reason: String?,
            override val urls: List<VideoFile> = emptyList(),
        ) : OnlineUrlsState
    }

    /** 视频详情与本地/在线播放决策的统一密封状态模型。 */
    sealed interface VideoDetailsState {
        /** 是否仍处于页面主加载流程中。 */
        val isLoading: Boolean
            get() = false

        /** 仅当远端视频元数据完整且非离线回退/删除/私密态时返回非空视频实体，供交互动作与评论写操作判定。 */
        val interactiveVideo: Video?
            get() = null

        val offlineDeletedAuthor: User?
            get() = null

        /** 用于页面标题、封面与尺寸展示的视频元数据。 */
        val displayVideo: Video?
            get() = interactiveVideo

        /** 若本地已下载且文件可访问则返回本地下载记录。 */
        val localDownload: DownloadItem?
            get() = null

        /** 当前播放器是否激活本地离线文件路径。 */
        val isLocalPlayback: Boolean
            get() = false

        /** 本地下载记录存在但物理文件不可访问时的提示标记。 */
        val localFileUnavailable: Boolean
            get() = false

        /** 在线清晰度解析状态。 */
        val onlineUrlsState: OnlineUrlsState
            get() = OnlineUrlsState.Idle

        /** 当前可用的在线视频清晰度文件列表。 */
        val urls: List<VideoFile>
            get() = onlineUrlsState.urls

        /** 返回应用了视频实体变换后的最新状态副本。 */
        fun withUpdatedVideo(transform: (Video) -> Video): VideoDetailsState =
            when (this) {
                is Local ->
                    when (metadata) {
                        is Local.Metadata.OnlineReady ->
                            copy(metadata = metadata.copy(video = transform(metadata.video)))
                        else -> this
                    }
                is Online.Loaded -> copy(video = transform(video))
                is Online.PartialSourceError -> copy(video = transform(video))
                else -> this
            }

        /** 返回应用了最新在线清晰度解析状态后的状态副本；若成功加载且原处于源地址错误态则自动收敛为已就绪。 */
        fun withUrlsState(newUrlsState: OnlineUrlsState): VideoDetailsState =
            when (this) {
                is Local ->
                    when (metadata) {
                        is Local.Metadata.OnlineReady ->
                            copy(metadata = metadata.copy(urlsState = newUrlsState))
                        else -> this
                    }
                is Online.Loaded -> copy(onlineUrlsState = newUrlsState)
                is Online.PartialSourceError ->
                    if (newUrlsState is OnlineUrlsState.Loaded) {
                        Online.Loaded(
                            localFileUnavailable = localFileUnavailable,
                            video = video,
                            onlineUrlsState = newUrlsState,
                        )
                    } else {
                        copy(onlineUrlsState = newUrlsState)
                    }
                else -> this
            }

        data object Idle : VideoDetailsState

        data class Loading(override val localFileUnavailable: Boolean = false) : VideoDetailsState {
            override val isLoading: Boolean = true
        }

        /** 本地已下载文件可播放时的组合态（起播后按远端详情结果收敛为在线联动或离线回退）。 */
        data class Local(
            val item: DownloadItem,
            val playingLocal: Boolean = true,
            val metadata: Metadata = Metadata.Loading,
        ) : VideoDetailsState {
            override val isLoading: Boolean
                get() = metadata is Metadata.Loading

            override val localDownload: DownloadItem
                get() = item

            override val isLocalPlayback: Boolean
                get() = playingLocal

            override val interactiveVideo: Video?
                get() = (metadata as? Metadata.OnlineReady)?.video

            override val offlineDeletedAuthor: User?
                get() =
                    ((metadata as? Metadata.OfflineFallback)?.status as?
                            LocalOfflineStatus.VideoDeleted)
                        ?.author

            override val onlineUrlsState: OnlineUrlsState
                get() = (metadata as? Metadata.OnlineReady)?.urlsState ?: OnlineUrlsState.Idle

            sealed interface Metadata {
                data object Loading : Metadata

                data class OnlineReady(
                    val video: Video,
                    val urlsState: OnlineUrlsState = OnlineUrlsState.Idle,
                ) : Metadata

                data class OfflineFallback(
                    val status: LocalOfflineStatus,
                ) : Metadata
            }
        }

        /** 无本地可用文件时的纯在线详情与播放源状态分支。 */
        sealed interface Online : VideoDetailsState {
            data class Loaded(
                override val localFileUnavailable: Boolean,
                val video: Video,
                override val onlineUrlsState: OnlineUrlsState,
            ) : Online {
                override val interactiveVideo: Video
                    get() = video
            }

            data class PartialSourceError(
                override val localFileUnavailable: Boolean,
                val video: Video,
                val errorReason: String?,
                override val onlineUrlsState: OnlineUrlsState = OnlineUrlsState.Idle,
            ) : Online {
                override val interactiveVideo: Video
                    get() = video
            }

            data class Private(
                override val localFileUnavailable: Boolean,
                val privateUser: User?,
                val errorReason: String?,
            ) : Online

            data class Failed(
                override val localFileUnavailable: Boolean,
                val isOnlineRemoved: Boolean,
                val errorReason: String?,
            ) : Online
        }
    }

    /** 点赞当前视频的用户分页展示状态。 */
    data class VideoLikesState(
        val users: List<User> = emptyList(),
        val page: Int = 1,
        val loadedPage: Int? = null,
        val pageRevision: Int = 0,
        val totalCount: Int = 0,
        val pageSize: Int = VIDEO_LIKES_PAGE_LIMIT,
        val loading: Boolean = false,
        val error: UiText? = null,
        val failedPage: Int? = null,
        val wantedFollowByUserId: Map<String, Boolean> = emptyMap(),
    ) {
        /** 结合总数与每页条数计算总页数，最小为 1。 */
        val totalPages: Int
            get() = if (totalCount <= 0) 1 else ((totalCount - 1) / pageSize) + 1

        /** 返回用户在点赞列表界面上应显示的关注状态（优先反映未决点击意图）。 */
        fun isFollowing(user: User): Boolean = wantedFollowByUserId[user.id] ?: user.following
    }

    data class VideoState(
        val details: VideoDetailsState = VideoDetailsState.Idle,
        val relatedVideos: VideoSection = VideoSection.Waiting,
        val authorVideos: VideoSection = VideoSection.Waiting,
        /** 作者的粉丝数，还没到时为空 */
        val followers: FollowerCount? = null,
        /** 比 [details] 里新的喜欢数和播放数 */
        val counts: FreshCounts = FreshCounts(),
        /** 刚点了喜欢或取消喜欢、服务器还没答复时，用户想要的样子 */
        val wantedLike: Boolean? = null,
        /** 刚点了关注或取消关注、服务器还没答复时，用户想要的样子 */
        val wantedFollow: Boolean? = null,
        val videoLikes: VideoLikesState = VideoLikesState(),
        val download: VideoDownloadStatus = VideoDownloadStatus(),
        val playlist: List<Playlist> = emptyList(),
    ) {
        /** 界面上的视频信息，喜欢按用户刚点的算 */
        val shownVideo: Video?
            get() = details.displayVideo?.let { it.withLiked(wantedLike ?: it.liked).withCounts(counts) }

        /** 有没有关注作者，按用户刚点的算 */
        val isFollowing: Boolean
            get() = wantedFollow ?: (details.followableAuthor?.following == true)

        /** 界面上的粉丝数，按用户刚点的算。没拿到时为空 */
        val shownFollowers: Int?
            get() {
                val confirmed = details.followableAuthor?.following == true
                val delta = if (isFollowing == confirmed) 0 else if (isFollowing) 1 else -1
                return followers?.changedBy(delta)?.count
            }

        /** 简介里的几段都加载完了，列表不会再变长 */
        val introSettled: Boolean
            get() =
                details.interactiveVideo == null ||
                    relatedVideos !is VideoSection.Waiting && authorVideos !is VideoSection.Waiting
    }

    sealed class VideoEvent {
        /** @property liked 本来要改成什么样 */
        data class LikeFailed(val liked: Boolean, val reason: UiText) : VideoEvent()

        /** @property following 本来要改成什么样 */
        data class FollowFailed(val following: Boolean, val reason: UiText) : VideoEvent()

        /** 在播放器里换画质时没拿到播放地址 */
        data class SourceFailed(val reason: String) : VideoEvent()
    }

    companion object {
        internal const val VIDEO_LIKES_PAGE_LIMIT = 20
    }
}
