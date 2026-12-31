package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.lastseen.LastSeenList
import me.rerere.awara.data.lastseen.LastSeenStore
import me.rerere.awara.data.repo.LikeChanges
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.awara.GridFeedScroll
import me.rerere.awara.ui.component.awara.MasonryFeedScroll
import me.rerere.awara.ui.component.awara.WorkFeedScroll
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.style.saveCopy
import org.junit.After
import org.junit.Assert.assertEquals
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 真实列表里的「上次看到这里」：什么时候记、放在哪、什么时候动。作品编号越大越新，编号就是发布时间。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class LastSeenInsertionTest {
    private companion object {
        /** 盖在列表上面的顶栏，和发现页差不多高 */
        const val TOP_BAR = 100
    }

    private enum class Kind {
        Cards,
        Rows,
        Images,
    }

    private class Work(val id: Int, val author: String = "甲")

    private class Owner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle
            get() = registry
    }

    private val saved = mutableMapOf<String, String>()
    private var now = Instant.now().atZone(ZoneId.systemDefault()).withHour(12).toInstant()
    private var store by mutableStateOf(launch())
    private val blocklist = UserBlocklist(readText = { "" }, writeText = {})
    private val owner = Owner()

    private var kind by mutableStateOf(Kind.Cards)
    private var feed by mutableStateOf(PagedFeedState<Media>())
    private var list by mutableStateOf<LastSeenList?>(LastSeenList.DiscoverVideos)
    private var conditions by mutableStateOf("全部")
    private var isShown by mutableStateOf(true)
    private var isOnPage by mutableStateOf(true)
    private lateinit var scroll: WorkFeedScroll

    @Before
    fun setUp() {
        startKoin { modules(module { single { blocklist }; single { LikeChanges() } }) }
        owner.registry.currentState = Lifecycle.State.RESUMED
    }

    @After fun tearDown() = stopKoin()

    /** 重新启动应用：保存的内容还在，内存里的都没了 */
    private fun launch() =
        LastSeenStore(
            readText = { saved[it].orEmpty() },
            writeText = { key, text -> saved[key] = text },
            now = { now },
        )

    private fun user(name: String) =
        User(
            id = name,
            username = name,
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
            avatar = null,
        )

    private fun Work.media(): Media {
        val publishedAt = Instant.EPOCH + Duration.ofHours(id.toLong())
        return if (kind == Kind.Images) {
            Image(
                id = "$id",
                title = "作品 $id",
                liked = false,
                numComments = 0,
                numLikes = 0,
                numViews = 0,
                body = null,
                createdAt = publishedAt,
                updatedAt = publishedAt,
                deletedAt = null,
                slug = null,
                user = user(author),
                tags = emptyList(),
                numImages = 1,
                rating = "general",
                files = emptyList(),
                thumbnail = File("f", "", "f.jpg", "", "", width = 100, height = 80 + id * 37 % 90),
            )
        } else {
            Video(
                id = "$id",
                title = "作品 $id",
                liked = false,
                numComments = 0,
                numLikes = 0,
                numViews = 0,
                body = null,
                createdAt = publishedAt,
                updatedAt = publishedAt,
                deletedAt = null,
                slug = null,
                user = user(author),
                tags = emptyList(),
                private = false,
                rating = "general",
                status = "active",
                embedUrl = null,
                file = null,
                fileUrl = null,
                thumbnail = 0,
            )
        }
    }

    private fun works(newest: Int, oldest: Int) = (newest downTo oldest).map { Work(it) }

    private fun show(
        works: List<Work>,
        page: Int = 1,
        mode: BrowseMode = BrowseMode.Paged,
        isNewBatch: Boolean = true,
    ) {
        feed =
            PagedFeedState(
                items = works.map { it.media() },
                page = page,
                total = 500,
                loadedPage = page,
                uiState = UiState.Success,
                mode = mode,
                tail = FeedTail.Loading,
                batch = if (isNewBatch) feed.batch + 1 else feed.batch,
            )
    }

    @OptIn(KoinInternalApi::class)
    @Composable
    private fun Page() {
        val grid = rememberLazyGridState()
        val masonry = rememberLazyStaggeredGridState()
        val videoScroll = remember { GridFeedScroll(grid, overscroll = null) }
        val imageScroll = remember { MasonryFeedScroll(masonry, overscroll = null) }
        scroll = if (kind == Kind.Images) imageScroll else videoScroll
        CompositionLocalProvider(
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope,
            LocalLifecycleOwner provides owner,
        ) {
            MaterialTheme {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                    if (isOnPage) Works(grid, masonry)
                }
            }
        }
    }

    @Composable
    private fun Works(grid: LazyGridState, masonry: LazyStaggeredGridState) {
        val insertion = rememberLastSeenInsertion(list, feed, scroll, conditions, { isShown }, store)
        if (kind == Kind.Images) {
            ImageFeed(
                feed = feed,
                imageOf = { it as Image },
                onRetry = {},
                onLoadNext = {},
                modifier = Modifier.fillMaxSize(),
                gridState = masonry,
                topPadding = TOP_BAR.dp,
                insertion = insertion,
                blocklist = blocklist,
                coverOf = { null },
                onOpen = {},
                onOpenAuthor = {},
            )
        } else {
            VideoFeed(
                feed = feed,
                videoOf = { it as Video },
                onRetry = {},
                onLoadNext = {},
                modifier = Modifier.fillMaxSize(),
                gridState = grid,
                topPadding = TOP_BAR.dp,
                insertion = insertion,
                layout = if (kind == Kind.Rows) VideoListLayout.Rows else VideoListLayout.Cards,
                blocklist = blocklist,
                coverOf = { null },
                onOpen = {},
                onOpenAuthor = {},
            )
        }
    }

    /** 上一次浏览看到第 [newest] 号，[minutesAgo] 分钟前离开 */
    private fun lastVisit(newest: Int, minutesAgo: Long = 60) {
        val current = now
        now -= Duration.ofMinutes(minutesAgo)
        launch().markSeen(LastSeenList.DiscoverVideos, Work(newest).media().createdAt)
        now = current
        store = launch()
    }

    private fun onPage(block: (ComposeTestScreen) -> Unit) = runCompose({ Page() }, block)

    /** 界面状态从 [registry] 里恢复，滚到哪里也在里面 */
    private fun onRestoredPage(
        registry: SaveableStateRegistry,
        block: (ComposeTestScreen) -> Unit,
    ) =
        runCompose(
            {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { Page() }
            },
            block,
        )

    private fun forEachKind(block: (ComposeTestScreen) -> Unit) {
        for (each in Kind.entries) {
            kind = each
            saved.clear()
            store = launch()
            feed = PagedFeedState()
            onPage(block)
        }
    }

    private fun ComposeTestScreen.divider(): Rect? = textStartingWith("上次看到这里")?.second

    private fun ComposeTestScreen.dividerText(): String? = textStartingWith("上次看到这里")?.first

    private fun ComposeTestScreen.textStartingWith(prefix: String): Pair<String, Rect>? =
        accessibilityFocusNodes().firstNotNullOfOrNull { node ->
            node.config
                .getOrNull(SemanticsProperties.Text)
                ?.firstOrNull { it.text.startsWith(prefix) }
                ?.let { it.text to node.boundsInRoot }
        }

    /** 标题的位置；滚到屏幕外面、但已经排好的也算 */
    private fun ComposeTestScreen.work(id: Int): Rect? =
        findUnmergedText("作品 $id")?.let { Rect(it.positionInRoot, it.size.toSize()) }

    /** 分隔线在 [above] 下面、[below] 上面 */
    private fun ComposeTestScreen.assertDividerBetween(message: String, above: Int?, below: Int) {
        val divider = divider()
        assertNotNull("$kind $message：没有分隔线", divider)
        if (above != null) {
            assertTrue("$kind $message：在 $above 下面", work(above)!!.bottom <= divider!!.top)
        }
        assertTrue("$kind $message：在 $below 上面", work(below)!!.top >= divider!!.bottom)
    }

    // ---- 记什么 ----

    @Test
    fun onlyWorksOnTheScreenAreRemembered() = onPage { screen ->
        isShown = false
        show(works(40, 17))
        screen.settle()
        assertTrue("加载到了但没有切过来看", saved.isEmpty())

        blocklist.block(user("乙"))
        show(listOf(Work(42, "乙"), Work(41, "乙")) + works(40, 17))
        isShown = true
        screen.settle()
        assertNull("第一次使用没有分隔线", screen.divider())

        blocklist.unblock("乙")
        store = launch()
        screen.settle()
        screen.assertDividerBetween("被拉黑的没有显示过，还算新的", above = 41, below = 40)
    }

    @Test
    fun theTimeIsWhenTheListWasLastOnTheScreen() = onPage { screen ->
        fun leaveAt(message: String, minutes: Long, hide: () -> Unit, comeBack: () -> Unit) {
            show(works(40, 17))
            screen.settle()
            now += Duration.ofMinutes(minutes)
            hide()
            screen.settle()
            val leftAt = now.atZone(ZoneId.systemDefault())
            now += Duration.ofMinutes(7)
            store = launch()
            screen.settle()
            comeBack()
            screen.settle()
            val expected = "上次看到这里 · 今天 %02d:%02d".format(leftAt.hour, leftAt.minute)
            assertEquals(message, expected, screen.dividerText())
        }
        leaveAt("切到另一个列表", 3, { isShown = false }, { isShown = true })
        leaveAt("切到别的一级页", 5, { isOnPage = false }, { isOnPage = true })
        leaveAt(
            "应用退到后台",
            11,
            { owner.registry.currentState = Lifecycle.State.CREATED },
            { owner.registry.currentState = Lifecycle.State.RESUMED },
        )
    }

    @Test
    fun aListWithoutNewestFirstNeitherShowsNorRemembers() = onPage { screen ->
        lastVisit(newest = 38)
        list = null
        show(works(40, 17))
        screen.settle()
        assertNull(screen.divider())
        list = LastSeenList.DiscoverVideos
        feed = feed.copy(loadedPage = null, uiState = UiState.Loading)
        screen.settle()
        store = launch()
        show(works(40, 17))
        screen.settle()
        screen.assertDividerBetween("按别的方式排序时看到的不算", above = 39, below = 38)
    }

    // ---- 放在哪 ----

    @Test
    fun newWorksAreAboveAndTheDividerIsOnTopWithoutThem() = forEachKind { screen ->
        lastVisit(newest = 38)
        show(works(40, 17))
        screen.settle()
        screen.assertDividerBetween("两部新的", above = 39, below = 38)

        lastVisit(newest = 40)
        show(works(40, 17))
        screen.settle()
        screen.assertDividerBetween("没有新的", above = null, below = 40)
        assertTrue("$kind 不能被顶栏挡住", screen.divider()!!.top >= TOP_BAR * screen.density())
    }

    @Test
    fun theDividerStaysWhileBrowsing() = forEachKind { screen ->
        lastVisit(newest = 38)
        show(works(40, 17))
        screen.settle()
        fun assertUnmoved(message: String) =
            screen.assertDividerBetween(message, above = 39, below = 38)
        assertUnmoved("刚打开")

        show(works(40, 17))
        screen.settle()
        assertUnmoved("刷新了，没有更新的")
        assertEquals(
            "$kind 看到就存下来，不等离开",
            Work(40).media().createdAt,
            launch().divider(LastSeenList.DiscoverVideos)?.newestWorkAt,
        )
        show(works(16, 1), page = 2)
        screen.settle()
        assertNull("$kind 第 2 页都看过", screen.divider())
        show(works(40, 17))
        screen.settle()
        assertUnmoved("翻页再翻回来")
        isShown = false
        screen.settle()
        isShown = true
        screen.settle()
        assertUnmoved("切换视频和图片")
        isOnPage = false
        screen.settle()
        isOnPage = true
        screen.settle()
        assertUnmoved("切到别的一级页再回来")
        store.onAppLeft()
        now += Duration.ofMinutes(30)
        store.onAppReturned()
        screen.settle()
        assertUnmoved("离开 30 分钟")
    }

    /** 从第 1 页往后看，再回到第 1 页，来了新作品 */
    @Test
    fun newWorksMoveTheDividerBelowThem() = forEachKind { screen ->
        lastVisit(newest = 58)
        show(works(60, 37))
        screen.settle()
        show(works(36, 13), page = 2)
        screen.settle()
        now += Duration.ofMinutes(40)
        show(works(62, 39))
        screen.settle()
        screen.assertDividerBetween("翻回第 1 页", above = 61, below = 60)
        val movedAt = now.atZone(ZoneId.systemDefault())
        val text = "上次看到这里 · 今天 %02d:%02d".format(movedAt.hour, movedAt.minute)
        assertEquals("$kind 写的是刚才看的时间", text, screen.dividerText())

        isOnPage = false
        screen.settle()
        isOnPage = true
        screen.settle()
        screen.assertDividerBetween("离开再回来", above = 61, below = 60)
        show(works(63, 40))
        screen.settle()
        screen.assertDividerBetween("在第 1 页刷新", above = 63, below = 62)
    }

    /** 只来了完全隐藏的，在用户看来就是没有新作品 */
    @Test
    fun hiddenNewWorksDoNotMoveTheDivider() = forEachKind { screen ->
        lastVisit(newest = 38)
        blocklist.block(user("乙"))
        show(works(40, 17))
        screen.settle()
        show(listOf(Work(41, "乙")) + works(40, 18))
        screen.settle()
        screen.assertDividerBetween("来的作品被拉黑", above = 39, below = 38)
        blocklist.unblock("乙")
    }

    @Test
    fun aBoundaryBetweenTwoPagesIsOnTopOfTheSecond() = forEachKind { screen ->
        lastVisit(newest = 20)
        show(works(44, 21))
        screen.settle()
        assertNull("$kind 第 1 页全是新的", screen.divider())
        show(works(20, 1), page = 2)
        screen.settle()
        screen.assertDividerBetween("第 2 页", above = null, below = 20)
        isOnPage = false
        screen.settle()
        isOnPage = true
        screen.settle()
        screen.assertDividerBetween("离开再回来", above = null, below = 20)
    }

    @Test
    fun waterfallShowsItOnceThePageArrives() = forEachKind { screen ->
        lastVisit(newest = 20)
        show(works(44, 21), mode = BrowseMode.Waterfall)
        screen.settle()
        repeat(6) { screen.dragVertically(1500f, 200f) }
        assertNull("$kind 分界还没加载到", screen.divider())
        show(works(44, 1), page = 2, mode = BrowseMode.Waterfall, isNewBatch = false)
        screen.settle()
        repeat(2) { screen.dragVertically(1500f, 700f) }
        screen.assertDividerBetween("接上以后", above = 21, below = 20)
    }

    @Test
    fun waterfallKeepsItOnTopWhenMorePagesArrive() = forEachKind { screen ->
        lastVisit(newest = 44)
        show(works(44, 21), mode = BrowseMode.Waterfall)
        screen.settle()
        show(works(44, 1), page = 2, mode = BrowseMode.Waterfall, isNewBatch = false)
        screen.settle()
        screen.assertDividerBetween("没有新作品，接上第 2 页", above = null, below = 44)
    }

    @Test
    fun aHiddenBoundaryWorkKeepsThePlace() = forEachKind { screen ->
        lastVisit(newest = 38)
        blocklist.block(user("乙"))
        show(works(40, 39) + Work(38, "乙") + works(37, 17))
        screen.settle()
        screen.assertDividerBetween("分界那一部被拉黑", above = 39, below = 37)
        blocklist.unblock("乙")
    }

    /** 筛了标签以后，一部作品在第几页就变了 */
    @Test
    fun tagsHaveTheirOwnPages() = onPage { screen ->
        lastVisit(newest = 20)
        show(works(44, 21))
        screen.settle()
        conditions = "标签"
        feed = feed.copy(loadedPage = null, uiState = UiState.Loading)
        screen.settle()
        show(listOf(Work(40), Work(30), Work(18), Work(16)))
        screen.settle()
        screen.assertDividerBetween("筛标签照常显示", above = 30, below = 18)
        show(works(14, 10), page = 2)
        screen.settle()
        assertNull("第 1 页已经有了", screen.divider())
    }

    /** 第 1 页原来全是新的，有一部被删掉，刷新后分界挪进了第 1 页 */
    @Test
    fun aDeletedNewWorkDoesNotLeaveTwoDividers() = onPage { screen ->
        lastVisit(newest = 20)
        show(works(44, 21))
        screen.settle()
        show(works(44, 31) + works(29, 20))
        screen.settle()
        repeat(4) { screen.dragVertically(1500f, 300f) }
        screen.assertDividerBetween("第 1 页最后", above = 21, below = 20)
        show(works(19, 1), page = 2)
        screen.settle()
        assertNull("第 2 页不能再有一条", screen.divider())
    }

    // ---- 离开很久再回来 ----

    /** 列表还是原来的内容，没有更新的作品，分隔线要移到最上面并且看得见 */
    @Test
    fun aNewVisitMovesTheDividerOnTopOfTheOldContent() = forEachKind { screen ->
        lastVisit(newest = 38)
        show(works(40, 17))
        screen.settle()
        store.onAppLeft()
        now += Duration.ofMinutes(31)
        store.onAppReturned()
        screen.settle()
        screen.assertDividerBetween("停在开头", above = null, below = 40)
        assertTrue("$kind 不能藏在顶栏后面", screen.divider()!!.top >= TOP_BAR * screen.density())
    }

    /** 新的一次浏览开始时，视频列表不在屏幕上：在看图片，或者在别的一级页 */
    @Test
    fun aNewVisitStartedElsewhereAlsoRevealsTheDivider() = forEachKind { screen ->
        lastVisit(newest = 38)
        show(works(40, 17))
        screen.settle()
        isOnPage = false
        screen.settle()
        store.onAppLeft()
        now += Duration.ofMinutes(31)
        store.onAppReturned()
        screen.settle()
        isOnPage = true
        screen.settle()
        screen.assertDividerBetween("切回来", above = null, below = 40)
        assertTrue("$kind 不能藏在顶栏后面", screen.divider()!!.top >= TOP_BAR * screen.density())
    }

    /** 屏幕上的第一项就是分隔线时，它移走了，列表也不能跟着走 */
    @Test
    fun aNewVisitDoesNotDragTheListAlongWithTheDivider() = forEachKind { screen ->
        lastVisit(newest = 40)
        show(works(60, 1))
        screen.settle()
        when (val current = scroll) {
            is GridFeedScroll -> current.grid.requestScrollToItem(20)
            is MasonryFeedScroll -> current.grid.requestScrollToItem(20)
        }
        screen.settle()
        assertNotNull("$kind 分隔线在屏幕最上面", screen.divider())
        store.onAppLeft()
        now += Duration.ofMinutes(31)
        store.onAppReturned()
        screen.settle()
        assertNull("$kind 分隔线移到开头去了", screen.divider())
        assertNotNull("$kind 列表留在原处", screen.work(39))
        assertNull("$kind 没有回到开头", screen.work(60))
    }

    /** 应用被系统回收后恢复：位置先回来，作品后到 */
    @Test
    fun aRestoredListStaysWhereItWas() {
        for (each in Kind.entries) {
            kind = each
            saved.clear()
            store = launch()
            feed = PagedFeedState()
            val before = SaveableStateRegistry(null) { true }
            var state = emptyMap<String, List<Any?>>()
            onRestoredPage(before) { screen ->
                show(works(40, 1))
                screen.settle()
                repeat(2) { screen.dragVertically(1500f, 500f) }
                assertNull("$kind 滚走了", screen.work(40))
                state = before.saveCopy()
            }
            store = launch()
            feed = PagedFeedState(uiState = UiState.Loading)
            onRestoredPage(SaveableStateRegistry(state) { true }) { screen ->
                show(works(40, 1))
                screen.settle()
                assertNull("$kind 不能回到开头", screen.divider() ?: screen.work(40))
            }
        }
    }

    /** 图片瀑布流两列会重新排，位置有出入，但看着的作品还在屏幕上 */
    @Test
    fun aNewVisitKeepsAListThatIsScrolledAway() = forEachKind { screen ->
        fun onScreen() =
            (1..60).filter { id -> screen.work(id)?.let { it.top in 0f..1720f && it.bottom > 0 } == true }
        lastVisit(newest = 38)
        show(works(60, 1))
        screen.settle()
        repeat(2) { screen.dragVertically(1500f, 500f) }
        val before = onScreen()
        assertTrue("$kind 滚到看不见开头，也没到分隔线", 60 !in before && screen.divider() == null)
        store.onAppLeft()
        now += Duration.ofMinutes(31)
        store.onAppReturned()
        screen.settle()
        val kept = before.intersect(onScreen().toSet())
        if (kind == Kind.Images) {
            assertTrue("$kind 原来 $before，还剩 $kept", kept.size >= before.size / 2)
        } else {
            assertEquals("$kind", before, kept.toList())
        }
    }
}
