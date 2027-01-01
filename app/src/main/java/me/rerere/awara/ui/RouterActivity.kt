package me.rerere.awara.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import me.rerere.awara.BuildConfig
import me.rerere.awara.data.SettingKeys
import me.rerere.awara.data.download.CompletedAppUpdate
import me.rerere.awara.data.download.DownloadNotifications
import me.rerere.awara.data.download.isTrustedAppUpdateUri
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.ui.component.common.AppUpdateInstallHost
import me.rerere.awara.ui.component.common.DialogProvider
import me.rerere.awara.ui.component.common.ExternalLinkConfirmDialog
import me.rerere.awara.ui.component.common.MessageProvider
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.page.download.DownloadManagerPage
import me.rerere.awara.ui.page.download.DownloadPage
import me.rerere.awara.ui.page.download.LocalVideoImportPage
import me.rerere.awara.ui.page.download.UnfinishedDownloadsDialog
import me.rerere.awara.ui.page.favorites.FavoritesPage
import me.rerere.awara.ui.page.follow.FollowPage
import me.rerere.awara.ui.page.friends.FriendsPage
import me.rerere.awara.ui.page.history.HistoryPage
import me.rerere.awara.ui.page.image.ImagePage
import me.rerere.awara.ui.page.index.IndexPage
import me.rerere.awara.ui.page.lab.ComponentGalleryPage
import me.rerere.awara.ui.page.lab.GestureLabPage
import me.rerere.awara.ui.page.lab.ImageDetailLab
import me.rerere.awara.ui.page.lab.ImageLabPage
import me.rerere.awara.ui.page.lab.ImageLabScene
import me.rerere.awara.ui.page.lab.LabPage
import me.rerere.awara.ui.page.lab.LibraryFeedLabDetail
import me.rerere.awara.ui.page.lab.LibraryFeedLabScene
import me.rerere.awara.ui.page.lab.LibraryFeedsLabPage
import me.rerere.awara.ui.page.lab.PlayerLabPage
import me.rerere.awara.ui.page.lab.ListLabPage
import me.rerere.awara.ui.page.lab.StyleLabPage
import me.rerere.awara.ui.page.lab.VideoLabPage
import me.rerere.awara.ui.page.lab.VideoLabScene
import me.rerere.awara.ui.page.lab.videoLabViewModel
import me.rerere.awara.ui.page.login.LoginPage
import me.rerere.awara.ui.page.message.ConversationsPage
import me.rerere.awara.ui.page.message.MessagePage
import me.rerere.awara.ui.page.notification.NotificationsPage
import me.rerere.awara.ui.page.playlist.PlaylistDetailPage
import me.rerere.awara.ui.page.playlist.PlaylistsPage
import me.rerere.awara.ui.page.search.SearchPage
import me.rerere.awara.ui.page.setting.SettingCategory
import me.rerere.awara.ui.page.setting.SettingDetailPage
import me.rerere.awara.ui.page.setting.SettingPage
import me.rerere.awara.ui.page.user.UserPage
import me.rerere.awara.ui.page.video.VideoPage
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserStoreProvider
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.FixedTextSizeActivity
import me.rerere.awara.ui.theme.AwaraTheme
import me.rerere.awara.util.TrustedExternalLinkStore
import me.rerere.awara.util.openExternalWebUrlDirectly
import me.rerere.awara.util.openUrl
import me.rerere.awara.util.parseIwaraRoute
import me.rerere.awara.util.resolveTrustedSiteKey
import me.rerere.awara.util.shouldPromptExternalLinkConfirmation
import me.rerere.compose_setting.preference.rememberIntPreference
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject

private const val TAG = "RouterActivity"
private val ROUTE_PLACEHOLDER_REGEX = Regex("\\{([^}]+)\\}")

/**
 * 将带占位参数的路由模板展开为当前栈顶真实路由，用于精确判断是否已在目标详情页。
 *
 * @param routePattern Navigation 路由模板（如 `video/{id}`）
 * @param argumentLookup 按参数名查询当前页面实际参数值的回调
 * @return 展开后的真实路由；模板为空或存在缺失参数时返回 null
 */
internal fun resolveRouteWithArguments(
    routePattern: String?,
    argumentLookup: (String) -> String?,
): String? {
    if (routePattern.isNullOrBlank()) return null
    val basePattern = routePattern.substringBefore('?')
    var missingRequiredArg = false
    val resolved =
        ROUTE_PLACEHOLDER_REGEX.replace(basePattern) { match ->
            val key = match.groupValues[1]
            val value = argumentLookup(key)
            if (value == null) {
                missingRequiredArg = true
                match.value
            } else {
                value
            }
        }
    return if (missingRequiredArg) null else resolved
}

private fun resolveBackStackEntryRoute(entry: NavBackStackEntry?): String? {
    val routePattern = entry?.destination?.route ?: return null
    val args = entry.arguments
    return resolveRouteWithArguments(routePattern) { key -> args?.getString(key) }
}

class RouterActivity : FixedTextSizeActivity() {
    private data class PendingRouteRequest(val token: Long, val route: String)

    private val trustedExternalLinkStore: TrustedExternalLinkStore by inject()
    private var pendingDownloadRoute by mutableStateOf<String?>(null)
    private var requestedDownloadResourceId by mutableStateOf<String?>(null)
    private var pendingInstallUpdate by mutableStateOf<CompletedAppUpdate?>(null)
    private var pendingRoute by mutableStateOf<PendingRouteRequest?>(null)
    private var pendingExternalLinkUrl by mutableStateOf<String?>(null)
    private var nextRouteToken: Long = 0L

    /**
     * 提交站内 Iwara 路由跳转请求；通过自增令牌更新状态，触发 [Routes] 中的导航副作用且避免同值吞并。
     *
     * @param route 已通过安全校验的站内目标路由（如 `video/abc123`）
     */
    internal fun navigateToInternalRoute(route: String) {
        pendingRoute = PendingRouteRequest(token = ++nextRouteToken, route = route)
    }

    /**
     * 处理非 Iwara 官方站点的外部网页跳转请求：若该站点已被设为「一律信任」则直接打开浏览器，
     * 否则弹出风险确认提示弹窗供用户核实链接。
     *
     * @param uri 已通过协议与主机校验的外部网页地址
     */
    internal fun requestExternalWebLink(uri: Uri) {
        val url = uri.toString()
        if (!shouldPromptExternalLinkConfirmation(url, trustedExternalLinkStore)) {
            openExternalWebUrlDirectly(uri)
            return
        }
        pendingExternalLinkUrl = url
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val splashScreen = installSplashScreen().apply { setKeepOnScreenCondition { true } }
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            pendingDownloadRoute = savedInstanceState.getString("pending_download_route")
            requestedDownloadResourceId = savedInstanceState.getString("download_focus_resource")
            val savedApkUri = savedInstanceState.getString("pending_install_apk_uri")
            val savedVersion = savedInstanceState.getString("pending_install_version").orEmpty()
            val parsedSavedUri = savedApkUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (savedApkUri != null && isTrustedAppUpdateUri(this, parsedSavedUri)) {
                pendingInstallUpdate =
                    CompletedAppUpdate(
                        version = savedVersion,
                        fileName = "",
                        apkUriString = savedApkUri,
                    )
            }
            savedInstanceState.getString("pending_route")?.let { navigateToInternalRoute(it) }
            pendingExternalLinkUrl = savedInstanceState.getString("pending_external_link_url")
        }
        if (savedInstanceState == null) {
            readDownloadIntent(intent)
            readRouteIntent(intent)
        }
        setContent {
            AwaraTheme {
                ContextProvider {
                    UserStoreProvider {
                        val userState = LocalUserStore.current.collectAsState()
                        LaunchedEffect(userState.refreshing) {
                            splashScreen.setKeepOnScreenCondition { userState.refreshing }
                        }
                        Box(
                            modifier =
                                Modifier.fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!userState.refreshing) {
                                Routes()
                            } else {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readDownloadIntent(intent)
        readRouteIntent(intent)
    }

    private fun readDownloadIntent(intent: Intent?) {
        val route = intent?.getStringExtra(DownloadNotifications.EXTRA_ROUTE)
        if (route == DownloadNotifications.ROUTE_INSTALL_UPDATE) {
            val apkUriString =
                intent.getStringExtra(DownloadNotifications.EXTRA_APK_URI)?.takeIf {
                    it.isNotBlank()
                } ?: return
            val parsedUri = runCatching { Uri.parse(apkUriString) }.getOrNull()
            if (!isTrustedAppUpdateUri(this, parsedUri)) return
            val version =
                intent.getStringExtra(DownloadNotifications.EXTRA_UPDATE_VERSION).orEmpty()
            pendingInstallUpdate =
                CompletedAppUpdate(
                    version = version,
                    fileName = "",
                    apkUriString = apkUriString,
                )
            return
        }
        if (
            route != DownloadNotifications.ROUTE_MANAGER &&
                route != DownloadNotifications.ROUTE_VIDEOS
        )
            return
        pendingDownloadRoute = route
        requestedDownloadResourceId =
            if (route == DownloadNotifications.ROUTE_VIDEOS) {
                intent.getStringExtra(DownloadNotifications.EXTRA_RESOURCE_ID)?.takeIf {
                    it.isNotBlank()
                }
            } else null
    }

    private fun readRouteIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val url = intent.data?.toString() ?: return
        val route = parseIwaraRoute(url)
        if (route != null) {
            navigateToInternalRoute(route)
        } else {
            openUrl(url)
            intent.data = null
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pending_download_route", pendingDownloadRoute)
        outState.putString("download_focus_resource", requestedDownloadResourceId)
        outState.putString("pending_install_apk_uri", pendingInstallUpdate?.apkUriString)
        outState.putString("pending_install_version", pendingInstallUpdate?.version)
        outState.putString("pending_route", pendingRoute?.route)
        outState.putString("pending_external_link_url", pendingExternalLinkUrl)
        super.onSaveInstanceState(outState)
    }

    @Composable
    private fun ContextProvider(content: @Composable () -> Unit) {
        MessageProvider {
            DialogProvider {
                content()
                UnfinishedDownloadsDialog()
                AppUpdateInstallHost(
                    externalRequest = pendingInstallUpdate,
                    onExternalRequestConsumed = {
                        pendingInstallUpdate = null
                        intent?.removeExtra(DownloadNotifications.EXTRA_ROUTE)
                        intent?.removeExtra(DownloadNotifications.EXTRA_APK_URI)
                        intent?.removeExtra(DownloadNotifications.EXTRA_UPDATE_VERSION)
                    },
                )
                pendingExternalLinkUrl?.let { targetUrl ->
                    val siteKey = remember(targetUrl) { resolveTrustedSiteKey(targetUrl) }
                    ExternalLinkConfirmDialog(
                        url = targetUrl,
                        siteKey = siteKey,
                        onDismiss = { pendingExternalLinkUrl = null },
                        onConfirm = { trustSite ->
                            if (trustSite) {
                                trustedExternalLinkStore.trust(requireNotNull(siteKey))
                            }
                            pendingExternalLinkUrl = null
                            openExternalWebUrlDirectly(Uri.parse(targetUrl))
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun Routes() {
        val navController = rememberNavController()
        CompositionLocalProvider(LocalRouterProvider provides navController) {
            PageNavHost(navController, startRoute = "index", Modifier.fillMaxSize()) {
                page("index") { IndexPage() }

                page("login") { LoginPage() }

                page(route = VIDEO_ROUTE, arguments = videoRouteArguments) { VideoPage() }

                page("image/{id}") { ImagePage() }

                page("user/{id}") { UserPage() }

                page(
                    route = "user/{username}/playlists",
                    arguments = listOf(navArgument("username") { type = NavType.StringType }),
                ) {
                    PlaylistsPage()
                }

                page(
                    route = "user/{userId}/follow?tab={tab}",
                    arguments =
                        listOf(
                            navArgument("userId") { type = NavType.StringType },
                            navArgument("tab") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                ) {
                    FollowPage()
                }

                page(
                    route = "playlists/{userId}",
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) {
                    PlaylistsPage()
                }

                page(
                    route = "playlist/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) {
                    PlaylistDetailPage()
                }

                page("favorites") { FavoritesPage() }

                page("setting") { SettingPage() }

                page(
                    route = "setting/{category}",
                    arguments = listOf(navArgument("category") { type = NavType.StringType }),
                ) { entry ->
                    SettingDetailPage(
                        category =
                            SettingCategory.fromRouteSegment(
                                entry.arguments?.getString("category")
                            )
                    )
                }

                page("user_blocklist") { me.rerere.awara.ui.page.user.UserBlocklistPage() }

                page(
                    route = "search?tag={tag}",
                    arguments =
                        listOf(
                            navArgument("tag") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        ),
                ) {
                    SearchPage()
                }

                page("history") { HistoryPage() }

                page("download/manager") { DownloadManagerPage() }
                page("download/import") { LocalVideoImportPage() }
                page("download/videos") { entry ->
                    val currentEntry by navController.currentBackStackEntryAsState()
                    DownloadPage(
                        // 返回栈或退场动画中的旧页面不能消费前台页面的新通知。
                        focusResourceId =
                            requestedDownloadResourceId.takeIf { currentEntry?.id == entry.id },
                        onFocusHandled = { requestedDownloadResourceId = null },
                    )
                }

                page(
                    "friends/{userId}?self={self}",
                    arguments =
                        listOf(
                            navArgument("userId") { type = NavType.StringType },
                            navArgument("self") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                        ),
                ) {
                    FriendsPage()
                }

                // 会话列表明确绑定当前登录用户，不保留无参数的旧占位路由。
                page(
                    "conversations/{userId}",
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) {
                    ConversationsPage()
                }

                page(
                    "conversation/{id}/messages",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) {
                    MessagePage()
                }

                if (BuildConfig.LAB_ENABLED) {
                    page("lab") { LabPage() }

                    page("lab/components") {
                        val style by
                            rememberIntPreference(
                                key = SettingKeys.UI_STYLE,
                                default = AwaraStyle.Material3.value,
                            )
                        ComponentGalleryPage(
                            style = AwaraStyle.fromValue(style),
                            onBack = { navController.popBackStack() },
                        )
                    }

                    page("lab/list") {
                        ListLabPage(onBack = { navController.popBackStack() })
                    }

                    page("lab/gestures") {
                        GestureLabPage(onLeave = { navController.popBackStack() })
                    }

                    page("lab/video") {
                        VideoLabPage(
                            onOpen = { navController.navigate("lab/video/${it.name}") },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    page(
                        "lab/video/{scene}",
                        arguments = listOf(navArgument("scene") { type = NavType.StringType }),
                    ) { entry ->
                        val scene = VideoLabScene.valueOf(entry.arguments?.getString("scene").orEmpty())
                        val context = LocalContext.current.applicationContext
                        val browseMode = koinInject<BrowseModeStore>()
                        val userBlocker = koinInject<UserBlocker>()
                        VideoPage(
                            viewModel { videoLabViewModel(context, scene, browseMode, userBlocker) }
                        )
                    }

                    page("lab/player") {
                        PlayerLabPage(onLeave = { navController.popBackStack() })
                    }

                    page("lab/images") {
                        ImageLabPage(
                            onOpenDetail = { navController.navigate("lab/image/${it.name}") },
                            onLeave = { navController.popBackStack() },
                        )
                    }

                    page(
                        "lab/image/{scene}",
                        arguments = listOf(navArgument("scene") { type = NavType.StringType }),
                    ) { entry ->
                        ImageDetailLab(
                            ImageLabScene.valueOf(entry.arguments?.getString("scene").orEmpty())
                        )
                    }

                    page("lab/library_feeds") {
                        LibraryFeedsLabPage(
                            onOpen = { navController.navigate("lab/library_feed/${it.name}") },
                            onBack = { navController.popBackStack() },
                        )
                    }

                    page(
                        "lab/library_feed/{scene}",
                        arguments = listOf(navArgument("scene") { type = NavType.StringType }),
                    ) { entry ->
                        LibraryFeedLabDetail(
                            LibraryFeedLabScene.valueOf(
                                entry.arguments?.getString("scene").orEmpty()
                            )
                        )
                    }

                    page(
                        "lab/style/{depth}",
                        arguments = listOf(navArgument("depth") { type = NavType.IntType }),
                    ) { entry ->
                        val depth = entry.arguments?.getInt("depth") ?: 1
                        val style =
                            rememberIntPreference(
                                key = SettingKeys.UI_STYLE,
                                default = AwaraStyle.Material3.value,
                            )
                        StyleLabPage(
                            style = AwaraStyle.fromValue(style.value),
                            onStyleChange = { style.value = it.value },
                            depth = depth,
                            onPush = { navController.navigate("lab/style/${depth + 1}") },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                page(
                    "notifications/{userId}",
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) {
                    NotificationsPage()
                }
            }
            LaunchedEffect(pendingDownloadRoute) {
                val route = pendingDownloadRoute ?: return@LaunchedEffect
                if (navController.currentDestination?.route != route) {
                    navController.navigate(route) { launchSingleTop = true }
                }
                pendingDownloadRoute = null
                intent?.removeExtra(DownloadNotifications.EXTRA_ROUTE)
                intent?.removeExtra(DownloadNotifications.EXTRA_RESOURCE_ID)
            }
            LaunchedEffect(pendingRoute) {
                val request = pendingRoute ?: return@LaunchedEffect
                val currentRoute = resolveBackStackEntryRoute(navController.currentBackStackEntry)
                if (currentRoute != request.route) {
                    // 不使用 launchSingleTop，避免同模板不同参数（如 video/A -> video/B）被命中而无反应
                    navController.navigate(request.route)
                }
                pendingRoute = null
                intent?.data = null
            }
        }
    }
}
