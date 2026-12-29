package me.rerere.awara.ui.page.video

import kotlinx.coroutines.CoroutineScope
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.page.video.VideoVM.VideoState

/** 喜欢这个视频、关注它的作者。点了立刻变，失败了变回来并发出事件。 */
internal class VideoReactionDelegate(
    videoId: String,
    mediaRepo: MediaRepo,
    userRepo: UserRepo,
    scope: CoroutineScope,
    private val readState: () -> VideoState,
    private val updateState: ((VideoState) -> VideoState) -> Unit,
    emitEvent: suspend (VideoEvent) -> Unit,
) {
    /** 一次已经办成的改动。每次都是新的对象，比较是不是同一个就知道后来有没有再改过 */
    private class Change(val on: Boolean)

    private var lastLike: Change? = null
    private var lastFollow: Change? = null

    private val like =
        OptimisticSwitch(
            scope = scope,
            confirmed = { readState().details.interactiveVideo?.liked },
            wanted = { readState().wantedLike },
            setWanted = { wanted -> updateState { it.copy(wantedLike = wanted) } },
            send = { if (it) mediaRepo.likeVideo(videoId) else mediaRepo.unlikeVideo(videoId) },
            onConfirmed = { liked ->
                lastLike = Change(liked)
                setLiked(liked)
                // 点赞的人变了，点赞列表下次打开要从第一页重新加载
                updateState { it.copy(videoLikes = it.videoLikes.copy(page = 1, loadedPage = null)) }
            },
            onFailed = { liked, reason -> emitEvent(VideoEvent.LikeFailed(liked, reason)) },
        )

    private val follow =
        OptimisticSwitch(
            scope = scope,
            confirmed = { readState().details.followableAuthor?.following },
            wanted = { readState().wantedFollow },
            setWanted = { wanted -> updateState { it.copy(wantedFollow = wanted) } },
            send = { following ->
                val authorId = checkNotNull(readState().details.followableAuthor).id
                if (following) userRepo.followUser(authorId) else userRepo.unfollowUser(authorId)
            },
            onConfirmed = ::confirmFollowing,
            onFailed = { following, reason ->
                emitEvent(VideoEvent.FollowFailed(following, reason))
            },
        )

    fun likeOrUnlike() = like.flip()

    fun followOrUnfollow() = follow.flip()

    /** 在别处取消了对 [userId] 的关注，例如从评论里拉黑。是作者时这里跟着变 */
    fun onUnfollowed(userId: String) {
        val author = readState().details.followableAuthor
        if (author?.id == userId && author.following) confirmFollowing(false)
    }

    /**
     * 执行 [refresh] 重新拿视频信息，期间办成的喜欢和关注都留着：拿回来的可能还是点之前的样子。
     *
     * @return [refresh] 的结果
     */
    suspend fun <T> keepDuring(refresh: suspend () -> T): T {
        val likeBefore = lastLike
        val followBefore = lastFollow
        val result = refresh()
        lastLike?.takeIf { it !== likeBefore }?.let { setLiked(it.on) }
        lastFollow?.takeIf { it !== followBefore }?.let { setFollowing(it.on) }
        return result
    }

    private fun confirmFollowing(following: Boolean) {
        lastFollow = Change(following)
        setFollowing(following)
        updateState { it.copy(followers = it.followers?.changedBy(if (following) 1 else -1)) }
    }

    private fun setLiked(liked: Boolean) = updateState { state ->
        state.copy(details = state.details.withUpdatedVideo { it.withLiked(liked) })
    }

    private fun setFollowing(following: Boolean) = updateState {
        it.copy(details = it.details.withAuthorFollowing(following))
    }
}

/** 可以关注的作者：账号还在的，包括视频已删除、只剩本地文件时的作者。 */
internal val VideoDetailsState.followableAuthor: User?
    get() = (interactiveVideo?.user ?: offlineDeletedAuthor)?.takeIf { it.deletedAt == null }

/** 喜欢或取消喜欢以后的样子，点赞数跟着加减。 */
internal fun Video.withLiked(liked: Boolean): Video {
    if (liked == this.liked) return this
    return copy(liked = liked, numLikes = (numLikes + if (liked) 1 else -1).coerceAtLeast(0))
}

private fun VideoDetailsState.withAuthorFollowing(following: Boolean): VideoDetailsState {
    val offlineAuthor = offlineDeletedAuthor
    if (this !is VideoDetailsState.Local || offlineAuthor == null) {
        return withUpdatedVideo { it.copy(user = it.user?.copy(following = following)) }
    }
    val author = offlineAuthor.copy(following = following)
    return copy(
        metadata =
            VideoDetailsState.Local.Metadata.OfflineFallback(LocalOfflineStatus.VideoDeleted(author))
    )
}
