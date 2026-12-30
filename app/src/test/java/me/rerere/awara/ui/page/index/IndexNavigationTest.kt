package me.rerere.awara.ui.page.index

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.room.Room
import coil.Coil
import coil.ImageLoader
import coil.request.ErrorResult
import java.lang.reflect.Proxy
import java.time.Instant
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlinx.coroutines.runBlocking
import me.rerere.awara.R
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.dto.AccessTokenRes
import me.rerere.awara.data.dto.NotificationCounts
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.dto.Self
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.data.lastseen.LastSeenStore
import me.rerere.awara.data.repo.LikeChanges
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.AppUpdateCheckResult
import me.rerere.awara.data.source.AppUpdatePreferences
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.SessionTokenStorage
import me.rerere.awara.data.source.UpdateAPI
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.ui.LocalDialogProvider
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.PageNavHost
import me.rerere.awara.ui.component.common.DialogHolder
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.page
import me.rerere.awara.ui.page.index.layout.IndexPageShell
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStore
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.style.saveCopy
import me.rerere.awara.ui.theme.LocalDarkMode
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.LocalKoinScope
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** 首页四个一级页之间的切换、返回、回顶和登录变化。屏幕 800 × 1720 px。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class IndexNavigationTest {
    private lateinit var navController: NavHostController
    private var unread = NotificationCounts()
    /** 打开后未读数的请求先不返回，留在 [heldCounts] 里 */
    private var holdsCounts = false
    private val heldCounts = mutableListOf<Continuation<NotificationCounts>>()
    private var usesRail by mutableStateOf(false)
    private val subscriptionRequests = mutableListOf<String>()
    /** 打开后视频订阅的请求先不返回，留在 [heldSubscriptions] 里 */
    private var holdsSubscriptions = false
    private val heldSubscriptions = mutableListOf<Continuation<Pager<Video>>>()

    private val updateApi =
        object : UpdateAPI {
            override suspend fun checkLatestUpdate(
                currentVersion: String,
                supportedAbis: List<String>,
            ) = AppUpdateCheckResult.UpToDate
        }
    private val updatePreferences = AppUpdatePreferences({ false }, { "" }, {})
    private val browseMode = BrowseModeStore({ BrowseMode.Paged.value }, {})
    private val blocklist = UserBlocklist(readText = { "" }, writeText = {})

    private val savedLastSeen = mutableMapOf<String, String>()
    private val lastSeen =
        LastSeenStore(
            readText = { savedLastSeen[it].orEmpty() },
            writeText = { key, text -> savedLastSeen[key] = text },
            now = { Instant.parse("2020-05-01T12:00:00Z") },
        )

    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        database =
            Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        startKoin {
            modules(
                module {
                    single<Context> { app }
                    single { blocklist }
                    single { LikeChanges() }
                    single { lastSeen }
                    single<UpdateAPI> { updateApi }
                    single { updatePreferences }
                    // 版本信息里检查到新版本后要用它下载，这里只要能创建
                    single {
                        DownloadManager(
                            context = app,
                            database = database,
                            storage = DownloadStorage(app),
                            mediaRepo = MediaRepo(OkHttpClient(), api()),
                            readAutoResumeEnabled = { false },
                            readAutomaticRetryEnabled = { false },
                        )
                    }
                }
            )
        }
        // 封面地址指向真实网站，测试里不发请求
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components {
                    add { chain -> ErrorResult(null, chain.request, IllegalStateException("测试不联网")) }
                }
                .build()
        )
    }

    @After
    fun tearDown() {
        Coil.reset()
        stopKoin()
        database.close()
    }

    private fun user(id: String) =
        User(
            id = id,
            username = "$id-name",
            name = "昵称 $id",
            createdAt = Instant.EPOCH,
            deletedAt = null,
            followedBy = false,
            following = false,
            friend = false,
            premium = false,
            role = "user",
            seenAt = null,
            updatedAt = Instant.EPOCH,
            avatar = null,
        )

    private fun video(title: String) =
        Video(
            id = title,
            title = title,
            liked = false,
            numComments = 0,
            numLikes = 0,
            numViews = 0,
            body = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = user("author"),
            tags = emptyList(),
            private = false,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = null,
            fileUrl = null,
            thumbnail = 0,
        )

    private fun videos(name: String) = Pager(24, 24, 0, List(24) { video("$name $it") })

    private fun viewModel(): IndexVM {
        val api = api()
        return IndexVM(
            UserRepo(api),
            MediaRepo(OkHttpClient(), api),
            updateApi,
            updatePreferences,
            browseMode,
            blocklist,
        )
    }

    private fun api(): IwaraAPI =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                _,
                method,
                arguments ->
                when (method.name) {
                    "getVideoList" -> {
                        @Suppress("UNCHECKED_CAST") val query = arguments[0] as Map<String, String>
                        val isSubscription = query["subscribed"] == "true"
                        if (isSubscription) subscriptionRequests += query["page"].orEmpty()
                        if (isSubscription && holdsSubscriptions) {
                            @Suppress("UNCHECKED_CAST")
                            heldSubscriptions += arguments.last() as Continuation<Pager<Video>>
                            COROUTINE_SUSPENDED
                        } else {
                            videos(if (isSubscription) "订阅作品" else "视频作品")
                        }
                    }
                    "getImageList" -> Pager<Image>(0, 24, 0, emptyList())
                    "getUserFollowing" -> Pager<User>(12, 1, 0, emptyList())
                    "getUserFollowers" -> Pager<User>(34, 1, 0, emptyList())
                    "getUserFriends" -> Pager<User>(56, 1, 0, emptyList())
                    "getNotificationCount" ->
                        if (holdsCounts) {
                            @Suppress("UNCHECKED_CAST")
                            heldCounts += arguments.last() as Continuation<NotificationCounts>
                            COROUTINE_SUSPENDED
                        } else {
                            unread
                        }
                    else -> error("没有准备 ${method.name}")
                }
            } as IwaraAPI

    private class Tokens : SessionTokenStorage {
        var token = "token"

        override fun readRefreshToken() = token

        override fun readAccessToken() = ""

        override fun writeAccessToken(token: String) = Unit

        override fun clearTokens() {
            token = ""
        }
    }

    private val tokens = Tokens()

    private fun store(state: UserStoreState) = UserStore(state, tokens)

    private fun loggedIn(id: String = "me") =
        store(UserStoreState(false, UserSessionStatus.Authenticated, user(id)))

    private fun loggedOut() = store(UserStoreState(refreshing = false))

    @OptIn(KoinInternalApi::class)
    @Composable
    private fun Index(vm: IndexVM, userStore: UserStore, registry: SaveableStateRegistry) {
        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
            navController = rememberNavController()
            CompositionLocalProvider(
                // 默认值在整个进程里只算一次，会留着上一个测试已经关掉的容器
                LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope,
                LocalRouterProvider provides navController,
                LocalUserStore provides userStore,
                LocalMessageProvider provides MessageHolder(),
                LocalDialogProvider provides DialogHolder(),
                LocalDarkMode provides false,
            ) {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, false, reducedMotion = false) {
                        PageNavHost(navController, "index", Modifier.fillMaxSize()) {
                            page("index") { IndexPageShell(vm, usesRail) }
                            for (route in Routes) page(route) { Box(Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        }
    }

    private fun onIndex(
        userStore: UserStore,
        saved: Map<String, List<Any?>>? = null,
        vm: IndexVM = viewModel(),
        block: (ComposeTestScreen, SaveableStateRegistry) -> Unit,
    ) {
        val registry = SaveableStateRegistry(saved) { true }
        runCompose(content = { Index(vm, userStore, registry) }) { screen -> block(screen, registry) }
    }

    /** 点一下写着 [text] 的控件，等界面稳定 */
    private fun ComposeTestScreen.open(text: String) {
        clickText(text)
        settle()
    }

    /** 在最顶层显示中的弹窗里点击指定按钮，等退场稳定。 */
    private fun ComposeTestScreen.clickDialogButton(text: String) {
        fun collectRoots(view: View): List<RootForTest> {
            val roots = mutableListOf<RootForTest>()
            if (view is RootForTest) roots += view
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) roots += collectRoots(view.getChildAt(i))
            }
            return roots
        }
        fun SemanticsNode.withDescendants(): List<SemanticsNode> =
            listOf(this) + children.flatMap { it.withDescendants() }

        val dialogDecor =
            requireNotNull(
                ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }?.window?.decorView
            ) {
                "当前没有显示中的弹窗"
            }
        val node =
            requireNotNull(
                collectRoots(dialogDecor)
                    .flatMap { it.semanticsOwner.rootSemanticsNode.withDescendants() }
                    .firstOrNull { candidate ->
                        SemanticsActions.OnClick in candidate.config &&
                            candidate.config.getOrNull(SemanticsProperties.Text)?.any {
                                it.text == text
                            } == true
                    }
            ) {
                "弹窗里没有可点的「$text」"
            }
        node.config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    /** 底部导航里的一项 */
    private fun ComposeTestScreen.tab(name: String): SemanticsNode? =
        clickableNodes().singleOrNull { node ->
            node.config.getOrNull(SemanticsProperties.Role) == Role.Tab &&
                node.boundsInRoot.top > 1500 &&
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == name }
        }

    private fun ComposeTestScreen.hasTab(name: String) = tab(name) != null

    private fun ComposeTestScreen.isSelected(name: String) =
        tab(name)?.config?.getOrNull(SemanticsProperties.Selected) == true

    private fun ComposeTestScreen.shows(work: String) = findText(work) != null

    private val route
        get() = navController.currentDestination?.route

    @Test
    fun subscriptionOnlyShowsWithAnAccount() {
        onIndex(loggedOut()) { screen, _ ->
            assertEquals(listOf(true, false, true, true), Tabs.map { screen.hasTab(it) })
        }
        for (status in listOf(UserSessionStatus.Recovering, UserSessionStatus.RecoveryFailed)) {
            onIndex(store(UserStoreState(false, status))) { screen, _ ->
                assertTrue("$status 时先占住位置，恢复后底栏不跳", screen.hasTab("订阅"))
            }
        }
        onIndex(loggedIn()) { screen, _ ->
            assertEquals(listOf(true, true, true, true), Tabs.map { screen.hasTab(it) })
        }
    }

    @Test
    fun everyEntryFromTheDrawerIsStillReachable() = onIndex(loggedIn()) { screen, _ ->
        val entries =
            mapOf(
                "库" to
                    mapOf(
                        "下载" to "download/manager",
                        "已下载" to "download/videos",
                        "导入本地视频" to "download/import",
                        "历史" to "history",
                        "播单" to "playlists/{id}",
                        "最爱" to "favorites",
                    ),
                "我的" to
                    mapOf(
                        "昵称 me" to "user/{id}",
                        "关注" to FOLLOW_ROUTE,
                        "粉丝" to FOLLOW_ROUTE,
                        "好友" to "friends/{id}?self={self}",
                        "私信" to "conversations/{id}",
                        "通知" to "notifications/{id}",
                        "黑名单" to "user_blocklist",
                        "设置" to "setting",
                    ),
            )
        for ((tab, rows) in entries) {
            screen.open(tab)
            for ((row, target) in rows) {
                screen.open(row)
                assertEquals("$tab 的「$row」", target, route)
                navController.popBackStack()
                screen.settle()
                assertTrue("返回后还在「$tab」", screen.isSelected(tab))
            }
        }
    }

    @Test
    fun messagesAndNotificationsNeedAnAccount() {
        fun ComposeTestScreen.actions() =
            listOf("搜索", "私信", "通知").filter { findContentDescription(it) != null }
        onIndex(loggedOut()) { screen, _ -> assertEquals(listOf("搜索"), screen.actions()) }
        onIndex(loggedIn()) { screen, _ ->
            for (tab in listOf("发现", "订阅")) {
                screen.open(tab)
                assertEquals(tab, listOf("搜索", "私信", "通知"), screen.actions())
            }
        }
    }

    /** 刘海在侧边导航那一侧时由导航避开，内容不能再空一次；在另一侧时由内容自己避开 */
    @Test
    fun contentBesideTheRailClearsTheCutoutOnce() {
        usesRail = true
        onIndex(loggedIn()) { screen, _ ->
            fun left(text: String) = screen.findUnmergedText(text)!!.positionInRoot.x
            fun right(description: String) =
                screen.findContentDescription(description)!!.boundsInRoot.right
            for ((tab, title) in listOf("发现" to "图片", "我的" to "昵称 me")) {
                screen.showDisplayCutout()
                screen.open(tab)
                val plain = left(title)
                screen.showDisplayCutout(left = 100)
                assertEquals("$tab：左边有刘海，整体右移一个刘海宽", plain + 100, left(title), 1f)
                screen.showDisplayCutout(right = 100)
                assertEquals("$tab：右边有刘海，左边不动", plain, left(title), 1f)
            }
            screen.open("发现")
            assertTrue("右上角的按钮避开刘海", right("通知") <= 700)
        }
    }

    @Test
    fun followingAndFollowersOpenOnTheirOwnTab() = onIndex(loggedIn()) { screen, _ ->
        screen.open("我的")
        for ((row, tab) in mapOf("关注" to "following", "粉丝" to "follower")) {
            screen.open(row)
            assertEquals(row, tab, navController.currentBackStackEntry?.arguments?.getString("tab"))
            navController.popBackStack()
            screen.settle()
        }
    }

    @Test
    fun accountEntriesHideWithoutAnAccount() = onIndex(loggedOut()) { screen, _ ->
        screen.open("库")
        assertNotNull(screen.findText("历史"))
        for (row in listOf("播单", "最爱")) assertNull(row, screen.findText(row))
        screen.open("我的")
        assertNotNull(screen.findText("设置"))
        for (row in listOf("关注", "粉丝", "好友", "私信", "通知", "退出登录")) {
            assertNull(row, screen.findText(row))
        }
        screen.open("未登录")
        assertEquals("login", route)
        navController.popBackStack("login", inclusive = true)
        screen.settle()
        assertTrue("登录后回到点登录之前的那一页", screen.isSelected("我的"))
        assertNull("返回栈里没有多余的首页", navController.previousBackStackEntry)
    }

    @Test
    fun scrollPositionSurvivesSwitchingOpeningPagesRotatingAndRestoring() {
        lateinit var saved: Map<String, List<Any?>>
        fun ComposeTestScreen.assertScrolled(message: String) {
            assertFalse(message, shows("视频作品 0"))
            assertTrue(message, shows("视频作品 10"))
        }
        onIndex(loggedIn()) { screen, registry ->
            screen.dragVertically(1300f, 200f)
            screen.dragVertically(1300f, 500f)
            screen.assertScrolled("先滚下去")
            screen.open("订阅")
            assertTrue("每一页各滚各的", screen.shows("订阅作品 0"))
            screen.open("发现")
            screen.assertScrolled("切走再回来")
            navController.navigate("setting")
            screen.settle()
            navController.popBackStack()
            screen.settle()
            screen.assertScrolled("打开别的页面再返回")
            usesRail = true
            screen.settle()
            usesRail = false
            screen.settle()
            screen.assertScrolled("手机和宽屏布局互换")
            saved = registry.saveCopy()
        }
        onIndex(loggedIn(), saved) { screen, _ -> screen.assertScrolled("应用被回收后恢复") }
    }

    /** 别的标签页显示着的时候换了浏览方式，发现页的列表已经从第 1 页重新开始 */
    @Test
    fun changingTheBrowseModeElsewhereStartsDiscoverOver() = onIndex(loggedIn()) { screen, _ ->
        screen.dragVertically(1300f, 200f)
        assertFalse(screen.shows("视频作品 0"))
        screen.open("订阅")
        screen.open("瀑布")
        assertEquals(BrowseMode.Waterfall, browseMode.mode.value)
        screen.open("发现")
        assertTrue("不能停在换之前滚到的位置", screen.shows("视频作品 0"))
    }

    @Test
    fun onlyDiscoverShowsWhereTheUserLeftOff() {
        val divider = "上次看到这里 · 2020-05-01"
        lastSeen.markSeen(LastSeenList.DiscoverVideos, Instant.EPOCH)
        lastSeen.startVisit()
        onIndex(loggedIn()) { screen, _ ->
            assertTrue(screen.shows(divider))
            screen.open("订阅")
            assertTrue(screen.shows("订阅作品 0"))
            assertFalse("订阅页在阶段 2 接入", screen.shows(divider))
            screen.open("发现")
            assertTrue("切走再回来还在", screen.shows(divider))
            navController.navigate("setting")
            screen.settle()
            navController.popBackStack()
            screen.settle()
            assertTrue("打开别的页面再返回还在", screen.shows(divider))
        }
    }

    @Test
    fun theSelectedTabComesBackEvenBeforeTheAccountIsKnown() {
        lateinit var saved: Map<String, List<Any?>>
        onIndex(loggedIn()) { screen, registry ->
            screen.open("订阅")
            saved = registry.saveCopy()
        }
        val starting = store(UserStoreState())
        onIndex(starting, saved) { screen, _ ->
            assertFalse("还不知道有没有账号", screen.hasTab("订阅"))
            starting.logIn("me")
            screen.settle()
            assertTrue(screen.isSelected("订阅"))
            assertTrue(screen.shows("订阅作品 0"))
        }
    }

    @Test
    fun choosingDiscoverBeforeTheAccountIsKnownSticks() {
        lateinit var saved: Map<String, List<Any?>>
        onIndex(loggedIn()) { screen, registry ->
            screen.open("订阅")
            saved = registry.saveCopy()
        }
        val starting = store(UserStoreState())
        onIndex(starting, saved) { screen, _ ->
            screen.open("发现")
            starting.logIn("me")
            screen.settle()
            assertTrue("用户已经选了发现，不能再带去订阅", screen.isSelected("发现"))
        }
    }

    @Test
    fun anotherAccountStartsAtTheTopOfItsSubscriptions() {
        val userStore = loggedIn("a")
        onIndex(userStore) { screen, _ ->
            screen.open("订阅")
            screen.dragVertically(1300f, 200f)
            assertFalse(screen.shows("订阅作品 0"))
            userStore.logout()
            screen.settle()
            userStore.logIn("b")
            screen.settle()
            screen.open("订阅")
            assertTrue("不能停在上一个账号滚到的位置", screen.shows("订阅作品 0"))
        }
    }

    @Test
    fun tappingTheCurrentTabReturnsToTheTop() = onIndex(loggedIn()) { screen, _ ->
        fun assertScrolled(message: String) =
            assertEquals(message, false to true, screen.shows("视频作品 0") to screen.shows("视频作品 6"))
        screen.dragVertically(1300f, 200f)
        assertScrolled("先滚下去")

        val center = screen.tab("发现")!!.boundsInRoot.center
        val finger = screen.press(center.x, center.y)
        finger.moveTo(center.x + 300f, center.y)
        finger.moveTo(center.x, center.y)
        finger.hold(100)
        finger.lift()
        screen.settle()
        assertTrue(screen.isSelected("发现"))
        assertScrolled("拖一圈放回原处不算再点")

        screen.open("发现")
        assertTrue("再点一次回到顶部", screen.shows("视频作品 0"))
    }

    @Test
    fun backGoesToDiscoverFirst() {
        for (tab in listOf("订阅", "库", "我的")) {
            onIndex(loggedIn()) { screen, _ ->
                val back = screen.activity.onBackPressedDispatcher
                screen.open(tab)
                back.onBackPressed()
                screen.settle()
                assertTrue("从「$tab」先回到发现", screen.isSelected("发现"))
                assertFalse(screen.activity.isFinishing)
                back.onBackPressed()
                assertTrue("在发现再按才退出", screen.activity.isFinishing)
            }
        }
    }

    @Test
    fun backRightAfterReturningGoesToDiscover() = onIndex(loggedIn()) { screen, _ ->
        val back = screen.activity.onBackPressedDispatcher
        screen.open("我的")
        screen.open("设置")
        back.onBackPressed()
        screen.frames(1)
        back.onBackPressed()
        screen.settle()
        assertFalse(screen.activity.isFinishing)
        assertTrue("设置页还没走完，再按就回到发现", screen.isSelected("发现"))
    }

    /** 二级页推进来时、拖动返回又取消时，都会露出首页。这时按返回是关掉二级页 */
    @Test
    fun theIndexBelowNeverTakesTheBack() {
        fun afterBack(interrupt: (ComposeTestScreen) -> Unit) = onIndex(loggedIn()) { screen, _ ->
            screen.open("我的")
            interrupt(screen)
            screen.activity.onBackPressedDispatcher.onBackPressed()
            screen.settle()
            assertEquals("设置页要关掉", "index", route)
            assertTrue("首页还停在「我的」", screen.isSelected("我的"))
        }
        afterBack { screen ->
            screen.clickText("设置")
            screen.frames(3)
        }
        afterBack { screen ->
            screen.open("设置")
            val gesture = DirectNavigationEventInput()
            screen.activity.navigationEventDispatcher.addInput(gesture)
            gesture.backStarted(NavigationEvent())
            gesture.backProgressed(NavigationEvent(progress = 0.25f))
            screen.frames(2)
            gesture.backCancelled()
            screen.frames(2)
        }
    }

    @Test
    fun loggingInOrOutKeepsTheCurrentTab() {
        val out = loggedOut()
        onIndex(out) { screen, _ ->
            screen.open("我的")
            out.logIn("me")
            screen.settle()
            assertTrue("底栏多了一项", screen.hasTab("订阅"))
            assertTrue(screen.isSelected("我的"))
            screen.open("退出登录")
            assertTrue("未确认前仍保持登录态", screen.hasTab("订阅"))
            screen.clickDialogButton("退出登录")
            assertFalse("底栏少了一项", screen.hasTab("订阅"))
            assertTrue(screen.isSelected("我的"))
        }
        val inside = loggedIn()
        onIndex(inside) { screen, _ ->
            screen.open("订阅")
            inside.logout()
            screen.settle()
            assertTrue("订阅没了就转到发现", screen.isSelected("发现"))
            inside.logIn("me")
            screen.settle()
            assertTrue("再登录时不会自己跳回订阅", screen.isSelected("发现"))
        }
    }

    @Test
    fun anotherAccountGetsItsOwnSubscriptions() {
        val userStore = loggedIn("a")
        onIndex(userStore) { screen, _ ->
            assertEquals("登录后加载一次订阅", 1, subscriptionRequests.size)
            navController.navigate("setting")
            screen.settle()
            navController.popBackStack()
            screen.settle()
            assertEquals("同一个账号回到首页不重新加载", 1, subscriptionRequests.size)
            userStore.logout()
            screen.settle()
            userStore.logIn("b")
            screen.settle()
            assertEquals("换了账号要重新加载", 2, subscriptionRequests.size)
        }
    }

    @Test
    fun lateSubscriptionsOfThePreviousAccountAreDropped() {
        holdsSubscriptions = true
        val userStore = loggedIn("a")
        val vm = viewModel()
        onIndex(userStore, vm = vm) { screen, _ ->
            userStore.logout()
            screen.settle()
            heldSubscriptions.forEach { it.resume(videos("a 的订阅")) }
            screen.settle()
            assertTrue(vm.state.subscriptions.items.isEmpty())
        }
    }

    @Test
    fun anotherAccountStartsWithVideoSubscriptions() {
        val userStore = loggedIn("a")
        val vm = viewModel()
        onIndex(userStore, vm = vm) { screen, _ ->
            vm.changeSubscriptionType(IndexVM.SubscriptionType.IMAGE)
            screen.settle()
            userStore.logout()
            screen.settle()
            userStore.logIn("b")
            screen.settle()
            screen.open("订阅")
            assertEquals(IndexVM.SubscriptionType.VIDEO, vm.state.subscriptionType)
            assertTrue(screen.shows("订阅作品 0"))
        }
    }

    /** 换账号时首页可能不在屏幕上，回来的第一帧也不能是上一个账号的内容 */
    @Test
    fun subscriptionsOfThePreviousAccountNeverFlash() {
        val userStore = loggedIn("a")
        onIndex(userStore) { screen, _ ->
            screen.open("订阅")
            assertTrue(screen.shows("订阅作品 0"))
            navController.navigate("setting")
            screen.settle()
            holdsSubscriptions = true
            userStore.logout()
            userStore.logIn("b")
            screen.settle()
            navController.popBackStack()
            repeat(10) { frame ->
                screen.frames(1)
                assertFalse("第 ${frame + 1} 帧", screen.shows("订阅作品 0"))
            }
        }
    }

    @Test
    fun lateCountsOfThePreviousAccountAreDropped() {
        holdsCounts = true
        val userStore = loggedIn("a")
        onIndex(userStore) { screen, _ ->
            val late = heldCounts.toList()
            userStore.logout()
            screen.settle()
            holdsCounts = false
            unread = NotificationCounts()
            userStore.logIn("b")
            screen.settle()
            late.forEach { it.resume(NotificationCounts(messages = 9)) }
            screen.settle()
            assertNull(screen.findUnmergedContentDescription("有未读"))
        }
    }

    @Test
    fun unreadShowsOnTheMeTab() {
        fun dots(screen: ComposeTestScreen) = screen.findUnmergedContentDescription("有未读")
        onIndex(loggedIn()) { screen, _ -> assertNull(dots(screen)) }
        unread = NotificationCounts(friendRequests = 3)
        onIndex(loggedIn()) { screen, _ -> assertNull("好友请求不算", dots(screen)) }
        unread = NotificationCounts(messages = 1)
        val userStore = loggedIn()
        onIndex(userStore) { screen, _ ->
            assertNotNull(dots(screen))
            userStore.logout()
            screen.settle()
            assertNull("退出登录后不留着上一个账号的红点", dots(screen))
        }
        onIndex(loggedOut()) { screen, _ -> assertNull(dots(screen)) }
    }

    @Test
    fun aFailedSessionCanBeRetriedFromSubscriptions() {
        val failed = store(UserStoreState(false, UserSessionStatus.RecoveryFailed))
        onIndex(failed) { screen, _ ->
            screen.open("订阅")
            assertNotNull(screen.findText(screen.activity.getString(R.string.user_session_recovery_failed)))
            val before = failed.recoveryTrigger.value
            screen.open("重试")
            assertEquals(before + 1, failed.recoveryTrigger.value)
        }
    }

    /** 走一遍真实的会话恢复，结果是登录成功 */
    private fun UserStore.logIn(id: String) {
        tokens.token = "token"
        runBlocking {
            restoreSession(
                renewToken = { AccessTokenRes("access") },
                getSelfProfile = {
                    Self(emptyList(), user(id), ProfileDto(user(id), null, Instant.EPOCH, null))
                },
            )
        }
    }

    private companion object {
        const val FOLLOW_ROUTE = "user/{userId}/follow?tab={tab}"
        val Tabs = listOf("发现", "订阅", "库", "我的")
        val Routes =
            listOf(
                "login",
                "search",
                "setting",
                "history",
                "favorites",
                "user_blocklist",
                "download/manager",
                "download/videos",
                "download/import",
                "playlists/{id}",
                "user/{id}",
                FOLLOW_ROUTE,
                "friends/{id}?self={self}",
                "conversations/{id}",
                "notifications/{id}",
            )
    }
}
