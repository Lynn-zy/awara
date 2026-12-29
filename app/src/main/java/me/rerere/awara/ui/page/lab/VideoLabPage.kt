package me.rerere.awara.ui.page.lab

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Instant
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.intercepted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.dto.CommentCreationDto
import me.rerere.awara.data.dto.CommentUpdateDto
import me.rerere.awara.data.dto.PlaylistCreationDto
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoLike
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.util.JsonInstance
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response

private const val REQUEST_MILLIS = 900L

private const val LAB_FILE_URL = "https://files.iwara.tv/file/lab?expires=1&hash=x"

private val LAB_SOURCES =
    listOf("Source", "540", "360").joinToString(",", "[", "]") {
        val url = "//lab.invalid/$it"
        """{"id":"$it","name":"$it","type":"video/mp4","src":{"view":"$url","download":"$url"}}"""
    }

/** 视频详情页会碰到的几种情况。 */
enum class VideoLabScene(
    val title: String,
    val isPortrait: Boolean = true,
    /** 打开时就知道宽高，像从首页点进来那样 */
    val sizeIsKnown: Boolean = true,
    val hasLocalFile: Boolean = false,
    /** 站上给出三档画质，假的地址，放不出来也下不下来 */
    val hasSources: Boolean = false,
) {
    Portrait("竖屏", hasLocalFile = true),
    Landscape("横屏", isPortrait = false, hasLocalFile = true),
    UnknownSize("事先不知道是竖屏", sizeIsKnown = false),
    Loading("一直加载"),
    Failed("加载失败，重试后正常"),
    Private("私享"),
    NoSource("拿不到播放地址"),
    Removed("站上已删除，有本地文件", hasLocalFile = true),
    Offline("断网，有本地文件，重试后正常", hasLocalFile = true),
    PartsFail("喜欢和关注总失败，相关视频重试后正常", isPortrait = false),
    AuthorGone("作者已注销，没有简介和标签", isPortrait = false),
    Download("下载：三档画质", isPortrait = false, hasSources = true),
    Upgrade("下载：已经下过 540", isPortrait = false, hasLocalFile = true, hasSources = true),
}

/** 选一种情况打开视频详情页。 */
@Composable
fun VideoLabPage(onOpen: (VideoLabScene) -> Unit, onBack: () -> Unit) {
    AwaraPage(topBar = { AwaraTopBar("视频详情页", onBack = onBack) }) { padding ->
        AwaraListGroup(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(16.dp)
        ) {
            VideoLabScene.entries.forEach { scene -> item(scene.title, onClick = { onOpen(scene) }) }
        }
    }
}

/**
 * 装着假数据的详情页 ViewModel：不联网，也不碰真实的下载、历史和账号。
 *
 * 要真的能播放，先把 `lab-portrait.mp4` 和 `lab-landscape.mp4` 放进应用的外部文件目录。
 */
fun videoLabViewModel(
    context: Context,
    scene: VideoLabScene,
    browseMode: BrowseModeStore,
    userBlocker: UserBlocker,
): VideoVM {
    val api = labApi(scene)
    val http =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                if (!scene.hasSources) throw IOException("实验页不联网")
                okhttp3.Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("")
                    .body(LAB_SOURCES.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
    val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    if (scene.hasLocalFile) {
        runBlocking(Dispatchers.IO) { database.downloadDao().insertDownloadItem(localFile(context, scene)) }
    }
    val size =
        when {
            !scene.sizeIsKnown -> emptyMap()
            scene.isPortrait -> mapOf("width" to 1080, "height" to 1920)
            else -> mapOf("width" to 1920, "height" to 1080)
        }
    val storage = DownloadStorage(context)
    val mediaRepo = MediaRepo(http, api)
    return VideoVM(
        savedStateHandle = SavedStateHandle(mapOf("id" to scene.name) + size),
        mediaRepo = mediaRepo,
        userRepo = UserRepo(api),
        commentRepo = CommentRepo(api),
        appDatabase = database,
        downloadStorage = storage,
        downloadManager = DownloadManager(SilentContext(context), database, storage, mediaRepo),
        browseMode = browseMode,
        userBlocker = userBlocker,
    )
}

/** 假任务没有真的在下载，通知发出去就一直挂着收不回来，所以装作没有通知权限。 */
private class SilentContext(base: Context) : ContextWrapper(base) {
    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        if (permission == Manifest.permission.POST_NOTIFICATIONS) PackageManager.PERMISSION_DENIED
        else super.checkPermission(permission, pid, uid)
}

private fun localFile(context: Context, scene: VideoLabScene): DownloadItem {
    val name = if (scene.isPortrait) "lab-portrait.mp4" else "lab-landscape.mp4"
    val file = File(context.getExternalFilesDir(null), name)
    return DownloadItem(
        title = "本地标题：${scene.title}",
        thumbnail = "",
        uri = Uri.fromFile(file).toString(),
        type = DownloadType.VIDEO,
        resourceId = scene.name,
        time = Instant.parse("2026-12-20T08:00:00Z"),
        authorId = "lab_author",
        authorName = "作者甲",
        quality = if (scene == VideoLabScene.Upgrade) "540" else "Source",
        sizeBytes = file.length(),
    )
}

private val requests = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private fun labApi(scene: VideoLabScene): IwaraAPI {
    var videoRequests = 0
    val failed = mutableSetOf<String>()
    val comments = LabComments(isFlaky = scene == VideoLabScene.PartsFail)
    val playlists =
        mutableListOf(
            Playlist("pl_1", 12, "稍后再看", null, added = true),
            Playlist("pl_2", 42, "精选 MMD 4K", null, added = false),
            Playlist("pl_3", 8, "舞蹈动作参考", null, added = false),
            Playlist("pl_4", 19, "晚间收藏", null, added = false),
        )
    val likers =
        List(26) { idx ->
            val role =
                when (idx) {
                    1 -> "admin"
                    2 -> "officer"
                    else -> "user"
                }
            labUser("liker_$idx")
                .copy(
                    id = "liker_$idx",
                    username = "liker_$idx",
                    name =
                        when (idx) {
                            0 -> "测试观众一号"
                            1 -> "站务管理员"
                            2 -> "非常非常长名字的高级版主用户测试省略"
                            else -> "喜欢者 ${idx + 1}"
                        },
                    role = role,
                    premium = idx % 3 == 0,
                    following = idx % 4 == 0,
                )
        }
    val followedIds = likers.filter { it.following }.mapTo(mutableSetOf()) { it.id }

    /** 只在 [VideoLabScene.PartsFail] 里第一次失败 */
    fun failOnce(method: String) {
        if (scene == VideoLabScene.PartsFail && failed.add(method)) throw IOException("连接超时")
    }

    fun react(): Response<Unit> {
        if (scene == VideoLabScene.PartsFail) throw IOException("连接超时")
        return Response.success(Unit)
    }
    suspend fun answer(method: String, arguments: Array<Any?>): Any {
        delay(REQUEST_MILLIS)
        return when (method) {
            "getVideo" -> {
                videoRequests++
                when (scene) {
                    VideoLabScene.Loading -> awaitCancellation()
                    VideoLabScene.Private -> throw httpError(403, "errors.privateVideo")
                    VideoLabScene.Removed -> throw httpError(404, "errors.notFound")
                    VideoLabScene.Failed,
                    VideoLabScene.Offline ->
                        if (videoRequests == 1) throw IOException("连接 iwara.tv 超时")
                    else -> Unit
                }
                val video =
                    labVideo(scene.name, "第 $videoRequests 次加载 · ${scene.title}", scene.isPortrait)
                when {
                    scene == VideoLabScene.AuthorGone ->
                        video.copy(user = null, body = null, tags = emptyList())
                    // 应用只认网站的域名；请求在上面的拦截器里就截住了，不会真发出去
                    scene.hasSources -> video.copy(fileUrl = LAB_FILE_URL)
                    else -> video
                }
            }
            "getVideoList" -> {
                failOnce(method)
                pagerOf(List(6) { labVideo("more$it", "作者的其他视频 ${it + 1}") })
            }
            "getRelatedVideo" -> {
                failOnce(method)
                pagerOf(List(20) { labVideo("related$it", "类似视频 ${it + 1}") })
            }
            "getUserFollowers" -> Pager<Any>(1999, 1, 0, emptyList())
            "likeVideo",
            "unlikeVideo" -> react()
            "followUser" -> {
                if (scene == VideoLabScene.PartsFail) throw IOException("连接超时")
                followedIds += arguments[0] as String
                Response.success(Unit)
            }
            "unfollowUser" -> {
                if (scene == VideoLabScene.PartsFail) throw IOException("连接超时")
                followedIds -= arguments[0] as String
                Response.success(Unit)
            }
            "getVideoComments" -> comments.page(arguments[1] as Map<*, *>)
            "postVideoComment" -> comments.post(arguments[1] as CommentCreationDto)
            "updateComment" ->
                comments.edit(arguments[0] as String, (arguments[1] as CommentUpdateDto).body)
            "deleteComment" -> comments.delete(arguments[0] as String)
            "getLightPlaylists" -> playlists.toList()
            "addVideoToPlaylist" -> {
                val id = arguments[0] as String
                if (scene == VideoLabScene.PartsFail && id == "pl_2") throw IOException("连接超时")
                val idx = playlists.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    val item = playlists[idx]
                    playlists[idx] =
                        item.copy(
                            added = true,
                            numVideos = item.numVideos + if (item.added == true) 0 else 1,
                        )
                }
                Response.success(Unit)
            }
            "removeVideoFromPlaylist" -> {
                val id = arguments[0] as String
                if (scene == VideoLabScene.PartsFail && id == "pl_1") throw IOException("连接超时")
                val idx = playlists.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    val item = playlists[idx]
                    playlists[idx] =
                        item.copy(
                            added = false,
                            numVideos = (item.numVideos - if (item.added == true) 1 else 0).coerceAtLeast(0),
                        )
                }
                Response.success(Unit)
            }
            "createPlaylist" -> {
                val dto = arguments[0] as PlaylistCreationDto
                val created = Playlist("pl_${playlists.size + 1}", 0, dto.title, null, added = false)
                playlists.add(0, created)
                created
            }
            "getVideoLikes" -> {
                val page = arguments[1] as Int
                val limit = arguments[2] as Int
                val slice =
                    likers.drop(page * limit).take(limit).map { user ->
                        VideoLike(user = user.copy(following = user.id in followedIds))
                    }
                Pager(likers.size, limit, page, slice)
            }
            else -> throw IOException("实验页没有这个接口：$method")
        }
    }
    return Proxy.newProxyInstance(IwaraAPI::class.java.classLoader, arrayOf(IwaraAPI::class.java)) {
            _,
            method,
            arguments ->
        @Suppress("UNCHECKED_CAST") val caller = arguments.last() as Continuation<Any>
        // 和真实接口一样回到调用方的线程，几个请求同时回来时才不会互相盖掉
        requests.launch {
            caller.intercepted().resumeWith(runCatching { answer(method.name, arguments) })
        }
        COROUTINE_SUSPENDED
    } as IwaraAPI
}

private fun <T> pagerOf(items: List<T>) = Pager(items.size, 32, 0, items)

private fun httpError(status: Int, message: String): HttpException {
    val author = JsonInstance.encodeToString(User.serializer(), labUser("作者甲"))
    val body =
        """{"message":"$message","data":{"user":$author}}"""
            .toResponseBody("application/json".toMediaType())
    return HttpException(Response.error<Any>(status, body))
}

private fun labVideo(id: String, title: String, isPortrait: Boolean = false): Video {
    val time = Instant.parse("2026-12-20T08:00:00Z")
    return Video(
        id = id,
        title = title,
        liked = false,
        numComments = 90,
        numLikes = 1234,
        numViews = 56789,
        body = "这是假数据的简介。\n第二行说明文字，用来看换行和展开。\n第三行。",
        createdAt = time,
        updatedAt = time,
        deletedAt = null,
        slug = null,
        user = labUser("作者甲"),
        tags = listOf("mmd", "dance", "genshin_impact", "4k", "60fps").map { Tag(it, "general") },
        private = false,
        rating = "general",
        status = "active",
        embedUrl = null,
        file =
            me.rerere.awara.data.entity.File(
                id = "f$id",
                mime = "video/mp4",
                name = "v.mp4",
                path = "/v.mp4",
                type = "video",
                duration = 60,
                width = if (isPortrait) 1080 else 1920,
                height = if (isPortrait) 1920 else 1080,
                size = 1_027_400_000,
            ),
        fileUrl = null,
        thumbnail = 0,
    )
}

