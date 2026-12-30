package me.rerere.awara.ui.page.video

import java.net.InetAddress
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.ui.page.video.VideoVM.OnlineUrlsState
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.VideoVM.VideoState
import me.rerere.awara.util.SerializationConverterFactory
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class VideoLikesTest {
    @Test
    fun loadsPaginatedVideoLikesPreservesPageOnFailureAndKeepsLoadedPageOnLike() = runBlocking {
        val server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val page1Json =
                """
                {
                  "count": 25,
                  "limit": 20,
                  "page": 0,
                  "results": [
                    {
                      "createdAt": "2026-11-01T00:00:00.000Z",
                      "user": {
                        "id": "u1",
                        "name": "Alice",
                        "username": "alice",
                        "status": "active",
                        "role": "user",
                        "followedBy": false,
                        "following": false,
                        "friend": false,
                        "premium": false,
                        "seenAt": "2026-11-01T00:00:00.000Z",
                        "avatar": null,
                        "createdAt": "2025-01-01T00:00:00.000Z",
                        "updatedAt": "2025-01-01T00:00:00.000Z"
                      }
                    }
                  ]
                }
                """.trimIndent()
            val page2Json =
                """
                {
                  "count": 25,
                  "limit": 20,
                  "page": 1,
                  "results": [
                    {
                      "createdAt": "2026-11-02T00:00:00.000Z",
                      "user": {
                        "id": "u2",
                        "name": "Bob",
                        "username": "bob",
                        "status": "active",
                        "role": "user",
                        "followedBy": false,
                        "following": false,
                        "friend": false,
                        "premium": false,
                        "seenAt": "2026-11-02T00:00:00.000Z",
                        "avatar": null,
                        "createdAt": "2025-01-01T00:00:00.000Z",
                        "updatedAt": "2025-01-01T00:00:00.000Z"
                      }
                    }
                  ]
                }
                """.trimIndent()

            server.enqueue(MockResponse().setResponseCode(200).setBody(page1Json))
            server.enqueue(MockResponse().setResponseCode(500).setBody("""{"message":"server_error"}"""))
            server.enqueue(MockResponse().setResponseCode(200).setBody(page2Json))
            server.enqueue(MockResponse().setResponseCode(201))
            server.enqueue(MockResponse().setResponseCode(200).setBody(page1Json))

            val client = OkHttpClient()
            val api =
                Retrofit.Builder()
                    .baseUrl("http://127.0.0.1:${server.port}/")
                    .client(client)
                    .addConverterFactory(SerializationConverterFactory.create())
                    .build()
                    .create(IwaraAPI::class.java)

            var currentState =
                VideoState(
                    details =
                        VideoDetailsState.Online.Loaded(
                            localFileUnavailable = false,
                            video = sampleVideo(liked = false, numLikes = 25),
                            onlineUrlsState = OnlineUrlsState.Idle,
                        )
                )

            val delegate =
                VideoSocialActionDelegate(
                    videoId = "vid-123",
                    mediaRepo = MediaRepo(client, api),
                    userRepo = UserRepo(api),
                    scope = scope,
                    readState = { currentState },
                    updateState = { transform -> currentState = transform(currentState) },
                )

            delegate.loadVideoLikes(page = 1)
            awaitCondition { !currentState.videoLikes.loading && currentState.videoLikes.loadedPage == 1 }

            val firstRequest = server.takeRequest()
            assertEquals("/video/vid-123/likes", firstRequest.requestUrl?.encodedPath)
            assertEquals("0", firstRequest.requestUrl?.queryParameter("page"))
            assertEquals("20", firstRequest.requestUrl?.queryParameter("limit"))
            assertEquals(listOf("u1"), currentState.videoLikes.users.map { it.id })
            assertEquals(25, currentState.videoLikes.totalCount)
            assertEquals(2, currentState.videoLikes.totalPages)

            // 翻页失败应保留旧页数据与旧页码，同时暴露错误信息
            delegate.loadVideoLikes(page = 2)
            awaitCondition { !currentState.videoLikes.loading && currentState.videoLikes.error != null }
            val failedRequest = server.takeRequest()
            assertEquals("1", failedRequest.requestUrl?.queryParameter("page"))
            assertEquals(1, currentState.videoLikes.page)
            assertEquals(listOf("u1"), currentState.videoLikes.users.map { it.id })
            assertNotNull(currentState.videoLikes.error)

            // 重试翻到第 2 页成功
            delegate.loadVideoLikes(page = 2, force = true)
            awaitCondition { !currentState.videoLikes.loading && currentState.videoLikes.loadedPage == 2 }
            val secondRequest = server.takeRequest()
            assertEquals("1", secondRequest.requestUrl?.queryParameter("page"))
            assertEquals(listOf("u2"), currentState.videoLikes.users.map { it.id })
            assertNull(currentState.videoLikes.error)

            // 点赞后 numLikes +1，不清空当前已打开点赞列表的 loadedPage；下次重开抽屉由 openVideoLikes 复位第 1 页
            VideoReactionDelegate(
                    videoId = "vid-123",
                    mediaRepo = MediaRepo(client, api),
                    userRepo = UserRepo(api),
                    scope = scope,
                    readState = { currentState },
                    updateState = { transform -> currentState = transform(currentState) },
                    emitEvent = {},
                )
                .likeOrUnlike()
            awaitCondition { currentState.details.interactiveVideo?.liked == true }
            assertEquals(26, currentState.details.interactiveVideo?.numLikes)
            assertEquals(2, currentState.videoLikes.page)
            assertEquals(2, currentState.videoLikes.loadedPage)
            assertFalse(currentState.videoLikes.loading)

            // 下次打开抽屉时重新加载第 1 页
            delegate.openVideoLikes()
            awaitCondition { !currentState.videoLikes.loading && currentState.videoLikes.loadedPage == 1 }
            assertEquals(1, currentState.videoLikes.page)
            assertEquals(listOf("u1"), currentState.videoLikes.users.map { it.id })
        } finally {
            scope.cancel()
            server.shutdown()
        }
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate()) {
            assertTrue("等待异步状态超时", System.currentTimeMillis() < deadline)
            delay(10)
        }
    }

    private fun sampleVideo(liked: Boolean, numLikes: Int): Video =
        Video(
            id = "vid-123",
            title = "测试视频",
            liked = liked,
            numComments = 0,
            numLikes = numLikes,
            numViews = 100,
            body = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user =
                User(
                    id = "author-1",
                    name = "Author",
                    username = "author",
                    status = "active",
                    role = "user",
                    followedBy = false,
                    following = false,
                    friend = false,
                    premium = false,
                    seenAt = Instant.EPOCH,
                    avatar = null,
                    createdAt = Instant.EPOCH,
                    updatedAt = Instant.EPOCH,
                    deletedAt = null,
                ),
            tags = emptyList(),
            private = false,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = null,
            fileUrl = null,
            thumbnail = 0,
        )
}
