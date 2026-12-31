package me.rerere.awara.ui.page.image

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsNode
import androidx.lifecycle.SavedStateHandle
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.request.ErrorResult
import coil.request.SuccessResult
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.image.ImageGallery
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.page.SitePageTestBase
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Before
import org.koin.core.context.GlobalContext
import org.koin.core.module.Module
import org.koin.dsl.module
import org.robolectric.Shadows.shadowOf

internal const val IMAGE_ID = "abc"
internal const val TITLE = "一组图"
internal const val AUTHOR_ID = "author"
internal const val SHEET = "图片信息"

/** 双击最多隔这么久（毫秒），点一下要等过了它才算数 */
internal const val AFTER_DOUBLE_TAP = 400

/**
 * 图片详情页测试共用的图片信息和图片。屏幕 800 × 1720 px，密度 2。
 *
 * 每张图都是 400 × 200 px 的蓝色。页面上铺满宽度，在顶栏和收起的抽屉中间；点开后占着竖向 660 到 1060 px。
 */
abstract class ImagePageTestBase : SitePageTestBase() {
    /** 站上的图片信息：返回图片，或者抛出请求失败的原因 */
    protected var image: () -> Any = { onlineImage() }

    /** 这些图加载不出来，写文件名 */
    protected val brokenFiles = mutableSetOf<String>()

    /** 按顺序记下加载过哪些图，例如 `large/0.png`，头像不算 */
    protected val loadedImages = mutableListOf<String>()

    /** 保存图片时下载了哪些原图，写文件名 */
    protected val downloads: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** 这些原图下载不下来，写文件名 */
    protected val unsavable: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** 喜欢这组图片的人 */
    protected var likers = emptyList<User>()

    /** 喜欢名单的总数，不写就和图片信息里的一样 */
    protected var likeTotal: Int? = null

    /** 作者最新的几组图片 */
    protected var authorImages = emptyList<Image>()

    /** 作者有多少粉丝 */
    protected var followers = 100

    private val blue =
        Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }

    private val png = ByteArrayOutputStream().also { blue.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "getImage" -> image()
            "likeImage",
            "unlikeImage",
            "followUser",
            "unfollowUser" -> retrofit2.Response.success(Unit)
            "getUserFollowers" -> Pager<Any>(followers, 1, 0, emptyList())
            "getImageLikes" ->
                likersPage(arguments, likers, likeTotal ?: (image() as Image).numLikes)
            "getImageList" -> Pager(7, 1, 0, authorImages)
            else -> error("图片详情页不该调用 $method")
        }

    override fun modules(): List<Module> {
        val http =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url
                    assertTrue("存的是原图：$url", "/image/original/" in url.encodedPath)
                    val name = url.pathSegments.last()
                    downloads += name
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(if (name in unsavable) 500 else 200)
                        .message("")
                        .body(png.toResponseBody("image/png".toMediaType()))
                        .build()
                }
                .build()
        return listOf(module { single { ImageGallery(app, http) } })
    }

    @Before
    fun loadImagesAtOnce() {
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .dispatcher(Dispatchers.Main.immediate)
                .interceptorDispatcher(Dispatchers.Main.immediate)
                .components {
                    add { chain ->
                        val url = chain.request.data.toString()
                        val name = url.substringAfterLast('/')
                        if ("/image/" in url) {
                            loadedImages += "${url.substringAfter("/image/").substringBefore('/')}/$name"
                        }
                        if (name in brokenFiles) ErrorResult(null, chain.request, IOException("断网"))
                        else
                            SuccessResult(
                                BitmapDrawable(app.resources, blue),
                                chain.request,
                                DataSource.MEMORY,
                            )
                    }
                }
                .build()
        )
    }

    /** [count] 张图，文件名依次是 `0.png`、`1.png`…… */
    protected fun onlineImage(count: Int = 3): Image {
        val files =
            List(count) { File("file$it", "image/png", "$it.png", path = "", type = "image") }
        return Image(
            id = IMAGE_ID,
            title = TITLE,
            liked = false,
            numComments = 0,
            numLikes = 10,
            numViews = 1234,
            body = "这组图的简介",
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = user(AUTHOR_ID),
            tags = listOf(Tag("tag_one", "general")),
            numImages = count,
            rating = "general",
            files = files,
            thumbnail = files.first(),
        )
    }

    protected fun viewModel() =
        ImageVM(
            savedStateHandle = SavedStateHandle(mapOf("id" to IMAGE_ID)),
            mediaRepo = mediaRepo,
            userRepo = UserRepo(api),
            appDatabase = db,
            userBlocker = GlobalContext.get().get(),
        )

    /** 等到图片信息有了结果。 */
    protected fun ImageVM.settled(): ImageVM {
        waitUntil({ "一直在加载" }) { state.content != ImageVM.ImageContent.Loading }
        shadowOf(Looper.getMainLooper()).idle()
        return this
    }

    /**
     * 打开图片详情页。
     *
     * @param wrap 页面外面还要套什么
     */
    internal fun onPage(
        vm: ImageVM = viewModel().settled(),
        reducedMotion: Boolean = true,
        wrap: @Composable (@Composable () -> Unit) -> Unit = { it() },
        check: (ComposeTestScreen) -> Unit,
    ) =
        runCompose(content = { wrap { Themed(reducedMotion) { ImagePage(vm) } } }) { screen ->
            screen.settle()
            check(screen)
        }

    /** 点开页面中间的图片 */
    internal fun ComposeTestScreen.openImage() {
        press(400f, 700f).lift()
        settle()
    }

    /** 点一下大图，等它确定不是双击 */
    internal fun ComposeTestScreen.tapFullImage() {
        press(400f, 860f).lift()
        waitFor(AFTER_DOUBLE_TAP)
        settle()
    }

    /** 是不是正看着大图 */
    internal fun ComposeTestScreen.showsFullImage() = findContentDescription("关闭") != null

    /** 抽屉顶上的拖动条，还在加载时没有 */
    internal fun ComposeTestScreen.grabber(): SemanticsNode? = findContentDescription(SHEET)

    internal val ComposeTestScreen.sheetTop: Float
        get() = requireNotNull(findTestTag(IMAGE_INFO_SHEET_TEST_TAG)) { "没有信息抽屉" }.boundsInRoot.top

    /** 抽屉让到了屏幕外面。那里量不出露出来的范围，只能看位置 */
    internal fun ComposeTestScreen.isSheetOffScreen() =
        requireNotNull(findTestTag(IMAGE_INFO_SHEET_TEST_TAG)).positionInRoot.y >= 1720f

    internal fun ComposeTestScreen.click(text: String) {
        clickText(text)
        settle()
    }
}
