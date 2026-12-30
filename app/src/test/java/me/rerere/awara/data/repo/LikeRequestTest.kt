package me.rerere.awara.data.repo

import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.util.SerializationConverterFactory
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit

/** 点成的喜欢和取消要记下来，列表才跟得上。 */
class LikeRequestTest {
    private val server = MockWebServer()
    private lateinit var repo: MediaRepo

    @Before
    fun setUp() {
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        val api =
            Retrofit.Builder()
                .baseUrl("http://127.0.0.1:${server.port}/")
                .addConverterFactory(SerializationConverterFactory.create())
                .build()
                .create(IwaraAPI::class.java)
        repo = MediaRepo(OkHttpClient(), api)
    }

    @After fun tearDown() = server.shutdown()

    @Test
    fun onlyWhatTheServerAcceptedIsRecorded() =
        runBlocking<Unit> {
            server.enqueue(MockResponse().setResponseCode(201))
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(500))
            repo.likeVideo("video")
            repo.unlikeImage("image")
            val failure = runCatching { repo.likeImage("image") }.exceptionOrNull()
            assertTrue("$failure", failure is HttpException)
            assertEquals(mapOf("video" to true, "image" to false), repo.likeChanges.entries.value)
        }

    /** 点完喜欢马上返回，页面没了的时候网站还没答复 */
    @Test
    fun leavingRightAfterTappingStillFinishesTheLike() =
        runBlocking<Unit> {
            server.enqueue(
                MockResponse().setResponseCode(201).setHeadersDelay(300, TimeUnit.MILLISECONDS)
            )
            val page = launch(Dispatchers.IO) { repo.likeVideo("video") }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            page.cancelAndJoin()
            assertEquals(mapOf("video" to true), repo.likeChanges.entries.value)
        }
}
