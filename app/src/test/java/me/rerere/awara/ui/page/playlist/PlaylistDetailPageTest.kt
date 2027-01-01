package me.rerere.awara.ui.page.playlist

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.lifecycle.SavedStateHandle
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.request.SuccessResult
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import me.rerere.awara.data.SettingKeys
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.PlaylistPager
import me.rerere.awara.data.entity.PlaylistThumbnail
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.coverUrl
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.VideoListLayout
import me.rerere.awara.ui.component.iwara.listCover
import me.rerere.awara.ui.page.SitePageTestBase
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DETAIL_PAGE_SIZE = 32
private const val PLAYLIST_TITLE = "精选舞台合集"

/** 播单详情页：顶部拼图与标题交接、翻页留头部在上方、工具行下拉不动、单双列、瀑布、黑名单与进程恢复。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class PlaylistDetailPageTest : SitePageTestBase() {
    private var totalVideos = 70
    private var blockedEverySecond = false
    private var playlistThumbnail: PlaylistThumbnail? = null
    private val pageRequests = mutableListOf<Int>()

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "getPlaylist" -> {
                val id = arguments[0] as String
                val page = arguments[1] as Int
                pageRequests += page + 1
                playlistPage(id, page)
            }
            else -> error("没有准备 $method")
        }

    private fun playlistPage(id: String, page: Int): PlaylistPager {
        val start = page * DETAIL_PAGE_SIZE
        val count = (totalVideos - start).coerceIn(0, DETAIL_PAGE_SIZE)
        val videos =
            List(count) { offset ->
                val index = start + offset
                val authorId = if (blockedEverySecond && index % 2 == 0) "blocked" else "author"
                video(index, authorId)
            }
        val playlist =
            Playlist(
                id = id,
                numVideos = totalVideos,
                title = PLAYLIST_TITLE,
                user = user("owner"),
                added = null,
                thumbnail = playlistThumbnail,
            )
        return PlaylistPager(
            count = totalVideos,
            limit = DETAIL_PAGE_SIZE,
            page = page,
            results = videos,
            playlist = playlist,
        )
    }

    private fun video(index: Int, authorId: String) =
        Video(
            id = "pl_video_$index",
            title = "播单视频 $index",
            liked = false,
            numComments = 0,
            numLikes = 20 + index,
            numViews = 100,
            body = null,
            createdAt = Instant.EPOCH - Duration.ofHours(index.toLong()),
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = user(authorId),
            tags = emptyList(),
            private = false,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = null,
            fileUrl = null,
            thumbnail = 0,
        )

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle(mapOf("id" to "pl_1"))) =
        PlaylistDetailVM(handle, mediaRepo, browseMode, blocklist)

    private fun onPage(
        vm: PlaylistDetailVM = viewModel(),
        saved: Map<String, List<Any?>>? = null,
        reducedMotion: Boolean = true,
        dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
        coverOf: (Video) -> Any? = Video::listCover,
        block: (ComposeTestScreen, SaveableStateRegistry) -> Unit,
    ) {
        val registry = SaveableStateRegistry(saved) { true }
        runCompose(
            content = {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    Themed(reducedMotion = reducedMotion) {
                        PlaylistDetailPage(vm = vm, coverOf = coverOf)
                    }
                }
            },
            dispatcher = dispatcher,
        ) { screen ->
            block(screen, registry)
        }
    }

    private fun installColorImageLoader(colorOf: (Any) -> Int?) {
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components {
                    add { chain ->
                        val color = colorOf(chain.request.data)
                        if (color != null) {
                            val bitmap =
                                Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
                                    eraseColor(color)
                                }
                            SuccessResult(
                                BitmapDrawable(app.resources, bitmap),
                                chain.request,
                                DataSource.MEMORY,
                            )
                        } else {
                            chain.proceed(chain.request)
                        }
                    }
                }
                .build()
        )
    }

    private fun ComposeTestScreen.mosaicQuadrantColors(): List<Int> {
        val bitmap = renderToBitmap()
        val density = density()
        val sizePx = 180f * density
        val bottom = requireNotNull(topOf(PLAYLIST_TITLE)) - 16f * density
        val top = bottom - sizePx
        val left = (bitmap.width - sizePx) / 2f
        val centers =
            listOf(
                left + sizePx * 0.25f to top + sizePx * 0.25f,
                left + sizePx * 0.75f to top + sizePx * 0.25f,
                left + sizePx * 0.25f to top + sizePx * 0.75f,
                left + sizePx * 0.75f to top + sizePx * 0.75f,
            )
        return centers.map { (x, y) -> bitmap.getPixel(x.toInt(), y.toInt()) }
    }

    private fun ComposeTestScreen.topOf(text: String): Float? =
        findUnmergedText(text)?.positionInRoot?.y

    @Test
    fun headerShowsAuthorAndCountAndTopBarTakesOverTitleAfterScroll() = onPage { screen, _ ->
        assertNotNull(screen.findText("名字owner\u2003共 70 个视频"))
        assertNotNull(screen.findText("70 个视频"))
        assertNotNull(screen.findText("瀑布"))
        assertNotNull(screen.findText("分页"))
        val initialTitleY = requireNotNull(screen.topOf(PLAYLIST_TITLE))
        assertTrue("初始标题在头部拼图下方", initialTitleY > 300f)

        // 把头部向上滚走
        screen.dragVertically(1400f, 300f)
        screen.settle()
        val collapsedTitleY = requireNotNull(screen.topOf(PLAYLIST_TITLE))
        assertTrue("头部滑走后标题显示在顶栏里", collapsedTitleY < 120f)
    }

    @Test
    fun turningPageReturnsToListStartWhileKeepingHeaderCollapsedAndBackToTopExpandsHeader() =
        onPage { screen, _ ->
            // 先把头部滑走并滚过几排视频
            screen.dragVertically(1400f, 200f)
            screen.dragVertically(1400f, 300f)
            screen.settle()
            assertTrue("翻页前头部已滑走", requireNotNull(screen.topOf(PLAYLIST_TITLE)) < 120f)

            // 翻到第 2 页：列表回到开头（播单视频 32），但头部留在上面、顶栏仍显示播单名称
            screen.clickContentDescription("下一页")
            screen.settle()
            assertNotNull("回到第 2 页列表开头", screen.findText("播单视频 32"))
            assertNotNull("工具行紧贴顶栏下方露出", screen.findText("70 个视频"))
            assertTrue("翻页后头部仍留在上面", requireNotNull(screen.topOf(PLAYLIST_TITLE)) < 120f)

            // 点回顶按钮：头部重新展开回到页面最顶部
            screen.clickContentDescription("回到顶部")
            screen.settle()
            assertTrue("点回顶后头部展开露出", requireNotNull(screen.topOf(PLAYLIST_TITLE)) > 300f)
        }

    @Test
    fun pullingRefreshKeepsToolRowInPlaceWhileMovingOnlyTheList() {
        onPage { screen, _ ->
            held += "getPlaylist"
            val toolBoundsBefore = requireNotNull(screen.findText("70 个视频")).boundsInRoot
            val listItemBefore = requireNotNull(screen.topOf("播单视频 0"))

            val finger = screen.press(400f, 1000f)
            finger.moveTo(400f, 1650f, steps = 20)
            finger.lift()
            screen.settle()

            val listItemDuring = requireNotNull(screen.topOf("播单视频 0"))
            assertTrue("下拉刷新时列表往下走", listItemDuring > listItemBefore + 10f)
            assertEquals(
                "下拉刷新时工具行保持原地不动",
                toolBoundsBefore,
                requireNotNull(screen.findText("70 个视频")).boundsInRoot,
            )

            answer("getPlaylist", playlistPage("pl_1", 0))
            screen.settle()
            assertEquals("刷完后列表回到原位", listItemBefore, requireNotNull(screen.topOf("播单视频 0")), 1f)
        }
    }

    @Test
    fun followsVideoListLayoutAndSharesBrowseModeWithWaterfallLoading() {
        DefaultSettingsMmkv.ints[SettingKeys.VIDEO_LIST_LAYOUT] = VideoListLayout.Cards.value
        onPage { screen, _ ->
            val card0Left = requireNotNull(screen.findUnmergedText("播单视频 0")).boundsInRoot.left
            val card1Left = requireNotNull(screen.findUnmergedText("播单视频 1")).boundsInRoot.left
            assertTrue("双列卡片并排显示", card1Left > card0Left + 100f)
        }

        DefaultSettingsMmkv.ints[SettingKeys.VIDEO_LIST_LAYOUT] = VideoListLayout.Rows.value
        onPage { screen, _ ->
            val row0Left = requireNotNull(screen.findUnmergedText("播单视频 0")).boundsInRoot.left
            val row1Left = requireNotNull(screen.findUnmergedText("播单视频 1")).boundsInRoot.left
            assertEquals("单列列表纵向对齐", row0Left, row1Left, 2f)

            // 切到瀑布模式后共享设置更新，滑到末尾自动续载第 2 页
            screen.clickText("瀑布")
            screen.settle()
            assertEquals(BrowseMode.Waterfall, browseMode.mode.value)
            repeat(12) {
                if (2 in pageRequests) return@repeat
                screen.dragVertically(1400f, 150f)
                screen.settle()
            }
            assertTrue("瀑布模式自动续加载第 2 页", 2 in pageRequests)
        }
    }

    @Test
    fun blocklistSupportsBothHideAndFoldModes() {
        blockedEverySecond = true
        blocklist.block(user("blocked"))
        blocklist.setHidesContent(true)
        onPage { screen, _ ->
            assertNull("完全隐藏时不显示被拉黑作者的视频", screen.findText("播单视频 0"))
            assertNotNull("可见作者正常显示", screen.findText("播单视频 1"))

            blocklist.setHidesContent(false)
            screen.settle()
            assertNotNull("非完全隐藏时显示占位卡片", screen.findText("已拉黑用户的视频"))
            assertNull("占位不露原视频标题", screen.findText("播单视频 0"))
            screen.clickText("已拉黑用户的视频")
            screen.settle()
            assertEquals("video/{id}?width={width}&height={height}" to "pl_video_0", destination())
        }
    }

    @Test
    fun emptyPlaylistKeepsHeaderAndShowsEmptyState() {
        totalVideos = 0
        onPage { screen, _ ->
            assertNotNull("空播单保留标题", screen.findText(PLAYLIST_TITLE))
            assertNotNull("空播单保留作者和总数", screen.findText("名字owner\u2003共 0 个视频"))
            assertNotNull("空播单显示专属空状态", screen.findText("这个播单里还没有视频"))
        }
    }

    @Test
    fun restoresPageHeaderStateAndPositionAfterReturnAndProcessDeath() {
        val handle = SavedStateHandle(mapOf("id" to "pl_1"))
        lateinit var saved: Map<String, List<Any?>>
        lateinit var anchoredTitle: String
        var anchoredTop = 0f

        onPage(viewModel(handle)) { screen, registry ->
            screen.dragVertically(1400f, 200f)
            screen.settle()
            screen.clickContentDescription("下一页")
            screen.settle()
            screen.dragVertically(1400f, 400f)
            screen.settle()

            anchoredTitle =
                (32 until 64)
                    .map { "播单视频 $it" }
                    .first { screen.topOf(it)?.let { y -> y > 300f } == true }
            anchoredTop = requireNotNull(screen.topOf(anchoredTitle))

            // 打开作品再返回，页码、头部收起态与滚动位置均保留
            screen.clickText(anchoredTitle)
            screen.settle()
            assertEquals("video/{id}?width={width}&height={height}", destination().first)
            router.popBackStack()
            screen.settle()
            assertEquals("返回后列表仍在原处", anchoredTop, requireNotNull(screen.topOf(anchoredTitle)), 1.5f)
            assertTrue("返回后头部仍收起", requireNotNull(screen.topOf(PLAYLIST_TITLE)) < 120f)

            saved = registry.saveCopy()
        }

        pageRequests.clear()
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        onPage(viewModel(restoredHandle), saved) { screen, _ ->
            assertEquals("进程回收后直接恢复第 2 页", listOf(2), pageRequests)
            assertEquals("进程回收后列表仍在原处", anchoredTop, requireNotNull(screen.topOf(anchoredTitle)), 1.5f)
            assertTrue("进程回收后头部保持收起、顶栏显示播单名", requireNotNull(screen.topOf(PLAYLIST_TITLE)) < 120f)
        }
    }

    @Test
    fun failedInitialLoadShowsTopBarFallbackAndCanRetry() {
        failing += "getPlaylist"
        onPage { screen, _ ->
            assertNotNull("首次加载失败时顶栏回退显示「播单」", screen.findText("播单"))
            assertNotNull(screen.findText("加载失败"))
            assertFalse("失败态不显示未加载的头部", screen.findText(PLAYLIST_TITLE) != null)

            failing.clear()
            screen.clickText("重试")
            screen.settle()
            assertNotNull(screen.findText(PLAYLIST_TITLE))
            assertNotNull(screen.findText("播单视频 0"))
        }
    }

    @Test
    fun interruptingBackToTopHeaderExpandLetsFingerTakeOver() =
        onPage(reducedMotion = false) { screen, _ ->
            // 先把头部滑走
            screen.dragVertically(1400f, 200f)
            screen.settle()
            assertTrue("回顶前头部已收起", requireNotNull(screen.topOf(PLAYLIST_TITLE)) < 120f)

            // 点回顶后只走约 80ms，半路按住往上推，展开动画必须被打断且头部留在收起态
            screen.clickContentDescription("回到顶部")
            screen.frames(5)
            screen.dragVertically(1400f, 300f)
            screen.settle()
            assertTrue("半路反向拖动打断展开后头部留在上方", requireNotNull(screen.topOf(PLAYLIST_TITLE)) < 120f)
        }

    @Test
    fun shortPlaylistHeaderFlingStopsImmediatelyWhenPressed() {
        for (count in listOf(0, 1)) {
            totalVideos = count
            onPage(reducedMotion = false, dispatcher = Dispatchers.Main) { screen, _ ->
                val titleBefore = requireNotNull(screen.topOf(PLAYLIST_TITLE))
                val fling = screen.press(400f, titleBefore - 80f)
                fling.moveTo(400f, titleBefore - 220f, steps = 4)
                fling.liftAt(400f, titleBefore - 290f)
                screen.frames(2)

                val midY = requireNotNull(screen.topOf(PLAYLIST_TITLE))
                val catchFinger = screen.press(400f, (midY - 60f).coerceAtLeast(150f))
                val caughtY = requireNotNull(screen.topOf(PLAYLIST_TITLE))
                assertTrue(
                    "视频数为 $count 时按住瞬间头部应仍在半路（caughtY=$caughtY, before=$titleBefore）",
                    caughtY in 180f..(titleBefore - 100f),
                )
                catchFinger.hold(320)
                val heldY = requireNotNull(screen.topOf(PLAYLIST_TITLE))
                catchFinger.lift()

                assertEquals(
                    "视频数为 $count 时按住甩动中的头部应立即停下",
                    caughtY,
                    heldY,
                    2f,
                )
            }
        }
    }

    @Test
    fun mosaicRendersFirstFourVisibleCoversAndSkipsBlockedAuthors() {
        val coverColors =
            mapOf(
                "cover://pl_video_0" to Color.RED,
                "cover://pl_video_1" to Color.GREEN,
                "cover://pl_video_2" to Color.BLUE,
                "cover://pl_video_3" to Color.YELLOW,
                "cover://pl_video_4" to Color.MAGENTA,
                "cover://pl_video_5" to Color.CYAN,
                "cover://pl_video_6" to Color.DKGRAY,
                "cover://pl_video_7" to Color.LTGRAY,
            )
        installColorImageLoader { coverColors[it] }

        onPage(coverOf = { "cover://${it.id}" }) { screen, _ ->
            assertEquals(
                "拼图四格应显示前 4 个视频封面",
                listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW),
                screen.mosaicQuadrantColors(),
            )
        }

        blockedEverySecond = true
        blocklist.block(user("blocked"))
        blocklist.setHidesContent(false)
        onPage(coverOf = { "cover://${it.id}" }) { screen, _ ->
            assertEquals(
                "拼图应跳过黑名单作者（含折叠模式）并顺延取可见作者封面",
                listOf(Color.GREEN, Color.YELLOW, Color.CYAN, Color.LTGRAY),
                screen.mosaicQuadrantColors(),
            )
        }
    }

    private fun defaultPlaylistThumbnail() =
        PlaylistThumbnail(
            file =
                File(
                    id = "playlist_thumb",
                    mime = "video/mp4",
                    name = "thumb.mp4",
                    path = "",
                    type = "video",
                    duration = 60,
                ),
            thumbnail = 0,
        )

    @Test
    fun processDeathRestoreOnLaterPageUsesPlaylistCoverUntilPageOneLoads() {
        playlistThumbnail = defaultPlaylistThumbnail()
        val playlistCover =
            requireNotNull(
                Playlist("pl_1", totalVideos, PLAYLIST_TITLE, user("owner"), null, playlistThumbnail)
                    .coverUrl()
            )
        val coverColors =
            mapOf(
                playlistCover to Color.CYAN,
                "cover://pl_video_0" to Color.RED,
                "cover://pl_video_1" to Color.GREEN,
                "cover://pl_video_2" to Color.BLUE,
                "cover://pl_video_3" to Color.YELLOW,
                "cover://pl_video_32" to Color.MAGENTA,
                "cover://pl_video_33" to Color.MAGENTA,
                "cover://pl_video_34" to Color.MAGENTA,
                "cover://pl_video_35" to Color.MAGENTA,
            )
        installColorImageLoader { coverColors[it] }

        val handle = SavedStateHandle(mapOf("id" to "pl_1", "playlist.page" to 2))
        onPage(vm = viewModel(handle), coverOf = { "cover://${it.id}" }) { screen, _ ->
            assertEquals(
                "进程回收恢复到第 2 页时应先用播单自身封面，不用第 2 页视频凑拼图",
                List(4) { Color.CYAN },
                screen.mosaicQuadrantColors(),
            )

            screen.clickContentDescription("上一页")
            screen.settle()
            assertEquals(
                "翻回第 1 页后切换为前 4 个视频的封面拼图",
                listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW),
                screen.mosaicQuadrantColors(),
            )
        }
    }

    @Test
    fun waterfallProcessDeathRestoreShowsFirstPageMosaicAndKeepsItWhenLoadingMore() {
        playlistThumbnail = defaultPlaylistThumbnail()
        val playlistCover =
            requireNotNull(
                Playlist("pl_1", totalVideos, PLAYLIST_TITLE, user("owner"), null, playlistThumbnail)
                    .coverUrl()
            )
        val coverColors =
            mapOf(
                playlistCover to Color.CYAN,
                "cover://pl_video_0" to Color.RED,
                "cover://pl_video_1" to Color.GREEN,
                "cover://pl_video_2" to Color.BLUE,
                "cover://pl_video_3" to Color.YELLOW,
                "cover://pl_video_32" to Color.MAGENTA,
                "cover://pl_video_64" to Color.DKGRAY,
            )
        installColorImageLoader { coverColors[it] }
        browseMode.select(BrowseMode.Waterfall)

        val handle = SavedStateHandle(mapOf("id" to "pl_1", "playlist.page" to 2))
        onPage(vm = viewModel(handle), coverOf = { "cover://${it.id}" }) { screen, _ ->
            assertEquals(listOf(1, 2), pageRequests.sorted())
            assertEquals(
                "瀑布模式恢复到第 2 页时应直接显示第 1 页前 4 个视频的封面拼图",
                listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW),
                screen.mosaicQuadrantColors(),
            )

            repeat(20) {
                if (3 in pageRequests) return@repeat
                screen.dragVertically(1400f, 150f)
                screen.settle()
            }
            assertTrue("瀑布模式续载第 3 页", 3 in pageRequests)
            screen.clickContentDescription("回到顶部")
            screen.settle()
            assertEquals(
                "续载第 3 页后头部拼图仍保持第 1 页前 4 个视频",
                listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW),
                screen.mosaicQuadrantColors(),
            )
        }
    }
}
