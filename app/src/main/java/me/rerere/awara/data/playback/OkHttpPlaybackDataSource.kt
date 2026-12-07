package me.rerere.awara.data.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.HttpUtil
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Call
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

private const val DEFAULT_CONNECT_TIMEOUT_SECONDS = 10L
private const val DEFAULT_READ_TIMEOUT_SECONDS = 10L
private const val DEFAULT_WRITE_TIMEOUT_SECONDS = 10L
private const val MAX_ERROR_BODY_BYTES = 8 * 1024
private const val SKIP_BUFFER_BYTES = 4 * 1024

/**
 * 基于 OkHttp 的在线流媒体 HTTP 数据源，支持任意线程安全且非阻塞地取消在途网络请求。
 *
 * 与 Android 内置 `HttpURLConnection`（`DefaultHttpDataSource`）不同，本类通过 [cancel] 调用线程安全的
 * `Call.cancel()` 立刻打断阻塞中的网络读写，并将响应体与输入流的 [close] 严格保留在拥有者线程顺序执行，
 * 避免跨线程并发关闭触发 `AsyncTimeout` 重入或主线程同步网络排空。
 *
 * @property callFactory OkHttp 调用工厂
 */
@OptIn(UnstableApi::class)
internal class OkHttpPlaybackDataSource(private val callFactory: Call.Factory) :
    BaseDataSource(/* isNetwork= */ true), PlaybackCancelable {

    /** 构造 [OkHttpPlaybackDataSource] 实例的数据源工厂。 */
    class Factory(private val callFactory: Call.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = OkHttpPlaybackDataSource(callFactory)
    }

    @Volatile private var activeCall: Call? = null
    private val cancelled = AtomicBoolean(false)
    private var currentDataSpec: DataSpec? = null
    private var response: Response? = null
    private var responseInputStream: InputStream? = null
    private var opened = false
    private var bytesToRead = 0L
    private var bytesRead = 0L

    /** 线程安全地取消当前在途 HTTP 请求，不直接关闭流或触发同步网络操作。 */
    override fun cancel() {
        cancelled.set(true)
        try {
            activeCall?.cancel()
        } catch (_: Exception) {}
    }

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        bytesRead = 0L
        bytesToRead = 0L
        transferInitializing(dataSpec)
        if (cancelled.get()) {
            throw cancelledOpenException(dataSpec)
        }

        val request = buildRequest(dataSpec)
        val call = callFactory.newCall(request)
        activeCall = call
        if (cancelled.get()) {
            call.cancel()
            activeCall = null
            throw cancelledOpenException(dataSpec)
        }

        val currentResponse =
            try {
                call.execute()
            } catch (error: IOException) {
                activeCall = null
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    error,
                    dataSpec,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN,
                )
            }

        response = currentResponse
        val body = currentResponse.body
        val statusCode = currentResponse.code
        val headers = currentResponse.headers.toMultimap()

        if (!currentResponse.isSuccessful) {
            if (statusCode == 416) {
                val documentSize =
                    HttpUtil.getDocumentSize(currentResponse.header("Content-Range"))
                if (dataSpec.position == documentSize) {
                    body?.close()
                    opened = true
                    transferStarted(dataSpec)
                    return 0L
                }
                closeConnectionQuietly()
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            val errorBody = readBoundedErrorBody(body?.byteStream())
            closeConnectionQuietly()
            throw HttpDataSource.InvalidResponseCodeException(
                statusCode,
                currentResponse.message,
                null,
                headers,
                dataSpec,
                errorBody,
            )
        }

        val bytesToSkip = if (statusCode == 200 && dataSpec.position != 0L) dataSpec.position else 0L
        val contentLength = body?.contentLength() ?: C.LENGTH_UNSET.toLong()
        val availableLength =
            if (contentLength != C.LENGTH_UNSET.toLong()) {
                (contentLength - bytesToSkip).coerceAtLeast(0L)
            } else {
                C.LENGTH_UNSET.toLong()
            }
        bytesToRead =
            when {
                dataSpec.length != C.LENGTH_UNSET.toLong() &&
                    availableLength != C.LENGTH_UNSET.toLong() ->
                    minOf(dataSpec.length, availableLength)
                dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                else -> availableLength
            }

        responseInputStream = body?.byteStream()
        if (bytesToSkip > 0L) {
            try {
                skipFully(bytesToSkip, dataSpec)
            } catch (error: IOException) {
                closeConnectionQuietly()
                throw error
            }
        }

        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val spec =
            currentDataSpec
                ?: throw IOException("OkHttpPlaybackDataSource 尚未打开")
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining == 0L) return C.RESULT_END_OF_INPUT
            val readLength = minOf(length.toLong(), remaining).toInt()
            return readInternal(buffer, offset, readLength, spec)
        }
        return readInternal(buffer, offset, length, spec)
    }

    override fun getUri(): Uri? =
        response?.request?.url?.toString()?.let(Uri::parse) ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: emptyMap()

    override fun close() {
        try {
            activeCall?.cancel()
        } catch (_: Exception) {}
        activeCall = null
        closeConnectionQuietly()
        if (opened) {
            opened = false
            transferEnded()
        }
        currentDataSpec = null
        cancelled.set(false)
    }

    private fun cancelledOpenException(dataSpec: DataSpec): HttpDataSource.HttpDataSourceException =
        HttpDataSource.HttpDataSourceException(
            IOException("播放网络请求已取消"),
            dataSpec,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            HttpDataSource.HttpDataSourceException.TYPE_OPEN,
        )

    private fun buildRequest(dataSpec: DataSpec): Request {
        val parsedUrl =
            dataSpec.uri.toString().toHttpUrlOrNull()
                ?: throw HttpDataSource.HttpDataSourceException(
                    "无效的播放请求地址",
                    dataSpec,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN,
                )
        val builder = Request.Builder().url(parsedUrl)
        var hasRangeHeader = false
        var hasAcceptEncodingHeader = false
        for ((name, value) in dataSpec.httpRequestHeaders) {
            if (name.equals("Range", ignoreCase = true)) hasRangeHeader = true
            if (name.equals("Accept-Encoding", ignoreCase = true)) hasAcceptEncodingHeader = true
            builder.header(name, value)
        }
        if (!hasRangeHeader) {
            HttpUtil.buildRangeRequestHeader(dataSpec.position, dataSpec.length)?.let { range ->
                builder.header("Range", range)
            }
        }
        if (!hasAcceptEncodingHeader && !dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP)) {
            builder.header("Accept-Encoding", "identity")
        }
        val body: RequestBody? =
            when {
                dataSpec.httpBody != null -> dataSpec.httpBody!!.toRequestBody(null)
                dataSpec.httpMethod == DataSpec.HTTP_METHOD_POST -> ByteArray(0).toRequestBody(null)
                else -> null
            }
        builder.method(dataSpec.httpMethodString, body)
        return builder.build()
    }

    private fun readInternal(buffer: ByteArray, offset: Int, length: Int, spec: DataSpec): Int {
        val stream = responseInputStream ?: return C.RESULT_END_OF_INPUT
        val count =
            try {
                stream.read(buffer, offset, length)
            } catch (error: IOException) {
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    error,
                    spec,
                    HttpDataSource.HttpDataSourceException.TYPE_READ,
                )
            }
        if (count == -1) {
            if (bytesToRead != C.LENGTH_UNSET.toLong() && bytesRead < bytesToRead) {
                throw HttpDataSource.HttpDataSourceException(
                    EOFException("响应流提前结束"),
                    spec,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    HttpDataSource.HttpDataSourceException.TYPE_READ,
                )
            }
            return C.RESULT_END_OF_INPUT
        }
        bytesRead += count
        bytesTransferred(count)
        return count
    }

    private fun skipFully(bytesToSkip: Long, dataSpec: DataSpec) {
        val stream = responseInputStream ?: throw DataSourceException(
            PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
        )
        var remaining = bytesToSkip
        val skipBuffer = ByteArray(SKIP_BUFFER_BYTES)
        while (remaining > 0L) {
            if (Thread.currentThread().isInterrupted || cancelled.get()) {
                throw InterruptedIOException("跳过前导字节被中断")
            }
            val read =
                try {
                    stream.read(skipBuffer, 0, minOf(remaining, skipBuffer.size.toLong()).toInt())
                } catch (error: IOException) {
                    throw HttpDataSource.HttpDataSourceException.createForIOException(
                        error,
                        dataSpec,
                        HttpDataSource.HttpDataSourceException.TYPE_OPEN,
                    )
                }
            if (read == -1) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            remaining -= read
            bytesTransferred(read)
        }
    }

    private fun readBoundedErrorBody(stream: InputStream?): ByteArray {
        if (stream == null) return byteArrayOf()
        return try {
            val buffer = ByteArray(MAX_ERROR_BODY_BYTES)
            var total = 0
            while (total < buffer.size) {
                val read = stream.read(buffer, total, buffer.size - total)
                if (read <= 0) break
                total += read
            }
            buffer.copyOf(total)
        } catch (_: IOException) {
            byteArrayOf()
        }
    }

    private fun closeConnectionQuietly() {
        try {
            responseInputStream?.close()
        } catch (_: IOException) {}
        responseInputStream = null
        try {
            response?.close()
        } catch (_: IOException) {}
        response = null
    }

    companion object {
        /**
         * 基于基础 [OkHttpClient] 派生支持跨协议重定向的纯净流媒体 HTTP 客户端。
         *
         * @param baseClient 共享连接池的基础客户端
         * @return 已清除应用层拦截器与 CookieJar 的流媒体专用 [OkHttpClient]
         */
        fun createClient(baseClient: OkHttpClient): OkHttpClient =
            baseClient
                .newBuilder()
                .apply {
                    interceptors().clear()
                    networkInterceptors().clear()
                    cookieJar(CookieJar.NO_COOKIES)
                }
                .followRedirects(true)
                .followSslRedirects(true)
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .connectTimeout(DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(DEFAULT_WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
    }
}
