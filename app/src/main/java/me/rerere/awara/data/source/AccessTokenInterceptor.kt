package me.rerere.awara.data.source

import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import me.rerere.awara.data.dto.AccessTokenRes
import me.rerere.awara.util.JsonInstance
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.ByteString.Companion.decodeBase64

private val TOKEN_URL = "https://api.iwara.tv/user/token".toHttpUrl()

/** 离过期不到这么久就先换新的，免得请求在路上时过期。 */
private val RENEW_AHEAD: Duration = Duration.ofMinutes(1)

/**
 * 给官方接口带上访问令牌，快过期时先换一张新的再发。
 *
 * 访问令牌约一小时过期。带着过期的令牌，公开的列表照常返回，但网站当成没登录，喜欢、最爱这些接口一律 403。
 *
 * 副作用：换到新令牌后写进 [storage]。
 *
 * @param storage 登录令牌存在哪
 * @param renewClient 换令牌用的客户端，自己不能带这个拦截器。单独一个客户端，页面关掉取消了请求也不会打断换令牌
 * @param now 当前时刻，单测里可以改
 */
internal class AccessTokenInterceptor(
    private val storage: SessionTokenStorage,
    private val renewClient: OkHttpClient,
    private val now: () -> Instant = Instant::now,
) : Interceptor {
    private var renewal: FutureTask<Unit>? = null

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // 只有官方接口和明确的视频源接口能收到令牌，CDN 和其他子域不能
        if (!request.url.canReceiveIwaraAccessToken()) return chain.proceed(request)
        val token = if (request.url == TOKEN_URL) storage.readRefreshToken() else validAccessToken()
        if (token.isEmpty()) return chain.proceed(request)
        return chain.proceed(
            request.newBuilder().header("Authorization", "Bearer $token").build()
        )
    }

    /** 没登录时返回空串。 */
    private fun validAccessToken(): String {
        val refreshToken = storage.readRefreshToken()
        if (refreshToken.isEmpty()) return ""
        if (storage.readAccessToken().needsRenewal()) renewOnce(refreshToken)
        return storage.readAccessToken()
    }

    private fun String.needsRenewal(): Boolean {
        if (isEmpty()) return true
        val expiry = jwtExpiry(this) ?: return false
        return expiry < now() + RENEW_AHEAD
    }

    /** 同时来的请求共用一次换令牌，成功和断网都一起得到结果。 */
    private fun renewOnce(refreshToken: String) {
        val task =
            synchronized(this) {
                renewal ?: FutureTask { renew(refreshToken) }.also { renewal = it }
            }
        task.run()
        try {
            task.get()
        } catch (error: ExecutionException) {
            throw error.cause as? IOException ?: IOException(error.cause)
        } finally {
            synchronized(this) { if (renewal === task) renewal = null }
        }
    }

    /** 网站拒绝时什么也不改，原来的请求照发。刷新令牌失效由 `UserStore` 在恢复登录时处理。 */
    private fun renew(refreshToken: String) {
        val request =
            Request.Builder()
                .url(TOKEN_URL)
                .header("Authorization", "Bearer $refreshToken")
                .post(ByteArray(0).toRequestBody())
                .build()
        renewClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return
            val body = response.body?.string() ?: return
            val renewed =
                runCatching { JsonInstance.decodeFromString<AccessTokenRes>(body) }.getOrNull() ?: return
            storage.writeAccessToken(renewed.accessToken)
        }
    }
}

/** 令牌里写的过期时刻；不是 JWT 或没写时返回 null。 */
private fun jwtExpiry(token: String): Instant? =
    runCatching {
            val payload = token.split('.')[1].decodeBase64()!!.utf8()
            val expiry = JsonInstance.parseToJsonElement(payload).jsonObject["exp"]!!
            Instant.ofEpochSecond(expiry.jsonPrimitive.long)
        }
        .getOrNull()
