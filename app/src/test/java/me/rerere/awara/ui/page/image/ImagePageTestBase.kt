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
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.image.ImageGallery
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.ui.page.SitePageTestBase
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
 * 每张图都是 400 × 200 px 的蓝色。页面上宽 608 px，点开后铺满屏幕宽度，占着竖向 660 到 1060 px。
 */
abstract class ImagePageTestBase : SitePageTestBase() {
    /** 站上的图片信息：返回图片，或者抛出请求失败的原因 */
    protected var image: () -> Any = { onlineImage() }

    /** 这些图加载不出来，写文件名 */
    protected val brokenFiles = mutableSetOf<String>()

    /** 按顺序记下加载过哪些图，例如 `large/0.png`，头像不算 */
    protected val loadedImages = mutableListOf<String>()

    /** 保存图片时下载了哪些地址 */
    protected val downloads = mutableListOf<String>()

    private val blue =
        Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "getImage" -> image()
            "likeImage",
            "unlikeImage",
            "followUser",
            "unfollowUser" -> retrofit2.Response.success(Unit)
            else -> error("图片详情页不该调用 $method")
        }

    override fun modules(): List<Module> {
        val http =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    downloads += chain.request().url.toString()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(500)
                        .message("")
                        .body("".toResponseBody())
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
            mediaRepo = MediaRepo(OkHttpClient(), api),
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

    internal fun ComposeTestScreen.click(text: String) {
        clickText(text)
        settle()
    }
}
