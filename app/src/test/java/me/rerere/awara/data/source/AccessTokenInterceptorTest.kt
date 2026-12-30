package me.rerere.awara.data.source

import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** 应用开着超过一小时，访问令牌过期以后，要登录的接口仍然能用。 */
class AccessTokenInterceptorTest {
    private var now = Instant.parse("2026-01-01T00:00:00Z")
    private val storage = Tokens()
    private val site = Site()
    private val client =
        OkHttpClient.Builder()
            .addInterceptor(
                AccessTokenInterceptor(
                    storage = storage,
                    renewClient = OkHttpClient.Builder().addInterceptor(site).build(),
                    now = { now },
                )
            )
            .addInterceptor(site)
            .build()

    @Test
    fun favoritesStillLoadAfterTheAccessTokenExpires() {
        assertEquals(200, get(FAVORITES))
        now += Duration.ofHours(2)
        assertEquals(200, get(FAVORITES))
    }

    @Test
    fun oneAccessTokenServesEveryRequestUntilItExpires() {
        repeat(5) { get(FAVORITES) }
        assertEquals(1, site.issued)
        now += Duration.ofMinutes(50)
        get(FAVORITES)
        assertEquals("还没过期就不换", 1, site.issued)
    }

    @Test
    fun requestsSentTogetherShareOneRenewal() {
        site.waitForSecondRenewal = CountDownLatch(2)
        val pool = Executors.newFixedThreadPool(4)
        try {
            val codes = pool.invokeAll(List(4) { Callable { get(FAVORITES) } }).map { it.get() }
            assertEquals(List(4) { 200 }, codes)
            assertEquals(1, site.issued)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun renewalRecoversOnceTheNetworkIsBack() {
        site.offline = true
        assertThrows(IOException::class.java) { get(FAVORITES) }
        site.offline = false
        assertEquals(200, get(FAVORITES))
    }

    @Test
    fun publicListsStillLoadWhenTheSiteRefusesToRenew() {
        site.refusesRenewal = true
        assertEquals(200, get(VIDEOS))
        assertEquals(403, get(FAVORITES))
    }

    @Test
    fun nothingIsSentAfterLoggingOut() {
        get(FAVORITES)
        storage.clearTokens()
        assertEquals(403, get(FAVORITES))
        assertNull(site.lastAuthorization(FAVORITES))
    }

    @Test
    fun imageServersNeverReceiveTheToken() {
        get(FAVORITES)
        get(THUMBNAIL)
        assertNull(site.lastAuthorization(THUMBNAIL))
    }

    private fun get(url: String): Int =
        client.newCall(Request.Builder().url(url).build()).execute().use { it.code }

    /** 照真的网站来：访问令牌一小时过期；过期后公开的列表照给，最爱返回 403。 */
    private inner class Site : Interceptor {
        @Volatile var issued = 0
        @Volatile var offline = false
        var refusesRenewal = false
        var waitForSecondRenewal: CountDownLatch? = null
        private val requests = CopyOnWriteArrayList<Request>()
        private val expiries = ConcurrentHashMap<String, Instant>()

        fun lastAuthorization(url: String): String? =
            requests.last { it.url.toString() == url }.header("Authorization")

        override fun intercept(chain: Interceptor.Chain): Response {
            if (offline) throw IOException("断网")
            val request = chain.request()
            requests += request
            val token = request.header("Authorization")?.removePrefix("Bearer ")
            return when (request.url.toString()) {
                TOKEN -> renew(request, refreshToken = token)
                FAVORITES -> request.answer(if (token?.isAlive() == true) 200 else 403)
                else -> request.answer(200)
            }
        }

        private fun renew(request: Request, refreshToken: String?): Response {
            if (refusesRenewal || refreshToken != REFRESH_TOKEN) return request.answer(401)
            synchronized(this) { issued++ }
            waitForSecondRenewal?.run {
                countDown()
                await(300, TimeUnit.MILLISECONDS)
            }
            val expiry = now + LIFETIME
            val token = accessToken(expiry).also { expiries[it] = expiry }
            return request.answer(200, """{"accessToken":"$token"}""")
        }

        private fun String.isAlive() = (expiries[this] ?: Instant.MIN) > now
    }

    private class Tokens : SessionTokenStorage {
        @Volatile private var refresh = REFRESH_TOKEN
        @Volatile private var access = accessToken(Instant.parse("2025-12-31T20:00:00Z"))

        override fun readRefreshToken() = refresh

        override fun readAccessToken() = access

        override fun writeAccessToken(token: String) {
            access = token
        }

        override fun clearTokens() {
            refresh = ""
            access = ""
        }
    }

    private companion object {
        const val REFRESH_TOKEN = "refresh"
        const val TOKEN = "https://api.iwara.tv/user/token"
        const val FAVORITES = "https://api.iwara.tv/favorites/videos"
        const val VIDEOS = "https://api.iwara.tv/videos"
        const val THUMBNAIL = "https://i.iwara.tv/image/thumbnail/1/a.jpg"
        val LIFETIME: Duration = Duration.ofHours(1)

        fun accessToken(expiry: Instant): String {
            fun part(json: String) = json.encodeUtf8().base64Url().trimEnd('=')
            return "${part("""{"alg":"HS256"}""")}.${part("""{"exp":${expiry.epochSecond}}""")}.sig"
        }

        fun Request.answer(code: Int, body: String = "{}"): Response =
            Response.Builder()
                .request(this)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("-")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
    }
}
