package me.rerere.awara.data.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import me.rerere.awara.data.diagnostics.CdnConnectionTracker
import me.rerere.awara.data.diagnostics.CdnTrackingDataSourceFactory
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 使用 IPv4 回环服务器验证 [OkHttpPlaybackDataSource] 的 Range、错误码与跨线程非阻塞取消行为。 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class OkHttpPlaybackDataSourceTest {
    private val server = MockWebServer()
    private val client = OkHttpPlaybackDataSource.createClient(OkHttpClient())

    @Before
    fun setUp() {
        server.start(InetAddress.getByName("127.0.0.1"), 0)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun loopbackUri(path: String): Uri =
        Uri.parse("http://127.0.0.1:${server.port}$path")

    /** 验证 Range 206 请求精确交付目标字节段且正确传递 Range 请求头。 */
    @Test
    fun rangeRequestReadsRequestedSegment() {
        val body = "0123456789abcdef".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 4-9/${body.size}")
                .setBody(Buffer().write(body, 4, 6))
        )
        val source = OkHttpPlaybackDataSource.Factory(client).createDataSource()
        try {
            val spec =
                DataSpec.Builder()
                    .setUri(loopbackUri("/video.mp4"))
                    .setPosition(4)
                    .setLength(6)
                    .build()
            assertEquals(6L, source.open(spec))
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16)
            while (true) {
                val read = source.read(buffer, 0, buffer.size)
                if (read == C.RESULT_END_OF_INPUT) break
                output.write(buffer, 0, read)
            }
            assertArrayEquals("456789".toByteArray(), output.toByteArray())
            val recorded = server.takeRequest(2, TimeUnit.SECONDS)
            assertEquals("bytes=4-9", recorded?.getHeader("Range"))
        } finally {
            source.close()
        }
    }

    /** 验证服务端忽略 Range 返回 200 OK 时，能正确跳过前导字节并交付指定区间。 */
    @Test
    fun okResponseSkipsLeadingBytesForNonZeroPosition() {
        val body = "abcdefghij".toByteArray()
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(body)))
        val source = OkHttpPlaybackDataSource.Factory(client).createDataSource()
        try {
            val spec =
                DataSpec.Builder()
                    .setUri(loopbackUri("/full.mp4"))
                    .setPosition(3)
                    .setLength(4)
                    .build()
            assertEquals(4L, source.open(spec))
            val buffer = ByteArray(4)
            assertEquals(4, source.read(buffer, 0, buffer.size))
            assertArrayEquals("defg".toByteArray(), buffer)
            assertEquals(C.RESULT_END_OF_INPUT, source.read(buffer, 0, buffer.size))
        } finally {
            source.close()
        }
    }

    /** 验证 403 抛出 [HttpDataSource.InvalidResponseCodeException]，416 越界抛出对应错误码。 */
    @Test
    fun httpErrorCodesMatchMedia3Exceptions() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("expired"))
        server.enqueue(
            MockResponse().setResponseCode(416).setHeader("Content-Range", "bytes */100")
        )
        val source = OkHttpPlaybackDataSource.Factory(client).createDataSource()
        try {
            try {
                source.open(DataSpec(loopbackUri("/expired.mp4")))
                fail("403 应抛出 InvalidResponseCodeException")
            } catch (error: HttpDataSource.InvalidResponseCodeException) {
                assertEquals(403, error.responseCode)
            } finally {
                source.close()
            }

            try {
                source.open(
                    DataSpec.Builder().setUri(loopbackUri("/oob.mp4")).setPosition(200).build()
                )
                fail("416 越界应抛出 DataSourceException")
            } catch (error: DataSourceException) {
                assertEquals(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE, error.reason)
            } finally {
                source.close()
            }
        } finally {
            source.close()
        }
    }

    /** 验证请求长度超过文件尾部剩余字节（如播放器末尾定长分片）时返回实际剩余长度且正常 EOF，不误抛异常。 */
    @Test
    fun tailRangeLongerThanRemainingBytesEndsCleanlyWithoutEofException() {
        val tail = "wxyz".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 10-13/14")
                .setBody(Buffer().write(tail))
        )
        val source = OkHttpPlaybackDataSource.Factory(client).createDataSource()
        try {
            val spec =
                DataSpec.Builder()
                    .setUri(loopbackUri("/tail.mp4"))
                    .setPosition(10)
                    .setLength(1024)
                    .build()
            assertEquals(4L, source.open(spec))
            val buffer = ByteArray(16)
            assertEquals(4, source.read(buffer, 0, buffer.size))
            assertArrayEquals(tail, buffer.copyOf(4))
            assertEquals(C.RESULT_END_OF_INPUT, source.read(buffer, 0, buffer.size))
        } finally {
            source.close()
        }
    }

    /** 验证完整单路在线管线（OkHttp -> CdnTracking -> ReadAhead）在流传输阻塞时可跨线程瞬时取消且不崩溃。 */
    @Test(timeout = 15_000)
    fun readAheadFactoryCloseCancelsBlockedOkHttpReadWithoutCrash() {
        // 构造较大响应体并以 1 KiB / 5s 节流，模拟读取中途在慢连接上退出页面
        val totalBytes = 8 * 1024
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(ByteArray(totalBytes) { 1 }))
                .throttleBody(1024, 5, TimeUnit.SECONDS)
                .setSocketPolicy(SocketPolicy.KEEP_OPEN)
        )
        val tracker = CdnConnectionTracker()
        val trackedFactory =
            CdnTrackingDataSourceFactory(OkHttpPlaybackDataSource.Factory(client), tracker)
        val readAheadFactory = PlaybackReadAheadDataSource.Factory(trackedFactory)
        val source = readAheadFactory.createDataSource()
        try {
            assertEquals(totalBytes.toLong(), source.open(DataSpec(loopbackUri("/slow.mp4"))))
            val firstByte = ByteArray(1024)
            assertTrue(source.read(firstByte, 0, firstByte.size) > 0)
            assertEquals(1, tracker.snapshot.value.connectionCount)

            val startNs = System.nanoTime()
            readAheadFactory.close()
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
            assertTrue("主线程关闭预读工厂不应阻塞等待慢连接，实际耗时=${elapsedMs}ms", elapsedMs < 1_000L)
            assertEquals(0, tracker.snapshot.value.connectionCount)
            try {
                source.read(firstByte, 0, firstByte.size)
                fail("关闭后继续读取应立即失败")
            } catch (_: IOException) {}
        } finally {
            readAheadFactory.close()
            tracker.close()
        }
    }
}
