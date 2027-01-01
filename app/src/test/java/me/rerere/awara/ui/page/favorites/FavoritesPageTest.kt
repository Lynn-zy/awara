package me.rerere.awara.ui.page.favorites

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.lifecycle.SavedStateHandle
import java.time.Duration
import java.time.Instant
import me.rerere.awara.data.SettingKeys
import me.rerere.awara.data.entity.FavoriteImage
import me.rerere.awara.data.entity.FavoriteVideo
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.VideoListLayout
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

private const val FAV_PAGE_SIZE = 32

/** 最爱页：视频/图片双标签切换与独立位置页码、喜欢状态实时同步、下拉不动标签工具行、黑名单、空态与进程恢复。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class FavoritesPageTest : SitePageTestBase() {
    private var videoIds = (0 until 70).toMutableList()
    private var imageIds = (0 until 50).toMutableList()
    private var blockedEverySecond = false
    private val requests = mutableListOf<String>()

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "getFavoriteVideos" -> {
                val page = arguments[0] as Int
                requests += "video ${page + 1}"
                favoriteVideosPage(page)
            }
            "getFavoriteImages" -> {
                val page = arguments[0] as Int
                requests += "image ${page + 1}"
                favoriteImagesPage(page)
            }
            else -> error("没有准备 $method")
        }

    private fun favoriteVideosPage(page: Int): Pager<FavoriteVideo> {
        val slice = videoIds.drop(page * FAV_PAGE_SIZE).take(FAV_PAGE_SIZE)
        val items =
            slice.map { index ->
                val authorId = if (blockedEverySecond && index % 2 == 0) "blocked" else "author"
                // 故意传 liked=false 模拟服务端嵌套对象未回填 liked，校验 VM 会规范化为已喜欢
                FavoriteVideo(
                    id = index,
                    createdAt = Instant.EPOCH,
                    user = user("me"),
                    video =
                        Video(
                            id = "fav_video_$index",
                            title = "最爱视频 $index",
                            liked = false,
                            numComments = 0,
                            numLikes = 10 + index,
                            numViews = 0,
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
                        ),
                )
            }
        return Pager(videoIds.size, FAV_PAGE_SIZE, page, items)
    }

    private fun favoriteImagesPage(page: Int): Pager<FavoriteImage> {
        val slice = imageIds.drop(page * FAV_PAGE_SIZE).take(FAV_PAGE_SIZE)
        val items =
            slice.map { index ->
                val authorId = if (blockedEverySecond && index % 2 == 0) "blocked" else "author"
                val file =
                    File("img_$index", "image/png", "img_$index.png", path = "", type = "image")
                FavoriteImage(
                    id = index,
                    createdAt = Instant.EPOCH,
                    user = user("me"),
                    image =
                        Image(
                            id = "fav_image_$index",
                            title = "最爱图片 $index",
                            liked = false,
                            numComments = 0,
                            numLikes = 20 + index,
                            numViews = 0,
                            body = null,
                            createdAt = Instant.EPOCH - Duration.ofHours(index.toLong()),
                            updatedAt = Instant.EPOCH,
                            deletedAt = null,
                            slug = null,
                            user = user(authorId),
                            tags = emptyList(),
                            numImages = 1,
                            rating = "general",
                            files = listOf(file),
                            thumbnail = file,
                        ),
                )
            }
        return Pager(imageIds.size, FAV_PAGE_SIZE, page, items)
    }

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
        FavoritesVM(handle, mediaRepo, browseMode, blocklist)

    private fun onFavorites(
        vm: FavoritesVM = viewModel(),
        saved: Map<String, List<Any?>>? = null,
        block: (ComposeTestScreen, SaveableStateRegistry) -> Unit,
    ) {
        logIn()
        val registry = SaveableStateRegistry(saved) { true }
        runCompose(
            content = {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    Themed { FavoritesPage(vm) }
                }
            }
        ) { screen ->
            block(screen, registry)
        }
    }

    private fun ComposeTestScreen.topOf(text: String): Float? =
        findUnmergedText(text)?.positionInRoot?.y

    private fun ComposeTestScreen.scrollAway(prefix: String, ids: IntRange): Pair<String, Float> {
        dragVertically(1400f, 300f)
        settle()
        val title =
            ids.map { "$prefix $it" }.first { topOf(it)?.let { y -> y > 400f } == true }
        return title to requireNotNull(topOf(title))
    }

    @Test
    fun tabsSwitchByTapAndSwipeAndKeepIndependentPageAndScrollPosition() =
        onFavorites { screen, _ ->
            assertNotNull(screen.findText("70 个视频"))
            screen.clickContentDescription("下一页")
            screen.settle()
            val videoPlace = screen.scrollAway("最爱视频", 32 until 64)

            // 左右滑动切到图片标签并震动一次
            haptics.vibrations.clear()
            screen.press(700f, 900f).apply { moveTo(100f, 900f) }.lift()
            screen.settle()
            assertEquals(listOf(HapticFeedbackType.SegmentTick), haptics.vibrations)
            assertNotNull("图片仍在第 1 页", screen.findText("最爱图片 0"))
            assertNotNull(screen.findText("50 张图片"))
            val imagePlace = screen.scrollAway("最爱图片", 0 until 32)

            // 切回视频：页码和位置都在原处
            screen.clickText("视频")
            screen.settle()
            assertEquals(
                "视频留在第 2 页原处",
                videoPlace.second,
                requireNotNull(screen.topOf(videoPlace.first)),
                1.5f,
            )

            // 切回图片并打开详情返回：位置仍在原处
            screen.clickText("图片")
            screen.settle()
            assertEquals(
                "图片留在原处",
                imagePlace.second,
                requireNotNull(screen.topOf(imagePlace.first)),
                1.5f,
            )
            screen.clickText(imagePlace.first)
            screen.settle()
            assertEquals("image/{id}", destination().first)
            router.popBackStack()
            screen.settle()
            assertEquals(
                "打开图片详情返回后位置不变",
                imagePlace.second,
                requireNotNull(screen.topOf(imagePlace.first)),
                1.5f,
            )
        }

    @Test
    fun unlikeInDetailUpdatesHeartWithoutJumpingAndDisappearsOnlyAfterPullRefresh() =
        onFavorites { screen, _ ->
            val beforeY = requireNotNull(screen.topOf("最爱视频 0"))
            assertNotNull("进入最爱页显示为已喜欢（粉红心形）", screen.findContentDescription("10 人喜欢，包括你"))

            // 模拟在详情页取消喜欢并返回
            mediaRepo.likeChanges.record("fav_video_0", false)
            screen.settle()

            assertNotNull("取消喜欢后不立即移除，列表不跳", screen.findText("最爱视频 0"))
            assertEquals("取消喜欢后卡片位置不跳", beforeY, requireNotNull(screen.topOf("最爱视频 0")), 1f)
            assertNull("心形不再是已喜欢", screen.findContentDescription("10 人喜欢，包括你"))
            assertNotNull("心形变回未喜欢且点赞数减 1", screen.findContentDescription("9 人喜欢"))

            // 服务端已删除该收藏，下拉刷新后消失
            videoIds.remove(0)
            val finger = screen.press(400f, 600f)
            finger.moveTo(400f, 1300f, steps = 20)
            finger.lift()
            screen.settle()

            assertNull("下拉刷新后取消喜欢的作品消失", screen.findText("最爱视频 0"))
            assertNotNull("新的第一条顶上", screen.findText("最爱视频 1"))
            assertNotNull("总数同步刷新", screen.findText("69 个视频"))
        }

    @Test
    fun pullingRefreshKeepsTabsAndToolRowStillWhileMovingOnlyTheList() = onFavorites { screen, _ ->
        held += "getFavoriteVideos"
        val tabBounds = requireNotNull(screen.findText("视频")).boundsInRoot
        val toolBounds = requireNotNull(screen.findText("70 个视频")).boundsInRoot
        val itemBefore = requireNotNull(screen.topOf("最爱视频 0"))

        val finger = screen.press(400f, 700f)
        finger.moveTo(400f, 1400f, steps = 20)
        finger.lift()
        screen.settle()

        assertTrue("列表往下走", requireNotNull(screen.topOf("最爱视频 0")) > itemBefore + 10f)
        assertEquals("标签栏不动", tabBounds, requireNotNull(screen.findText("视频")).boundsInRoot)
        assertEquals("工具行不动", toolBounds, requireNotNull(screen.findText("70 个视频")).boundsInRoot)

        answer("getFavoriteVideos", favoriteVideosPage(0))
        screen.settle()
        assertEquals("刷完收回原位", itemBefore, requireNotNull(screen.topOf("最爱视频 0")), 1f)
    }

    @Test
    fun videoFollowsListLayoutWhileImagesStayTwoColumnMasonry() {
        DefaultSettingsMmkv.ints[SettingKeys.VIDEO_LIST_LAYOUT] = VideoListLayout.Rows.value
        onFavorites { screen, _ ->
            val v0Left = requireNotNull(screen.findUnmergedText("最爱视频 0")).boundsInRoot.left
            val v1Left = requireNotNull(screen.findUnmergedText("最爱视频 1")).boundsInRoot.left
            assertEquals("单列设置下视频排成单列", v0Left, v1Left, 2f)

            screen.clickText("图片")
            screen.settle()
            val i0Left = requireNotNull(screen.findUnmergedText("最爱图片 0")).boundsInRoot.left
            val i1Left = requireNotNull(screen.findUnmergedText("最爱图片 1")).boundsInRoot.left
            assertTrue("单列设置下图片仍保持双列瀑布流", i1Left > i0Left + 100f)
        }
    }

    @Test
    fun blocklistSupportsHideAndFoldOnBothVideosAndImages() {
        blockedEverySecond = true
        blocklist.block(user("blocked"))
        blocklist.setHidesContent(true)
        onFavorites { screen, _ ->
            assertNull("完全隐藏时屏蔽视频不显示", screen.findText("最爱视频 0"))
            assertNotNull(screen.findText("最爱视频 1"))

            blocklist.setHidesContent(false)
            screen.settle()
            assertNotNull("非完全隐藏时视频显示占位", screen.findText("已拉黑用户的视频"))

            screen.clickText("图片")
            screen.settle()
            assertNotNull("非完全隐藏时图片显示占位", screen.findText("已拉黑用户的图片"))
            blocklist.setHidesContent(true)
            screen.settle()
            assertNull("完全隐藏时屏蔽图片不显示", screen.findText("最爱图片 0"))
            assertNotNull(screen.findText("最爱图片 1"))
        }
    }

    @Test
    fun emptyFavoritesShowsDedicatedEmptyStatePerTab() {
        videoIds.clear()
        imageIds.clear()
        onFavorites { screen, _ ->
            assertNotNull(screen.findText("还没有喜欢的视频"))
            screen.clickText("图片")
            screen.settle()
            assertNotNull(screen.findText("还没有喜欢的图片"))
        }
    }

    @Test
    fun restoresSelectedTabPageAndScrollAfterProcessDeathInPagedAndWaterfallModes() {
        val handle = SavedStateHandle()
        lateinit var saved: Map<String, List<Any?>>
        lateinit var imagePlace: Pair<String, Float>

        onFavorites(viewModel(handle)) { screen, registry ->
            screen.clickText("图片")
            screen.settle()
            screen.clickContentDescription("下一页")
            screen.settle()
            imagePlace = screen.scrollAway("最爱图片", 32 until 50)
            saved = registry.saveCopy()
        }

        requests.clear()
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        onFavorites(viewModel(restoredHandle), saved) { screen, _ ->
            assertEquals("恢复后直接加载视频第 1 页与图片第 2 页", listOf("video 1", "image 2"), requests)
            assertEquals(
                "恢复后停在图片第 2 页原处",
                imagePlace.second,
                requireNotNull(screen.topOf(imagePlace.first)),
                1.5f,
            )
            assertFalse("没有跳回视频标签", screen.findText("最爱视频 0") != null)
        }

        // 切到瀑布模式再验证一次共享设置与自动续载恢复
        browseMode.select(BrowseMode.Waterfall)
        val waterfallHandle = SavedStateHandle()
        lateinit var waterfallSaved: Map<String, List<Any?>>
        lateinit var videoPlace: Pair<String, Float>
        requests.clear()
        onFavorites(viewModel(waterfallHandle)) { screen, registry ->
            while ("video 2" !in requests) videoPlace = screen.scrollAway("最爱视频", 0 until 70)
            videoPlace = screen.scrollAway("最爱视频", 0 until 70)
            waterfallSaved = registry.saveCopy()
        }
        val loadedVideos = requests.filter { it.startsWith("video") }
        requests.clear()
        val restoredWaterfall =
            SavedStateHandle(waterfallHandle.keys().associateWith { waterfallHandle.get<Any>(it) })
        onFavorites(viewModel(restoredWaterfall), waterfallSaved) { screen, _ ->
            assertEquals("瀑布恢复把前面几页一起载回", loadedVideos, requests.filter { it.startsWith("video") })
            assertEquals(
                "瀑布恢复回到原处",
                videoPlace.second,
                requireNotNull(screen.topOf(videoPlace.first)),
                1.5f,
            )
        }
    }
}
