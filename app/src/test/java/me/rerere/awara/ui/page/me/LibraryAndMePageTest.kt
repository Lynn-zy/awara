package me.rerere.awara.ui.page.me

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.graphics.Insets
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import coil.Coil
import coil.ImageLoader
import coil.request.ErrorResult
import java.lang.reflect.Proxy
import java.time.Instant
import java.util.Locale
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import me.rerere.awara.R
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.dto.NotificationCounts
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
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
import me.rerere.awara.ui.component.awara.LARGE_TITLE_COLLAPSED_TEST_TAG
import me.rerere.awara.ui.component.awara.LARGE_TITLE_HEADER_TEST_TAG
import me.rerere.awara.ui.component.awara.LARGE_TITLE_MEASURE_CONTAINER_TEST_TAG
import me.rerere.awara.ui.component.awara.computeLargeTitleProgress
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.common.DialogHolder
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.page
import me.rerere.awara.ui.page.index.IndexVM
import me.rerere.awara.ui.page.library.LibraryPage
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStore
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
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

/**
 * 逐条验证 #48「库」和「我的」页面外观的全部验收标准。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class LibraryAndMePageTest {
    private lateinit var navController: NavHostController
    private lateinit var database: AppDatabase

    private val likeChanges = LikeChanges()

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        database =
            Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        val stubApi =
            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                    _,
                    method,
                    _ ->
                    error("测试不应调用 ${method.name}")
                } as IwaraAPI
        startKoin {
            modules(
                module {
                    single<Context> { app }
                    single<UpdateAPI> {
                        object : UpdateAPI {
                            override suspend fun checkLatestUpdate(
                                currentVersion: String,
                                supportedAbis: List<String>,
                            ) = AppUpdateCheckResult.UpToDate
                        }
                    }
                    single { AppUpdatePreferences({ false }, { "" }, {}) }
                    single { likeChanges }
                    single {
                        DownloadManager(
                            context = app,
                            database = database,
                            storage = DownloadStorage(app),
                            mediaRepo = MediaRepo(OkHttpClient(), stubApi),
                            readAutoResumeEnabled = { false },
                            readAutomaticRetryEnabled = { false },
                        )
                    }
                }
            )
        }
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components {
                    add { chain ->
                        requestedImages += chain.request.data
                        ErrorResult(null, chain.request, IllegalStateException("测试不联网"))
                    }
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

    private val requestedImages = mutableListOf<Any>()

    private class FakeTokens(var token: String = "refresh") : SessionTokenStorage {
        override fun readRefreshToken(): String = token

        override fun readAccessToken(): String = ""

        override fun writeAccessToken(token: String) = Unit

        override fun clearTokens() {
            token = ""
        }
    }

    private fun sampleUser(
        id: String = "me",
        name: String = "雪乃 KuroStudio",
        username: String = "kuro_studio",
        avatar: File? = null,
    ) =
        User(
            id = id,
            username = username,
            name = name,
            createdAt = Instant.EPOCH,
            deletedAt = null,
            followedBy = false,
            following = false,
            friend = false,
            premium = false,
            role = "user",
            seenAt = null,
            updatedAt = Instant.EPOCH,
            avatar = avatar,
        )

    private fun storeWith(state: UserStoreState, token: String = "refresh") =
        UserStore(state, FakeTokens(token))

    @OptIn(KoinInternalApi::class)
    @Composable
    private fun PageHost(
        userStore: UserStore,
        style: AwaraStyle = AwaraStyle.Material3,
        darkTheme: Boolean = false,
        locale: Locale? = null,
        messageHolder: MessageHolder = remember { MessageHolder() },
        content: @Composable () -> Unit,
    ) {
        val baseContext = LocalContext.current
        val baseConfig = LocalConfiguration.current
        val localizedConfig =
            remember(baseConfig, locale) {
                if (locale == null) baseConfig
                else Configuration(baseConfig).apply { setLocale(locale) }
            }
        val localizedContext: Context =
            remember(baseContext, localizedConfig, locale) {
                if (locale == null) baseContext
                else baseContext.createConfigurationContext(localizedConfig)
            }

        navController = rememberNavController()
        CompositionLocalProvider(
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope,
            LocalRouterProvider provides navController,
            LocalUserStore provides userStore,
            LocalMessageProvider provides messageHolder,
            LocalDialogProvider provides DialogHolder(),
            LocalDarkMode provides darkTheme,
        ) {
            MaterialTheme {
                AwaraStyleProvider(style = style, darkTheme = darkTheme, reducedMotion = false) {
                    PageNavHost(navController, "host", Modifier.fillMaxSize()) {
                        page("host") {
                            CompositionLocalProvider(
                                LocalConfiguration provides localizedConfig,
                                LocalResources provides localizedContext.resources,
                            ) {
                                content()
                            }
                        }
                        for (route in TestRoutes) page(route) { Box(Modifier.fillMaxSize()) }
                    }
                }
            }
        }
    }

    @Test
    fun libraryAndMeLargeTitleCollapsesOnScrollInBothStyles() {
        for (style in listOf(AwaraStyle.Material3, AwaraStyle.Apple)) {
            val userStore =
                storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
            lateinit var libraryScroll: ScrollState
            runOverlayCompose(
                screenWidthPx = 800,
                screenHeightPx = 820,
                content = {
                    PageHost(userStore = userStore, style = style) {
                        libraryScroll = rememberScrollState()
                        LibraryPage(scroll = libraryScroll)
                    }
                },
            ) { screen ->
                assertNotNull(
                    screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading)
                )
                assertNull(
                    screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading)
                )
                val finger = screen.press(400f, 650f)
                finger.moveTo(400f, 150f, steps = 12)
                finger.hold(60)
                finger.lift()
                screen.settle()
                assertTrue("$style 库页应向上滚动", libraryScroll.value > 100)
                assertNotNull(
                    "$style 库页滚过阈值后顶栏小标题应接管标题语义",
                    screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading),
                )
            }

            lateinit var meScroll: ScrollState
            runOverlayCompose(
                screenWidthPx = 800,
                screenHeightPx = 820,
                content = {
                    PageHost(userStore = userStore, style = style) {
                        meScroll = rememberScrollState()
                        MePage(
                            index =
                                IndexVM.IndexState(
                                    accountId = "me",
                                    followingCount = 12,
                                    followerCount = 34,
                                    friendsCount = 56,
                                ),
                            scroll = meScroll,
                            onRefresh = { RefreshResult.Ignored },
                        )
                    }
                },
            ) { screen ->
                assertNotNull(
                    screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading)
                )
                val finger = screen.press(400f, 680f)
                finger.moveTo(400f, 160f, steps = 12)
                finger.hold(60)
                finger.lift()
                screen.settle()
                assertTrue("$style 我的页应向上滚动", meScroll.value > 100)
                assertNotNull(
                    "$style 我的页滚过阈值后顶栏小标题应接管标题语义",
                    screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading),
                )
            }
        }
    }

    @Test
    fun mePageAt360x780dpScrolledToBottomKeepsReadableCollapsedTitleAndHeading() {
        val userStore =
            storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
        for (style in listOf(AwaraStyle.Material3, AwaraStyle.Apple)) {
            lateinit var meScroll: ScrollState
            // 360×780dp @ xhdpi = 720×1560px，模拟带状态栏（44dp）与底栏+手势条（Material 3 共 88dp，Apple 共 92dp）的一级页视口。
            // Material 3 下「我的」滚到底约 41dp，刚好收拢完
            runOverlayCompose(
                screenWidthPx = 720,
                screenHeightPx = 1560,
                content = {
                    PageHost(userStore = userStore, style = style) {
                        meScroll = rememberScrollState()
                        MePage(
                            index =
                                IndexVM.IndexState(
                                    accountId = "me",
                                    followingCount = 128,
                                    followerCount = 12,
                                    friendsCount = 6,
                                    notificationCounts =
                                        NotificationCounts(friendRequests = 2, messages = 3, notifications = 5),
                                ),
                            scroll = meScroll,
                            onRefresh = { RefreshResult.Ignored },
                        )
                    }
                },
            ) { screen ->
                val bottomBarPx = if (style == AwaraStyle.Material3) 176 else 184
                screen.setSystemInsets(systemBars = Insets.of(0, 88, 0, bottomBarPx))
                val largeTitleHeightPx =
                    requireNotNull(screen.findTag(LARGE_TITLE_MEASURE_CONTAINER_TEST_TAG))
                        .boundsInRoot
                        .height

                // 滚到本页内容底部，确认真正滚到底且进入收拢区（非展开态恒真）
                val drag = screen.press(360f, 1100f)
                drag.moveTo(360f, 200f, steps = 14)
                drag.hold(60)
                drag.lift()
                screen.settle()

                assertTrue(
                    "$style 360×780dp 我的页应存在有限滚底距离（max=${meScroll.maxValue}）",
                    meScroll.maxValue > 0,
                )
                assertEquals("$style 应滚到底部", meScroll.maxValue, meScroll.value)
                val ratio = meScroll.value / largeTitleHeightPx
                assertTrue(
                    "$style 360×780dp 滚到底应实际落入收拢区（ratio=$ratio, scroll=${meScroll.value}, titleH=$largeTitleHeightPx）",
                    ratio >= 0.58f,
                )
                // 停得太靠下时，收拢区间偏晚的曲线也能通过。Apple 的内容更高，本来就停得靠下
                if (style == AwaraStyle.Material3) assertTrue("应停在刚收拢完的位置（ratio=$ratio）", ratio <= 0.75f)
                val progress = computeLargeTitleProgress(meScroll.value.toFloat(), largeTitleHeightPx)
                assertEquals("$style 360×780dp 滚到底时顶栏底色应完全遮严残余大标题", 1f, progress.barAlpha, 0.001f)
                assertEquals("$style 360×780dp 滚到底时顶栏小标题应完全清晰", 1f, progress.collapsedTitleAlpha, 0.001f)
                assertEquals("$style 360×780dp 滚到底时读屏应能找到唯一「我的」标题", 1, screen.findAllText("我的").size)
                assertNotNull(
                    "$style 360×780dp 滚到底时顶栏小标题必须接管 Heading 语义",
                    screen.findTag(LARGE_TITLE_COLLAPSED_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading),
                )
                assertNull(
                    "$style 360×780dp 滚到底时大标题不再持有 Heading 语义",
                    screen.findTag(LARGE_TITLE_HEADER_TEST_TAG)?.config?.getOrNull(SemanticsProperties.Heading),
                )
            }
        }
    }

    @Test
    fun libraryShowsThreeGroupsLoggedInAndHidesCollectionWhenLoggedOut() {
        val loggedIn = storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
        runOverlayCompose(
            content = {
                PageHost(userStore = loggedIn) { LibraryPage(scroll = rememberScrollState()) }
            },
        ) { screen ->
            val offlineTop = requireNotNull(screen.findText("离线")).boundsInRoot.top
            val recordTop = requireNotNull(screen.findText("记录")).boundsInRoot.top
            val collectionTop = requireNotNull(screen.findText("收藏")).boundsInRoot.top
            assertTrue("库分组顺序应为离线 -> 记录 -> 收藏", offlineTop < recordTop && recordTop < collectionTop)
            for (item in listOf("下载", "已下载", "导入本地视频", "历史", "播单", "最爱")) {
                assertNotNull("缺少入口：$item", screen.findText(item))
            }
        }

        val loggedOut = storeWith(UserStoreState(refreshing = false), token = "")
        runOverlayCompose(
            content = {
                PageHost(userStore = loggedOut) { LibraryPage(scroll = rememberScrollState()) }
            },
        ) { screen ->
            assertNotNull(screen.findText("离线"))
            assertNotNull(screen.findText("记录"))
            assertNull("未登录时不应显示收藏组标题", screen.findText("收藏"))
            assertNull("未登录时不应显示播单", screen.findText("播单"))
            assertNull("未登录时不应显示最爱", screen.findText("最爱"))
        }
    }

    @Test
    fun mePageSectionOrderAndLoggedOutTrimMatchSpec() {
        val loggedIn = storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
        runOverlayCompose(
            content = {
                PageHost(userStore = loggedIn) {
                    MePage(
                        index =
                            IndexVM.IndexState(
                                accountId = "me",
                                followingCount = 128,
                                followerCount = 12,
                                friendsCount = 6,
                                notificationCounts =
                                    NotificationCounts(friendRequests = 2, messages = 3, notifications = 5),
                            ),
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            val profileTop = requireNotNull(screen.findText("雪乃 KuroStudio")).boundsInRoot.top
            val statsTop = requireNotNull(screen.findText("关注")).boundsInRoot.top
            val inboxTop = requireNotNull(screen.findText("私信")).boundsInRoot.top
            val settingsTop = requireNotNull(screen.findText("设置")).boundsInRoot.top
            val logoutTop = requireNotNull(screen.findText("退出登录")).boundsInRoot.top
            assertTrue(
                "我的页顺序应为资料行 < 数字块 < 私信与通知 < 黑名单/设置/关于 < 退出登录",
                profileTop < statsTop &&
                    statsTop < inboxTop &&
                    inboxTop < settingsTop &&
                    settingsTop < logoutTop,
            )
            // 验证三个数字块水平并排在同一行
            val followingBounds = requireNotNull(screen.findText("关注")).boundsInRoot
            val followerBounds = requireNotNull(screen.findText("粉丝")).boundsInRoot
            val friendsBounds = requireNotNull(screen.findText("好友")).boundsInRoot
            assertEquals(followingBounds.top, followerBounds.top, 2f)
            assertEquals(followerBounds.top, friendsBounds.top, 2f)
            assertTrue(followingBounds.right <= followerBounds.left)
            assertTrue(followerBounds.right <= friendsBounds.left)
        }

        val loggedOut = storeWith(UserStoreState(refreshing = false), token = "")
        runOverlayCompose(
            content = {
                PageHost(userStore = loggedOut) {
                    MePage(
                        index = IndexVM.IndexState(),
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            assertNotNull(screen.findText("未登录"))
            assertNotNull(screen.findText("黑名单"))
            assertNotNull(screen.findText("设置"))
            assertNotNull(screen.findText("关于与更新"))
            for (hidden in listOf("关注", "粉丝", "好友", "私信", "通知", "退出登录")) {
                assertNull("未登录时不应显示「$hidden」", screen.findText(hidden))
            }
        }
    }

    @Test
    fun profileRowShowsOwnAvatarOrTheSiteDefault() {
        fun imagesFor(avatar: File?): List<Any> {
            requestedImages.clear()
            val user = sampleUser(avatar = avatar)
            runOverlayCompose(
                content = {
                    PageHost(
                        userStore = storeWith(UserStoreState(false, UserSessionStatus.Authenticated, user))
                    ) {
                        MePage(
                            index = IndexVM.IndexState(accountId = "me"),
                            scroll = rememberScrollState(),
                            onRefresh = { RefreshResult.Ignored },
                        )
                    }
                },
            ) { screen ->
                screen.settle()
            }
            return requestedImages.distinct()
        }

        val own = File(id = "a1", mime = "image/jpeg", name = "me.jpg", path = "", type = "image")
        // 测试里图片都加载不出来，随后会再要一次默认头像
        assertEquals("https://i.iwara.tv/image/avatar/a1/me.jpg", imagesFor(own).first())
        assertEquals(
            "没设置头像时和作者主页一样用网站的默认头像",
            listOf("https://iwara.tv/images/default-avatar.jpg"),
            imagesFor(null),
        )
    }

    @Test
    fun profileRowHandlesAllFiveAccountStatesAndActions() {
        // 1. 已登录：进入个人主页
        val authenticated =
            storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
        runOverlayCompose(
            content = {
                PageHost(userStore = authenticated) {
                    MePage(
                        index = IndexVM.IndexState(accountId = "me"),
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            assertNotNull(screen.findText("@kuro_studio"))
            screen.clickText("雪乃 KuroStudio")
            screen.settle()
            assertEquals("user/{id}", navController.currentDestination?.route)
        }

        // 2. 恢复中：不可点击
        val recovering = storeWith(UserStoreState(false, UserSessionStatus.Recovering))
        runOverlayCompose(
            content = {
                PageHost(userStore = recovering) {
                    MePage(
                        index = IndexVM.IndexState(),
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            val node = requireNotNull(screen.findText("正在恢复登录…"))
            assertTrue("恢复中资料行必须不可点击", SemanticsActions.OnClick !in node.config)
        }

        // 3. 恢复失败：点按触发重试
        val failed = storeWith(UserStoreState(false, UserSessionStatus.RecoveryFailed))
        runOverlayCompose(
            content = {
                PageHost(userStore = failed) {
                    MePage(
                        index = IndexVM.IndexState(),
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            assertNotNull(screen.findText("点击重试"))
            val before = failed.recoveryTrigger.value
            screen.clickText("登录状态暂未恢复")
            screen.settle()
            assertEquals("点击恢复失败资料行应触发恢复重试", before + 1L, failed.recoveryTrigger.value)
        }

        // 4. 已过期：打开登录页
        val expired = storeWith(UserStoreState(false, UserSessionStatus.SessionExpired), token = "")
        runOverlayCompose(
            content = {
                PageHost(userStore = expired) {
                    MePage(
                        index = IndexVM.IndexState(),
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            assertNotNull(screen.findText("点击重新登录"))
            screen.clickText("登录已过期")
            screen.settle()
            assertEquals("login", navController.currentDestination?.route)
        }

        // 5. 未登录：打开登录页
        val loggedOut = storeWith(UserStoreState(false, UserSessionStatus.LoggedOut), token = "")
        runOverlayCompose(
            content = {
                PageHost(userStore = loggedOut) {
                    MePage(
                        index = IndexVM.IndexState(),
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            assertNotNull(screen.findText("点击登录"))
            screen.clickText("未登录")
            screen.settle()
            assertEquals("login", navController.currentDestination?.route)
        }
    }

    @Test
    fun friendRequestsBadgeInboxUnreadBadgesAndUnloadedCountsNeverShowZero() {
        val loggedIn = storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
        var indexState by
            mutableStateOf(
                IndexVM.IndexState(
                    accountId = "me",
                    followingCount = null,
                    followerCount = null,
                    friendsCount = null,
                    notificationCounts = NotificationCounts(friendRequests = 0, messages = 0, notifications = 0),
                )
            )

        runOverlayCompose(
            content = {
                PageHost(userStore = loggedIn) {
                    MePage(
                        index = indexState,
                        scroll = rememberScrollState(),
                        onRefresh = { RefreshResult.Ignored },
                    )
                }
            },
        ) { screen ->
            assertNull("数字未加载时不显示成 0", screen.findText("0"))
            assertNull("没有待处理好友请求时不显示红标", screen.findContentDescription("0 条待处理好友请求"))

            // 加载返回含 0、正数与未读数，验证好友请求角标位于好友块右上角且私信/通知行尾出现未读徽标
            indexState =
                IndexVM.IndexState(
                    accountId = "me",
                    followingCount = 0,
                    followerCount = 12,
                    friendsCount = 6,
                    notificationCounts =
                        NotificationCounts(friendRequests = 4, messages = 3, notifications = 105),
                )
            screen.settle()

            assertNotNull("接口真实返回 0 时才显示 0", screen.findText("0"))
            assertNotNull(screen.findText("12"))
            assertNotNull(screen.findText("6"))

            val friendsTile = requireNotNull(screen.findText("好友")).boundsInRoot
            val friendBadge =
                requireNotNull(
                        screen.allUnmergedNodes().firstOrNull { node ->
                            node.config
                                .getOrNull(SemanticsProperties.ContentDescription)
                                ?.any { it == "4 条待处理好友请求" } == true
                        }
                    )
                    .boundsInRoot
            val friendsNumber = requireNotNull(screen.findUnmergedText("6")).boundsInRoot
            assertEquals("数字在好友块正中", friendsTile.center.x, friendsNumber.center.x, 1f)
            assertEquals(
                "好友请求数紧挨着数字（badge=$friendBadge, number=$friendsNumber）",
                friendsNumber.right + 2 * screen.density(),
                // 量到的是角标里的数字，左右各有 5dp 内边距
                friendBadge.left - 5 * screen.density(),
                1f,
            )
            assertTrue(
                "好友请求数在数字的右上角（badge=$friendBadge, number=$friendsNumber）",
                friendBadge.top < friendsNumber.top && friendBadge.bottom > friendsNumber.top,
            )

            val messagesRow = requireNotNull(screen.findText("私信")).boundsInRoot
            val messagesBadge =
                requireNotNull(
                        screen.allUnmergedNodes().firstOrNull { node ->
                            node.config
                                .getOrNull(SemanticsProperties.ContentDescription)
                                ?.any { it == "3 条未读" } == true
                        }
                    )
                    .boundsInRoot
            assertTrue(
                "私信未读徽标应位于私信行尾（badge=$messagesBadge, row=$messagesRow）",
                messagesBadge.left > messagesRow.center.x,
            )

            assertNotNull(
                "通知未读超过 99 时仍以完整读屏语义呈现",
                screen.findContentDescription("105 条未读"),
            )
            assertNotNull("通知未读超过 99 界面文本应格式化为 99+", screen.findUnmergedText("99+"))
        }
    }

    @Test
    fun logoutShowsConfirmationWithImpactAndCancelsOrConfirmsCorrectly() {
        val userStore = storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
        val messageHolder = MessageHolder()
        runOverlayCompose(
            content = {
                PageHost(userStore = userStore, messageHolder = messageHolder) {
                    Box(Modifier.fillMaxSize()) {
                        MePage(
                            index = IndexVM.IndexState(accountId = "me"),
                            scroll = rememberScrollState(),
                            onRefresh = { RefreshResult.Ignored },
                        )
                        messageHolder.messages.forEach { it.content() }
                    }
                }
            },
        ) { screen ->
            assertNotNull("退出登录行应附带不可用范围副标题", screen.findText("退出后订阅、播单和最爱不可用"))
            screen.clickText("退出登录")
            screen.settle()

            assertNotNull("应弹出退出确认标题", screen.findText("退出登录？"))
            assertNotNull(
                "弹窗正文需写明不可用和保留内容",
                screen.findText("退出后订阅、播单和最爱不可用，下载和历史仍保留在本机。"),
            )
            assertNotNull("确认前不应登出", userStore.state.value.user)

            likeChanges.record("liked", liked = true)
            // 点取消保持登录态
            screen.clickText("取消")
            screen.settle()
            assertNull("取消后弹窗应关闭", screen.findText("退出登录？"))
            assertNotNull("取消后仍保持登录态", userStore.state.value.user)
            assertEquals(mapOf("liked" to true), likeChanges.entries.value)

            // 再次打开并确认退出
            screen.clickText("退出登录")
            screen.settle()
            assertNotNull(screen.findText("退出登录？"))
            screen.clickText("退出登录")
            screen.settle()
            assertNull("确认后应已退出登录", userStore.state.value.user)
            assertEquals("换个账号登录，不能带着上一个账号的喜欢", emptyMap<String, Boolean>(), likeChanges.entries.value)
            assertEquals(UserSessionStatus.LoggedOut, userStore.state.value.sessionStatus)
            assertNull("退出后弹窗关闭", screen.findText("退出登录？"))
            assertNotNull("退出后资料行立即切回未登录", screen.findText("未登录"))
            assertNotNull("退出后应弹出「已退出登录」提示", screen.findText("已退出登录"))
        }
    }

    @Test
    fun mePagePullToRefreshUpdatesCountsInPlaceAndHandlesFailuresAndLoggedOut() {
        var following = 12
        var follower = 34
        var friends = 56
        var unread = NotificationCounts(friendRequests = 1, messages = 2, notifications = 3)
        var failFollower = false
        var failAll = false
        var holdFollowing = false
        val heldFollowing = mutableListOf<Continuation<Pager<User>>>()

        val api =
            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                    _,
                    method,
                    args ->
                    when (method.name) {
                        "getVideoList" -> Pager<Video>(0, 24, 0, emptyList())
                        "getImageList" -> Pager<Image>(0, 24, 0, emptyList())
                        "getUserFollowing" -> {
                            if (failAll) error("network down")
                            if (holdFollowing) {
                                @Suppress("UNCHECKED_CAST")
                                heldFollowing += args.last() as Continuation<Pager<User>>
                                COROUTINE_SUSPENDED
                            } else {
                                Pager<User>(following, 1, 0, emptyList())
                            }
                        }
                        "getUserFollowers" -> {
                            if (failAll || failFollower) error("follower timeout")
                            Pager<User>(follower, 1, 0, emptyList())
                        }
                        "getUserFriends" -> {
                            if (failAll) error("network down")
                            Pager<User>(friends, 1, 0, emptyList())
                        }
                        "getNotificationCount" -> {
                            if (failAll) error("network down")
                            unread
                        }
                        else -> error("unexpected ${method.name}")
                    }
                } as IwaraAPI

        val updateApi =
            object : UpdateAPI {
                override suspend fun checkLatestUpdate(
                    currentVersion: String,
                    supportedAbis: List<String>,
                ) = AppUpdateCheckResult.UpToDate
            }
        val vm =
            IndexVM(
                userRepo = UserRepo(api),
                mediaRepo = MediaRepo(OkHttpClient(), api),
                updateChecker = updateApi,
                updatePreferences = AppUpdatePreferences({ false }, { "" }, {}),
                browseMode = BrowseModeStore({ BrowseMode.Paged.value }, {}),
                blocklist = UserBlocklist({ "" }, {}),
            )

        // 监测主线程未捕获异常，锁死 syncAccount 同步完成时不抛 lateinit 等异常
        val uncaughtErrors = mutableListOf<Throwable>()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable -> uncaughtErrors += throwable }
        try {
            // 先模拟首次加载全部失败，验证数字不变成 0
            failAll = true
            vm.syncAccount("me")
            assertTrue("syncAccount 同步返回失败时不应产生未捕获异常：$uncaughtErrors", uncaughtErrors.isEmpty())

            // 再验证同步成功返回时也不产生未捕获异常并正确写入计数
            failAll = false
            vm.syncAccount("me")
            assertTrue("syncAccount 同步返回成功时不应产生未捕获异常：$uncaughtErrors", uncaughtErrors.isEmpty())
            assertEquals(12, vm.state.followingCount)

            // 重置为失败态后进入界面交互校验
            vm.syncAccount(null)
            failAll = true
            vm.syncAccount("me")
            assertTrue("syncAccount 切号重拉不应产生未捕获异常：$uncaughtErrors", uncaughtErrors.isEmpty())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        }
        val loggedIn = storeWith(UserStoreState(false, UserSessionStatus.Authenticated, sampleUser()))
        val messageHolder = MessageHolder()
        runOverlayCompose(
            content = {
                PageHost(userStore = loggedIn, messageHolder = messageHolder) {
                    MePage(
                        index = vm.state.forAccount("me"),
                        scroll = rememberScrollState(),
                        onRefresh = vm::refreshAccountCounts,
                    )
                }
            },
        ) { screen ->
            assertNull("首次失败时关注/粉丝/好友不应显示成 0", screen.findText("0"))

            // 恢复网络并真实下拉刷新：更新到第一批数字
            failAll = false
            val firstPull = screen.press(400f, 350f)
            firstPull.moveTo(400f, 950f, steps = 12)
            firstPull.lift()
            screen.settle()
            assertNotNull(screen.findText("12"))
            assertNotNull(screen.findText("34"))
            assertNotNull(screen.findText("56"))
            assertNotNull(screen.findContentDescription("1 条待处理好友请求"))

            // 第二次下拉刷新（挂起关注接口）：刷新期间旧数字留在原处不闪成空或 0
            following = 25
            follower = 40
            friends = 70
            unread = NotificationCounts(friendRequests = 5, messages = 6, notifications = 7)
            holdFollowing = true
            val secondPull = screen.press(400f, 350f)
            secondPull.moveTo(400f, 950f, steps = 12)
            secondPull.lift()
            screen.frames(6)
            assertNotNull("刷新中旧关注数应保留不闪烁", screen.findText("12"))
            assertNotNull("已返回的粉丝数原地更新", screen.findText("40"))

            // 放行挂起的关注接口，完成原地刷新
            holdFollowing = false
            heldFollowing.forEach { it.resume(Pager(following, 1, 0, emptyList())) }
            heldFollowing.clear()
            screen.settle()
            assertNotNull(screen.findText("25"))
            assertNotNull(screen.findText("70"))
            assertNotNull(screen.findContentDescription("5 条待处理好友请求"))
            assertNotNull(screen.findContentDescription("6 条未读"))
            assertNotNull(screen.findContentDescription("7 条未读"))

            // 部分失败时经由真实下拉手势：成功的原地更新、失败的保留旧值不变成 0，并弹出失败消息
            following = 26
            failFollower = true
            val messagesBefore = messageHolder.messages.size
            val failPull = screen.press(400f, 350f)
            failPull.moveTo(400f, 950f, steps = 12)
            failPull.lift()
            screen.settle()
            assertNotNull("成功的关注数应更新为 26", screen.findText("26"))
            assertNotNull("失败的粉丝数应保留旧值 40 而不是 0", screen.findText("40"))
            assertEquals("部分失败时应通过消息宿主提示用户", messagesBefore + 1, messageHolder.messages.size)
            failFollower = false
        }

        // 并发竞态 1：旧的慢刷新在新的快刷新完成后才返回，不能覆盖新结果
        runBlocking {
            holdFollowing = true
            following = 100
            val slowRefresh = async { vm.refreshAccountCounts() }
            while (heldFollowing.isEmpty()) kotlinx.coroutines.yield()
            val staleContinuation = heldFollowing.removeAt(0)

            holdFollowing = false
            following = 88
            val fastResult = vm.refreshAccountCounts()
            assertEquals(RefreshResult.Success, fastResult)
            assertEquals(88, vm.state.followingCount)

            staleContinuation.resume(Pager(999, 1, 0, emptyList()))
            assertEquals("被新刷新取代的旧刷新应安静返回 Ignored", RefreshResult.Ignored, slowRefresh.await())
            assertEquals("旧刷新迟到结果绝不能覆盖新值", 88, vm.state.followingCount)
        }

        // 并发竞态 2：刷新中途退出登录，返回 Ignored 且不污染已清空状态
        runBlocking {
            holdFollowing = true
            val inFlight = async { vm.refreshAccountCounts() }
            while (heldFollowing.isEmpty()) kotlinx.coroutines.yield()
            val logoutContinuation = heldFollowing.removeAt(0)

            vm.syncAccount(null)
            logoutContinuation.resume(Pager(777, 1, 0, emptyList()))
            assertEquals("刷新中途退出登录应安静返回 Ignored", RefreshResult.Ignored, inFlight.await())
            assertNull("退出登录后旧账号数字不能回写", vm.state.followingCount)
            holdFollowing = false
        }

        // 未登录时禁用下拉刷新
        var refreshCalled = false
        val loggedOut = storeWith(UserStoreState(refreshing = false), token = "")
        runOverlayCompose(
            content = {
                PageHost(userStore = loggedOut) {
                    MePage(
                        index = IndexVM.IndexState(),
                        scroll = rememberScrollState(),
                        onRefresh = {
                            refreshCalled = true
                            RefreshResult.Success
                        },
                    )
                }
            },
        ) { screen ->
            val pull = screen.press(400f, 350f)
            pull.moveTo(400f, 950f, steps = 12)
            pull.lift()
            screen.settle()
            assertFalse("未登录时下拉不应触发刷新", refreshCalled)
        }
    }

    @Test
    fun narrow360dpLongNicknameFourLocalesAndThemesRenderWithoutOverflow() {
        val longNickname = "SuperUltraLongCreatorDisplayName_超级无敌超长作者昵称测试不截断头像也不溢出屏幕边界"
        val longUsername = "super_long_iwara_creator_handle_2026_test"
        val locales =
            listOf(
                Locale.SIMPLIFIED_CHINESE,
                Locale.TRADITIONAL_CHINESE,
                Locale.ENGLISH,
                Locale.JAPANESE,
            )
        val userStore =
            storeWith(
                UserStoreState(
                    refreshing = false,
                    sessionStatus = UserSessionStatus.Authenticated,
                    user = sampleUser(name = longNickname, username = longUsername),
                )
            )

        // 360dp @ xhdpi = 720px 宽
        val narrowWidthPx = 720
        val screenHeightPx = 1520

        fun localizedContext(locale: Locale): Context {
            val localizedConfig =
                Configuration(RuntimeEnvironment.getApplication().resources.configuration)
                    .apply { setLocale(locale) }
            return RuntimeEnvironment.getApplication().createConfigurationContext(localizedConfig)
        }

        for (locale in locales) {
            val localizedRes = localizedContext(locale)
            for (darkTheme in listOf(false, true)) {
                for (style in listOf(AwaraStyle.Material3, AwaraStyle.Apple)) {
                    runOverlayCompose(
                        screenWidthPx = narrowWidthPx,
                        screenHeightPx = screenHeightPx,
                        content = {
                            PageHost(
                                userStore = userStore,
                                style = style,
                                darkTheme = darkTheme,
                                locale = locale,
                            ) {
                                MePage(
                                    index =
                                        IndexVM.IndexState(
                                            accountId = "me",
                                            followingCount = 1280,
                                            followerCount = 9540,
                                            friendsCount = 42,
                                            notificationCounts =
                                                NotificationCounts(
                                                    friendRequests = 12,
                                                    messages = 9,
                                                    notifications = 128,
                                                ),
                                        ),
                                    scroll = rememberScrollState(),
                                    onRefresh = { RefreshResult.Ignored },
                                )
                            }
                        },
                    ) { screen ->
                        val nickLayout = screen.textLayout(longNickname)
                        assertTrue(
                            "$locale/$darkTheme/$style 超长昵称应最多 2 行，实际=${nickLayout.lineCount}",
                            nickLayout.lineCount in 1..2,
                        )
                        val nickBounds = requireNotNull(screen.findUnmergedText(longNickname)).boundsInRoot
                        assertTrue(
                            "$locale/$darkTheme/$style 超长昵称不能溢出 360dp 屏宽且应给 56dp 头像留出空间（bounds=$nickBounds）",
                            nickBounds.left >= 120f && nickBounds.right <= narrowWidthPx && nickBounds.width > 120f,
                        )

                        // 校验三格统计块全部在 360dp 内且文字单行不溢出、互不重叠
                        val statLabels =
                            listOf(R.string.following, R.string.follower, R.string.friends).map {
                                localizedRes.getString(it)
                            }
                        val tileBounds =
                            statLabels.map { label ->
                                val layout = screen.textLayout(label)
                                assertEquals("$locale 统计标签「$label」应单行展示", 1, layout.lineCount)
                                assertFalse(
                                    "$locale/$style 统计标签「$label」不应视觉截断 " +
                                        "(overflowW=${layout.didOverflowWidth}, overflowH=${layout.didOverflowHeight}, " +
                                        "size=${layout.size}, multiH=${layout.multiParagraph.height})",
                                    layout.hasVisualOverflow,
                                )
                                requireNotNull(screen.findText(label)).boundsInRoot
                            }
                        tileBounds.forEach { bounds ->
                            assertTrue("$locale 统计格左边界越界", bounds.left >= 0f)
                            assertTrue("$locale 统计格右边界越界", bounds.right <= narrowWidthPx)
                            assertTrue("$locale 统计格宽度被挤没", bounds.width > 40f)
                        }
                        assertTrue("$locale 格 1 与格 2 不重叠", tileBounds[0].right <= tileBounds[1].left)
                        assertTrue("$locale 格 2 与格 3 不重叠", tileBounds[1].right <= tileBounds[2].left)

                        // 同步验证 360dp 四语言退出确认弹窗按钮完整可见且在屏宽内
                        val logoutText = localizedRes.getString(R.string.logout)
                        val cancelText = localizedRes.getString(R.string.cancel)
                        val confirmTitle = localizedRes.getString(R.string.me_logout_confirm_title)
                        screen.clickText(logoutText)
                        screen.settle()
                        assertNotNull("$locale 应弹出退出确认弹窗", screen.findText(confirmTitle))
                        val cancelBounds = requireNotNull(screen.findText(cancelText)).boundsInRoot
                        val confirmBounds = requireNotNull(screen.findText(logoutText)).boundsInRoot
                        assertTrue(
                            "$locale 确认弹窗取消按钮应在 360dp 屏宽内：$cancelBounds",
                            cancelBounds.left >= 0f &&
                                cancelBounds.right <= narrowWidthPx &&
                                cancelBounds.width >= 80f,
                        )
                        assertTrue(
                            "$locale 确认弹窗退出按钮应在 360dp 屏宽内：$confirmBounds",
                            confirmBounds.left >= 0f &&
                                confirmBounds.right <= narrowWidthPx &&
                                confirmBounds.width >= 80f,
                        )
                        screen.clickText(cancelText)
                        screen.settle()
                    }

                    // 同步核对「库」页在 360dp 四语言与深浅双风格下不错乱
                    runOverlayCompose(
                        screenWidthPx = narrowWidthPx,
                        screenHeightPx = screenHeightPx,
                        content = {
                            PageHost(
                                userStore = userStore,
                                style = style,
                                darkTheme = darkTheme,
                                locale = locale,
                            ) {
                                LibraryPage(scroll = rememberScrollState())
                            }
                        },
                    ) { screen ->
                        for (resId in
                            listOf(
                                R.string.library_group_offline,
                                R.string.library_downloads,
                                R.string.library_downloaded,
                                R.string.library_import,
                                R.string.library_group_record,
                                R.string.library_group_collection,
                                R.string.library_playlists,
                                R.string.library_favorites,
                            )) {
                            val label = localizedRes.getString(resId)
                            val bounds = requireNotNull(screen.findText(label)).boundsInRoot
                            assertTrue(
                                "$locale/$darkTheme/$style 库页「$label」越界：$bounds",
                                bounds.left >= 0f && bounds.right <= narrowWidthPx && bounds.width > 10f,
                            )
                        }
                    }
                }
            }
        }
    }

    private companion object {
        val TestRoutes =
            listOf(
                "login",
                "setting",
                "history",
                "favorites",
                "user_blocklist",
                "download/manager",
                "download/videos",
                "download/import",
                "playlists/{id}",
                "user/{id}",
                "user/{userId}/follow?tab={tab}",
                "friends/{id}?self={self}",
                "conversations/{id}",
                "notifications/{id}",
            )
    }
}
