package me.rerere.awara.ui.page.lab

import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.intercepted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.util.JsonInstance
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response

/** 每个请求都等这么久（毫秒）才有结果，看得见加载中的样子 */
private const val REQUEST_MILLIS = 900L

private val requests = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * 实验页用的假网站，不联网。
 *
 * @param answer 按接口名和参数给出结果，或者抛出请求失败的原因
 */
internal fun labApi(answer: suspend (method: String, arguments: Array<Any?>) -> Any): IwaraAPI =
    Proxy.newProxyInstance(IwaraAPI::class.java.classLoader, arrayOf(IwaraAPI::class.java)) {
        _,
        method,
        arguments ->
        @Suppress("UNCHECKED_CAST") val caller = arguments.last() as Continuation<Any>
        // 和真实接口一样回到调用方的线程，几个请求同时回来时才不会互相盖掉
        requests.launch {
            delay(REQUEST_MILLIS)
            caller.intercepted().resumeWith(runCatching { answer(method.name, arguments) })
        }
        COROUTINE_SUSPENDED
    } as IwaraAPI

/** 网站返回的错误，例如 404 `errors.notFound`。 */
internal fun httpError(status: Int, message: String): HttpException {
    val author = JsonInstance.encodeToString(User.serializer(), labUser("作者甲"))
    val body =
        """{"message":"$message","data":{"user":$author}}"""
            .toResponseBody("application/json".toMediaType())
    return HttpException(Response.error<Any>(status, body))
}
