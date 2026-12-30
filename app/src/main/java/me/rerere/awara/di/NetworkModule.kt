package me.rerere.awara.di

import android.util.Log
import me.rerere.awara.BuildConfig
import me.rerere.awara.data.source.AccessTokenInterceptor
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.ManifestUpdateClient
import me.rerere.awara.data.source.MmkvSessionTokenStorage
import me.rerere.awara.data.source.UpdateAPI
import me.rerere.awara.util.SerializationConverterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.dsl.module
import retrofit2.Retrofit

private const val TAG = "NetworkModule"
private const val UA =
    "Mozilla/5.0 (Linux; Android 12; Pixel 6 Build/SD1A.210817.023; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/94.0.4606.71 Mobile Safari/537.36"

val networkModule = module {
    single {
        OkHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .addInterceptor {
                val request = it.request()
                val url = request.url
                val newRequest =
                    request
                        .newBuilder()
                        .apply {
                            if (url.host == "iwara.tv" || url.host.endsWith(".iwara.tv")) {
                                addHeader("User-Agent", UA)
                                addHeader("Origin", "https://www.iwara.tv")
                                addHeader("Referer", "https://www.iwara.tv/")
                                addHeader("Accept-Language", "en-US,en;q=0.9,zh-CN;q=0.8,zh;q=0.7")
                            }
                        }
                        .build()
                it.proceed(newRequest)
            }
            .addInterceptor(
                HttpLoggingInterceptor { message ->
                        val redacted =
                            message.replace(Regex("https?://[^\\s]+")) {
                                it.value.substringBefore('?')
                            }
                        Log.d(TAG, redacted)
                    }
                    .apply {
                        redactHeader("Authorization")
                        redactHeader("Cookie")
                        redactHeader("Set-Cookie")
                        redactHeader("X-Version")
                        setLevel(
                            if (BuildConfig.DEBUG) {
                                HttpLoggingInterceptor.Level.HEADERS
                            } else {
                                HttpLoggingInterceptor.Level.NONE
                            }
                        )
                    }
            )
            //            .addInterceptor {
            //                val request = it.request()
            //                val url = request.url
            //                if(url.pathSegments.contains("video")){
            //                    // 403模拟
            //                    val response = okhttp3.Response.Builder()
            //                        .request(request)
            //                        .protocol(okhttp3.Protocol.HTTP_1_1)
            //                        .code(403)
            //                        .message("Forbidden")
            //                        .body(
            //                            "".toResponseBody()
            //                        )
            //                        .build()
            //                    response
            //                } else {
            //                    it.proceed(request)
            //                }
            //            }
            .build()
            .withAccessToken()
    }

    single {
        Retrofit.Builder()
            .client(get())
            .baseUrl("https://api.iwara.tv")
            .addConverterFactory(SerializationConverterFactory.create())
            .build()
            .create(IwaraAPI::class.java)
    }

    // 通过 GitHub Releases 永久直链拉取静态更新清单 update.json，彻底规避 api.github.com 匿名限流与 HTML 解析脆弱性
    single<UpdateAPI> { ManifestUpdateClient(okHttpClient = get()) }
}

/** 排在最前面，日志里才看得到（并隐去）带上的令牌。 */
private fun OkHttpClient.withAccessToken(): OkHttpClient {
    val interceptor = AccessTokenInterceptor(MmkvSessionTokenStorage, renewClient = this)
    return newBuilder().apply { interceptors().add(0, interceptor) }.build()
}
