package me.rerere.awara.ui.page.lab

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.imageLoader
import coil.intercept.Interceptor
import coil.request.ErrorResult
import coil.request.ImageResult
import coil.size.Size
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.ui.component.image.ImagePreviewHost
import me.rerere.awara.ui.page.image.ImagePage
import me.rerere.awara.ui.page.image.ImageVM
import okhttp3.OkHttpClient
import org.koin.compose.koinInject
import retrofit2.Response

private const val IMAGE_MILLIS = 700L
private const val ORIGINAL_MILLIS = 1_500L

/** 压缩过的图最长的一边 */
private const val COMPRESSED_PX = 240

private const val LONG_TEXT =
    "渲染用的是 Blender 4.2，灯光只有一盏主光和一盏轮廓光。模型来自 https://example.com/models/a-very-long-address-that-gets-shortened 。\n\n"

/** 图片详情页会碰到的几种情况。 */
enum class ImageLabScene(val title: String) {
    Many("五张，横图、竖图、方图和超长图"),
    Single("只有一张"),
    LongText("长标题和长简介"),
    Bare("没有简介和标签，作者已注销"),
    Broken("第 2 张加载不出来，重试后正常"),
    ReactionsFail("喜欢和关注总失败"),
    Loading("一直加载"),
    Failed("加载失败，重试后正常"),
    Deleted("已经删除"),
}

/** 装着假数据的图片详情页：不联网，也不碰真实的历史和账号。 */
@Suppress("DEPRECATION")
@Composable
fun ImageDetailLab(scene: ImageLabScene) {
    val context = LocalContext.current.applicationContext
    val blocker = koinInject<UserBlocker>()
    val loader = remember(context) { labImageLoader(context, scene) }
    CompositionLocalProvider(LocalImageLoader provides loader) {
        // 大图画在外面那一层，也要用上面的加载器
        ImagePreviewHost { ImagePage(viewModel { imageLabViewModel(context, scene, blocker) }) }
    }
}

private fun imageLabViewModel(
    context: Context,
    scene: ImageLabScene,
    blocker: UserBlocker,
): ImageVM {
    var requests = 0
    val likers = LabLikers()
    fun react(change: () -> Unit = {}): Response<Unit> {
        if (scene == ImageLabScene.ReactionsFail) throw IOException("连接超时")
        change()
        return Response.success(Unit)
    }
    val api = labApi { method, arguments ->
        when (method) {
            "getImage" -> {
                requests++
                when (scene) {
                    ImageLabScene.Loading -> awaitCancellation()
                    ImageLabScene.Deleted -> throw httpError(404, "errors.notFound")
                    ImageLabScene.Failed ->
                        if (requests == 1) throw IOException("连接 iwara.tv 超时")
                    else -> Unit
                }
                labImage(scene)
            }
            "likeImage",
            "unlikeImage" -> react()
            "followUser" -> react { likers.follow(arguments[0] as String) }
            "unfollowUser" -> react { likers.unfollow(arguments[0] as String) }
            "getUserFollowers" -> Pager<Any>(12_345, 1, 0, emptyList())
            "getImageLikes" -> likers.page(arguments)
            "getImageList" -> Pager(86, 1, 0, listOf(labImage(scene)))
            else -> throw IOException("实验页没有这个接口：$method")
        }
    }
    return ImageVM(
        savedStateHandle = SavedStateHandle(mapOf("id" to scene.name)),
        mediaRepo = MediaRepo(OkHttpClient(), api),
        userRepo = UserRepo(api),
        appDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build(),
        userBlocker = blocker,
    )
}

/** 网站上的图换成现画的测试图，每张等一会儿才出来。压缩过的故意弄糊，看得出什么时候换成了原图。 */
private fun labImageLoader(context: Context, scene: ImageLabScene): ImageLoader {
    val brokenOnce = mutableSetOf<String>()
    val downloaded = mutableSetOf<String>()
    val interceptor = Interceptor { chain ->
        val url = chain.request.data.toString()
        val name = url.substringAfterLast("/lab-", "")
        if (name.isEmpty()) return@Interceptor chain.proceed(chain.request)
        val isCompressed = "/large/" in url
        if (url !in downloaded) delay(if (isCompressed) IMAGE_MILLIS else ORIGINAL_MILLIS)
        downloaded += url
        if (scene == ImageLabScene.Broken && name == "tall" && brokenOnce.add(name)) {
            return@Interceptor ErrorResult(null, chain.request, IOException("连接超时")) as ImageResult
        }
        val samples = withContext(Dispatchers.IO) { SampleImages(context) }
        val request =
            chain.request.newBuilder().data(samples.named(name)).memoryCacheKey(url).build()
        val sized = if (isCompressed) chain.withSize(Size(COMPRESSED_PX, COMPRESSED_PX)) else chain
        sized.proceed(request)
    }
    return context.imageLoader.newBuilder().components { add(interceptor) }.build()
}

private fun labImage(scene: ImageLabScene): Image {
    val names =
        when (scene) {
            ImageLabScene.Single -> listOf("tall")
            else -> listOf("wide", "tall", "square", "strip", "wide")
        }
    val files =
        names.mapIndexed { index, name ->
            File(id = "lab$index", mime = "image/png", name = "lab-$name", path = "", type = "image")
        }
    val isBare = scene == ImageLabScene.Bare
    val time = Instant.now().minusSeconds(3 * 24 * 3600)
    val author = labUser("作者甲")
    return Image(
        id = scene.name,
        title =
            if (scene == ImageLabScene.LongText) "名字特别特别长的一组图，".repeat(6) else scene.title,
        liked = false,
        numComments = 0,
        numLikes = 1234,
        numViews = 56789,
        body =
            when {
                isBare -> null
                scene == ImageLabScene.LongText -> LONG_TEXT.repeat(12)
                else -> LONG_TEXT
            },
        createdAt = time,
        updatedAt = time,
        deletedAt = null,
        slug = null,
        user = if (isBare) author.copy(deletedAt = time) else author,
        tags =
            if (isBare) emptyList()
            else listOf("mmd", "genshin_impact", "blender", "4k").map { Tag(it, "general") },
        numImages = files.size,
        rating = "general",
        files = files,
        thumbnail = files.first(),
    )
}
