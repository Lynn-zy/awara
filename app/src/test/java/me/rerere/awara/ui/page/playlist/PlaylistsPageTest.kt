package me.rerere.awara.ui.page.playlist

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.lifecycle.SavedStateHandle
import java.time.Instant
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.page.SitePageTestBase
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.style.saveCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PLAYLISTS_PAGE_SIZE = 32

/** 播单列表页：自己的和别人的播单入口、点击跳转详情、空态、错误重试、多页翻页与系统回收恢复。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class PlaylistsPageTest : SitePageTestBase() {
    private var totalPlaylists = 4
    private val playlistRequests = mutableListOf<Pair<String, Int>>()
    private val profileRequests = mutableListOf<String>()

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "getProfile" -> {
                val username = arguments[0] as String
                profileRequests += username
                ProfileDto(
                    body = null,
                    updatedAt = Instant.EPOCH,
                    header = null,
                    user = user("resolved_$username"),
                )
            }
            "getPlaylists" -> {
                val query = arguments[0] as Map<*, *>
                val userId = query["user"].toString()
                val page = query["page"].toString().toInt()
                playlistRequests += userId to (page + 1)
                val start = page * PLAYLISTS_PAGE_SIZE
                val count = (totalPlaylists - start).coerceIn(0, PLAYLISTS_PAGE_SIZE)
                val items =
                    List(count) { offset ->
                        val index = start + offset
                        Playlist(
                            id = "pl_$index",
                            numVideos = index + 5,
                            title = "播单 $index",
                            user = user(userId),
                            added = null,
                        )
                    }
                Pager(totalPlaylists, PLAYLISTS_PAGE_SIZE, page, items)
            }
            else -> error("没有准备 $method")
        }

    private fun viewModel(handle: SavedStateHandle) =
        PlaylistsVM(handle, mediaRepo, UserRepo(api), browseMode)

    private fun onPage(
        vm: PlaylistsVM,
        saved: Map<String, List<Any?>>? = null,
        block: (ComposeTestScreen, SaveableStateRegistry) -> Unit,
    ) {
        val registry = SaveableStateRegistry(saved) { true }
        runCompose(
            content = {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    Themed { PlaylistsPage(vm) }
                }
            }
        ) { screen ->
            block(screen, registry)
        }
    }

    @Test
    fun listsOwnPlaylistsAndNavigatesToDetail() {
        val vm = viewModel(SavedStateHandle(mapOf("userId" to "me")))
        onPage(vm) { screen, _ ->
            assertNotNull(screen.findText("播单 0"))
            assertNotNull(screen.findText("共 5 个视频"))
            assertEquals(listOf("me" to 1), playlistRequests)
            assertNull("一页以内不显示页码条", screen.findContentDescription("下一页"))

            screen.clickText("播单 1")
            screen.settle()
            assertEquals("playlist/{id}" to "pl_1", destination())
        }
    }

    @Test
    fun resolvesOtherUsersPlaylistsByUsernameRoute() {
        val vm = viewModel(SavedStateHandle(mapOf("username" to "kuro")))
        onPage(vm) { screen, _ ->
            assertNotNull(screen.findText("播单 0"))
            assertEquals(listOf("kuro"), profileRequests)
            assertEquals(listOf("resolved_kuro" to 1), playlistRequests)
        }
    }

    @Test
    fun emptyPlaylistsShowsDedicatedEmptyMessage() {
        totalPlaylists = 0
        val vm = viewModel(SavedStateHandle(mapOf("userId" to "me")))
        onPage(vm) { screen, _ ->
            assertNotNull(screen.findText("还没有播单"))
        }
    }

    @Test
    fun failedLoadCanRetryAndPullRefreshUpdatesList() {
        failing += "getPlaylists"
        val vm = viewModel(SavedStateHandle(mapOf("userId" to "me")))
        onPage(vm) { screen, _ ->
            assertNotNull(screen.findText("加载失败"))
            failing.clear()
            screen.clickText("重试")
            screen.settle()
            assertNotNull(screen.findText("播单 0"))

            totalPlaylists = 6
            val finger = screen.press(400f, 500f)
            finger.moveTo(400f, 1200f, steps = 20)
            finger.lift()
            screen.settle()
            assertNotNull(screen.findText("播单 5"))
        }
    }

    @Test
    fun multiPagePlaylistsRestoresPageAndPositionAfterProcessDeath() {
        totalPlaylists = 70
        val handle = SavedStateHandle(mapOf("username" to "kuro"))
        lateinit var saved: Map<String, List<Any?>>
        var restoredItem = ""
        var restoredTop = 0f

        onPage(viewModel(handle)) { screen, registry ->
            screen.clickContentDescription("下一页")
            screen.settle()
            assertNotNull(screen.findText("播单 32"))
            screen.dragVertically(1300f, 200f)
            screen.settle()
            restoredItem =
                (32 until 64)
                    .map { "播单 $it" }
                    .first { screen.findUnmergedText(it)?.positionInRoot?.y?.let { y -> y > 300f } == true }
            restoredTop = screen.findUnmergedText(restoredItem)!!.positionInRoot.y
            saved = registry.saveCopy()
        }

        profileRequests.clear()
        playlistRequests.clear()
        val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        onPage(viewModel(restoredHandle), saved) { screen, _ ->
            assertTrue("系统回收恢复时复用已解析用户 ID", profileRequests.isEmpty())
            assertEquals(listOf("resolved_kuro" to 2), playlistRequests)
            val actualTop = requireNotNull(screen.findUnmergedText(restoredItem)).positionInRoot.y
            assertEquals("恢复后回到原位置", restoredTop, actualTop, 1.5f)
        }
    }
}
