package me.rerere.awara.ui.page

import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.room.Room
import coil.Coil
import coil.ImageLoader
import coil.request.ErrorResult
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Instant
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.WorkLike
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.common.DialogProvider
import me.rerere.awara.ui.component.common.MessageProvider
import me.rerere.awara.ui.component.image.ImagePreviewHost
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStore
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.RecordingHaptics
import me.rerere.awara.ui.theme.LocalDarkMode
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.koin.compose.LocalKoinScope
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import retrofit2.HttpException

/** 整页测试共用的假网站和外层环境。接口返回什么、哪个断网、哪个一直不返回，都能在测试里改。 */
abstract class SitePageTestBase {
    protected val app = RuntimeEnvironment.getApplication()
    protected val calls = mutableListOf<String>()
    protected lateinit var db: AppDatabase

    /** 这些接口断网，名字和 [IwaraAPI] 里的方法一样 */
    protected val failing = mutableSetOf<String>()

    /** 这些接口一直不返回，等 [answer] 给结果 */
    protected val held = mutableSetOf<String>()
    private val waiting = mutableMapOf<String, Continuation<Any>>()

    /** 断网：所有接口都连不上 */
    protected var isOffline = false

    /** 让一直没返回的 [method] 成功，返回默认结果；[failure] 不为空时失败。 */
    protected fun answer(method: String, result: Any, failure: Exception? = null) {
        val caller = requireNotNull(waiting.remove(method)) { "$method 没有在等" }
        held -= method
        if (failure == null) caller.resume(result) else caller.resumeWithException(failure)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** 这一页的接口返回什么，或者抛出请求失败的原因。 */
    protected abstract fun respond(method: String, arguments: Array<Any?>): Any

    protected val api =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                _,
                method,
                arguments ->
            calls += method.name
            try {
                if (isOffline || method.name in failing) throw IOException("断网")
                if (method.name in held) {
                    @Suppress("UNCHECKED_CAST")
                    waiting[method.name] = arguments.last() as Continuation<Any>
                    return@newProxyInstance COROUTINE_SUSPENDED
                }
                respond(method.name, arguments)
            } catch (failure: Exception) {
                @Suppress("UNCHECKED_CAST")
                (arguments.last() as Continuation<Any>).resumeWithException(failure)
                COROUTINE_SUSPENDED
            }
        } as IwaraAPI

    /** 详情页和列表用的是同一个，和应用里一样 */
    protected open val mediaRepo by lazy { MediaRepo(OkHttpClient(), api) }

    protected val blocklist = UserBlocklist(readText = { "" }, writeText = {})
    protected val browseMode = BrowseModeStore(readValue = { 0 }, writeValue = {})

    /** 除了黑名单和标签译名，这一页还要哪些依赖 */
    protected open fun modules(): List<Module> = emptyList()

    @Before
    fun setUp() {
        stopKoin()
        db =
            Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        startKoin {
            modules(
                module {
                    single { blocklist }
                    single { mediaRepo.likeChanges }
                    single { UserBlocker(blocklist, UserRepo(api)) }
                    single { TagI18NResolver(app) }
                }
            )
            modules(this@SitePageTestBase.modules())
        }
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components {
                    add { chain -> ErrorResult(null, chain.request, IOException("测试不联网")) }
                }
                .build()
        )
    }

    @After
    fun tearDown() {
        DefaultSettingsMmkv.ints.clear()
        Coil.reset()
        stopKoin()
        db.close()
    }

    protected fun httpError(status: Int, body: String) =
        HttpException(
            retrofit2.Response.error<Any>(status, body.toResponseBody("application/json".toMediaType()))
        )

    /** 等到 [isDone]。第一条测试要冷启动数据库，机器忙时超过 10 秒，所以上限放得很宽，只用来防止卡死 */
    protected fun waitUntil(failure: () -> String, isDone: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 60_000
        while (!isDone()) {
            assertTrue(failure(), System.currentTimeMillis() < deadline)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    protected val haptics = RecordingHaptics()
    protected lateinit var router: NavHostController
        private set

    /** 登录状态，换一个就是登录或退出 */
    private var userStore by mutableStateOf(UserStore(UserStoreState(refreshing = false)))

    protected fun user(id: String) =
        User(
            id = id,
            username = id,
            name = "名字$id",
            createdAt = Instant.EPOCH,
            deletedAt = null,
            followedBy = false,
            following = false,
            friend = false,
            premium = false,
            role = "user",
            seenAt = null,
            status = "active",
            updatedAt = Instant.EPOCH,
            avatar = null,
        )

    /**
     * 喜欢名单接口返回的一页。
     *
     * @param arguments 接口的参数：作品 id、从 0 开始的页码、每页几个
     * @param total 只要一条的是来问总数的，告诉它这么多
     */
    protected fun likersPage(arguments: Array<Any?>, likers: List<User>, total: Int): Pager<WorkLike> {
        val page = arguments[1] as Int
        val limit = arguments[2] as Int
        val shown = likers.drop(page * limit).take(limit).map(::WorkLike)
        return Pager(if (limit == 1) total else likers.size, limit, page, shown)
    }

    protected fun logIn(id: String = "me") {
        val me = user(id)
        userStore = UserStore(UserStoreState(false, UserSessionStatus.Authenticated, me))
    }

    /** 应用刚打开，登录还在恢复，不知道是谁 */
    protected fun startRecovering() {
        userStore = UserStore(UserStoreState(true, UserSessionStatus.Recovering))
    }

    /** 现在在哪一页，例如 `search?tag={tag}`，还有路由里的参数 */
    protected fun destination(): Pair<String?, String?> {
        val entry = requireNotNull(router.currentBackStackEntry)
        val arguments = entry.arguments
        return entry.destination.route to
            listOf("tag", "name", "id").firstNotNullOfOrNull { arguments?.getString(it) }
    }

    @OptIn(KoinInternalApi::class)
    @Composable
    protected fun Themed(reducedMotion: Boolean = true, content: @Composable () -> Unit) {
        router = rememberNavController()
        if (router.currentDestination == null) {
            router.graph =
                router.createGraph("home") {
                    ROUTES.forEach { route -> composable(route) {} }
                }
        }
        CompositionLocalProvider(
            // Compose 会记住第一条测试的依赖容器，后面的测试要自己传现在这个
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope,
            LocalDarkMode provides false,
            LocalRouterProvider provides router,
            LocalUserStore provides userStore,
            LocalHapticFeedback provides haptics,
        ) {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion) {
                DialogProvider {
                    MessageProvider { ImagePreviewHost(content = content) }
                }
            }
        }
    }

    private companion object {
        val ROUTES =
            listOf(
                "home",
                "login",
                "search?tag={tag}",
                "user/{name}",
                "video/{id}?width={width}&height={height}",
                "image/{id}",
                "playlist/{id}",
                "download/manager",
            )
    }
}
