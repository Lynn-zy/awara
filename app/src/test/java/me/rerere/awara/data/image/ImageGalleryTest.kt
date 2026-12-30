package me.rerere.awara.data.image

import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 把网络图片存进相册的 `Pictures/Awara`。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageGalleryTest {
    private val context = RuntimeEnvironment.getApplication()
    private val gallery = ImageGallery(context, OkHttpClient())
    private val server = MockWebServer()
    private val album =
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "Awara",
        )

    private val jpeg =
        ByteArrayOutputStream()
            .also {
                Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
                    .compress(Bitmap.CompressFormat.JPEG, 90, it)
            }
            .toByteArray()

    @Before fun setUp() = server.start(InetAddress.getByName("127.0.0.1"), 0)

    @After
    fun tearDown() {
        server.shutdown()
        album.deleteRecursively()
    }

    private fun save(path: String, body: ByteArray, type: String = "image/jpeg") = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", type).setBody(Buffer().write(body)))
        saveAll(path).single()
    }

    private suspend fun saveAll(vararg paths: String, onSaving: (Int) -> Unit = {}) =
        gallery.saveAll(paths.map { "http://127.0.0.1:${server.port}$it" }, onSaving)

    private fun leftoverDownloads() =
        context.cacheDir.listFiles().orEmpty().filter { it.name.startsWith("awara_img_download_") }

    /** 存的是下载下来的原文件，没有重新压缩；重名时另起名字，不盖掉旧的 */
    @Test
    @Config(sdk = [28])
    fun oldAndroidGetsTheOriginalFileInPictures() {
        assertEquals(ImageSaveResult.Saved, save("/large/cover.jpg", jpeg))
        assertEquals(ImageSaveResult.Saved, save("/large/cover.jpg", jpeg))
        assertEquals(setOf("cover.jpg", "cover (1).jpg"), album.list()!!.toSet())
        assertArrayEquals(jpeg, File(album, "cover.jpg").readBytes())
        assertTrue(leftoverDownloads().isEmpty())
    }

    /** 地址写的是 png，内容其实是 jpeg，存成相册打得开的扩展名 */
    @Test
    @Config(sdk = [28])
    fun theExtensionFollowsTheContentNotTheUrl() {
        assertEquals(ImageSaveResult.Saved, save("/a/cover.png", jpeg, type = "image/png"))
        assertEquals(listOf("cover.jpg"), album.list()!!.toList())
    }

    @Test
    @Config(sdk = [28])
    fun aPageThatOnlyClaimsToBeAnImageIsNotSaved() {
        val page = "<html>请先登录</html>".toByteArray()
        assertEquals(ImageSaveResult.NotAnImage, save("/a/cover.png", page, type = "image/png"))
        assertEquals(ImageSaveResult.NotAnImage, save("/a/cover.png", page, type = "text/html"))
        assertFalse(album.exists() && album.list()!!.isNotEmpty())
        assertTrue(leftoverDownloads().isEmpty())
    }

    @Test
    @Config(sdk = [28])
    fun aFailedDownloadLeavesNothingBehind() {
        server.enqueue(MockResponse().setResponseCode(404))
        val result = runBlocking { saveAll("/gone.jpg").single() }
        assertEquals(ImageSaveResult.Failed, result)
        assertFalse(album.exists() && album.list()!!.isNotEmpty())
        assertTrue(leftoverDownloads().isEmpty())
    }

    /** 中间一张下载不了，后面的照样存 */
    @Test
    @Config(sdk = [28])
    fun aBatchIsSavedInOrderAndSkipsWhatFails() {
        fun enqueue(status: Int) =
            server.enqueue(MockResponse().setResponseCode(status).setBody(Buffer().write(jpeg)))
        listOf(200, 404, 200).forEach(::enqueue)
        val started = mutableListOf<Int>()
        val results = runBlocking { saveAll("/a.jpg", "/b.jpg", "/c.jpg") { started += it } }
        assertEquals(listOf(ImageSaveResult.Saved, ImageSaveResult.Failed, ImageSaveResult.Saved), results)
        assertEquals(listOf(0, 1, 2), started)
        assertEquals(listOf("/a.jpg", "/b.jpg", "/c.jpg"), List(3) { server.takeRequest().path })
        assertEquals(setOf("a.jpg", "c.jpg"), album.list()!!.toSet())
    }

    /** Android 10 起不用权限，先登记成没写完，写完才让相册看到 */
    @Test
    @Config(sdk = [33])
    fun newAndroidPublishesThroughTheMediaStore() {
        val resolver = shadowOf(context.contentResolver)
        assertFalse(gallery.needsStoragePermission())
        assertEquals(ImageSaveResult.Saved, save("/large/cover.jpg", jpeg))
        val added = resolver.insertStatements.single()
        assertEquals(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, added.uri)
        assertEquals("cover.jpg", added.contentValues.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
        assertEquals("Pictures/Awara", added.contentValues.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        val published = resolver.updateStatements.single()
        assertEquals(0, published.contentValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
    }

    @Test
    @Config(sdk = [28])
    fun oldAndroidAsksForPermissionFirst() {
        assertTrue(gallery.needsStoragePermission())
        shadowOf(context).grantPermissions(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        assertFalse(gallery.needsStoragePermission())
    }
}
