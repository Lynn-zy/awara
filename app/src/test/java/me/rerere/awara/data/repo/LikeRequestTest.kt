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

/** 网站返回的第 2 页，一共 25 个人 */
private const val LIKERS =
    """{"count":25,"limit":20,"page":1,"results":[{"createdAt":"2026-11-01T00:00:00.000Z","user":{
        "id":"u1","name":"Alice","username":"alice","status":"active","role":"user","followedBy":false,
        "following":false,"friend":false,"premium":false,"seenAt":"2026-11-01T00:00:00.000Z","avatar":null,
        "createdAt":"2025-01-01T00:00:00.000Z","updatedAt":"2025-01-01T00:00:00.000Z"}}]}"""

/** 喜欢、取消和喜欢名单的请求。点成的要记下来，列表才跟得上。 */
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

    /** 视频和图片的名单只有地址不一样，页码都从 0 开始 */
    @Test
    fun theLikersOfVideosAndImagesComeFromTheirOwnAddress() =
        runBlocking<Unit> {
            val pages = listOf("video" to repo::getVideoLikes, "image" to repo::getImageLikes)
            for ((kind, getLikes) in pages) {
                server.enqueue(MockResponse().setBody(LIKERS))
                val pager = getLikes("abc", 1, 20)
                assertEquals("/$kind/abc/likes?page=1&limit=20", server.takeRequest().path)
                assertEquals(25, pager.count)
                assertEquals(listOf("u1"), pager.results.map { it.user.id })
            }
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
