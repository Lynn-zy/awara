package me.rerere.awara.ui.page.index

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.SavedStateHandle
import java.time.Duration
import java.time.Instant
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.dto.NotificationCounts
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.data.lastseen.LastSeenStore
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.AppUpdateCheckResult
import me.rerere.awara.data.source.AppUpdatePreferences
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.UpdateAPI
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.page.SitePageTestBase
import me.rerere.awara.ui.page.index.layout.IndexPageShell
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.style.saveCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.module.Module
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PAGE_SIZE = 24
private const val SERVER_PAGES = 9

/**
 * 订阅页的两个列表、「上次看到这里」和换账号。屏幕 800 × 1720 px。
 *
 * 顶栏收放、翻页、瀑布、下拉和中途打断是和发现页共用的，在 [IndexDiscoverPageTest] 里。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class IndexSubscriptionPageTest : SitePageTestBase() {
    /** 每次请求订阅的种类和页码，例如 `video 1` */
    private val requests = mutableListOf<String>()
    private var following = 3

    /** 关注的人一共发了几页作品 */
    private var pages = SERVER_PAGES

    /** 打开页面以后又发了几部，排在 0 号前面，编号是 -1、-2…… */
    private var posted = 0
    private val savedLastSeen = mutableMapOf<String, String>()
    private val lastSeen =
        LastSeenStore(
            readText = { savedLastSeen[it].orEmpty() },
            writeText = { key, text -> savedLastSeen[key] = text },
            now = { Instant.parse("2020-05-01T12:00:00Z") },
        )

    override fun modules(): List<Module> = listOf(module { single { lastSeen } })

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "getVideoList" -> works(arguments, "视频", ::video)
            "getImageList" -> works(arguments, "图片", ::image)
            "getUserFollowing" -> Pager<User>(following, 1, 0, emptyList())
            "getUserFollowers",
            "getUserFriends" -> Pager<User>(0, 1, 0, emptyList())
            "getNotificationCount" -> NotificationCounts()
            else -> error("没有准备 $method")
        }

    private fun <T : Media> works(
        arguments: Array<Any?>,
        kind: String,
        work: (title: String, publishedAt: Instant) -> T,
    ): Pager<T> {
        val query = arguments[0] as Map<*, *>
        val page = query["page"].toString().toInt()
        val isSubscribed = query["subscribed"] == "true"
        if (isSubscribed) requests += "$kind ${page + 1}"
        val prefix = if (isSubscribed) "订阅" else "全站"
        val shown =
            if (page < pages) List(PAGE_SIZE) { page * PAGE_SIZE + it - posted } else emptyList()
        val count = minOf(page + 2, pages) * PAGE_SIZE
        val works = shown.map { work("$prefix$kind $it", Instant.EPOCH - Duration.ofHours(it.toLong())) }
        return Pager(count, PAGE_SIZE, page, works)
    }

    private fun video(title: String, publishedAt: Instant) =
        Video(
            id = title,
            title = title,
            liked = false,
            numComments = 0,
            numLikes = 0,
            numViews = 0,
            body = null,
            createdAt = publishedAt,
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

    private fun image(title: String, publishedAt: Instant): Image {
        val file = File(title, "image/png", "$title.png", path = "", type = "image")
        return Image(
            id = title,
            title = title,
            liked = false,
            numComments = 0,
            numLikes = 0,
            numViews = 0,
            body = null,
            createdAt = publishedAt,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = user("author"),
            tags = emptyList(),
            numImages = 1,
            rating = "general",
            files = listOf(file),
            thumbnail = file,
        )
    }

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        IndexVM(
            savedState,
            UserRepo(api),
            mediaRepo,
            object : UpdateAPI {
                override suspend fun checkLatestUpdate(
                    currentVersion: String,
                    supportedAbis: List<String>,
                ) = AppUpdateCheckResult.UpToDate
            },
            AppUpdatePreferences({ false }, { "" }, {}),
            browseMode,
            blocklist,
        )

    private fun onIndex(
        vm: IndexVM = viewModel(),
        saved: Map<String, List<Any?>>? = null,
        block: (ComposeTestScreen, SaveableStateRegistry) -> Unit,
    ) {
        val registry = SaveableStateRegistry(saved) { true }
        runCompose(
            content = {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    Themed { IndexPageShell(vm, useNavigationRail = false) }
                }
            }
        ) { screen ->
            block(screen, registry)
        }
    }

    /** 登录后打开订阅页 */
    private fun onSubscriptions(block: (ComposeTestScreen) -> Unit) {
        logIn()
        onIndex { screen, _ ->
            screen.open("订阅")
            block(screen)
        }
    }

    private fun ComposeTestScreen.open(text: String) {
        clickText(text)
        settle()
    }

    private fun ComposeTestScreen.nextPage() {
        clickContentDescription("下一页")
        settle()
    }

    private fun ComposeTestScreen.shows(work: String) = findText(work) != null

    private fun ComposeTestScreen.topOf(work: String): Float? =
        findUnmergedText(work)?.positionInRoot?.y

    /** 往下滚一屏多，返回滚到了哪里：屏幕上一部作品和它的位置 */
    private fun ComposeTestScreen.scrollAway(kind: String): Pair<String, Float> {
        dragVertically(1300f, 200f)
        settle()
        val work =
            (0 until PAGE_SIZE * SERVER_PAGES)
                .map { "订阅$kind $it" }
                .first { topOf(it)?.let { top -> top > 400f } == true }
        return work to topOf(work)!!
    }

    private fun ComposeTestScreen.assertAt(message: String, place: Pair<String, Float>) {
        val (work, top) = place
        assertEquals("$message：$work", top, requireNotNull(topOf(work)) { "$message，没有 $work" }, 1f)
    }

    @Test
    fun videosAndImagesKeepTheirOwnPlaceAndPage() = onSubscriptions { screen ->
        assertTrue(screen.shows("订阅视频 0"))
        screen.nextPage()
        val videoPlace = screen.scrollAway("视频")
        screen.open("图片")
        assertTrue("图片还在第 1 页开头", screen.shows("订阅图片 0"))
        val imagePlace = screen.scrollAway("图片")

        screen.open("视频")
        screen.assertAt("视频在原处", videoPlace)
        screen.open("图片")
        screen.assertAt("图片在原处", imagePlace)
        screen.open("发现")
        assertTrue("和发现页分开记", screen.shows("全站视频 0"))
        screen.open("订阅")
        screen.assertAt("切到别的一级页再回来", imagePlace)
        router.navigate("login")
        screen.settle()
        router.popBackStack()
        screen.settle()
        screen.assertAt("打开别的页面再返回", imagePlace)
        assertEquals("每一页只加载一次", listOf("视频 1", "图片 1", "视频 2"), requests)
    }

    @Test
    fun swipingSwitchesListsAndVibratesOnce() = onSubscriptions { screen ->
        haptics.vibrations.clear()
        screen.press(700f, 900f).apply { moveTo(100f, 900f) }.lift()
        screen.settle()
        assertTrue(screen.shows("订阅图片 0"))
        assertFalse(screen.shows("订阅视频 0"))
        assertEquals(listOf(HapticFeedbackType.SegmentTick), haptics.vibrations)
    }

    /** 工具行只有「瀑布 | 分页」，往下滚收起，再点一次「订阅」回顶时露出来 */
    @Test
    fun theToolRowOnlyHasTheBrowseModeAndFollowsTheList() = onSubscriptions { screen ->
        assertNotNull(screen.findText("瀑布"))
        assertNull("没有排序", screen.findContentDescription("排序：日期"))
        assertNull("没有筛选", screen.findText("筛选"))
        screen.scrollAway("视频")
        assertNull("跟着收起", screen.findText("瀑布"))
        screen.open("订阅")
        assertTrue(screen.shows("订阅视频 0"))
        assertNotNull(screen.findText("瀑布"))
    }

    /** 应用在图片第 2 页被回收。回来时先要恢复登录，之后还在原来那一页、那个位置 */
    @Test
    fun aPageComesBackAfterTheSystemKillsTheApp() {
        logIn()
        val handle = SavedStateHandle()
        lateinit var place: Pair<String, Float>
        lateinit var saved: Map<String, List<Any?>>
        onIndex(viewModel(handle)) { screen, registry ->
            screen.open("订阅")
            screen.open("图片")
            screen.nextPage()
            place = screen.scrollAway("图片")
            saved = registry.saveCopy()
        }
        requests.clear()
        startRecovering()
        onIndex(viewModel(handle.restored()), saved) { screen, _ ->
            assertTrue("不知道是谁之前不加载", requests.isEmpty())
            logIn()
            screen.settle()
            screen.assertAt("回到图片第 2 页", place)
            assertEquals(listOf("视频 1", "图片 2"), requests)
        }
    }

    /** 在订阅里滚下去以后去了「发现」，在那里被回收。回来打开订阅，还在原来的位置 */
    @Test
    fun aPageComesBackEvenIfTheAppWasKilledOnAnotherTab() {
        logIn()
        val handle = SavedStateHandle()
        lateinit var place: Pair<String, Float>
        lateinit var saved: Map<String, List<Any?>>
        onIndex(viewModel(handle)) { screen, registry ->
            screen.open("订阅")
            screen.nextPage()
            place = screen.scrollAway("视频")
            screen.open("发现")
            saved = registry.saveCopy()
        }
        onIndex(viewModel(handle.restored()), saved) { screen, _ ->
            screen.open("订阅")
            screen.assertAt("回到视频第 2 页", place)
        }
    }

    /** 瀑布接到第 3 页时被回收，前 3 页一起加载，回得到原来的位置，再往下接第 4 页 */
    @Test
    fun aWaterfallComesBackAfterTheSystemKillsTheApp() {
        logIn()
        browseMode.select(BrowseMode.Waterfall)
        val handle = SavedStateHandle()
        lateinit var place: Pair<String, Float>
        lateinit var saved: Map<String, List<Any?>>
        onIndex(viewModel(handle)) { screen, registry ->
            screen.open("订阅")
            while ("视频 3" !in requests) place = screen.scrollAway("视频")
            place = screen.scrollAway("视频")
            saved = registry.saveCopy()
        }
        val loaded = requests.filter { it.startsWith("视频") }
        requests.clear()
        onIndex(viewModel(handle.restored()), saved) { screen, _ ->
            screen.assertAt("回到原来的位置", place)
            assertEquals(loaded, requests.filter { it.startsWith("视频") })
            requests.clear()
            repeat(6) { screen.scrollAway("视频") }
            assertEquals("接着往下加载", "视频 ${loaded.size + 1}", requests.first())
        }
    }

    /** 系统回收之前会保存的只有放进去的值，应用重新打开时是一个新的对象 */
    private fun SavedStateHandle.restored() = SavedStateHandle(keys().associateWith { get<Any>(it) })

    @Test
    fun anotherAccountStartsWithVideosOnTheFirstPage() {
        logIn("a")
        val handle = SavedStateHandle()
        onIndex(viewModel(handle)) { screen, _ ->
            screen.open("订阅")
            screen.nextPage()
            screen.open("图片")
            screen.nextPage()
            requests.clear()
            logIn("b")
            screen.settle()
            assertTrue("从视频第 1 页看起", screen.shows("订阅视频 0"))
            assertEquals(listOf("视频 1", "图片 1"), requests)
        }
    }

    @Test
    fun whereTheUserLeftOffIsKeptForEachAccountAndList() {
        val divider = "上次看到这里 · 2020-05-01"
        lastSeen.markSeen(LastSeenList.subscribedVideos("a"), Instant.EPOCH)
        lastSeen.startVisit()
        logIn("a")
        onIndex { screen, _ ->
            screen.open("订阅")
            assertTrue("a 的视频看过", screen.shows(divider))
            screen.open("图片")
            assertFalse("图片单独记，还没看过", screen.shows(divider))
            logIn("b")
            screen.settle()
            assertTrue(screen.shows("订阅视频 0"))
            assertFalse("b 没看过", screen.shows(divider))

            // 下一次打开应用，两个人都看过视频了，图片只有 a 看过
            lastSeen.startVisit()
            screen.settle()
            assertTrue("b 刚才看过视频", screen.shows(divider))
            screen.open("图片")
            assertFalse("b 没看过图片", screen.shows(divider))
        }
    }

    @Test
    fun newWorksAreAboveWhereTheUserLeftOff() = onSubscriptions { screen ->
        val divider = "上次看到这里 · 2020-05-01"
        assertFalse("第一次看", screen.shows(divider))
        screen.nextPage()
        posted = 2
        screen.clickContentDescription("上一页")
        screen.settle()
        val top = screen.topOf(divider)
        assertNotNull("翻回来时多了两部", top)
        assertTrue("新来的在上面", screen.topOf("订阅视频 -1")!! < top!!)
        assertTrue("看过的在下面", screen.topOf("订阅视频 0")!! > top)
    }

    @Test
    fun anEmptyListSaysWhetherAnyoneIsFollowed() {
        pages = 0
        following = 0
        onSubscriptions { assertNotNull(it.findText("还没有关注任何人\n关注后，他们的新作品会出现在这里")) }
        following = 2
        onSubscriptions { assertNotNull(it.findText("还没有作品")) }
    }

    @Test
    fun blockedAuthorsDoNotShow() {
        blocklist.block(user("author"))
        onSubscriptions { screen ->
            assertFalse(screen.shows("订阅视频 0"))
            assertNotNull(screen.findText("本页没有可显示的作品"))
        }
    }
}
