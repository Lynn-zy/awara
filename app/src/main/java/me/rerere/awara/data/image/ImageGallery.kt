package me.rerere.awara.data.image

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okhttp3.OkHttpClient

/** 存到相册里的哪个文件夹 */
private const val ALBUM = "Awara"

private const val SVG_TYPE = "image/svg+xml"

/** 保存图片的结果 */
enum class ImageSaveResult {
    Saved,
    TooLarge,
    NotAnImage,
    Failed,
}

/**
 * 把网络图片存进系统相册的 `Pictures/Awara`。
 *
 * 先下载到缓存里，确认是完整的图片以后才放进相册，失败时相册里不会留下半张图。
 */
class ImageGallery(private val context: Context, private val client: OkHttpClient) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 现在保存要不要先申请存储权限。Android 10 起往相册里添加图片不需要权限 */
    fun needsStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED

    /**
     * 一张一张地下载 [urls] 并存进相册，先后和传进来的一样。
     *
     * 调用方取消了也会存完：点了保存就离开页面，图片照样在相册里。
     *
     * @param onSaving 开始存第几张，从 0 数。在后台线程调用
     * @return 每一张的结果
     */
    suspend fun saveAll(urls: List<String>, onSaving: (index: Int) -> Unit): List<ImageSaveResult> =
        scope
            .async {
                urls.mapIndexed { index, url ->
                    onSaving(index)
                    saveNow(url)
                }
            }
            .await()

    private suspend fun saveNow(url: String): ImageSaveResult =
        try {
            val download = File.createTempFile("awara_img_download_", ".tmp", context.cacheDir)
            try {
                download.outputStream().use { downloadImageStream(client, url, it) }
                val type = imageType(download, url)
                if (type == null) {
                    ImageSaveResult.NotAnImage
                } else {
                    val name = "${imageBaseName(url)}.${extensionOf(type)}"
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        addToMediaStore(download, name, type)
                    } else {
                        copyToPictures(download, name, type)
                    }
                    ImageSaveResult.Saved
                }
            } finally {
                download.delete()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: ImageTooLargeException) {
            ImageSaveResult.TooLarge
        } catch (_: IllegalArgumentException) {
            ImageSaveResult.NotAnImage
        } catch (_: Exception) {
            ImageSaveResult.Failed
        }

    /** 先登记成「还没写完」，写完才让相册看到。 */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun addToMediaStore(image: File, name: String, type: String) {
        val resolver = context.contentResolver
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, type)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/$ALBUM",
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        val entry =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("相册没有接受这张图片")
        try {
            val output = resolver.openOutputStream(entry) ?: throw IOException("打不开相册里的文件")
            output.use { image.inputStream().use { input -> input.copyTo(it) } }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(entry, values, null, null)
        } catch (failure: Exception) {
            resolver.delete(entry, null, null)
            throw failure
        }
    }

    /** Android 9 及以下直接写文件，再通知相册来扫。 */
    private fun copyToPictures(image: File, name: String, type: String) {
        @Suppress("DEPRECATION")
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val album = File(pictures, ALBUM)
        if (!album.isDirectory && !album.mkdirs()) throw IOException("建不了相册文件夹")
        val target = unusedFile(album, name)
        try {
            image.copyTo(target)
        } catch (failure: Exception) {
            target.delete()
            throw failure
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(type), null)
    }
}

/** 按文件内容认出图片格式，认不出来的返回空。地址里的扩展名常常和内容对不上。 */
private fun imageType(file: File, url: String): String? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    return bounds.outMimeType
        ?: SVG_TYPE.takeIf { url.substringBefore('?').substringBefore('#').endsWith(".svg", true) }
}

private fun extensionOf(type: String): String =
    when (type) {
        "image/jpeg" -> "jpg"
        SVG_TYPE -> "svg"
        "image/x-ms-bmp" -> "bmp"
        else -> type.substringAfter('/')
    }

/** [folder] 里还没有人用的文件名：重名时在后面加 (1)、(2)。 */
private fun unusedFile(folder: File, name: String): File {
    val base = name.substringBeforeLast('.')
    val extension = name.substringAfterLast('.')
    return generateSequence(0) { it + 1 }
        .map { File(folder, if (it == 0) name else "$base ($it).$extension") }
        .first { !it.exists() }
}
