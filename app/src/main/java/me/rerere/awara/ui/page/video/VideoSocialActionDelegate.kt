package me.rerere.awara.ui.page.video

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.onError
import me.rerere.awara.data.source.onException
import me.rerere.awara.data.source.onSuccess
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.page.video.VideoVM.VideoState

private const val TAG = "VideoSocialAction"

/** 在离线视频被删除但作者仍存活的详情态下切换作者关注标记。 */
internal fun toggleOfflineDeletedAuthorFollowing(
    details: VideoDetailsState,
    following: Boolean,
): VideoDetailsState {
    val currentLocal = details as? VideoDetailsState.Local ?: return details
    val currentAuthor = currentLocal.offlineDeletedAuthor ?: return details
    return currentLocal.copy(
        metadata =
            VideoDetailsState.Local.Metadata.OfflineFallback(
                status = LocalOfflineStatus.VideoDeleted(currentAuthor.copy(following = following))
            )
    )
}

/** 按关键词过滤播单列表（大小写不敏感包含匹配，空关键词返回原列表）。 */
internal fun filterPlaylistsByQuery(
    playlists: List<Playlist>,
    query: String,
): List<Playlist> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return playlists
    return playlists.filter { it.title.contains(trimmed, ignoreCase = true) }
}

/** 生成指定播单增减当前视频后的乐观状态副本。 */
internal fun applyPlaylistMembershipDelta(
    playlists: List<Playlist>,
    playlistId: String,
    added: Boolean,
): List<Playlist> =
    playlists.map { item ->
        if (item.id != playlistId) {
            item
        } else {
            val wasAdded = item.added == true
            val delta =
                when {
                    !wasAdded && added -> 1
                    wasAdded && !added -> -1
                    else -> 0
                }
            item.copy(
                added = added,
                numVideos = (item.numVideos + delta).coerceAtLeast(0),
            )
        }
    }

/**
 * 封装视频详情页的推荐列表加载、作者更多视频、点赞、关注与播单成员维护逻辑。
 */
internal class VideoSocialActionDelegate(
    private val videoId: String,
    private val mediaRepo: MediaRepo,
    private val userRepo: UserRepo,
    private val scope: CoroutineScope,
    private val readState: () -> VideoState,
    private val updateState: ((VideoState) -> VideoState) -> Unit,
    private val emitEvent: suspend (VideoEvent) -> Unit = {},
) {
    private var userMoreVideosJob: Job? = null
    private var videoLikesJob: Job? = null
    private var playlistMutationVersion = 0L

    fun loadRelatedVideos() {
        scope.launch {
            runAPICatching { mediaRepo.getRelatedVideos(videoId) }
                .onSuccess { pager ->
                    updateState { current ->
                        current.copy(
                            relatedVideos = pager.results.filter { video -> video.id != videoId }
                        )
                    }
                }
                .onError { Log.w(TAG, "getRelatedVideos: $it") }
                .onException {
                    if (it.exception is CancellationException) throw it.exception
                    Log.w(TAG, "getRelatedVideos: ${it.exception}")
                }
            updateState { it.copy(relatedVideosSettled = true) }
        }
    }

    /** 加载作者更多视频；仅在线完整详情可用时发起请求。 */
    fun loadUserMoreVideos() {
        userMoreVideosJob?.cancel()
        val video = readState().details.interactiveVideo
        val userId =
            video?.user?.takeIf { it.deletedAt == null }?.id?.takeIf { it.isNotBlank() }
        if (userId == null) {
            updateState {
                it.copy(
                    userMoreVideos = emptyList(),
                    userMoreVideosLoading = false,
                    userMoreVideosError = null,
                )
            }
            return
        }
        updateState { it.copy(userMoreVideosLoading = true, userMoreVideosError = null) }
        userMoreVideosJob =
            scope.launch {
                try {
                    runAPICatching {
                            mediaRepo.getVideoList(
                                mapOf("user" to userId, "limit" to "6", "exclude" to videoId)
                            )
                        }
                        .onSuccess { pager ->
                            if (readState().details.interactiveVideo?.user?.id == userId) {
                                updateState {
                                    it.copy(
                                        userMoreVideos =
                                            pager.results.filter { item -> item.id != videoId },
                                        userMoreVideosError = null,
                                    )
                                }
                            }
                        }
                        .onError { error ->
                            Log.w(TAG, "loadUserMoreVideos: $error")
                            if (readState().details.interactiveVideo?.user?.id == userId) {
                                updateState { it.copy(userMoreVideosError = error.message) }
                            }
                        }
                        .onException { exception ->
                            if (exception.exception is CancellationException) {
                                throw exception.exception
                            }
                            Log.w(TAG, "loadUserMoreVideos: ${exception.exception}")
                            if (readState().details.interactiveVideo?.user?.id == userId) {
                                val reason =
                                    exception.exception.message
                                        ?: exception.exception.javaClass.simpleName
                                updateState { it.copy(userMoreVideosError = reason) }
                            }
                        }
                } finally {
                    if (isActive) {
                        updateState { it.copy(userMoreVideosLoading = false) }
                    }
                }
            }
    }

    fun likeOrUnlike() {
        val targetVideo = readState().details.interactiveVideo ?: return
        scope.launch {
            updateState { it.copy(likeLoading = true) }
            runAPICatching {
                    if (targetVideo.liked) {
                        mediaRepo.unlikeVideo(targetVideo.id)
                    } else {
                        mediaRepo.likeVideo(targetVideo.id)
                    }
                    updateState { current ->
                        val nextLiked = !targetVideo.liked
                        val delta = if (nextLiked) 1 else -1
                        current.copy(
                            details =
                                current.details.withUpdatedVideo { video ->
                                    video.copy(
                                        liked = nextLiked,
                                        numLikes = (video.numLikes + delta).coerceAtLeast(0),
                                    )
                                },
                            // 点赞状态变更后复位页码与已加载标记，防止重开抽屉时停留在已越界的旧页
                            videoLikes = current.videoLikes.copy(page = 1, loadedPage = null),
                        )
                    }
                }
                .onError { Log.w(TAG, "likeOrUnlike(error): $it") }
                .onException {
                    if (it.exception is CancellationException) throw it.exception
                    Log.w(TAG, "likeOrUnlike(exception)", it.exception)
                }
            updateState { it.copy(likeLoading = false) }
        }
    }

    /** 关注或取消关注视频作者；成功后局部翻转关注状态，不触发整页重载。 */
    fun followOrUnfollow() {
        if (readState().followLoading) return
        val details = readState().details
        val interactiveAuthor = details.interactiveVideo?.user?.takeIf { it.deletedAt == null }
        val author =
            interactiveAuthor
                ?: details.offlineDeletedAuthor?.takeIf { it.deletedAt == null }
                ?: return
        val nextFollowing = !author.following
        scope.launch {
            updateState { it.copy(followLoading = true) }
            try {
                runAPICatching {
                        if (author.following) {
                            userRepo.unfollowUser(author.id)
                        } else {
                            userRepo.followUser(author.id)
                        }
                    }
                    .onSuccess {
                        updateState { current ->
                            val updatedDetails =
                                if (interactiveAuthor != null) {
                                    current.details.withUpdatedVideo { video ->
                                        video.copy(
                                            user = video.user?.copy(following = nextFollowing)
                                        )
                                    }
                                } else {
                                    toggleOfflineDeletedAuthorFollowing(
                                        current.details,
                                        nextFollowing,
                                    )
                                }
                            current.copy(details = updatedDetails)
                        }
                    }
                    .onError { Log.w(TAG, "followOrUnfollow(error): $it") }
                    .onException {
                        if (it.exception is CancellationException) throw it.exception
                        Log.w(TAG, "followOrUnfollow(exception)", it.exception)
                    }
            } finally {
                updateState { it.copy(followLoading = false) }
            }
        }
    }

    /**
     * 创建新的播放列表；[addCurrentVideo] 为 true 时自动将当前视频加入刚创建的播单。
     *
     * 实际网络与状态更新运行在 ViewModel 作用域内，关闭抽屉不会中断后续自动加入当前视频流程。
     *
     * @return 创建请求本身是否成功（供弹窗决定是否收起输入框与清空文本）
     */
    suspend fun createPlaylist(title: String, addCurrentVideo: Boolean = true): Boolean {
        val trimmed = title.trim()
        if (trimmed.isEmpty() || readState().playlistCreating) return false
        return scope
            .async {
                updateState { it.copy(playlistCreating = true) }
                try {
                    var createdPlaylist: Playlist? = null
                    runAPICatching { mediaRepo.createPlaylist(trimmed) }
                        .onSuccess { createdPlaylist = it }
                        .onError { error ->
                            Log.w(TAG, "createPlaylist(error): $error")
                            emitEvent(VideoEvent.PlaylistCreateFailed(error.message))
                        }
                        .onException { exception ->
                            if (exception.exception is CancellationException) throw exception.exception
                            Log.w(TAG, "createPlaylist(exception)", exception.exception)
                            emitEvent(VideoEvent.PlaylistCreateFailed(exception.exception.message))
                        }

                    val created = createdPlaylist ?: return@async false
                    playlistMutationVersion++
                    val shouldAdd = addCurrentVideo && readState().details.interactiveVideo != null
                    if (!shouldAdd) {
                        insertOrUpdatePlaylistTop(created.copy(added = false))
                        emitEvent(
                            VideoEvent.PlaylistCreated(
                                title = created.title,
                                addedCurrentVideo = false,
                            )
                        )
                        return@async true
                    }

                    var addedOk = false
                    runAPICatching { mediaRepo.addVideoToPlaylist(created.id, videoId) }
                        .onSuccess { addedOk = true }
                        .onError { Log.w(TAG, "autoAddToCreatedPlaylist(error): $it") }
                        .onException { exception ->
                            if (exception.exception is CancellationException) throw exception.exception
                            Log.w(TAG, "autoAddToCreatedPlaylist(exception)", exception.exception)
                        }

                    playlistMutationVersion++
                    if (addedOk) {
                        insertOrUpdatePlaylistTop(
                            created.copy(added = true, numVideos = maxOf(created.numVideos, 1))
                        )
                        emitEvent(
                            VideoEvent.PlaylistCreated(
                                title = created.title,
                                addedCurrentVideo = true,
                            )
                        )
                    } else {
                        insertOrUpdatePlaylistTop(created.copy(added = false))
                        emitEvent(VideoEvent.PlaylistCreatedButAddFailed(title = created.title))
                    }
                    true
                } finally {
                    updateState { it.copy(playlistCreating = false) }
                }
            }
            .await()
    }

    /** 加载当前视频所属的轻量播放列表；存在并发写操作或代次落后时跳过覆写以免覆盖最新状态。 */
    fun loadPlaylistForVideo() {
        val showInitialLoading = readState().playlist.isEmpty()
        val requestVersion = playlistMutationVersion
        scope.launch {
            if (showInitialLoading) {
                updateState { it.copy(playlistInitialLoading = true, playlistLoadError = null) }
            }
            try {
                runAPICatching { mediaRepo.getLightPlaylist(videoId) }
                    .onSuccess { playlists ->
                        Log.i(TAG, "loadPlaylistForVideo: ${playlists.size} items")
                        updateState { current ->
                            if (
                                requestVersion != playlistMutationVersion ||
                                    current.playlistPendingIds.isNotEmpty()
                            ) {
                                current.copy(playlistLoadError = null)
                            } else {
                                current.copy(playlist = playlists, playlistLoadError = null)
                            }
                        }
                    }
                    .onError { error ->
                        Log.w(TAG, "loadPlaylistForVideo: $error")
                        updateState { it.copy(playlistLoadError = error.message) }
                    }
                    .onException { exception ->
                        if (exception.exception is CancellationException) throw exception.exception
                        Log.w(TAG, "loadPlaylistForVideo: ${exception.exception}")
                        val reason =
                            exception.exception.message ?: exception.exception.javaClass.simpleName
                        updateState { it.copy(playlistLoadError = reason) }
                    }
            } finally {
                if (showInitialLoading) {
                    updateState { it.copy(playlistInitialLoading = false) }
                }
            }
        }
    }

    /**
     * 单行乐观切换当前视频与指定播单的归属关系：
     * 立即更新当前行并锁定该行防连点，不阻塞其他播单操作；若请求失败则精确回滚该行并发出失败事件。
     */
    fun updatePlaylistMembership(playlistId: String, add: Boolean) {
        readState().details.interactiveVideo ?: return
        val snapshot = readState()
        if (playlistId in snapshot.playlistPendingIds) return
        val target = snapshot.playlist.firstOrNull { it.id == playlistId } ?: return
        val previousAdded = target.added == true
        val previousNumVideos = target.numVideos
        val actionName = if (add) "addVideoToPlaylist" else "removeVideoFromPlaylist"

        playlistMutationVersion++
        updateState { current ->
            current.copy(
                playlist = applyPlaylistMembershipDelta(current.playlist, playlistId, add),
                playlistPendingIds = current.playlistPendingIds + playlistId,
            )
        }

        scope.launch {
            var failed = false
            try {
                runAPICatching {
                        // 保留 MediaRepo 当前参数位置契约：首位传 playlistId、次位传 videoId
                        if (add) {
                            mediaRepo.addVideoToPlaylist(playlistId, videoId)
                        } else {
                            mediaRepo.removeVideoFromPlaylist(playlistId, videoId)
                        }
                    }
                    .onSuccess { Log.i(TAG, "$actionName: $playlistId") }
                    .onError {
                        failed = true
                        Log.w(TAG, "$actionName(error): $it")
                    }
                    .onException {
                        if (it.exception is CancellationException) throw it.exception
                        failed = true
                        Log.w(TAG, "$actionName(exception)", it.exception)
                    }
                if (failed) {
                    updateState { current ->
                        current.copy(
                            playlist =
                                current.playlist.map { item ->
                                    if (item.id == playlistId) {
                                        item.copy(
                                            added = previousAdded,
                                            numVideos = previousNumVideos,
                                        )
                                    } else {
                                        item
                                    }
                                }
                        )
                    }
                    emitEvent(VideoEvent.PlaylistToggleFailed(title = target.title, added = add))
                }
            } finally {
                updateState { current ->
                    current.copy(playlistPendingIds = current.playlistPendingIds - playlistId)
                }
            }
        }
    }

    /**
     * 分页加载点赞当前视频的用户列表；[force] 为 false 且目标页已加载时跳过重复请求。
     *
     * 请求进行中不提前覆盖当前展示页码，失败时保留既有页码与用户列表并暴露错误供重试。
     */
    fun loadVideoLikes(page: Int = 1, force: Boolean = false) {
        val targetPage = page.coerceAtLeast(1)
        val currentLikes = readState().videoLikes
        if (!force && currentLikes.loadedPage == targetPage && currentLikes.error == null) {
            return
        }
        videoLikesJob?.cancel()
        updateState { current ->
            current.copy(
                videoLikes =
                    current.videoLikes.copy(
                        loading = true,
                        error = null,
                    )
            )
        }
        videoLikesJob =
            scope.launch {
                try {
                    runAPICatching {
                            mediaRepo.getVideoLikes(
                                id = videoId,
                                page = targetPage - 1,
                                limit = currentLikes.pageSize,
                            )
                        }
                        .onSuccess { pager ->
                            updateState { current ->
                                current.copy(
                                    videoLikes =
                                        current.videoLikes.copy(
                                            users = pager.results.map { it.user },
                                            page = targetPage,
                                            loadedPage = targetPage,
                                            totalCount = pager.count.coerceAtLeast(0),
                                            pageSize = pager.limit.takeIf { it > 0 } ?: current.videoLikes.pageSize,
                                            error = null,
                                        )
                                )
                            }
                        }
                        .onError { error ->
                            Log.w(TAG, "loadVideoLikes: $error")
                            updateState { current ->
                                current.copy(
                                    videoLikes =
                                        current.videoLikes.copy(
                                            page = current.videoLikes.loadedPage ?: 1,
                                            error = error.message,
                                        )
                                )
                            }
                        }
                        .onException { exception ->
                            if (exception.exception is CancellationException) {
                                throw exception.exception
                            }
                            Log.w(TAG, "loadVideoLikes: ${exception.exception}")
                            val reason =
                                exception.exception.message
                                    ?: exception.exception.javaClass.simpleName
                            updateState { current ->
                                current.copy(
                                    videoLikes =
                                        current.videoLikes.copy(
                                            page = current.videoLikes.loadedPage ?: 1,
                                            error = reason,
                                        )
                                )
                            }
                        }
                } finally {
                    if (isActive) {
                        updateState { current ->
                            current.copy(videoLikes = current.videoLikes.copy(loading = false))
                        }
                    }
                }
            }
    }

    private fun insertOrUpdatePlaylistTop(playlist: Playlist) {
        updateState { current ->
            val rest = current.playlist.filterNot { it.id == playlist.id }
            current.copy(playlist = listOf(playlist) + rest, playlistLoadError = null)
        }
    }
}
