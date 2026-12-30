package me.rerere.awara.ui.page.video

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.onError
import me.rerere.awara.data.source.onException
import me.rerere.awara.data.source.onSuccess
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.ui.component.iwara.OptimisticSwitch
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.page.video.VideoVM.VideoState

private const val TAG = "VideoSocialAction"

/** 点赞列表抽屉内某次关注/取消关注请求失败的通知。 */
internal data class LikesFollowFailure(
    val following: Boolean,
    val reason: UiText,
)

/** 点赞列表在已有旧页数据时翻页失败的一次性通知。 */
internal data class LikesPageFailure(
    val targetPage: Int,
    val reason: UiText,
)

/**
 * 封装视频详情页的播单预拉同步、点赞用户分页列表与点赞列表内的乐观关注。
 *
 * 播单的编辑、差量提交与新建统一由共享组件 [me.rerere.awara.ui.component.iwara.SaveToPlaylistSheet] 承担，
 * 本协作者仅负责详情页预拉与状态回写，以及点赞列表分页与按用户独立的 [OptimisticSwitch]。
 */
internal class VideoSocialActionDelegate(
    private val videoId: String,
    private val mediaRepo: MediaRepo,
    private val userRepo: UserRepo,
    private val scope: CoroutineScope,
    private val readState: () -> VideoState,
    private val updateState: ((VideoState) -> VideoState) -> Unit,
    private val onLikesFollowFailed: suspend (LikesFollowFailure) -> Unit = {},
    private val onLikesPageFailed: suspend (LikesPageFailure) -> Unit = {},
) {
    private var videoLikesJob: Job? = null
    private var playlistMutationVersion = 0L

    /** 每个用户已确认的关注状态；翻页后仍保留，确保在途 [OptimisticSwitch] 不丢失基准态。 */
    private val confirmedFollowByUserId = mutableMapOf<String, Boolean>()
    private val followSwitches = mutableMapOf<String, OptimisticSwitch>()

    /** 抽屉保存或新建播单后写回详情页已确认播单列表，并推进代次防止早先的预拉响应覆盖。 */
    fun onPlaylistsUpdated(playlists: List<Playlist>) {
        playlistMutationVersion++
        updateState { current -> current.copy(playlist = playlists) }
    }

    /** 加载当前视频所属的轻量播放列表（驱动详情页「播单」按钮高亮）；代次落后时跳过覆写。 */
    fun loadPlaylistForVideo() {
        val requestVersion = playlistMutationVersion
        scope.launch {
            runAPICatching { mediaRepo.getLightPlaylist(videoId) }
                .onSuccess { playlists ->
                    Log.i(TAG, "loadPlaylistForVideo: ${playlists.size} items")
                    updateState { current ->
                        if (requestVersion != playlistMutationVersion) current
                        else current.copy(playlist = playlists)
                    }
                }
                .onError { error -> Log.w(TAG, "loadPlaylistForVideo: $error") }
                .onException { exception ->
                    if (exception.exception is CancellationException) throw exception.exception
                    Log.w(TAG, "loadPlaylistForVideo: ${exception.exception}")
                }
        }
    }

    /**
     * 打开点赞列表抽屉时重置到第 1 页并重新请求，避免闪烁旧页、残留旧滚动位置或断网重开错报「翻页失败」。
     */
    fun openVideoLikes() {
        updateState { current ->
            current.copy(
                videoLikes =
                    current.videoLikes.copy(
                        users = emptyList(),
                        page = 1,
                        loadedPage = null,
                        loading = true,
                        error = null,
                        failedPage = null,
                    )
            )
        }
        loadVideoLikes(page = 1, force = true)
    }

    /**
     * 分页加载点赞当前视频的用户列表。
     *
     * 翻页请求期间保留旧页数据与旧页码，失败时保留旧页并通过 [onLikesPageFailed] 发出一次性翻页失败通知。
     *
     * @param page 1 基目标页码
     * @param force 为 false 且目标页已加载无误时跳过重复请求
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
                        failedPage = null,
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
                            val users = pager.results.map { it.user }
                            val pendingIds = readState().videoLikes.wantedFollowByUserId.keys
                            val mergedUsers =
                                users.map { user ->
                                    if (user.id in pendingIds && user.id in confirmedFollowByUserId) {
                                        // 保持与 OptimisticSwitch 基准态一致，避免在途失败时回退到新旧分叉的状态
                                        user.copy(following = confirmedFollowByUserId.getValue(user.id))
                                    } else {
                                        confirmedFollowByUserId[user.id] = user.following
                                        user
                                    }
                                }
                            updateState { current ->
                                current.copy(
                                    videoLikes =
                                        current.videoLikes.copy(
                                            users = mergedUsers,
                                            page = targetPage,
                                            loadedPage = targetPage,
                                            pageRevision = current.videoLikes.pageRevision + 1,
                                            totalCount = pager.count.coerceAtLeast(0),
                                            pageSize =
                                                pager.limit.takeIf { it > 0 }
                                                    ?: current.videoLikes.pageSize,
                                            error = null,
                                            failedPage = null,
                                        )
                                )
                            }
                        }
                        .onError { error ->
                            Log.w(TAG, "loadVideoLikes: $error")
                            val reason = UiText.ApiError(error)
                            val hadOldPage = readState().videoLikes.users.isNotEmpty()
                            updateState { current ->
                                current.copy(
                                    videoLikes =
                                        current.videoLikes.copy(
                                            page = current.videoLikes.loadedPage ?: 1,
                                            error = reason,
                                            failedPage = targetPage,
                                        )
                                )
                            }
                            if (hadOldPage) {
                                onLikesPageFailed(LikesPageFailure(targetPage, reason))
                            }
                        }
                        .onException { exception ->
                            if (exception.exception is CancellationException) {
                                throw exception.exception
                            }
                            Log.w(TAG, "loadVideoLikes: ${exception.exception}")
                            val reason = UiText.fromException(exception.exception)
                            val hadOldPage = readState().videoLikes.users.isNotEmpty()
                            updateState { current ->
                                current.copy(
                                    videoLikes =
                                        current.videoLikes.copy(
                                            page = current.videoLikes.loadedPage ?: 1,
                                            error = reason,
                                            failedPage = targetPage,
                                        )
                                )
                            }
                            if (hadOldPage) {
                                onLikesPageFailed(LikesPageFailure(targetPage, reason))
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

    /**
     * 切换点赞列表中指定用户的关注状态，走 [OptimisticSwitch]：
     * 点了立刻变，连点只补发最后一次，失败变回服务器确认态并发出失败通知。
     */
    fun toggleLikedUserFollow(user: User) {
        if (user.id.isBlank() || user.deletedAt != null) return
        if (user.id !in confirmedFollowByUserId) {
            confirmedFollowByUserId[user.id] = user.following
        }
        followSwitchFor(user.id).flip()
    }

    /**
     * 别处取消或更新了对 [userId] 的关注（如拉黑用户或作者卡片切换关注）时同步点赞列表状态。
     *
     * @param clearPending 为 true 时一并清除在途未决意图（用于拉黑强制取关，避免下一轮循环重新关注）
     */
    fun syncUserFollowing(userId: String, following: Boolean, clearPending: Boolean = false) {
        if (userId in confirmedFollowByUserId) {
            confirmedFollowByUserId[userId] = following
        }
        updateState { current ->
            val nextWanted =
                if (clearPending) current.videoLikes.wantedFollowByUserId - userId
                else current.videoLikes.wantedFollowByUserId
            val hasUser = current.videoLikes.users.any { it.id == userId }
            if (!hasUser && nextWanted == current.videoLikes.wantedFollowByUserId) {
                current
            } else {
                current.copy(
                    videoLikes =
                        current.videoLikes.copy(
                            users =
                                if (hasUser) {
                                    current.videoLikes.users.map { item ->
                                        if (item.id == userId) item.copy(following = following)
                                        else item
                                    }
                                } else {
                                    current.videoLikes.users
                                },
                            wantedFollowByUserId = nextWanted,
                        )
                )
            }
        }
    }

    private fun followSwitchFor(userId: String): OptimisticSwitch =
        followSwitches.getOrPut(userId) {
            OptimisticSwitch(
                scope = scope,
                confirmed = { confirmedFollowByUserId[userId] },
                wanted = { readState().videoLikes.wantedFollowByUserId[userId] },
                setWanted = { wanted ->
                    updateState { current ->
                        val nextWanted =
                            if (wanted == null) {
                                current.videoLikes.wantedFollowByUserId - userId
                            } else {
                                current.videoLikes.wantedFollowByUserId + (userId to wanted)
                            }
                        current.copy(
                            videoLikes = current.videoLikes.copy(wantedFollowByUserId = nextWanted)
                        )
                    }
                },
                send = { following ->
                    if (following) userRepo.followUser(userId) else userRepo.unfollowUser(userId)
                },
                setConfirmed = { following ->
                    confirmedFollowByUserId[userId] = following
                    syncUserFollowing(userId, following)
                },
                onFailed = { following, reason ->
                    onLikesFollowFailed(LikesFollowFailure(following, reason))
                },
            )
        }
}
