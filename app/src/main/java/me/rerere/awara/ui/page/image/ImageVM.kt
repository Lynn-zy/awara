package me.rerere.awara.ui.page.image

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.FreshCounts
import me.rerere.awara.data.entity.HistoryItem
import me.rerere.awara.data.entity.HistoryType
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.thumbnailUrl
import me.rerere.awara.data.entity.withCounts
import me.rerere.awara.data.entity.withLiked
import me.rerere.awara.data.history.HistoryRetention
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.ui.component.iwara.OptimisticSwitch
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.component.iwara.WorkLikers

private const val TAG = "ImageVM"

/** 拿作者最新的几组图片。新发布的作品详情里的数字最不准，它多半就在这几组里 */
private const val LATEST_WORKS = 6

class ImageVM(
    savedStateHandle: SavedStateHandle,
    private val mediaRepo: MediaRepo,
    private val userRepo: UserRepo,
    private val appDatabase: AppDatabase,
    userBlocker: UserBlocker,
) : ViewModel() {
    val id = checkNotNull(savedStateHandle.get<String>("id"))

    var state by mutableStateOf(ImageState())
        private set

    val events = MutableSharedFlow<ImageEvent>()

    /** 页面显示期间有过没登录的时候，登录完成后要把喜欢和关注换成这个账号的 */
    private var needsAccountRefresh = false

    private val like =
        OptimisticSwitch(
            scope = viewModelScope,
            confirmed = { state.image?.liked },
            wanted = { state.wantedLike },
            setWanted = { state = state.copy(wantedLike = it) },
            send = { if (it) mediaRepo.likeImage(id) else mediaRepo.unlikeImage(id) },
            setConfirmed = { liked -> updateImage { it.withLiked(liked) } },
            onFailed = { liked, reason -> events.emit(ImageEvent.LikeFailed(liked, reason)) },
        )

    private val follow =
        OptimisticSwitch(
            scope = viewModelScope,
            confirmed = { followableAuthor?.following },
            wanted = { state.wantedFollow },
            setWanted = { state = state.copy(wantedFollow = it) },
            send = { following ->
                val authorId = checkNotNull(followableAuthor).id
                if (following) userRepo.followUser(authorId) else userRepo.unfollowUser(authorId)
            },
            setConfirmed = { following ->
                updateImage { it.copy(user = it.user.copy(following = following)) }
            },
            onFailed = { following, reason ->
                events.emit(ImageEvent.FollowFailed(following, reason))
            },
        )

    /** 喜欢这组图片的人 */
    internal val likers =
        WorkLikers(
            scope = viewModelScope,
            userRepo = userRepo,
            fetchPage = { page, limit -> mediaRepo.getImageLikes(id, page, limit) },
            shownAuthor = { state.shownImage?.user?.takeIf { it.deletedAt == null } },
            followOrUnfollowAuthor = ::followOrUnfollow,
        )

    private val followableAuthor
        get() = state.image?.user?.takeIf { it.deletedAt == null }

    init {
        viewModelScope.launch {
            userBlocker.unfollowed.collect { userId ->
                val author = followableAuthor
                if (author?.id == userId && author.following) follow.confirm(false)
            }
        }
        load()
    }

    /** 加载图片信息，失败后重试也用它。 */
    fun load() {
        state = state.copy(content = ImageContent.Loading)
        viewModelScope.launch {
            val content = request()
            state = state.copy(content = content)
            if (content !is ImageContent.Loaded) return@launch
            launch { loadAuthorStats(content.image.user) }
            launch { loadLikeCount() }
            writeHistory(content.image)
        }
    }

    /** 喜欢或取消喜欢，[ImageState.shownImage] 立刻变。 */
    fun likeOrUnlike() = like.flip()

    /** 关注或取消关注作者，[ImageState.shownImage] 立刻变。 */
    fun followOrUnfollow() = follow.flip()

    /**
     * 页面显示时和登录状态变了时调用。登录完成得比页面晚时，喜欢和关注要换成这个账号的：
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
            // 登录恢复得比图片快时，正在加载的还是没带账号的请求，等它完了再换
            snapshotFlow { state.content }.first { it != ImageContent.Loading }
            // 登录后才能看的，重新加载就能看了
            if (state.image == null) {
                load()
                return@launch
            }
            like.keepDuring {
                follow.keepDuring {
                    val fresh = request()
                    if (fresh is ImageContent.Loaded) state = state.copy(content = fresh)
                }
            }
            state.image?.let {
                launch { loadLikeCount() }
                loadAuthorStats(it.user)
            }
        }
    }

    /** 详情里的喜欢数能旧几个小时，另外要一次。没拿到就接着用原来的 */
    private suspend fun loadLikeCount() {
        val result = runAPICatching { mediaRepo.getImageLikeCount(id) }
        currentCoroutineContext().ensureActive()
        val total = (result as? APIResult.Success)?.data ?: return
        state = state.copy(counts = state.counts.withLikes(total, state.image?.liked == true))
    }

    /** 作者的粉丝数和作品数，哪个没拿到就空着。作者的作品里有这一组时，顺便用它更新的浏览数。 */
    private suspend fun loadAuthorStats(author: User) = coroutineScope {
        if (author.deletedAt != null) return@coroutineScope
        val followers = async { runAPICatching { userRepo.getFollowerCount(author.id) } }
        val images = async {
            runAPICatching {
                mediaRepo.getImageList(mapOf("user" to author.id, "limit" to "$LATEST_WORKS"))
            }
        }
        val latest = (images.await() as? APIResult.Success)?.data
        val listed = latest?.results?.find { it.id == id }
        val stats =
            AuthorStats(
                otherFollowers =
                    (followers.await() as? APIResult.Success)?.data?.let {
                        if (author.following) it - 1 else it
                    },
                images = latest?.count,
            )
        currentCoroutineContext().ensureActive()
        state =
            state.copy(
                authorStats = stats,
                counts = listed?.let(state.counts::withListed) ?: state.counts,
            )
    }

    private suspend fun request(): ImageContent {
        val result = runAPICatching { mediaRepo.getImage(id) }
        currentCoroutineContext().ensureActive()
        return when (result) {
            is APIResult.Success ->
                if (result.data.deletedAt == null) ImageContent.Loaded(result.data)
                else ImageContent.Deleted
            is APIResult.Error ->
                if (result.status == 404) ImageContent.Deleted
                else ImageContent.Failed(UiText.ApiError(result))
            is APIResult.Exception ->
                ImageContent.Failed(UiText.fromException(result.exception, R.string.load_failed))
        }
    }

    private fun updateImage(change: (Image) -> Image) {
        val image = state.image ?: return
        state = state.copy(content = ImageContent.Loaded(change(image)))
    }

    /** 写入浏览历史，并按保留范围清理过期的。 */
    private suspend fun writeHistory(image: Image) {
        try {
            val history = appDatabase.historyDao()
            history.insertHistory(
                HistoryItem(
                    time = Instant.now(),
                    type = HistoryType.IMAGE,
                    resourceId = id,
                    title = image.title,
                    thumbnail = image.thumbnailUrl(),
                )
            )
            HistoryRetention.current().cutoff()?.let { cutoff ->
                history.deleteHistoryBefore(cutoff.epochSecond)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "writeHistory: $failure")
        }
    }

    sealed interface ImageContent {
        data object Loading : ImageContent

        data class Failed(val reason: UiText) : ImageContent

        data object Deleted : ImageContent

        data class Loaded(val image: Image) : ImageContent
    }

    /**
     * @property otherFollowers 除了自己，还有多少人关注作者，没拿到时为空
     * @property images 作者发过多少组图片，没拿到时为空
     */
    data class AuthorStats(val otherFollowers: Int?, val images: Int?)

    /**
     * @property authorStats 还没到时为空
     * @property counts 比 [content] 里新的喜欢数和浏览数
     * @property wantedLike 点了喜欢或取消、服务器还没答复时想要的样子，没有时为空
     * @property wantedFollow 同上，关注作者的
     */
    data class ImageState(
        val content: ImageContent = ImageContent.Loading,
        val authorStats: AuthorStats? = null,
        val counts: FreshCounts = FreshCounts(),
        val wantedLike: Boolean? = null,
        val wantedFollow: Boolean? = null,
    ) {
        /** 服务器上现在的样子，没加载出来时为空 */
        val image: Image?
            get() = (content as? ImageContent.Loaded)?.image

        /** 界面上的样子，点了喜欢、关注立刻变 */
        val shownImage: Image?
            get() =
                image?.let {
                    val following = wantedFollow ?: it.user.following
                    it.withLiked(wantedLike ?: it.liked)
                        .withCounts(counts)
                        .copy(user = it.user.copy(following = following))
                }

        /** 界面上的粉丝数，按用户刚点的算。没拿到时为空 */
        val shownFollowers: Int?
            get() =
                authorStats?.otherFollowers?.let {
                    if (shownImage?.user?.following == true) it + 1 else it
                }
    }

    /** 没办成的事，[liked]、[following] 是用户原来想要的样子。 */
    sealed interface ImageEvent {
        data class LikeFailed(val liked: Boolean, val reason: UiText) : ImageEvent

        data class FollowFailed(val following: Boolean, val reason: UiText) : ImageEvent
    }
}
