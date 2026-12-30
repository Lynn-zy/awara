package me.rerere.awara.ui.component.image

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageResult
import coil.request.SuccessResult
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import me.rerere.awara.data.image.ImageGallery
import me.rerere.awara.ui.PageNavHost
import me.rerere.awara.ui.page
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.material3Tokens
import me.rerere.awara.ui.style.runCompose
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.LocalKoinScope
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val URL = "https://example.com/blue.png"

/**
 * 大图预览。屏幕 800 × 1720 px，页面是白的，小图是 240 × 120 px 的蓝色，左上角在 (100, 200)。
 *
 * 小图和大图都是蓝的，画面上蓝色的范围就是图片现在的位置；两张同时出现时范围会变大。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class ImagePreviewTest {
    private val context = RuntimeEnvironment.getApplication()
    private val blue =
        Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }
    private var fullImage = blue
    private val thumbnailRect = Rect(100f, 200f, 340f, 320f)

    /** 连上了一直不回，保存就停在进行中 */
    private val neverAnswers =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                CountDownLatch(1).await(5, TimeUnit.SECONDS)
                throw IOException("${chain.request().url}")
            }
            .build()

    private lateinit var preview: ImagePreviewState
    private var showsThumbnail by mutableStateOf(true)
    private var failsToLoad = false
    private var pageTaps = 0

    @Before
    fun setUp() {
        startKoin { modules(module { single { ImageGallery(context, neverAnswers) } }) }
        val loader =
            ImageLoader.Builder(context)
                .dispatcher(Dispatchers.Main.immediate)
                .interceptorDispatcher(Dispatchers.Main.immediate)
                .components {
                    add(
                        object : Interceptor {
                            override suspend fun intercept(chain: Interceptor.Chain): ImageResult =
                                if (failsToLoad) {
                                    ErrorResult(null, chain.request, IOException("没有网络"))
                                } else {
                                    SuccessResult(
                                        BitmapDrawable(context.resources, fullImage),
                                        chain.request,
                                        DataSource.MEMORY,
                                    )
                                }
                        }
                    )
                }
                .build()
        loader.memoryCache!![MemoryCache.Key(URL)] = MemoryCache.Value(blue)
        Coil.setImageLoader(loader)
    }

    @After
    fun tearDown() {
        Coil.reset()
        stopKoin()
    }

    @OptIn(KoinInternalApi::class)
    @Composable
    private fun Styled(reducedMotion: Boolean = false, content: @Composable () -> Unit) =
        CompositionLocalProvider(
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope
        ) {
            MaterialTheme {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion, content = content)
            }
        }

    /** 白色页面，上面有一张小图。点小图放大，点别处记一次 */
    @Composable
    private fun PageWithThumbnail() {
        preview = LocalImagePreview.current
        val source = rememberImagePreviewSource()
        Box(
            Modifier.fillMaxSize().background(Color.White).clickable(null, null) { pageTaps++ }
        ) {
            Text("页面上的字", Modifier.offset(200.dp, 700.dp))
            if (showsThumbnail) {
                Box(
                    Modifier.offset(50.dp, 100.dp)
                        .size(120.dp, 60.dp)
                        .imagePreviewSource(source)
                        .background(Color.Blue)
                        .clickable(null, null) { preview.open(PreviewImage(URL, "蓝色的图"), source) }
                )
            }
        }
    }

    private fun onPage(reducedMotion: Boolean = false, block: (ComposeTestScreen) -> Unit) =
        runCompose(
            content = { Styled(reducedMotion) { ImagePreviewHost { PageWithThumbnail() } } },
            block = block,
        )

    private fun ComposeTestScreen.openPreview() = press(220f, 260f).lift()

    /** 画面上蓝色的范围。半透明的蓝也算 */
    private fun ComposeTestScreen.blueArea(): Rect? {
        val bitmap = renderToBitmap()
        val row = IntArray(800)
        var area: Rect? = null
        for (y in 0 until 1720 step 2) {
            bitmap.getPixels(row, 0, 800, 0, y, 800, 1)
            val isBlue = { x: Int -> Color(row[x]).let { it.blue > it.red + 0.15f && it.blue > it.green + 0.15f } }
            val left = (0 until 800).firstOrNull(isBlue) ?: continue
            val right = (799 downTo 0).first(isBlue)
            area =
                Rect(
                    minOf(area?.left ?: 800f, left.toFloat()),
                    area?.top ?: y.toFloat(),
                    maxOf(area?.right ?: 0f, right + 1f),
                    y + 2f,
                )
        }
        return area
    }

    private fun assertNear(expected: Rect, actual: Rect?, tolerance: Float) {
        assertNotNull("画面上没有图片", actual)
        val off =
            listOf(
                    actual!!.left - expected.left,
                    actual.top - expected.top,
                    actual.right - expected.right,
                    actual.bottom - expected.bottom,
                )
                .maxOf(::abs)
        assertTrue("应在 $expected，实际 $actual", off <= tolerance)
    }

    /** 放大后占满屏宽、上下居中：800 × 400 */
    private val fullRect = Rect(0f, 660f, 800f, 1060f)

    @Test
    fun theImageGrowsFromTheThumbnailToTheFullWidth() = onPage { screen ->
        screen.openPreview()
        var previous = screen.blueArea()!!
        assertNear(thumbnailRect, previous, tolerance = 90f)
        repeat(12) {
            screen.frames(1)
            val now = screen.blueArea()!!
            assertTrue("越来越大：${previous.width} → ${now.width}", now.width >= previous.width - 2)
            assertEquals("只有一张图在飞，形状不变", now.width / 2, now.height, 6f)
            previous = now
        }
        screen.settle()
        assertNear(fullRect, screen.blueArea(), tolerance = 2f)
    }

    /** 一组几十张的原图全留着会占满内存，应用会被系统杀掉 */
    @Test
    fun aGalleryKeepsOnlyTheImagesNearTheOneOnScreen() =
        runCompose(
            content = {
                Styled { ImagePreviewHost { preview = LocalImagePreview.current } }
            }
        ) { screen ->
            val images = List(8) { PreviewImage("$URL?$it", "第 ${it + 1} 张") }
            val source = ImagePreviewSource()
            preview.open(PreviewGallery(images, sourceOf = { source }), page = 0)
            screen.settle()
            val shown = requireNotNull(preview.shown)
            repeat(7) {
                screen.press(700f, 860f).apply { moveTo(100f, 860f) }.lift()
                screen.settle()
            }
            assertEquals("翻到了最后一张", 7, shown.pager.currentPage)
            assertEquals(
                "还留着原图的",
                listOf(5, 6, 7),
                images.indices.filter { shown.pageAt(it).fullImage != null },
            )
        }

    @Test
    fun tappingTheImageSendsItBackToTheThumbnail() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        screen.press(400f, 860f).lift()
        // 等过了双击的时间才算点了一下
        screen.waitFor(400)
        screen.settle()
        assertFalse(preview.isOpen)
        assertNull(preview.shown)
        assertNear(thumbnailRect, screen.blueArea(), tolerance = 1f)
        assertEquals("这一下没有落到页面上", 0, pageTaps)
    }

    /** 放大到一半关闭，再放大，每次都从当时的大小接着走 */
    @Test
    fun theFlightTurnsAroundFromWhereverItIs() = onPage { screen ->
        screen.openPreview()
        screen.frames(4)
        val opening = screen.blueArea()!!
        assertTrue("确实停在半路：$opening", opening.width in 300f..780f)
        preview.close()
        screen.frames(1)
        assertNear(opening, screen.blueArea(), tolerance = 90f)
        screen.frames(3)
        val closing = screen.blueArea()!!
        // 缩回去的路上再点小图
        screen.press(220f, 260f).lift()
        assertTrue(preview.isOpen)
        assertNear(closing, screen.blueArea(), tolerance = 130f)
        screen.settle()
        assertNear(fullRect, screen.blueArea(), tolerance = 2f)
    }

    /** 开着的时候列表刷新，小图没了：原地淡出，不往别处飞 */
    @Test
    fun theImageFadesOutInPlaceWhenItsThumbnailIsGone() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        showsThumbnail = false
        screen.settle()
        preview.close()
        repeat(5) {
            screen.frames(1)
            assertNear(fullRect, screen.blueArea(), tolerance = 2f)
        }
        screen.settle()
        assertNull(preview.shown)
        assertNull(screen.blueArea())
    }

    @Test
    fun reducedMotionFadesInsteadOfFlying() = onPage(reducedMotion = true) { screen ->
        screen.openPreview()
        screen.frames(2)
        // 淡入时原处的小图还在，大图直接在最后的位置出现
        assertNear(Rect(0f, 200f, 800f, 1060f), screen.blueArea(), tolerance = 4f)
        screen.settle()
        assertNear(fullRect, screen.blueArea(), tolerance = 2f)
        preview.close()
        screen.settle()
        assertNear(thumbnailRect, screen.blueArea(), tolerance = 1f)
    }

    @Test
    fun draggingDownFollowsTheFingerAndClosesWhenFarEnough() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        val finger = screen.press(400f, 860f)
        finger.moveTo(400f, 950f)
        val started = screen.blueArea()!!
        finger.moveTo(400f, 1050f)
        val dragged = screen.blueArea()!!
        assertEquals("手指走多少图片走多少", 100f, dragged.center.y - started.center.y, 6f)
        assertTrue("越往下越小", dragged.width < started.width)
        finger.hold(160)
        finger.lift()
        screen.settle()
        assertTrue("拖得不够远，弹回来", preview.isOpen)
        assertNear(fullRect, screen.blueArea(), tolerance = 2f)

        screen.press(400f, 860f).apply { moveTo(400f, 1300f); hold(160) }.lift()
        assertFalse("拖远了，松手就关", preview.isOpen)
        screen.settle()
        assertNear(thumbnailRect, screen.blueArea(), tolerance = 1f)
    }

    @Test
    fun aQuickFlickDownClosesTheImage() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        val finger = screen.press(400f, 860f)
        finger.moveTo(400f, 950f, steps = 3)
        val before = screen.blueArea()!!
        finger.liftAt(400f, 980f)
        assertFalse(preview.isOpen)
        // 小图在上面，但刚松手时还顺着手指往下走一点，不会猛地折回
        assertTrue(screen.blueArea()!!.center.y >= before.center.y - 5f)
        screen.settle()
        assertNear(thumbnailRect, screen.blueArea(), tolerance = 1f)
    }

    /** 往上拖、横着拖都不关；放大以后往下拖是平移 */
    @Test
    fun otherDragsDoNotCloseTheImage() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        for ((x, y) in listOf(400f to 300f, 700f to 900f)) {
            screen.press(400f, 860f).apply { moveTo(x, y) }.lift()
            screen.settle()
            assertTrue(preview.isOpen)
        }
        screen.press(400f, 860f).lift()
        screen.waitFor(80)
        screen.press(400f, 860f).lift()
        screen.settle()
        assertTrue(preview.shown!!.current.zoom.isZoomed)
        screen.press(400f, 860f).apply { moveTo(400f, 1400f) }.lift()
        screen.settle()
        assertTrue(preview.isOpen)
    }

    /** 拖到一半按下第二根手指改成缩放，图片回到原处而不是关掉 */
    @Test
    fun aSecondFingerTurnsTheDragIntoAPinch() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        val fingers = screen.TwoFingers(Offset(300f, 860f), Offset(500f, 860f))
        fingers.moveTo(Offset(200f, 1200f), Offset(600f, 1200f))
        fingers.lift()
        screen.settle()
        assertTrue(preview.isOpen)
        assertEquals(2f, preview.shown!!.current.zoom.transform.scale, 0.1f)
        assertEquals(Offset.Zero, preview.shown!!.drag.offset)
    }

    @Test
    fun aFailedImageCanBeRetried() {
        failsToLoad = true
        onPage { screen ->
            screen.openPreview()
            screen.settle()
            assertNotNull(screen.findText("图片加载失败"))
            assertNear(fullRect, screen.blueArea(), tolerance = 2f)
            failsToLoad = false
            screen.clickText("重试")
            screen.settle()
            assertNull(screen.findText("图片加载失败"))
            assertTrue(preview.isOpen)
        }
    }

    /** [text] 所在的那块底板现在的颜色 */
    private fun ComposeTestScreen.colorBehind(text: String): Color {
        val bounds = findUnmergedText(text)!!.boundsInRoot
        return Color(renderToBitmap().getPixel(bounds.left.toInt() - 12, bounds.center.y.toInt()))
    }

    /** 失败的说明和顶上的按钮一样，起飞到后半程才出现，往下拖时先消失 */
    @Test
    fun theFailureNoteFadesWithTheImage() {
        failsToLoad = true
        onPage { screen ->
            screen.openPreview()
            assertTrue("刚起飞时还看不到", screen.colorBehind("图片加载失败").luminance() > 0.5f)

            screen.settle()
            val finger = screen.press(400f, 1200f)
            finger.moveTo(400f, 1650f)
            val at = screen.findUnmergedText("图片加载失败")!!.boundsInRoot
            val picture = screen.renderToBitmap()
            assertEquals(
                "拖到一半已经看不到了",
                picture.getPixel(40, at.center.y.toInt()),
                picture.getPixel(at.left.toInt() - 12, at.center.y.toInt()),
            )
            finger.cancel()
        }
    }

    @Test
    fun tappingTheFailureNoteDoesNotCloseTheImage() {
        failsToLoad = true
        onPage { screen ->
            screen.openPreview()
            screen.settle()
            val note = screen.findUnmergedText("图片加载失败")!!.boundsInRoot.center
            screen.press(note.x, note.y).lift()
            screen.waitFor(400)
            assertTrue(preview.isOpen)
        }
    }

    /** 大图开着时提示条压在黑底上，用深色主题的浅底；关掉以后回到浅色的页面上，换回深底 */
    @Test
    fun theSnackbarMatchesWhatIsBehindIt() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        screen.clickContentDescription("复制图片链接")
        screen.settle()
        assertEquals(material3Tokens(darkTheme = true).colors.snackbar, screen.colorBehind("已复制到剪贴板"))
        screen.clickContentDescription("蓝色的图")
        screen.settle()
        assertNull(preview.shown)
        assertEquals(material3Tokens(darkTheme = false).colors.snackbar, screen.colorBehind("已复制到剪贴板"))
    }

    @Test
    fun screenReadersReachTheImageAndItsButtonsButNotThePageBelow() = onPage { screen ->
        assertNotNull(screen.findText("页面上的字"))
        screen.openPreview()
        screen.settle()
        assertNull(screen.findText("页面上的字"))
        assertNotNull(screen.findContentDescription("复制图片链接"))
        assertNotNull(screen.findText("保存图片"))
        screen.clickContentDescription("蓝色的图")
        screen.settle()
        assertFalse(preview.isOpen)
        assertNotNull(screen.findText("页面上的字"))
        assertNull("关掉以后按钮不能还在", screen.findText("保存图片"))
    }

    /** 保存中按钮是灰的，再点它或者点按钮之间的空隙，大图都不能关掉 */
    @Test
    fun tappingTheTopBarNeverClosesTheImage() = onPage { screen ->
        screen.openPreview()
        screen.settle()
        val save = screen.findText("保存图片")!!.boundsInRoot.center
        repeat(2) {
            screen.press(save.x, save.y).lift()
            screen.waitFor(400)
            assertTrue(preview.isOpen)
        }
        screen.press(250f, save.y).lift()
        screen.waitFor(400)
        assertTrue(preview.isOpen)
    }

    /** 透明图片放大后，缩略图不能还垫在下面。这里原图是全透明的，画了缩略图就会看到蓝色 */
    @Test
    fun theThumbnailIsGoneOnceTheFullImageIsShown() {
        fullImage = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        onPage { screen ->
            screen.openPreview()
            screen.settle()
            assertNull(screen.blueArea())
        }
    }

    /** 小图上半截滚到了外面，起飞时那一半也不露出来 */
    @Test
    fun theHiddenPartOfTheThumbnailStaysHiddenAtTakeOff() {
        var source: ImagePreviewSource? = null
        runCompose(
            content = {
                Styled {
                    ImagePreviewHost {
                        preview = LocalImagePreview.current
                        val thumbnail = rememberImagePreviewSource().also { source = it }
                        Box(Modifier.fillMaxSize().background(Color.White)) {
                            Box(
                                Modifier.offset(50.dp, 130.dp)
                                    .size(120.dp, 30.dp)
                                    .verticalScroll(rememberScrollState(initial = 60))
                            ) {
                                Box(
                                    Modifier.size(120.dp, 60.dp)
                                        .imagePreviewSource(thumbnail)
                                        .background(Color.Blue)
                                )
                            }
                        }
                    }
                }
            }
        ) { screen ->
            assertNear(Rect(100f, 260f, 340f, 320f), screen.blueArea(), tolerance = 2f)
            preview.open(PreviewImage(URL, ""), source!!)
            screen.frames(1)
            assertTrue("上半截没有突然冒出来", screen.blueArea()!!.top >= 250f)
            screen.settle()
            assertNear(fullRect, screen.blueArea(), tolerance = 2f)
        }
    }

    /** 第一次返回收起大图，紧接着第二次离开页面，大图跟着页面一起走，不留在下一页上 */
    @Test
    fun aSecondBackLeavesThePageAndTakesTheImageAlong() {
        lateinit var navController: NavHostController
        runCompose(
            content = {
                Styled {
                    navController = rememberNavController()
                    PageNavHost(navController, startRoute = "home", Modifier.fillMaxSize()) {
                        page("home") { Box(Modifier.fillMaxSize().background(Color.Red)) }
                        page("photo") { PageWithThumbnail() }
                    }
                }
            }
        ) { screen ->
            navController.navigate("photo")
            screen.settle()
            screen.openPreview()
            screen.settle()
            val back = screen.activity.onBackPressedDispatcher

            back.onBackPressed()
            assertFalse(preview.isOpen)
            assertEquals("第一次只收起大图", "photo", navController.currentDestination?.route)
            screen.frames(3)
            back.onBackPressed()
            assertEquals("home", navController.currentDestination?.route)
            screen.settle()
            assertNull(screen.blueArea())
            assertEquals(Color.Red, Color(screen.renderToBitmap().getPixel(400, 860)))
        }
    }
}
