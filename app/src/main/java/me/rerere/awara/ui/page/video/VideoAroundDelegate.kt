package me.rerere.awara.ui.page.video

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.page.video.VideoVM.VideoState

/** 「作者的其他视频」最多放几个，更多的在作者主页看 */
private const val AUTHOR_VIDEO_COUNT = 6

/** 简介下面单独加载的一段视频。已经有内容时，重新加载和加载失败都不换掉它。 */
sealed interface VideoSection {
    /** 第一次还没到，显示骨架屏 */
    data object Waiting : VideoSection

    /** @property total 站上一共有多少个，[videos] 只是其中一部分 */
    data class Loaded(val videos: List<Video>, val total: Int) : VideoSection

    /** @property isRetrying 点了重试，还没有结果 */
    data class Failed(val reason: UiText, val isRetrying: Boolean = false) : VideoSection
}

private fun VideoSection.reloading() =
    if (this is VideoSection.Failed) copy(isRetrying = true) else this

private fun VideoSection.replacedBy(result: VideoSection) =
    if (result is VideoSection.Failed && this is VideoSection.Loaded) this else result

/** 作者的粉丝数，[count] 为空是没拿到。 */
data class FollowerCount(val count: Int?) {
    fun changedBy(delta: Int) = FollowerCount(count?.let { (it + delta).coerceAtLeast(0) })
}

/** 加载和这个视频有关的内容：类似视频、作者的其他视频和粉丝数，还有最新的喜欢数。各自失败，互不影响。 */
internal class VideoAroundDelegate(
    private val videoId: String,
    private val mediaRepo: MediaRepo,
    private val userRepo: UserRepo,
    private val scope: CoroutineScope,
    private val readState: () -> VideoState,
    private val updateState: ((VideoState) -> VideoState) -> Unit,
) {
    private var relatedJob: Job? = null
    private var authorJob: Job? = null
    private var likeCountJob: Job? = null

    fun loadRelated() {
        relatedJob?.cancel()
        updateState { it.copy(relatedVideos = it.relatedVideos.reloading()) }
        relatedJob =
            scope.launch {
                val result = loadSection { mediaRepo.getRelatedVideos(videoId) }
                updateState { it.copy(relatedVideos = it.relatedVideos.replacedBy(result)) }
            }
    }

    /** 加载作者的其他视频和粉丝数，要等视频信息到了才知道作者是谁。 */
    fun loadAuthor() {
        authorJob?.cancel()
        val author = readState().details.interactiveVideo?.user
        if (author == null || author.deletedAt != null) {
            updateState {
                it.copy(
                    authorVideos = VideoSection.Loaded(emptyList(), total = 0),
                    followers = FollowerCount(null),
                )
            }
            return
        }
        updateState { it.copy(authorVideos = it.authorVideos.reloading()) }
        authorJob =
            scope.launch {
                launch { loadFollowers(author.id) }
                val result = loadSection {
                    // 多要一个，去掉正在看的这个以后还够数
                    val limit = AUTHOR_VIDEO_COUNT + 1
                    val latest =
                        mediaRepo.getVideoList(mapOf("user" to author.id, "limit" to "$limit"))
                    latest.results.find { it.id == videoId }?.let { listed ->
                        updateState { it.copy(counts = it.counts.withListed(listed)) }
                    }
                    latest
                }
                updateState { it.copy(authorVideos = it.authorVideos.replacedBy(result)) }
            }
    }

    /** 要等视频信息到了，才知道总数里有没有自己。没拿到就接着用原来的。 */
    fun loadLikeCount() {
        likeCountJob?.cancel()
        likeCountJob =
            scope.launch {
                val result = runAPICatching { mediaRepo.getVideoLikeCount(videoId) }
                currentCoroutineContext().ensureActive()
                val total = (result as? APIResult.Success)?.data ?: return@launch
                updateState {
                    val isMine = it.details.interactiveVideo?.liked == true
                    it.copy(counts = it.counts.withLikes(total, isMine))
                }
            }
    }

    private suspend fun loadFollowers(authorId: String) {
        val result = runAPICatching { userRepo.getFollowerCount(authorId) }
        currentCoroutineContext().ensureActive()
        val count = (result as? APIResult.Success)?.data
        updateState { it.copy(followers = FollowerCount(count ?: it.followers?.count)) }
    }

    private suspend fun loadSection(request: suspend () -> Pager<Video>): VideoSection {
        val result = runAPICatching(request)
        currentCoroutineContext().ensureActive()
        return when (result) {
            is APIResult.Success -> {
                val others = result.data.results.filter { it.id != videoId }.distinctBy { it.id }
                VideoSection.Loaded(others, result.data.count)
            }
            is APIResult.Error -> VideoSection.Failed(UiText.ApiError(result))
            is APIResult.Exception -> VideoSection.Failed(UiText.fromException(result.exception))
        }
    }
}
