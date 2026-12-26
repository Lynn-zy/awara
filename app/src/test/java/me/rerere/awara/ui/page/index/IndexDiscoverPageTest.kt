package me.rerere.awara.ui.page.index

import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import coil.Coil
import coil.ImageLoader
import coil.request.ErrorResult
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.data.lastseen.LastSeenStore
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.AppUpdateCheckResult
import me.rerere.awara.data.source.AppUpdatePreferences
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.UpdateAPI
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.LocalDialogProvider
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.PAGINATION_SPINNER_TEST_TAG
import me.rerere.awara.ui.component.common.DialogHolder
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.OnlineMediaPagedGrid
import me.rerere.awara.ui.component.iwara.WorkSortAndFilterControls
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.page.index.pager.IndexDiscoverPage
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.RecordingHaptics
import me.rerere.awara.ui.style.runCompose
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PAGE_SIZE = 24
private const val FRAME_MILLIS = 1000f / 60

/** 发现页的顶栏收放、翻页、瀑布、下拉刷新和中途打断。屏幕 800 × 1720 px（400 × 860 dp）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class IndexDiscoverPageTest {
    /** 一次还没返回的列表请求 */
    private class Request(
        val kind: String,
        val query: Map<String, String>,
        private val answer: Continuation<Any>,
        private val content: Pager<*>,
    ) {
        val page = query.getValue("page").toInt() + 1

        fun returns() = answer.resume(content)

        fun fails() = answer.resumeWithException(IOException("断网"))
    }

    private var style = AwaraStyle.Material3
    private var holdsRequests = false
    private val requests = mutableListOf<Request>()
    private val messages = MessageHolder()
    private lateinit var blocklist: UserBlocklist
    private lateinit var browseMode: BrowseModeStore
    private lateinit var vm: IndexVM
    private lateinit var tabs: IndexTabsState

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        blocklist = UserBlocklist(readText = { "" }, writeText = {})
        browseMode = BrowseModeStore(readValue = { BrowseMode.Paged.value }, writeValue = {})
        startKoin {
            modules(
                module {
                    single { blocklist }
                    single { lastSeenStore() }
                }
            )
        }
        // 封面地址指向真实网站，测试里不发请求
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
        Coil.reset()
        stopKoin()
    }

    private val savedLastSeen = mutableMapOf<String, String>()

    private fun lastSeenStore() =
        LastSeenStore(
            readText = { savedLastSeen[it].orEmpty() },
            writeText = { key, text -> savedLastSeen[key] = text },
            now = { Instant.parse("2020-05-01T12:00:00Z") },
        )

    // ---- 服务端：每一页都估算「后面还有一页」，一共 9 页 ----

    private fun contentOf(kind: String, query: Map<String, String>): Pager<*> {
        val page = query.getValue("page").toInt()
        val sort = query["sort"].orEmpty()
        val prefix = if (sort == "date") "" else "$sort "
        val ids = page * PAGE_SIZE until (page + 1) * PAGE_SIZE
        val results =
            when {
                page >= SERVER_PAGES -> emptyList()
                kind == "getVideoList" -> ids.map { video("${prefix}视频 $it") }
                else -> ids.map { image("${prefix}图片 $it") }
            }
        val count = minOf(page + 2, SERVER_PAGES) * PAGE_SIZE
        return Pager(count, PAGE_SIZE, page, results)
    }

    private fun api(): IwaraAPI =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                _,
                method,
                arguments ->
                @Suppress("UNCHECKED_CAST") val query = arguments[0] as Map<String, String>
                @Suppress("UNCHECKED_CAST") val answer = arguments.last() as Continuation<Any>
                val content = contentOf(method.name, query)
                requests += Request(method.name, query, answer, content)
                if (holdsRequests) COROUTINE_SUSPENDED else content
            } as IwaraAPI


    private val haptics = RecordingHaptics()
    private val vibrations
        get() = haptics.vibrations

    private fun viewModel(): IndexVM {
        val api = api()
        val updates =
            object : UpdateAPI {
                override suspend fun checkLatestUpdate(
                    currentVersion: String,
                    supportedAbis: List<String>,
                ) = AppUpdateCheckResult.UpToDate
            }
        return IndexVM(
            UserRepo(api),
            MediaRepo(OkHttpClient(), api),
            updates,
            AppUpdatePreferences({ false }, { "" }, {}),
            browseMode,
            blocklist,
        )
    }

    @Composable
    private fun Discover() = Themed {
        tabs = rememberIndexTabsState()
        val scope = rememberCoroutineScope()
        val spring = Awara.motion.page
        IndexDiscoverPage(
            vm = vm,
            tabs = tabs,
            onReturnToTop = {
                scope.launch { tabs.returnToTop(spring, vm.state.subscriptionType) }
            },
            actions = {},
        )
    }

    @OptIn(KoinInternalApi::class)
    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope,
            LocalRouterProvider provides rememberNavController(),
            LocalMessageProvider provides messages,
            LocalDialogProvider provides DialogHolder(),
            LocalDarkMode provides false,
            LocalHapticFeedback provides haptics,
        ) {
            MaterialTheme {
                AwaraStyleProvider(style, darkTheme = false, reducedMotion = false) { content() }
            }
        }
    }

    private fun onDiscover(block: (ComposeTestScreen) -> Unit) {
        requests.clear()
        vm = viewModel()
        runCompose(content = { Discover() }, block)
    }

    private fun inBothStyles(block: (ComposeTestScreen) -> Unit) {
        for (each in AwaraStyle.entries) {
            style = each
            browseMode.select(BrowseMode.Paged)
            holdsRequests = false
            onDiscover(block)
        }
    }

    private val header
        get() = tabs.discoverHeader

    private fun ComposeTestScreen.topOf(work: String): Float? =
        findUnmergedText(work)?.positionInRoot?.y

    private fun ComposeTestScreen.shows(work: String) = findText(work) != null

    /** 页码条上正显示的页 */
    private fun ComposeTestScreen.shownPage(): Int? =
        accessibilityFocusNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            .firstNotNullOfOrNull { Regex("第 (\\d+) 页").find(it) }
            ?.let { it.groupValues[1].toInt() }

    // ---- 顶栏两段收起 ----

    @Test
    fun theHeaderCollapsesWithTheFingerAndTheListNeverJumps() = inBothStyles { screen ->
        val density = screen.density()
        val finger = screen.press(400f, 1300f)
        // 先越过系统判定成滚动的那一小段
        finger.moveTo(400f, 1260f, steps = 4)
        var list = requireNotNull(screen.topOf("视频 2"))
        var y = 1260f
        repeat(12) {
            val collapsedBefore = header.toolRowCollapse
            y -= 6f
            finger.moveTo(400f, y, steps = 1)
            val now = requireNotNull(screen.topOf("视频 2"))
            assertEquals("$style 列表 1:1 跟手，不受顶栏变矮影响", 6f, list - now, 1f)
            list = now
            if (collapsedBefore > 0f && header.toolRowCollapse < 1f) {
                assertEquals(
                    "$style 工具行按滚过的距离收",
                    6f / (48 * density),
                    header.toolRowCollapse - collapsedBefore,
                    0.001f,
                )
            }
        }
        finger.moveTo(400f, y - 200f)
        assertEquals("$style 工具行收完", 1f, header.toolRowCollapse, 0f)
        assertEquals("$style 标题收小", 1f, header.titleShrink, 0f)
        assertNull("$style 收起后点不到", screen.findContentDescription("排序：日期"))
        finger.lift()
    }

    @Test
    fun aLittleScrollBackBringsTheToolRowBackOnThePrototypeCurve() = inBothStyles { screen ->
        val finger = screen.press(400f, 1300f)
        finger.moveTo(400f, 400f)
        assertEquals(1f, header.toolRowCollapse, 0f)
        finger.moveTo(400f, 408f, steps = 1)
        assertEquals("$style 往回 4dp 还不叫回来", 1f, header.toolRowCollapse, 0f)
        finger.moveTo(400f, 416f, steps = 1)
        val curve = recordFrames(screen, 30) { header.toolRowCollapse }
        assertSameCurve(
            prototype = if (style == AwaraStyle.Material3) M3_LAYOUT else APPLE_LAYOUT,
            actual = curve,
        )
        assertEquals("$style 标题往回滚时保持紧凑", 1f, header.titleShrink, 0f)
        finger.lift()
    }

    /** 手指停在屏幕上看封面时，工具行不能自己动；松手以后才走完剩下的半截。 */
    @Test
    fun aHalfCollapsedToolRowWaitsForTheFingerThenFinishesByDistance() = inBothStyles { screen ->
        screen.dragVertically(1300f, 400f)
        for ((stopAt, range, end) in
            listOf(Triple(380f, 0.2f..0.49f, 0f), Triple(355f, 0.51f..0.75f, 1f))) {
            val finger = screen.press(400f, 400f)
            finger.moveTo(400f, 440f, steps = 5)
            finger.moveTo(400f, 420f, steps = 5)
            finger.hold(600)
            val halfwayBack = header.toolRowCollapse
            finger.hold(600)
            assertEquals("$style 按着不放", halfwayBack, header.toolRowCollapse, 0.001f)
            finger.moveTo(400f, 460f, steps = 5)
            finger.hold(600)
            assertEquals("$style 先叫回来", 0f, header.toolRowCollapse, 0f)
            finger.moveTo(400f, stopAt + 40f, steps = 5)
            val halfway = header.toolRowCollapse
            assertTrue("$style 停在半截 $halfway", halfway in range)
            finger.hold(1_000)
            assertEquals("$style 按着不放", halfway, header.toolRowCollapse, 0f)
            finger.lift()
            screen.settle()
            assertEquals("$style 收了 $halfway 松手", end, header.toolRowCollapse, 0.01f)
        }
    }

    /** 甩出去的惯性停在半截时也要走完。 */
    @Test
    fun aFlingThatEndsHalfwayStillFinishesTheToolRow() = inBothStyles { screen ->
        for (distance in 60..180 step 40) {
            header.show()
            screen.settle()
            val finger = screen.press(400f, 1000f)
            finger.moveTo(400f, 1000f - distance, steps = 4)
            finger.lift()
            screen.settle()
            val end = header.toolRowCollapse
            assertTrue("$style 甩 $distance 后停在 $end", end == 0f || end == 1f)
        }
    }

    /** 往上滚了一大段，手指重新按下去时难免带着列表往回走一点，工具行不能跟着收走。录屏里是 3dp */
    @Test
    fun pressingAgainAfterScrollingBackKeepsTheToolRow() = inBothStyles { screen ->
        val density = screen.density()
        for (draggedBack in listOf(3f, 16f)) {
            screen.dragVertically(1500f, 100f)
            assertEquals("$style 先收起", 1f, header.toolRowCollapse, 0.01f)
            val scrollingBack = screen.press(400f, 600f)
            scrollingBack.moveTo(400f, 1000f)
            scrollingBack.hold(700)
            scrollingBack.lift()
            screen.settle()
            assertEquals("$style 往上滚叫回来", 0f, header.toolRowCollapse, 0f)

            val distance = requireNotNull(tabs.videos.distanceFromStart)
            assertTrue("$style 离顶部还远：$distance", distance > 100 * density)
            // 离开头的距离是估算的，会跳几个像素，量卡片在屏幕上的位置才准
            val card = (0..60).map { "视频 $it" }.first { (screen.topOf(it) ?: 0f) in 600f..1300f }
            val start = requireNotNull(screen.topOf(card))
            fun listMoved() = start - requireNotNull(screen.topOf(card))
            val finger = screen.press(400f, 1000f)
            var y = 1000f
            while (listMoved() < draggedBack * density && y > 800f) {
                y -= 2f
                finger.moveTo(400f, y, steps = 1)
            }
            assertEquals("$style 列表被带动", draggedBack * density, listMoved(), 3f)
            if (draggedBack < 6f) {
                assertEquals("$style 带动不到 6dp 时不动", 0f, header.toolRowCollapse, 0f)
            }
            finger.hold(700)
            finger.lift()
            screen.settle()
            assertEquals("$style 带动 $draggedBack dp 松手以后", 0f, header.toolRowCollapse, 0.01f)
        }
    }

    /** 每次只往下挪一点、停一下再挪，工具行不能每次都弹回来挡着 */
    @Test
    fun smallScrollsDownAddUpAcrossPauses() = inBothStyles { screen ->
        screen.dragVertically(1300f, 400f)
        val callingBack = screen.press(400f, 400f)
        callingBack.moveTo(400f, 460f, steps = 4)
        callingBack.hold(700)
        callingBack.lift()
        screen.settle()
        assertEquals("$style 先叫回来", 0f, header.toolRowCollapse, 0f)
        for ((nth, end) in listOf(0f, 1f).withIndex()) {
            val finger = screen.press(400f, 1000f)
            // 前 8dp 是触摸阈值
            finger.moveTo(400f, 1000f - 8 * screen.density() - 40f, steps = 8)
            finger.hold(700)
            finger.lift()
            screen.settle()
            assertEquals("$style 第 ${nth + 1} 次往下挪 20dp", end, header.toolRowCollapse, 0.01f)
        }
    }

    @Test
    fun aTinyReversalDoesNotStopTheToolRowComingBack() = inBothStyles { screen ->
        val finger = screen.press(400f, 1300f)
        finger.moveTo(400f, 400f)
        finger.moveTo(400f, 430f, steps = 2)
        screen.frames(3)
        assertTrue("$style 正在弹回来 ${header.toolRowCollapse}", header.toolRowCollapse in 0.2f..0.98f)
        val comingBack = header.toolRowCollapse
        finger.moveTo(400f, 426f, steps = 1)
        finger.hold(32)
        assertTrue("$style 接着往回弹", header.toolRowCollapse < comingBack - 0.05f)
        finger.hold(700)
        assertEquals("$style 往回抖了 2dp", 0f, header.toolRowCollapse, 0.01f)
        finger.lift()
    }

    @Test
    fun nearTheTopTheHeaderIsAlwaysComplete() = inBothStyles { screen ->
        screen.dragVertically(1300f, 300f)
        assertEquals(1f, header.toolRowCollapse, 0.01f)
        screen.dragVertically(300f, 1500f)
        assertTrue(screen.shows("视频 0"))
        assertHeaderComplete("$style 手指滚回顶部")
    }

    @Test
    fun switchingListsAndReturningToTheTopBringTheHeaderBack() = inBothStyles { screen ->
        screen.dragVertically(1300f, 100f)
        screen.clickText("图片")
        screen.settle()
        assertTrue(screen.shows("图片 0"))
        assertHeaderComplete("$style 切换到图片")

        screen.dragVertically(1300f, 100f)
        assertEquals(1f, header.toolRowCollapse, 0.01f)
        screen.clickContentDescription("回到顶部")
        screen.settle()
        assertTrue(screen.shows("图片 0"))
        assertHeaderComplete("$style 点回顶")

        screen.clickText("视频")
        screen.settle()
        assertFalse("$style 视频还在原来滚到的地方", screen.shows("视频 0"))
        assertHeaderComplete("$style 切回滚过的列表")
    }

    @Test
    fun returningToTheTopFollowsThePrototypeCurve() = inBothStyles { screen ->
        // 滚出去不到两屏，和量原型时差不多
        screen.dragVertically(1500f, 100f)
        val distance = requireNotNull(tabs.videos.distanceFromStart)
        screen.clickContentDescription("回到顶部")
        val curve = recordFrames(screen, 34) { (tabs.videos.distanceFromStart ?: 0f) / distance }
        assertSameCurve(
            prototype = if (style == AwaraStyle.Material3) M3_RETURN else APPLE_RETURN,
            actual = curve,
        )
        for (i in 1..curve.lastIndex) {
            assertTrue("$style 第 $i 帧往回走，$curve", curve[i] <= curve[i - 1] + 0.001f)
        }
        assertEquals(0f, curve.last(), 0f)
    }

    // ---- 两个列表各记各的 ----

    @Test
    fun videosAndImagesKeepTheirOwnPlacePageAndConditions() = onDiscover { screen ->
        screen.clickContentDescription("下一页")
        screen.settle()
        screen.dragVertically(1300f, 200f)
        val place = screen.topOf("视频 30")
        assertNotNull(place)

        screen.clickText("图片")
        screen.settle()
        assertEquals("图片还在第 1 页", 1, screen.shownPage())
        vm.updateImageSort("likes")
        screen.settle()
        assertTrue(screen.shows("likes 图片 0"))
        assertNotNull("图片按喜欢排", screen.findContentDescription("排序：喜欢"))

        screen.clickText("视频")
        screen.settle()
        assertEquals("视频还在第 2 页", 2, screen.shownPage())
        assertEquals("视频停在原来的位置", place, screen.topOf("视频 30"))
        assertNotNull("视频仍按日期排", screen.findContentDescription("排序：日期"))
    }

    @Test
    fun swipingTheContentSwitchesLists() = onDiscover { screen ->
        val finger = screen.press(700f, 900f)
        finger.moveTo(100f, 900f)
        finger.lift()
        screen.settle()
        assertTrue(screen.shows("图片 0"))
        assertFalse(screen.shows("视频 0"))
    }

    // ---- 分页 ----

    /** 服务端只告诉「后面还有一页」，连点时也要能一直往后数 */
    @Test
    fun rapidTurnsAddUpAndOnlyTheLastPageShows() = onDiscover { screen ->
        holdsRequests = true
        requests.clear()
        for (expected in 2..4) {
            screen.clickContentDescription("下一页")
            screen.frames(2)
            assertEquals("点一下马上显示目标页", expected, screen.shownPage())
            assertTrue("旧的一页先留着", screen.shows("视频 0"))
        }
        screen.clickContentDescription("上一页")
        screen.frames(2)
        assertEquals("往回点也接着数", 3, screen.shownPage())
        requests.asReversed().forEach { it.returns() }
        screen.settle()
        assertEquals(3, screen.shownPage())
        assertTrue("只显示最后一次的结果", screen.shows("视频 48"))
        assertFalse(screen.shows("视频 72"))
    }

    @Test
    fun turningBackToTheShownPageCancelsAProbe() = onDiscover { screen ->
        holdsRequests = true
        requests.clear()
        screen.clickContentDescription("下一页")
        screen.frames(2)
        screen.clickContentDescription("下一页")
        screen.frames(2)
        repeat(2) {
            screen.clickContentDescription("上一页")
            screen.frames(2)
        }
        assertEquals(1, screen.shownPage())
        requests.forEach { it.returns() }
        screen.settle()
        assertEquals("已经点回来了，迟到的结果不能再换页", 1, screen.shownPage())
        assertTrue(screen.shows("视频 0"))
    }

    @Test
    fun aPageThatDoesNotExistKeepsTheListAndSaysWhy() = onDiscover { screen ->
        vm.updateVideoPage(SERVER_PAGES - 1)
        screen.settle()
        holdsRequests = true
        screen.clickContentDescription("下一页")
        screen.frames(1)
        screen.clickContentDescription("下一页")
        screen.frames(1)
        assertEquals(SERVER_PAGES + 1, vm.state.videos.targetPage)
        requests.last().returns()
        screen.settle()
        assertEquals(1, messages.messages.size)
        assertEquals(SERVER_PAGES - 1, screen.shownPage())
    }

    @Test
    fun aNewPageStartsAtTheTopAndSlidesInFromItsSide() = inBothStyles { screen ->
        screen.dragVertically(1300f, 200f)
        val curves =
            listOf("下一页" to 1, "上一页" to -1).map { (button, side) ->
                holdsRequests = true
                screen.clickContentDescription(button)
                screen.frames(2)
                requests.last().returns()
                holdsRequests = false
                val first = if (side == 1) "视频 24" else "视频 0"
                val offsets = mutableListOf<Float>()
                var frames = 0
                while (offsets.size < 30 && frames++ < 40) {
                    screen.frames(1)
                    val card = screen.findUnmergedText(first) ?: continue
                    offsets += card.positionInRoot.x
                    assertTrue("$style 第 ${offsets.size} 帧就在开头", screen.shows(first))
                }
                val end = offsets.last()
                offsets.map { (it - end) / (20 * screen.density()) * side }
            }
        for (curve in curves) {
            assertTrue("$style 从 20dp 外开始，${curve.first()}", curve.first() in 0.9f..1.01f)
            assertSameCurve(
                prototype = if (style == AwaraStyle.Material3) M3_LAYOUT else APPLE_LAYOUT,
                actual = curve,
            )
        }
        assertHeaderComplete("$style 翻页后")
    }

    @Test
    fun failingToTurnLeavesTheHeaderWithinReach() = onDiscover { screen ->
        screen.dragVertically(1300f, 200f)
        assertEquals(1f, header.toolRowCollapse, 0.01f)
        holdsRequests = true
        screen.clickContentDescription("下一页")
        screen.frames(2)
        requests.last().fails()
        screen.settle()
        assertNotNull(screen.findText("断网"))
        assertHeaderComplete("加载失败时没有东西可滚")
        holdsRequests = false
        screen.clickText("重试")
        screen.settle()
        assertTrue(screen.shows("视频 24"))
    }

    /** 断网时重试还是失败，要能翻回前一页。 */
    @Test
    fun retryingAFailedPageKeepsTheWayBack() = onDiscover { screen ->
        holdsRequests = true
        screen.clickContentDescription("下一页")
        screen.frames(2)
        requests.last().fails()
        screen.settle()
        screen.clickText("重试")
        screen.frames(2)
        assertEquals("重试时还能翻页", 2, screen.shownPage())
        requests.last().fails()
        screen.settle()
        holdsRequests = false
        screen.clickContentDescription("上一页")
        screen.settle()
        assertEquals(1, screen.shownPage())
        assertTrue(screen.shows("视频 0"))
    }

    @Test
    fun theSpinnerOfOneListDoesNotFollowToTheOther() = onDiscover { screen ->
        holdsRequests = true
        screen.clickContentDescription("下一页")
        screen.frames(1)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350))
        screen.frames(20)
        assertNotNull("视频在转圈", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
        screen.clickText("图片")
        screen.frames(14)
        assertEquals(1, tabs.mediaPager.currentPage)
        assertNull("图片没有在翻页", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
        assertEquals(1, screen.shownPage())
    }

    /** 整页都被本地黑名单过滤，屏幕上只有说明文字，没有东西可滚 */
    @Test
    fun aFullyBlockedPageLeavesTheHeaderWithinReach() = onDiscover { screen ->
        screen.dragVertically(1300f, 200f)
        assertEquals(1f, header.toolRowCollapse, 0.01f)
        blocklist.block(user("author"))
        screen.settle()
        assertNotNull(screen.findText("本页没有可显示的作品"))
        assertHeaderComplete("整页被过滤")
    }

    @Test
    fun thePageBarClearsTheCutout() = onDiscover { screen ->
        screen.showDisplayCutout(right = 100)
        val right = screen.findContentDescription("下一页")!!.boundsInRoot.right
        assertTrue("右边被刘海占掉 100 像素，页码条到 $right", right <= 700)
    }

    // ---- 换条件 ----

    @Test
    fun changingConditionsStartsOverOnPageOneAndDropsOldRequests() = onDiscover { screen ->
        screen.clickContentDescription("下一页")
        screen.settle()
        holdsRequests = true
        screen.clickContentDescription("下一页")
        screen.frames(2)
        val old = requests.last()
        screen.clickContentDescription("排序：日期")
        screen.settle()
        vm.updateVideoSort("likes")
        screen.frames(2)
        old.returns()
        screen.settle()
        assertFalse("旧请求作废", screen.shows("视频 48"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350))
        screen.frames(20)
        assertNull("新内容没到，不知道一共几页", screen.shownPage())
        requests.last().returns()
        screen.frames(1)
        val left = screen.findUnmergedText("likes 视频 0")!!.boundsInRoot.left
        screen.settle()
        assertEquals("只淡入，不平移", left, screen.findUnmergedText("likes 视频 0")!!.boundsInRoot.left)
        assertEquals(1, screen.shownPage())
        assertNull("换条件不是翻页", screen.findTestTag(PAGINATION_SPINNER_TEST_TAG))
        assertEquals("0", requests.last().query["page"])
    }

    // ---- 瀑布 ----

    @Test
    fun waterfallLoadsNearTheEndAndOffersAWayBack() = onDiscover { screen ->
        screen.clickText("瀑布")
        screen.settle()
        assertEquals(BrowseMode.Waterfall, browseMode.mode.value)
        assertNull("没有页码条", screen.findContentDescription("下一页"))
        assertNull("还没滚过一屏", screen.findContentDescription("回到顶部"))
        screen.dragVertically(1300f, 900f)
        assertNull("滚一点还不出现", screen.findContentDescription("回到顶部"))
        repeat(3) { screen.dragVertically(1500f, 100f) }
        assertNotNull(screen.findContentDescription("回到顶部"))
        repeat(4) { screen.dragVertically(1500f, 100f) }
        assertTrue("滑到末尾附近自动接页", vm.state.videos.items.size >= PAGE_SIZE * 2)
        screen.clickContentDescription("回到顶部")
        screen.settle()
        assertTrue(screen.shows("视频 0"))
        assertNull(screen.findContentDescription("回到顶部"))
    }

    @Test
    fun theBrowseModeIsSharedWithSubscriptions() = onDiscover { screen ->
        vm.syncAccount(null)
        screen.clickText("瀑布")
        screen.settle()
        assertEquals(BrowseMode.Waterfall, vm.state.subscriptions.mode)
        assertEquals("换账号后也不变", BrowseMode.Waterfall, vm.state.forAccount("b").subscriptions.mode)
        vm.selectBrowseMode(BrowseMode.Paged)
        screen.settle()
        assertEquals("在别处切换，这里也跟着变", 1, screen.shownPage())
    }

    // ---- 上次看到这里 ----

    /** 上次浏览是 2020 年，两个列表都看过现有的全部作品 */
    @Test
    fun theLastSeenDividerNeedsNewestFirstAndNoYear() {
        for (list in listOf(LastSeenList.DiscoverVideos, LastSeenList.DiscoverImages)) {
            lastSeenStore().markSeen(list, Instant.EPOCH)
        }
        val divider = "上次看到这里 · 2020-05-01"
        onDiscover { screen ->
            fun assertShown(message: String, expected: Boolean, filters: List<FilterValue>) {
                vm.applyVideoFilters(filters)
                screen.settle()
                assertEquals(message, expected, screen.shows(divider))
            }
            assertTrue("按日期排序", screen.shows(divider))
            assertHeaderComplete("分隔线在最上面")
            assertShown("筛标签", true, listOf(FilterValue(FilterKeys.TAGS, "blender")))
            assertShown("筛评级", true, listOf(FilterValue(FilterKeys.RATING, "ecchi")))
            assertShown("筛年份", false, listOf(FilterValue(FilterKeys.DATE, "2024")))
            assertShown("筛月份", false, listOf(FilterValue(FilterKeys.DATE, "2024-3")))
            assertShown("清掉筛选", true, emptyList())
            vm.updateVideoSort("likes")
            screen.settle()
            assertFalse("按喜欢排序", screen.shows(divider))

            screen.clickText("图片")
            screen.settle()
            assertTrue("图片仍按日期排", screen.shows(divider))
        }
    }

    // ---- 下拉刷新 ----

    @Test
    fun pullingMovesOnlyTheListEvenFromTheToolRow() = inBothStyles { screen ->
        for (startY in listOf(150f, 900f)) {
            holdsRequests = true
            requests.clear()
            val tools = requireNotNull(screen.findContentDescription("排序：日期")).boundsInRoot
            val rest = requireNotNull(screen.topOf("视频 0"))
            val finger = screen.press(400f, startY)
            finger.moveTo(400f, startY + 700f, steps = 20)
            finger.lift()
            screen.settle()
            assertEquals("$style 从 $startY 起手要能刷新", 1, requests.size)
            val held = requireNotNull(screen.topOf("视频 0")) - rest
            // 原型：Material 3 停在 62 × 0.32，Apple 停在 52
            val expected = if (style == AwaraStyle.Material3) 62 * 0.32f else 52f
            assertEquals("$style 列表让出的距离", expected * screen.density(), held, 1.5f)
            assertEquals(
                "$style 顶栏不动",
                tools,
                requireNotNull(screen.findContentDescription("排序：日期")).boundsInRoot,
            )
            requests.last().returns()
            screen.settle()
            assertEquals("$style 刷完收回去", rest, requireNotNull(screen.topOf("视频 0")), 0.5f)
        }
    }

    /** 拉到松手就会刷新的位置震一下；推回去再拉到，又震一下。 */
    @Test
    fun pullingFarEnoughVibratesOnce() = inBothStyles { screen ->
        vibrations.clear()
        val finger = screen.press(400f, 500f)
        finger.moveTo(400f, 640f)
        assertEquals("$style 没拉够", emptyList<HapticFeedbackType>(), vibrations)
        finger.moveTo(400f, 1000f)
        finger.hold(200)
        assertEquals("$style 拉够了", listOf(HapticFeedbackType.GestureThresholdActivate), vibrations)
        finger.moveTo(400f, 560f)
        finger.moveTo(400f, 1000f)
        assertEquals("$style 推回去再拉到", 2, vibrations.size)
        finger.lift()
        screen.settle()
        assertEquals("$style 刷新和收回时不再震", 2, vibrations.size)
    }

    /** 点标签、滑过去都轻震一下；点已经选中的、滑一半退回来，什么都没变，不震。 */
    @Test
    fun switchingListsVibratesOnceAndOnlyWhenItSwitches() = inBothStyles { screen ->
        val tick = listOf(HapticFeedbackType.SegmentTick)
        fun felt(block: () -> Unit): List<HapticFeedbackType> {
            vibrations.clear()
            block()
            screen.settle()
            return vibrations.toList()
        }
        fun swipe(toX: Float) {
            val finger = screen.press(400f, 900f)
            finger.moveTo(toX, 900f)
            finger.hold(160)
            finger.lift()
        }
        fun tapTab(name: String) {
            val tab = requireNotNull(screen.findUnmergedText(name)).boundsInRoot.center
            screen.press(tab.x, tab.y).lift()
        }
        assertEquals("$style 点图片", tick, felt { tapTab("图片") })
        assertEquals("$style 再点一次图片", emptyList<HapticFeedbackType>(), felt { tapTab("图片") })
        assertEquals("$style 滑回视频", tick, felt { swipe(toX = 1000f) })
        assertEquals("$style 只滑一点", emptyList<HapticFeedbackType>(), felt { swipe(toX = 300f) })
    }

    // ---- 做到一半改主意 ----

    @Test
    fun aFlingStopsUnderTheFinger() = inBothStyles { screen ->
        val finger = screen.press(400f, 1300f)
        finger.moveTo(400f, 700f, steps = 4)
        finger.lift()
        screen.frames(3)
        val catcher = screen.press(400f, 900f)
        catcher.hold(32)
        val caught = requireNotNull(tabs.videos.distanceFromStart)
        catcher.hold(64)
        assertEquals("$style 按住就停", caught, tabs.videos.distanceFromStart!!, 0.5f)
        catcher.lift()
    }

    /** 甩一下列表，惯性还没停 */
    private fun ComposeTestScreen.flingList() {
        val finger = press(400f, 1400f)
        finger.moveTo(400f, 700f, steps = 3)
        finger.lift()
        frames(2)
    }

    /** 列表还在滑，手指横着走就换页，不能只把列表按停。 */
    @Test
    fun swipingSidewaysDuringAFlingSwitchesLists() = inBothStyles { screen ->
        screen.flingList()
        val finger = screen.press(700f, 900f)
        finger.moveTo(400f, 915f, steps = 6)
        val position = tabs.mediaPager.run { currentPage + currentPageOffsetFraction }
        assertEquals("$style 页面跟着手指走", 300f / 800f, position, 0.05f)
        finger.liftAt(340f, 918f)
        screen.settle()
        assertTrue("$style 松手换到图片", screen.shows("图片 0"))
        assertHeaderComplete("$style 惯性没停就横滑")
    }

    /** 竖着拖和按住都不归换页管。 */
    @Test
    fun draggingDownDuringAFlingStillScrollsTheList() = inBothStyles { screen ->
        screen.flingList()
        val finger = screen.press(400f, 900f)
        val caught = requireNotNull(tabs.videos.distanceFromStart)
        finger.moveTo(430f, 700f, steps = 8)
        finger.hold(96)
        assertEquals("$style 列表跟手", caught + 200f, tabs.videos.distanceFromStart!!, 40f)
        finger.lift()
        screen.settle()
        assertEquals("$style 没有换页", 0, tabs.mediaPager.currentPage)
    }

    /** 换页还没停稳就竖着滑，新的一页照样滚，换页也接着走完。 */
    @Test
    fun scrollingDownWhileThePageStillSettles() = inBothStyles { screen ->
        val sideways = screen.press(700f, 900f)
        sideways.moveTo(420f, 900f, steps = 5)
        sideways.liftAt(360f, 900f)
        screen.frames(3)
        val offset = tabs.mediaPager.run { currentPage + currentPageOffsetFraction }
        assertTrue("$style 还没停稳 $offset", offset > 0.4f && offset < 0.98f)
        val finger = screen.press(600f, 1200f)
        finger.moveTo(590f, 900f, steps = 8)
        val scrolled = requireNotNull(tabs.images.distanceFromStart)
        assertEquals("$style 图片列表跟手", 300f, scrolled, 60f)
        finger.lift()
        screen.settle()
        assertEquals("$style 停在图片", 1, tabs.mediaPager.currentPage)
        assertEquals("$style 对齐", 0f, tabs.mediaPager.currentPageOffsetFraction, 0f)
    }

    @Test
    fun switchingDuringAFlingStillBringsTheHeaderBack() = inBothStyles { screen ->
        screen.flingList()
        val tab = requireNotNull(screen.findUnmergedText("图片")).boundsInRoot.center
        screen.press(tab.x, tab.y).lift()
        repeat(2) { screen.settle() }
        assertTrue("$style 惯性没停也一点就切换", screen.shows("图片 0"))
        assertHeaderComplete("$style 惯性没停就点标签")
    }

    /** 读屏的点按没有手指按下，列表的惯性会继续走，但它已经不是当前列表 */
    @Test
    fun aListLeftBehindNoLongerMovesTheHeader() = inBothStyles { screen ->
        screen.flingList()
        screen.clickText("图片")
        repeat(2) { screen.settle() }
        assertTrue(screen.shows("图片 0"))
        assertHeaderComplete("$style 旧列表还在滚")
    }

    /** 从哪边甩出去的惯性，按住另一边都要停 */
    @Test
    fun aFlingStopsNoMatterWhichPartIsTouched() = inBothStyles { screen ->
        fun distance() = requireNotNull(tabs.videos.distanceFromStart)
        fun assertHeld(message: String, y: Float) {
            val before = distance()
            screen.frames(1)
            assertTrue("$style $message：按之前还在走", abs(distance() - before) > 5f)
            val finger = screen.press(400f, y)
            finger.hold(32)
            val caught = distance()
            finger.hold(160)
            assertEquals("$style $message", caught, distance(), 0.5f)
            finger.lift()
            screen.settle()
        }
        screen.flingList()
        assertHeld("甩列表，按住顶栏", y = 50f)

        repeat(2) { screen.dragVertically(1500f, 100f) }
        val finger = screen.press(400f, 50f)
        finger.moveTo(400f, 450f, steps = 5)
        finger.lift()
        screen.frames(2)
        assertHeld("从顶栏甩，按住列表", y = 900f)
    }

    @Test
    fun draggingTheHeaderTakesOverTheReturnToTheTop() = inBothStyles { screen ->
        screen.dragVertically(1500f, 100f)
        screen.clickContentDescription("回到顶部")
        screen.frames(5)
        val finger = screen.press(400f, 90f)
        val caught = requireNotNull(tabs.videos.distanceFromStart)
        finger.moveTo(400f, 10f, steps = 8)
        finger.hold(100)
        val dragged = requireNotNull(tabs.videos.distanceFromStart)
        assertTrue("$style 跟着手指往下滚，$caught → $dragged", dragged > caught)
        finger.lift()
    }

    /** 滚下去以后翻页失败，列表已经拆掉，从工具行往下拉仍然要能重试 */
    @Test
    fun aFailedPageCanBePulledFromTheToolRow() = inBothStyles { screen ->
        screen.dragVertically(1300f, 200f)
        holdsRequests = true
        screen.clickContentDescription("下一页")
        screen.frames(2)
        requests.last().fails()
        screen.settle()
        requests.clear()
        screen.dragVertically(150f, 850f)
        assertEquals("$style", 1, requests.size)
        requests.last().returns()
        screen.settle()
    }

    @Test
    fun scrollingAgainWhileTheToolRowReturnsContinuesFromThere() = inBothStyles { screen ->
        val finger = screen.press(400f, 1300f)
        finger.moveTo(400f, 400f)
        finger.moveTo(400f, 416f, steps = 2)
        screen.frames(4)
        val halfway = header.toolRowCollapse
        assertTrue("$style 弹到一半 $halfway", halfway in 0.1f..0.95f)
        finger.moveTo(400f, 410f, steps = 1)
        assertTrue(
            "$style 从 $halfway 接着收，实际 ${header.toolRowCollapse}",
            header.toolRowCollapse in halfway - 0.2f..halfway + 0.1f,
        )
        finger.lift()
    }

    @Test
    fun touchingTheListStopsTheReturnToTheTop() = inBothStyles { screen ->
        screen.dragVertically(1500f, 100f)
        screen.clickContentDescription("回到顶部")
        screen.frames(5)
        val finger = screen.press(400f, 900f)
        finger.hold(32)
        val caught = requireNotNull(tabs.videos.distanceFromStart)
        assertTrue("$style 还在半路 $caught", caught > 0f)
        finger.hold(200)
        assertEquals("$style 按住就停", caught, tabs.videos.distanceFromStart!!, 0.5f)
        finger.lift()
    }

    @Test
    fun switchingBackHalfwayTurnsAroundInPlace() = inBothStyles { screen ->
        fun position() = tabs.mediaPager.currentPage + tabs.mediaPager.currentPageOffsetFraction
        for (frames in listOf(2, 5, 9)) {
            screen.clickText("图片")
            screen.frames(frames)
            val before = position()
            screen.clickText("视频")
            screen.frames(1)
            assertEquals("$style 第 $frames 帧掉头不跳", before, position(), 0.13f)
            screen.settle()
            assertEquals(0f, position(), 0f)
            assertTrue(screen.shows("视频 0"))
        }
    }

    @Test
    fun aPullCanBePushedBack() = inBothStyles { screen ->
        requests.clear()
        val rest = requireNotNull(screen.topOf("视频 0"))
        val finger = screen.press(400f, 700f)
        finger.moveTo(400f, 1000f, steps = 15)
        assertTrue("$style 列表往下走", requireNotNull(screen.topOf("视频 0")) > rest + 5)
        var last = requireNotNull(screen.topOf("视频 0"))
        finger.moveTo(400f, 700f, steps = 15) {
            val now = requireNotNull(screen.topOf("视频 0"))
            assertTrue("$style 跟着手指收回去，不跳：$last → $now", abs(now - last) < 45)
            last = now
        }
        finger.hold(100)
        finger.lift()
        screen.settle()
        assertEquals("$style 推回去就不刷新", 0, requests.size)
        assertEquals(rest, requireNotNull(screen.topOf("视频 0")), 45f)
    }

    /** 新的一页滑到一半又换了排序，透明度从当时接着走 */
    @Test
    fun aNewBatchDuringTheEntranceDoesNotFlash() = onDiscover { screen ->
        holdsRequests = true
        screen.clickContentDescription("下一页")
        screen.frames(1)
        requests.last().returns()
        screen.frames(3)
        vm.updateVideoSort("likes")
        requests.last().returns()
        repeat(4) {
            screen.frames(1)
            assertFalse("换过的内容不能再出现", screen.shows("视频 24"))
        }
        screen.settle()
        assertTrue(screen.shows("likes 视频 0"))
    }

    // ---- 一屏放得下多少 ----

    /** 改版前后同样大的屏幕、同样的作品，数一数完整露出来几部；页码条那么高的地方不算 */
    @Test
    fun aPhoneScreenShowsNoFewerWorksThanBefore() {
        for (size in listOf(DpSize(360.dp, 700.dp), DpSize(400.dp, 780.dp), DpSize(400.dp, 860.dp))) {
            countWorks(size)
        }
    }

    private fun countWorks(size: DpSize) {
        fun ComposeTestScreen.wholeWorks(bottomBar: String): Int {
            val limit = requireNotNull(findUnmergedContentDescription(bottomBar)).positionInRoot.y
            return (0 until PAGE_SIZE).count { index ->
                val title = findUnmergedText("视频 $index") ?: return@count false
                // 提前排好但不在屏幕上的卡片大小是 0；标题下面还有作者那一行
                title.boundsInRoot.height > 0 &&
                    title.boundsInRoot.bottom + 30 * density() <= limit
            }
        }
        var before = 0
        vm = viewModel()
        val area = Modifier.requiredSize(size)
        runCompose(content = { Box(area) { OldDiscover() } }) { screen ->
            before = screen.wholeWorks("下一页")
        }
        runCompose(content = { Box(area) { Discover() } }) { screen ->
            val now = screen.wholeWorks("下一页")
            assertTrue("$size 改版前 $before 部，现在 $now 部", before >= 4 && now >= before)
        }
    }

    /** 改版前的发现页：标题栏、标签栏、列表和底部整行的翻页栏 */
    @Composable
    private fun OldDiscover() = Themed {
        AwaraPage(
            topBar = {
                Column {
                    AwaraTopBar("发现")
                    AwaraTabRow(listOf("视频", "图片"), selectedIndex = 0, onSelect = {})
                }
            }
        ) { innerPadding ->
            OnlineMediaPagedGrid(
                feed = vm.state.videos,
                authorId = { it.user?.id },
                mediaOf = { it },
                itemKey = { it.id },
                onPageChange = { null },
                onErrorRetry = {},
                onRefresh = { RefreshResult.Ignored },
                modifier = Modifier.padding(innerPadding),
                paginationLeading = {
                    WorkSortAndFilterControls("date", {}, emptyList(), {})
                },
            )
        }
    }

    private fun assertHeaderComplete(message: String) {
        assertEquals("$message：工具行完整", 0f, header.toolRowCollapse, 0.001f)
        assertEquals("$message：大标题", 0f, header.titleShrink, 0.001f)
    }

    private fun recordFrames(screen: ComposeTestScreen, count: Int, read: () -> Float): List<Float> =
        List(count) {
            screen.frames(1)
            read()
        }

    /**
     * 比较两条从 1 走到 0 的曲线：走到九成、一半、一成的时间差，以及冲过头多少。
     *
     * 两边开始的那一帧对不齐，所以不逐帧比数值。
     */
    private fun assertSameCurve(prototype: List<Float>, actual: List<Float>) {
        fun crossing(curve: List<Float>, level: Float, frameMillis: Float): Float {
            val points = listOf(1f) + curve
            val index = points.indexOfFirst { it <= level }
            assertTrue("没走到 $level：$curve", index > 0)
            val before = points[index - 1]
            return (index - 1 + (before - level) / (before - points[index])) * frameMillis
        }
        for ((from, to) in listOf(0.9f to 0.5f, 0.5f to 0.1f)) {
            val expected = crossing(prototype, to, 16f) - crossing(prototype, from, 16f)
            val measured = crossing(actual, to, FRAME_MILLIS) - crossing(actual, from, FRAME_MILLIS)
            assertEquals("$style 从 $from 到 $to 的毫秒数，$actual", expected, measured, 6f)
        }
        assertEquals("$style 冲过头多少", minOf(0f, prototype.min()), minOf(0f, actual.min()), 0.006f)
    }

    private fun user(id: String) =
        User(
            id = id,
            username = id,
            name = id,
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

    private fun image(title: String) =
        Image(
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
            numImages = 1,
            rating = "general",
            files = emptyList(),
            thumbnail = File("f", "", "f.jpg", "", "", width = 100, height = 80),
        )

    /** 原型每 16 毫秒一帧的实测值，2026-12-26 用固定时钟量的 */
    private companion object {
        const val SERVER_PAGES = 9

        /** 工具行弹回来、翻页滑入，两处用同一档弹簧 */
        val M3_LAYOUT =
            listOf(0.986f, 0.904f, 0.783f, 0.649f, 0.518f, 0.4f, 0.298f, 0.215f, 0.148f, 0.098f) +
                listOf(0.06f, 0.033f, 0.015f, 0.003f, -0.004f, -0.008f, -0.01f, -0.01f, -0.009f)
        val APPLE_LAYOUT =
            listOf(0.994f, 0.93f, 0.832f, 0.722f, 0.614f, 0.515f, 0.427f, 0.351f, 0.286f, 0.232f) +
                listOf(0.188f, 0.151f, 0.122f, 0.097f, 0.078f, 0.062f, 0.05f, 0.04f, 0.032f)

        /** 从 700 像素处回顶 */
        val M3_RETURN =
            listOf(667, 600, 519, 436, 357, 287, 226, 175, 133, 100, 74, 53, 38, 26, 18, 12, 7, 4)
                .map { it / 700f }
        val APPLE_RETURN =
            listOf(655, 578, 491, 406, 331, 266, 212, 168, 132, 103, 81, 63, 49, 38, 30, 23, 18, 14)
                .map { it / 700f }
    }
}
