package me.rerere.awara.ui.component.iwara

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.WorkLike
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.runAPICatching

private const val LIKERS_PER_PAGE = 20

/**
 * 喜欢一个作品的人，视频和图片详情页共用，用 [WorkLikersSheet] 显示。
 *
 * 每个人有一个关注开关，点了立刻变，见 [OptimisticSwitch]。作品的作者也在名单里时，
 * 他那一行和作者卡片用同一个开关，不会各发各的请求。只在主线程用。
 *
 * @param fetchPage 请求某一页，页码从 0 开始
 * @param shownAuthor 可以关注的作者，`following` 是界面上的样子，没有时为空
 * @param followOrUnfollowAuthor 按一下作者卡片上的关注按钮
 */
@Stable
internal class WorkLikers(
    private val scope: CoroutineScope,
    private val userRepo: UserRepo,
    private val fetchPage: suspend (page: Int, limit: Int) -> Pager<WorkLike>,
    private val shownAuthor: () -> User?,
    private val followOrUnfollowAuthor: () -> Unit,
) {
    var state by mutableStateOf(LikersState())
        private set

    private val mutableFailures = MutableSharedFlow<LikersFailure>()
    val failures: SharedFlow<LikersFailure> = mutableFailures.asSharedFlow()

    /** 点过关注的人，键是用户 id。翻走再翻回来还接着用，路上的请求不会丢 */
    private val follows = mutableStateMapOf<String, LikerFollow>()
    private var request: Job? = null

    /** 从第 1 页看起。每次打开都重新加载，加载失败后重试也用它。 */
    fun open() {
        state = LikersState()
        loadPage(1)
    }

    /** 翻到第 [page] 页，从 1 开始。新的一页到之前旧的留着。 */
    fun loadPage(page: Int) {
        request?.cancel()
        state = state.copy(isLoading = true)
        request =
            scope.launch {
                val result = runAPICatching { fetchPage(page - 1, LIKERS_PER_PAGE) }
                ensureActive()
                when (result) {
                    is APIResult.Success -> show(page, result.data)
                    is APIResult.Error -> fail(page, UiText.ApiError(result))
                    is APIResult.Exception -> fail(page, UiText.fromException(result.exception))
                }
            }
    }

    private fun show(page: Int, pager: Pager<WorkLike>) {
        val users = pager.results.map { it.user }
        users.forEach { follows[it.id]?.refresh(it.following) }
        state =
            LikersState(
                users = users,
                page = page,
                total = pager.count,
                totalPages = calculateMaxPage(pager.count, LIKERS_PER_PAGE),
            )
    }

    private suspend fun fail(page: Int, reason: UiText) {
        if (state.page == null) {
            state = LikersState(error = reason)
        } else {
            state = state.copy(isLoading = false)
            mutableFailures.emit(LikersFailure.TurnPage(page, reason))
        }
    }

    /** 界面上有没有关注 [user]，按刚点的算。 */
    fun isFollowing(user: User): Boolean {
        val author = shownAuthor()
        if (author?.id == user.id) return author.following
        return follows[user.id]?.isFollowing ?: user.following
    }

    /** 关注或取消关注 [user]，[isFollowing] 立刻变。 */
    fun followOrUnfollow(user: User) {
        if (shownAuthor()?.id == user.id) followOrUnfollowAuthor()
        else follows.getOrPut(user.id) { LikerFollow(user) }.flip()
    }

    private inner class LikerFollow(user: User) {
        private var confirmed by mutableStateOf(user.following)
        private var wanted by mutableStateOf<Boolean?>(null)

        private val switch =
            OptimisticSwitch(
                scope = scope,
                confirmed = { confirmed },
                wanted = { wanted },
                setWanted = { wanted = it },
                send = { if (it) userRepo.followUser(user.id) else userRepo.unfollowUser(user.id) },
                setConfirmed = { confirmed = it },
                onFailed = { following, reason ->
                    mutableFailures.emit(LikersFailure.Follow(following, reason))
                },
            )

        val isFollowing: Boolean
            get() = wanted ?: confirmed

        fun flip() = switch.flip()

        /** 名单重新加载了。还在等答复时不换，拿到的可能是点之前的样子 */
        fun refresh(following: Boolean) {
            if (wanted == null) confirmed = following
        }
    }
}

/**
 * @property page [users] 是第几页，从 1 开始，一页都没有加载出来时为空
 * @property total 一共多少人喜欢
 * @property error 第一页没有加载出来的原因
 */
internal data class LikersState(
    val users: List<User> = emptyList(),
    val page: Int? = null,
    val total: Int = 0,
    val totalPages: Int = 0,
    val isLoading: Boolean = false,
    val error: UiText? = null,
)

/** 没办成的事，名单里的内容都还在。 */
internal sealed interface LikersFailure {
    val reason: UiText

    /** @property page 本来要翻到第几页 */
    data class TurnPage(val page: Int, override val reason: UiText) : LikersFailure

    /** @property following 本来要改成什么样 */
    data class Follow(val following: Boolean, override val reason: UiText) : LikersFailure
}
