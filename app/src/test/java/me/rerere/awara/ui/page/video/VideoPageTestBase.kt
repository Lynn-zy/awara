package me.rerere.awara.ui.page.video

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.dto.CommentCreationDto
import me.rerere.awara.data.dto.PlaylistCreationDto
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoLike
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.page.SitePageTestBase
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.koin.core.context.GlobalContext
import org.koin.core.module.Module
import org.koin.dsl.module
import org.robolectric.Shadows.shadowOf

internal const val VIDEO_ID = "abc"

/** 视频详情页测试共用的视频、评论和相关作品，都能在测试里改。 */
abstract class VideoPageTestBase : SitePageTestBase() {
    /** 站上的视频信息：返回视频，或者抛出请求失败的原因 */
    protected var video: () -> Any = { onlineVideo() }

    /** 播放地址接口的状态码 */
    protected var sourceStatus = 200

    /** 站上有哪几档画质 */
    protected var qualities = listOf("Source")

    /** 一级评论，最早的在前，和真的网站一样 */
    protected var comments = emptyList<Comment>()

    /** 每条一级评论下面的回复，最早的在前 */
    protected val replies = mutableMapOf<String, List<Comment>>()
    protected var relatedVideos = emptyList<Video>()
    protected var authorVideos = emptyList<Video>()
    protected var playlists = emptyList<Playlist>()
    protected var videoLikesUsers = emptyList<User>()

    /** 喜欢名单的总数，不写就和视频信息里的一样 */
    protected var likeTotal: Int? = null
    protected val failingPlaylistIds = mutableSetOf<String>()
    protected val playlistMutations = mutableListOf<String>()
    protected val createdPlaylistTitles = mutableListOf<String>()
    protected var followers = 1200

    private val http =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls += "source"
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(sourceStatus)
                    .message("")
                    .body(sourcesJson().toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    override val mediaRepo by lazy { MediaRepo(http, api) }

    override fun modules(): List<Module> {
        val storage = DownloadStorage(app)
        return listOf(
            module {
                single { storage }
                single { DownloadManager(app, db, storage, mediaRepo, { false }, { false }) }
            }
        )
    }

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "getVideo" -> video()
            "getVideoComments" -> commentPage(arguments[1] as Map<*, *>)
            "postVideoComment" -> postComment(arguments[1] as CommentCreationDto)
            "getRelatedVideo" -> Pager(relatedVideos.size, 32, 0, relatedVideos)
            "getVideoList" -> Pager(authorVideos.size, 32, 0, authorVideos)
            "getUserFollowers" -> Pager<Any>(followers, 1, 0, emptyList())
            "updateComment",
            "deleteComment",
            "likeVideo",
            "unlikeVideo",
            "followUser",
            "unfollowUser" -> retrofit2.Response.success(Unit)
            "getProfile" ->
                ProfileDto(onlineVideo().user, header = null, updatedAt = Instant.EPOCH, body = "")
            "getLightPlaylists" -> playlists
            "addVideoToPlaylist" -> {
                val playlistId = arguments[0] as String
                playlistMutations += "add:$playlistId"
                if (playlistId in failingPlaylistIds) throw IOException("播单写入失败")
                playlists =
                    playlists.map {
                        if (it.id == playlistId) {
                            it.copy(
                                added = true,
                                numVideos = it.numVideos + if (it.added == true) 0 else 1,
                            )
                        } else {
                            it
                        }
                    }
                retrofit2.Response.success(Unit)
            }
            "removeVideoFromPlaylist" -> {
                val playlistId = arguments[0] as String
                playlistMutations += "remove:$playlistId"
                if (playlistId in failingPlaylistIds) throw IOException("播单移除失败")
                playlists =
                    playlists.map {
                        if (it.id == playlistId) {
                            it.copy(
                                added = false,
                                numVideos =
                                    (it.numVideos - if (it.added == true) 1 else 0)
                                        .coerceAtLeast(0),
                            )
                        } else {
                            it
                        }
                    }
                retrofit2.Response.success(Unit)
            }
            "createPlaylist" -> {
                val dto = arguments[0] as PlaylistCreationDto
                createdPlaylistTitles += dto.title
                val created =
                    Playlist("pl_created_${createdPlaylistTitles.size}", 0, dto.title, null, added = false)
                playlists = listOf(created) + playlists
                created
            }
            "getVideoLikes" -> {
                val page = arguments[1] as Int
                val limit = arguments[2] as Int
                val slice =
                    videoLikesUsers.drop(page * limit).take(limit).map { user ->
                        VideoLike(user = user)
                    }
                // 只要一条的是来问总数的
                val total = if (limit == 1) likeTotal ?: (video() as Video).numLikes else videoLikesUsers.size
                Pager(total, limit, page, slice)
            }
            else -> Pager<Any>(0, 32, 0, emptyList())
        }

    private fun sourcesJson() =
        qualities.joinToString(",", "[", "]") {
            """{"id":"$it","name":"$it","type":"video/mp4","src":{"view":"//files.iwara.tv/v/$it","download":"//files.iwara.tv/d/$it"}}"""
        }

    private fun commentPage(query: Map<*, *>): Pager<Comment> {
        val parent = query["parent"]
        val page = query["page"].toString().toInt()
        val all =
            if (parent != null) replies[parent].orEmpty()
            else comments.map { it.copy(numReplies = replies[it.id].orEmpty().size) }
        return Pager(all.size, 32, page, all.drop(page * 32).take(32))
    }

    /** 返回的新评论不带作者 */
    private fun postComment(dto: CommentCreationDto): Comment {
        val created =
            Comment(dto.body, Instant.now(), Instant.now(), "new${calls.size}", 0, user = null)
        val parent = dto.parentId
        if (parent == null) comments = comments + created
        else replies[parent] = replies[parent].orEmpty() + created
        return created
    }

    protected fun comment(id: String, body: String, author: String = "someone") =
        Comment(
            body = body,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            id = id,
            numReplies = 0,
            user = onlineVideo().user?.copy(id = author, username = author, name = "名字$author"),
        )

    protected fun onlineVideo(title: String = "在线标题") =
        VideoPlaybackLoadTest.createDummyVideo(VIDEO_ID)
            .copy(title = title, fileUrl = "https://files.iwara.tv/file/$VIDEO_ID?expires=1&hash=x")

    /** 评论和类似视频都够长，两个标签页都能往下滚 */
    protected fun fillBothTabs() {
        relatedVideos = List(20) { onlineVideo("类似视频 $it").copy(id = "related$it") }
        comments =
            List(30) {
                Comment("评论 $it", Instant.EPOCH, Instant.EPOCH, "c$it", 0, onlineVideo().user)
            }
    }

    protected fun viewModel() =
        VideoVM(
            savedStateHandle = SavedStateHandle(mapOf("id" to VIDEO_ID)),
            mediaRepo = mediaRepo,
            userRepo = UserRepo(api),
            commentRepo = CommentRepo(api),
            appDatabase = db,
            downloadStorage = DownloadStorage(app),
            downloadManager = GlobalContext.get().get(),
            browseMode = browseMode,
            userBlocker = GlobalContext.get().get(),
        )

    protected fun VideoVM.settled(): VideoDetailsState {
        waitUntil({ "一直在加载：${state.details}" }) {
            !state.details.isLoading && !state.details.onlineUrlsState.isLoading
        }
        shadowOf(Looper.getMainLooper()).idle()
        return state.details
    }

    protected fun downloaded(): DownloadItem {
        val file = java.io.File(app.cacheDir, "local.mp4").apply { writeText("视频") }
        val item =
            DownloadItem(
                title = "本地标题",
                thumbnail = "",
                uri = file.toURI().toString(),
                type = DownloadType.VIDEO,
                resourceId = VIDEO_ID,
                time = Instant.parse("2026-12-01T00:00:00Z"),
                authorId = "online_user",
                authorName = "在线作者名",
                quality = "Source",
                sizeBytes = 5_000_000,
            )
        runBlocking { db.downloadDao().insertDownloadItem(item) }
        return item
    }
}
