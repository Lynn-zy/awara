package me.rerere.awara.data.image

import java.io.IOException
import java.io.OutputStream
import java.net.URI
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import me.rerere.awara.ui.component.iwara.isSafeImageUrl
import okhttp3.OkHttpClient
import okhttp3.Request

// 单张图片最大下载限制（默认 30MB）
const val DEFAULT_MAX_IMAGE_SIZE = 30 * 1024 * 1024L
private const val BUFFER_SIZE = 8192

/** 使用独立异常类型区分大小限制，界面无需解析底层错误文本。 */
internal class ImageTooLargeException : IOException("Image exceeds size limit")

/**
 * 校验响应的 Content-Type 是否为合法的图片 MIME 类型
 *
 * @param contentType HTTP 响应头中的 Content-Type
 * @param url 请求的图片 URL
 * @return 若为图片类型或已知图片扩展名则返回 true
 */
internal fun isImageContentType(contentType: String?, url: String): Boolean {
    val cleanType = contentType?.substringBefore(';')?.trim()?.lowercase()
    if (cleanType != null && cleanType.startsWith("image/")) {
        return true
    }
    // 某些 CDN 对二进制文件返回 octet-stream 或无类型，此时通过 URL 扩展名进行二次判断
    if (
        cleanType == null ||
            cleanType == "application/octet-stream" ||
            cleanType == "binary/octet-stream"
    ) {
        val path =
            try {
                URI(url).path?.lowercase().orEmpty()
            } catch (_: Exception) {
                url.substringBefore('?').substringBefore('#').lowercase()
            }
        val allowedExtensions = listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp", ".svg")
        return allowedExtensions.any { path.endsWith(it) }
    }
    return false
}

/**
 * 从图片地址里取一个能当文件名的名字，不带扩展名。
 *
 * @return 地址里没有像样的名字时用 `awara_` 加当前时间
 */
internal fun imageBaseName(url: String): String {
    val path =
        try {
            URI(url).path.orEmpty()
        } catch (_: Exception) {
            url.substringBefore('?').substringBefore('#')
        }
    val name = path.substringAfterLast('/').substringBeforeLast('.')
    return name.replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_").take(120).ifBlank {
        "awara_${System.currentTimeMillis()}"
    }
}

/**
 * 从网络下载图片流并写入目标输出流（纯传输函数，便于单测与 MockWebServer 验证）
 *
 * @param client OkHttpClient 实例
 * @param url 图片地址
 * @param outputStream 目标输出流（由调用方负责打开与关闭）
 * @param maxSizeBytes 最大允许下载字节数，默认 30MB
 * @return 实际写入的字节总数
 */
suspend fun downloadImageStream(
    client: OkHttpClient,
    url: String,
    outputStream: OutputStream,
    maxSizeBytes: Long = DEFAULT_MAX_IMAGE_SIZE,
): Long =
    withContext(Dispatchers.IO) {
        require(isSafeImageUrl(url)) { "Invalid image URL" }
        require(maxSizeBytes > 0) { "Invalid image size limit" }
        val request = Request.Builder().url(url).header("Accept", "image/*,*/*;q=0.8").build()
        val call = client.newCall(request)
        suspendCancellableCoroutine { continuation ->
            // 响应头读完后仍保持取消绑定，阻塞在读图片正文时也能立即断开连接。
            continuation.invokeOnCancellation { call.cancel() }
            try {
                val copied =
                    call.execute().use { response ->
                        if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                        val body = response.body ?: throw IOException("Empty response body")
                        require(isImageContentType(body.contentType()?.toString(), url)) {
                            "Invalid image content type"
                        }
                        if (body.contentLength() > maxSizeBytes) throw ImageTooLargeException()
                        var total = 0L
                        body.byteStream().use { input ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                continuation.context.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > maxSizeBytes) throw ImageTooLargeException()
                                outputStream.write(buffer, 0, count)
                            }
                        }
                        if (total == 0L) throw IOException("Empty image body")
                        outputStream.flush()
                        total
                    }
                continuation.resume(copied)
            } catch (exception: Exception) {
                continuation.resumeWithException(exception)
            }
        }
    }
