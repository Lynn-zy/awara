package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.Instant
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.LikeChanges
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.ext.DynamicStaggeredGridCells
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStore
import me.rerere.awara.ui.stores.UserStoreState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.style.saveCopy
import me.rerere.awara.util.formatPublishedAgo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 作品列表的排法、状态和接页。屏幕 800 × 1720 px（400 × 860 dp）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class WorkFeedTest {
    private enum class Kind {
        Cards,
        Rows,
        Images,
    }

    private class Work(
        val id: Int,
        val author: String,
        val daysAgo: Long = 0,
        val isLiked: Boolean = false,
        val hasLeft: Boolean = false,
    )

    private lateinit var videoGrid: LazyGridState
    private val blocklist = UserBlocklist(readText = { "" }, writeText = {})
    private var kind by mutableStateOf(Kind.Cards)
    private var feed by mutableStateOf(PagedFeedState<Work>())
    private var insertion by mutableStateOf<FeedInsertion?>(null)
    private var retries = 0
    private var nextPages = 0
    private var opened = ""
    private val likeChanges = LikeChanges()
    private var account by mutableStateOf(guest())
    private var saved = emptyMap<String, List<Any?>>()

    private fun works(ids: IntRange, author: String = "甲") = ids.map { Work(it, author) }

    private fun loaded(
        items: List<Work>,
        mode: BrowseMode = BrowseMode.Paged,
        tail: FeedTail = FeedTail.Ready,
        batch: Int = 1,
    ) =
        PagedFeedState(
            items = items,
            total = 500,
            loadedPage = 1,
            uiState = UiState.Success,
            mode = mode,
            tail = tail,
            batch = batch,
        )

    private fun guest() = UserStore(UserStoreState(refreshing = false))

    private fun loggedIn() =
        UserStore(UserStoreState(false, UserSessionStatus.Authenticated, user("我")))

    private fun user(name: String, hasLeft: Boolean = false) =
        User(
            id = name,
            username = name,
            name = name,
            createdAt = Instant.EPOCH,
            deletedAt = Instant.EPOCH.takeIf { hasLeft },
            followedBy = false,
            following = false,
            friend = false,
            premium = false,
            role = "user",
            seenAt = null,
            updatedAt = Instant.EPOCH,
            avatar = null,
        )

    /** 长短标题交替，双列里同一行的两张卡片高度不同 */
    private fun title(id: Int) = if (id % 2 == 0) "作品 $id" else "作品 $id 标题比较长要折成两行才放得下的那种作品"

    private fun Work.video() =
        Video(
            id = "$id",
            title = title(id),
            liked = isLiked,
            numComments = 0,
            numLikes = 12_345,
            numViews = 0,
            body = null,
            createdAt = Instant.now() - Duration.ofDays(daysAgo),
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = user(author, hasLeft),
            tags = emptyList(),
            private = false,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = null,
            fileUrl = null,
            thumbnail = 0,
            duration = 1_309,
        )

    private fun Work.image(width: Int? = 100, height: Int? = 80 + id * 37 % 90) =
        Image(
            id = "$id",
            title = title(id),
            liked = isLiked,
            numComments = 0,
            numLikes = 0,
            numViews = 0,
            body = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = user(author, hasLeft),
            tags = emptyList(),
            numImages = 1,
            rating = "general",
            files = emptyList(),
            thumbnail = File("f", "", "f.jpg", "", "", width = width, height = height),
        )

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalUserStore provides account) {
            MaterialTheme {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                    content()
                }
            }
        }
    }

    @Composable
    private fun Feed() = Themed {
        if (kind == Kind.Images) {
            ImageFeed(
                feed = feed,
                imageOf = { it.image() },
                onRetry = { retries++ },
                onLoadNext = { nextPages++ },
                modifier = Modifier.fillMaxSize(),
                insertion = insertion,
                blocklist = blocklist,
                likeChanges = likeChanges,
                coverOf = { null },
                onOpen = { opened = it.id },
                onOpenAuthor = { opened = "主页 $it" },
            )
        } else {
            videoGrid = rememberLazyGridState()
            VideoFeed(
                feed = feed,
                videoOf = { it.video() },
                onRetry = { retries++ },
                onLoadNext = { nextPages++ },
                modifier = Modifier.fillMaxSize(),
                gridState = videoGrid,
                insertion = insertion,
                layout = if (kind == Kind.Cards) VideoListLayout.Cards else VideoListLayout.Rows,
                blocklist = blocklist,
                likeChanges = likeChanges,
                coverOf = { null },
                onOpen = { opened = it.id },
                onOpenAuthor = { opened = "主页 $it" },
            )
        }
    }

    private fun onFeed(block: (ComposeTestScreen) -> Unit) = runCompose({ Feed() }, block)

    /** 界面状态从 [registry] 里恢复 */
    private fun onRestoredFeed(registry: SaveableStateRegistry, block: (ComposeTestScreen) -> Unit) =
        runCompose(
            {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { Feed() }
            },
            block,
        )

    /** 三种排法各从刚打开的样子开始走一遍 */
    private fun forEachKind(block: (Kind, ComposeTestScreen) -> Unit) {
        for (each in Kind.entries) {
            kind = each
            feed = PagedFeedState()
            retries = 0
            nextPages = 0
            onFeed { screen -> block(each, screen) }
        }
    }

    /** 卡片里标题的位置，没有排出来时为空 */
    private fun ComposeTestScreen.titleOf(id: Int): Rect? = findUnmergedText(title(id))?.boundsInRoot

    private fun ComposeTestScreen.shown(ids: IntRange) = ids.filter { titleOf(it) != null }

    @Test
    fun cardsLineUpInRowsAndRowsStack() = onFeed { screen ->
        feed = loaded(works(1..40))
        screen.settle()
        assertEquals("同一行的两张对齐", screen.titleOf(1)!!.top, screen.titleOf(2)!!.top)
        assertEquals("上一行标题长短不一，下一行仍然对齐", screen.titleOf(3)!!.top, screen.titleOf(4)!!.top)
        kind = Kind.Rows
        screen.settle()
        val tops = (1..4).map { screen.titleOf(it)!!.top }
        assertEquals("单列一行一部", tops.sorted().distinct(), tops)
    }

    @Test
    fun switchingLayoutStaysNearTheSameWork() = onFeed { screen ->
        feed = loaded(works(1..60))
        screen.settle()
        videoGrid.requestScrollToItem(30)
        screen.settle()
        for (next in listOf(Kind.Rows, Kind.Cards)) {
            val before = videoGrid.firstVisibleItemIndex
            kind = next
            screen.settle()
            assertTrue(
                "换成 $next 前在第 $before 部，换完在第 ${videoGrid.firstVisibleItemIndex} 部",
                videoGrid.firstVisibleItemIndex in before - 2..before + 2,
            )
        }
    }

    @Test
    fun showsLoadingFailureAndEmptiness() {
        forEachKind { each, screen ->
            screen.settle()
            assertNotNull("$each 还没开始加载", screen.findUnmergedContentDescription("正在加载…"))

            feed = PagedFeedState(items = works(1..4), uiState = UiState.Loading)
            screen.settle()
            assertNotNull("$each 换了条件", screen.findUnmergedContentDescription("正在加载…"))
            assertNull("$each 旧条件的内容不能当成新结果", screen.titleOf(1))

            feed = feed.copy(uiState = UiState.Error(reason = UiText.Dynamic("连不上服务器")))
            screen.settle()
            assertNotNull("$each 写明原因", screen.findText("连不上服务器"))
            screen.clickText("重试")
            assertEquals(1, retries)

            feed = PagedFeedState(loadedPage = 1, uiState = UiState.Empty)
            screen.settle()
            assertNotNull("$each 没有内容", screen.findText("还没有作品"))
            feed = feed.copy(uiState = UiState.Loading)
            screen.settle()
            assertNotNull("$each 刷新空列表时说明还在", screen.findText("还没有作品"))
        }
    }

    @Test
    fun onlyWaterfallHasATail() {
        forEachKind { each, screen ->
            val few = works(1..2)
            feed = loaded(few)
            screen.settle()
            assertNull("$each 分页没有末尾", screen.findText("已经到底了"))
            assertEquals("$each 分页不自动加载", 0, nextPages)

            feed = loaded(few, BrowseMode.Waterfall, FeedTail.End)
            screen.settle()
            assertNotNull("$each 到底", screen.findText("已经到底了"))

            feed = loaded(few, BrowseMode.Waterfall, FeedTail.Failed(UiText.Dynamic("断网了")))
            screen.settle()
            assertNotNull("$each 接页失败", screen.findText("断网了"))
            assertNotNull("$each 已有的作品还在", screen.titleOf(1))
            screen.clickText("重试")
            assertEquals(1, nextPages)

            feed = loaded(few, BrowseMode.Waterfall, FeedTail.Ready)
            screen.settle()
            assertEquals("$each 接近末尾自动加载", 2, nextPages)
        }
    }

    @Test
    fun blockedAuthorsDisappearAndAFullyBlockedPageExplainsItself() {
        forEachKind { each, screen ->
            feed = loaded(works(1..2, "乙") + works(3..4, "甲"))
            screen.settle()
            assertEquals(listOf(1, 2, 3, 4), screen.shown(1..4))
            blocklist.block(user("乙"))
            screen.settle()
            assertEquals("$each 拉黑后立即消失", listOf(3, 4), screen.shown(1..4))

            feed = loaded(works(1..2, "乙"))
            screen.settle()
            assertNotNull("$each 分页整页被过滤", screen.findText("本页没有可显示的作品"))

            feed = loaded(works(1..2, "乙"), BrowseMode.Waterfall, FeedTail.Paused)
            screen.settle()
            val before = nextPages
            screen.clickText("继续加载")
            assertEquals("$each 瀑布仍然可以继续加载", before + 1, nextPages)

            feed = loaded(works(1..2, "乙"), BrowseMode.Waterfall, FeedTail.End)
            screen.settle()
            assertNotNull("$each 瀑布全部被过滤", screen.findText("本页没有可显示的作品"))
            blocklist.unblock("乙")
        }
    }

    /** 不完全隐藏时原位换成占位，看不出是谁的什么作品，点了照样能进去 */
    @Test
    fun blockedWorksCanBecomePlaceholdersInstead() {
        blocklist.setHidesContent(false)
        forEachKind { each, screen ->
            feed = loaded(works(1..1, "乙") + works(2..3, "甲"))
            blocklist.block(user("乙"))
            screen.settle()
            assertEquals("$each", listOf(2, 3), screen.shown(1..3))
            val placeholder = if (each == Kind.Images) "已拉黑用户的图片" else "已拉黑用户的视频"
            opened = ""
            screen.clickText(placeholder)
            assertEquals("$each 点了能进去", "1", opened)
            blocklist.unblock("乙")
            screen.settle()
            assertEquals("$each", listOf(1, 2, 3), screen.shown(1..3))
        }
    }

    @Test
    fun appendingAPageMovesNothing() {
        forEachKind { each, screen ->
            // 奇数部，双列里最后一行缺一张
            feed = loaded(works(1..7), BrowseMode.Waterfall, FeedTail.Loading)
            screen.settle()
            screen.dragVertically(1300f, 700f)
            val before = screen.shown(1..30).associateWith { screen.titleOf(it) }
            assertTrue("$each 要看得到几部才比得出来", before.size >= 3)
            feed = loaded(works(1..30), BrowseMode.Waterfall, FeedTail.Loading)
            screen.settle()
            assertEquals("$each 已经显示的不动", before, before.keys.associateWith { screen.titleOf(it) })
            assertTrue("$each 新的接在后面", screen.shown(8..30).isNotEmpty())
        }
    }

    @Test
    fun aNewBatchReturnsToTheTop() {
        forEachKind { each, screen ->
            feed = loaded(works(1..60))
            screen.settle()
            screen.dragVertically(1300f, 200f)
            assertNull(screen.titleOf(1))
            feed = loaded(works(61..120), batch = 2)
            repeat(5) { frame ->
                screen.frames(1)
                assertNotNull("$each 换一批后第 ${frame + 1} 帧就在开头", screen.titleOf(61))
            }
        }
    }

    /** 骨架屏要等新内容显出来再退下，中间不能露出空白的底色 */
    @Test
    fun theSkeletonStaysUntilTheFirstBatchAppears() {
        forEachKind { each, screen ->
            screen.settle()
            fun paintedPixels(): Int {
                val bitmap = screen.renderToBitmap()
                val background = bitmap.getPixel(2, 2)
                return (0 until 800 step 8).sumOf { x ->
                    (0 until 1720 step 8).count { y -> bitmap.getPixel(x, y) != background }
                }
            }
            val skeleton = paintedPixels()
            feed = loaded(works(1..60))
            repeat(20) { frame ->
                screen.frames(1)
                val painted = paintedPixels()
                assertTrue(
                    "$each 第 ${frame + 1} 帧只剩 $painted 个点有内容，骨架屏有 $skeleton 个",
                    painted > skeleton / 2,
                )
            }
            screen.settle()
            assertNull("$each 骨架屏退下了", screen.findUnmergedContentDescription("正在加载…"))
        }
    }

    /** 换账号这类操作会换掉整个列表状态，批次重新从 1 数起 */
    @Test
    fun aListStartedOverReturnsToTheTop() {
        forEachKind { each, screen ->
            feed = loaded(works(1..60))
            screen.settle()
            screen.dragVertically(1300f, 200f)
            assertNull(screen.titleOf(1))
            feed = PagedFeedState(uiState = UiState.Loading)
            screen.settle()
            feed = loaded(works(61..120), batch = 1)
            repeat(5) { frame ->
                screen.frames(1)
                assertNotNull("$each 重新开始后第 ${frame + 1} 帧就在开头", screen.titleOf(61))
            }
        }
    }

    /** 回收前刷新过，批次数到了 3；恢复后重新从 1 数起，不能当成换了一批 */
    @Test
    fun aRestoredListStaysWhereItWas() {
        for (each in Kind.entries) {
            kind = each
            val before = SaveableStateRegistry(null) { true }
            var positions = emptyMap<Int, Rect?>()
            feed = loaded(works(1..60), batch = 3)
            onRestoredFeed(before) { screen ->
                screen.dragVertically(1300f, 200f)
                positions = screen.shown(4..60).take(4).associateWith { screen.titleOf(it) }
                assertNull(screen.titleOf(1))
                saved = before.saveCopy()
            }
            feed = PagedFeedState()
            onRestoredFeed(SaveableStateRegistry(saved) { true }) { screen ->
                feed = loaded(works(1..60), batch = 1)
                screen.settle()
                assertEquals("$each", positions, positions.keys.associateWith { screen.titleOf(it) })
            }
        }
    }

    @Test
    fun theInsertedRowTakesTheFullWidthBetweenTwoWorks() {
        insertion = FeedInsertion("2") { AwaraText("上次看到这里") }
        forEachKind { each, screen ->
            feed = loaded(works(1..20))
            screen.settle()
            val row = screen.findText("上次看到这里")!!.boundsInRoot
            assertTrue("$each 第 1 部在上面", screen.titleOf(1)!!.bottom <= row.top)
            for (id in 2..3) assertTrue("$each 第 $id 部在下面", screen.titleOf(id)!!.top >= row.bottom)
        }
    }

    @Test
    fun theInsertedRowKeepsItsPlaceWhenWorksAreHidden() {
        val all = (1..6).toList()
        fun order(target: Int, visible: Collection<Int>, mode: BrowseMode = BrowseMode.Paged): List<String> {
            val works = all.map { Work(it, "甲") }
            return feedEntries(
                    feed = loaded(works, mode),
                    visible = works.filter { it.id in visible },
                    insertion = FeedInsertion("$target") {},
                    keyOf = { "${it.id}" },
                )
                .map { if (it is FeedEntry.Insertion) "插入的一行" else it.key }
        }
        val row = "插入的一行"
        val tail = FeedEntry.Tail.key
        assertEquals("没有新作品时在最上面", listOf(row, "1", "2", "3", "4", "5", "6"), order(1, all))
        assertEquals("目标被过滤", listOf("1", "2", row, "5", "6"), order(4, listOf(1, 2, 5, 6)))
        assertEquals("目标和后面的都被过滤", listOf("1", "2", row), order(4, listOf(1, 2)))
        assertEquals("目标不在列表里", listOf("1", "2", "3", "4", "5", "6"), order(9, all))
        val waterfall = BrowseMode.Waterfall
        assertEquals("瀑布的末尾永远在最后", listOf("1", "2", row, tail), order(4, listOf(1, 2), waterfall))
        assertEquals("一部都不剩时只有末尾", listOf(tail), order(4, emptyList(), waterfall))
    }

    @Test
    fun imagesKeepTheirOwnProportions() = onFeed { screen ->
        kind = Kind.Images
        val wide = Work(1, "甲").image(width = 200, height = 100)
        val tall = Work(2, "甲").image(width = 100, height = 150)
        assertEquals(2f, wide.coverRatio)
        assertEquals("比例已知用大图，小图是裁过的", "https://i.iwara.tv/image/large/f/f.jpg", tall.listCover())
        val unknown = Work(3, "甲").image(width = null, height = null)
        assertNull(unknown.coverRatio)
        assertEquals("https://i.iwara.tv/image/thumbnail/f/f.jpg", unknown.listCover())
        assertNull("还没处理完的视频没有封面", Work(1, "甲").video().listCover())
    }

    /** 手机的时钟常常比服务器慢几秒 */
    @Test
    fun aWorkFromTheNearFutureWasJustPublished() {
        val now = Instant.now()
        runCompose({ Themed { AwaraText(formatPublishedAgo(now.plusSeconds(5), now)) } }) { screen ->
            assertNotNull(screen.findText("刚刚"))
        }
    }

    /** 点赞过万的作品，时间也要完整显示 */
    @Test
    fun oldWorksShowHowLongAgoWithoutBeingCutOff() {
        val ages =
            listOf(0L to "刚刚", 1L to "1 天前", 6L to "6 天前", 7L to "1 周前", 29L to "4 周前", 30L to "1 个月前") +
                listOf(364L to "11 个月前", 365L to "1 年前", 4_000L to "10 年前")
        for (each in listOf(Kind.Cards, Kind.Rows)) {
            for ((days, text) in ages) {
                kind = each
                feed = loaded(listOf(Work(1, "甲", days)))
                onFeed { screen ->
                    val shown = if (each == Kind.Cards) text else "12.3K\u2003$text"
                    assertNotNull("$each 第 $days 天写成 $text", screen.findUnmergedText(shown))
                    assertFalse("$each 「$shown」被截断", screen.textLayout(shown).isLineEllipsized(0))
                }
            }
        }
    }

    @Test
    fun tappingAWorkOpensIt() {
        forEachKind { each, screen ->
            feed = loaded(works(1..6))
            screen.settle()
            val target = screen.titleOf(3)!!.center
            screen.press(target.x, target.y).lift()
            screen.settle()
            assertEquals("$each", "3", opened)
        }
    }

    @Test
    fun tappingTheAuthorOpensTheirProfile() {
        forEachKind { each, screen ->
            feed = loaded(works(1..1, "甲") + Work(2, "乙", hasLeft = true))
            screen.settle()
            screen.clickText("甲")
            assertEquals("$each", "主页 甲", opened)
            screen.clickText("乙")
            assertEquals("$each 注销的人没有主页，和点作品一样", "2", opened)
        }
    }

    private fun ComposeTestScreen.likes(count: String, including: Boolean): Boolean {
        val shown = if (including) "$count 人喜欢，包括你" else "$count 人喜欢"
        // 单列里和发布时间念在一起
        return listOf(shown, "$shown，刚刚").any { findUnmergedContentDescription(it) != null }
    }

    /** 列表里认得出喜欢过的。在详情页改了，列表跟着变，不用刷新 */
    @Test
    fun likedWorksStandOutAndFollowWhatWasTappedElsewhere() {
        for (each in listOf(Kind.Cards, Kind.Rows)) {
            kind = each
            account = loggedIn()
            likeChanges.clear()
            feed = loaded(listOf(Work(1, "甲", isLiked = true)))
            onFeed { screen ->
                assertTrue("$each 网站说喜欢过", screen.likes("12.3K", including = true))

                likeChanges.record("1", liked = false)
                screen.settle()
                assertTrue("$each 取消了", screen.likes("12.3K", including = false))

                likeChanges.record("1", liked = true)
                screen.settle()
                assertTrue("$each 又喜欢了", screen.likes("12.3K", including = true))

                account = guest()
                screen.settle()
                assertTrue("$each 没登录就都不算", screen.likes("12.3K", including = false))
            }
        }
    }

    @Test
    fun wideScreensNeverHaveFewerColumnsThanTheOldList() {
        val old = DynamicStaggeredGridCells()
        for (width in 320..1600) {
            val before =
                with(old) { Density(1f).calculateCrossAxisCellSizes(width - 16, spacing = 8) }.size
            assertTrue(
                "$width dp 宽时旧列表 $before 列，现在 ${cardColumns(width.dp)} 列",
                cardColumns(width.dp) >= before,
            )
        }
        assertEquals("手机竖屏", 2, cardColumns(360.dp))
        assertEquals("手机竖屏单列", 1, rowColumns(411.dp))
        assertEquals("平板单列列表", 2, rowColumns(800.dp))
    }
}
