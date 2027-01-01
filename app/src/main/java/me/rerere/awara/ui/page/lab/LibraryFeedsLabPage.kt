package me.rerere.awara.ui.page.lab

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import me.rerere.awara.data.entity.FavoriteImage
import me.rerere.awara.data.entity.FavoriteVideo
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.PlaylistPager
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.page.favorites.FavoritesPage
import me.rerere.awara.ui.page.favorites.FavoritesVM
import me.rerere.awara.ui.page.playlist.PlaylistDetailPage
import me.rerere.awara.ui.page.playlist.PlaylistDetailVM
import me.rerere.awara.ui.page.playlist.PlaylistsPage
import me.rerere.awara.ui.page.playlist.PlaylistsVM
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.UserSessionStatus
import me.rerere.awara.ui.stores.UserStore
import me.rerere.awara.ui.stores.UserStoreState
import okhttp3.OkHttpClient
import org.koin.compose.koinInject

private const val LAB_FEED_DELAY_MS = 180L
private const val LAB_PAGE_LIMIT = 32

/** 播单列表、播单详情与最爱的实验室场景。 */
enum class LibraryFeedLabScene(val title: String) {
    Playlists("播单列表（5 个播单）"),
    PlaylistsEmpty("播单列表（空状态）"),
    PlaylistDetail("播单详情（42 个视频 · 四图拼图）"),
    PlaylistDetailEmpty("播单详情（空播单）"),
    Favorites("最爱（86 视频 / 40 图片 · 粉红心形）"),
    FavoritesEmpty("最爱（空状态）"),
}

/** 播单与最爱实验室入口页，供模拟器用假数据核对深浅主题与双风格视觉。 */
@Composable
fun LibraryFeedsLabPage(onOpen: (LibraryFeedLabScene) -> Unit, onBack: () -> Unit) {
    AwaraPage(topBar = { AwaraTopBar("播单与最爱", onBack = onBack) }) { padding ->
        AwaraListGroup(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(16.dp)
        ) {
            LibraryFeedLabScene.entries.forEach { scene ->
                item(scene.title, onClick = { onOpen(scene) })
            }
        }
    }
}

/** 按选定场景挂载真实的播单列表、播单详情或最爱页面，使用纯本地假数据与本地封面图。 */
@Composable
fun LibraryFeedLabDetail(scene: LibraryFeedLabScene) {
    val browseMode = koinInject<BrowseModeStore>()
    val blocklist = koinInject<UserBlocklist>()
    val covers = rememberSampleCoverBitmaps()
    val loggedInUserStore = remember {
        UserStore(UserStoreState(false, UserSessionStatus.Authenticated, labUser("AoiFan")))
    }

    CompositionLocalProvider(LocalUserStore provides loggedInUserStore) {
        when (scene) {
            LibraryFeedLabScene.Playlists,
            LibraryFeedLabScene.PlaylistsEmpty -> {
                val vm =
                    viewModel(key = scene.name) {
                        val api = libraryLabApi(empty = scene == LibraryFeedLabScene.PlaylistsEmpty)
                        PlaylistsVM(
                            savedStateHandle = SavedStateHandle(mapOf("userId" to "lab_me")),
                            mediaRepo = MediaRepo(OkHttpClient(), api),
                            userRepo = UserRepo(api),
                            browseMode = browseMode,
                        )
                    }
                PlaylistsPage(
                    vm = vm,
                    coverOf = { playlist ->
                        playlist.id.removePrefix("pl_").toIntOrNull()?.let { covers[it % covers.size] }
                    },
                )
            }

            LibraryFeedLabScene.PlaylistDetail,
            LibraryFeedLabScene.PlaylistDetailEmpty -> {
                val vm =
                    viewModel(key = scene.name) {
                        val api =
                            libraryLabApi(empty = scene == LibraryFeedLabScene.PlaylistDetailEmpty)
                        PlaylistDetailVM(
                            savedStateHandle = SavedStateHandle(mapOf("id" to "pl_1")),
                            mediaRepo = MediaRepo(OkHttpClient(), api),
                            browseMode = browseMode,
                            blocklist = blocklist,
                        )
                    }
                PlaylistDetailPage(
                    vm = vm,
                    coverOf = { video ->
                        val index = video.id.removePrefix("v_").toIntOrNull() ?: 0
                        covers[index % covers.size]
                    },
                )
            }

            LibraryFeedLabScene.Favorites,
            LibraryFeedLabScene.FavoritesEmpty -> {
                val vm =
                    viewModel(key = scene.name) {
                        val api = libraryLabApi(empty = scene == LibraryFeedLabScene.FavoritesEmpty)
                        FavoritesVM(
                            savedStateHandle = SavedStateHandle(),
                            mediaRepo = MediaRepo(OkHttpClient(), api),
                            browseMode = browseMode,
                            blocklist = blocklist,
                        )
                    }
                FavoritesPage(
                    vm = vm,
                    videoCoverOf = { video ->
                        val index = video.id.removePrefix("v_").toIntOrNull() ?: 0
                        covers[index % covers.size]
                    },
                    imageCoverOf = { image ->
                        val index = image.id.removePrefix("i_").toIntOrNull() ?: 0
                        covers[index % covers.size]
                    },
                )
            }
        }
    }
}

private fun libraryLabApi(empty: Boolean) = labApi { method, arguments ->
    delay(LAB_FEED_DELAY_MS)
    val owner = labUser("AoiFan")
    val authors = listOf(labUser("KuroStudio"), labUser("HinataMMD"), labUser("TsukiDance"))
    val now = Instant.now()
    val sampleTitles =
        listOf(
            "霓虹反射布光研究 · 夜景舞台",
            "【MMD】ヒバナ 4K 60fps 舞台灯光版，镜头和布料都重新做过一遍",
            "Rainy Street 体积雾长镜头测试",
            "雪夜布光 #3 · 角色材质对照",
            "Cloth simulation study in Blender",
        )
    fun fakeVideo(index: Int): Video =
        Video(
            id = "v_$index",
            title = "${index + 1} · ${sampleTitles[index % sampleTitles.size]}",
            liked = true,
            numComments = 18,
            numLikes = 240 + index * 19,
            numViews = 4200 + index * 130,
            body = null,
            createdAt = now - Duration.ofHours((index + 1).toLong() * 5),
            updatedAt = now,
            deletedAt = null,
            slug = null,
            user = authors[index % authors.size],
            tags = emptyList(),
            private = index == 3,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = File("f_$index", "video/mp4", "v.mp4", path = "", type = "video", duration = 125 + index * 9),
            fileUrl = null,
            thumbnail = 0,
            duration = 125 + index * 9,
        )

    fun fakeImage(index: Int): Image {
        val height = 720 + (index * 137) % 640
        val thumb = File("im_$index", "image/jpeg", "img.jpg", path = "", type = "image", width = 900, height = height)
        return Image(
            id = "i_$index",
            title = "图集 ${index + 1} · ${sampleTitles[index % sampleTitles.size]}",
            liked = true,
            numComments = 6,
            numLikes = 120 + index * 13,
            numViews = 1500 + index * 60,
            body = null,
            createdAt = now - Duration.ofHours((index + 1).toLong() * 7),
            updatedAt = now,
            deletedAt = null,
            slug = null,
            user = authors[index % authors.size],
            tags = emptyList(),
            numImages = index % 4 + 1,
            rating = "general",
            files = listOf(thumb),
            thumbnail = thumb,
        )
    }

    when (method) {
        "getPlaylists" -> {
            if (empty) return@labApi Pager<Playlist>(0, LAB_PAGE_LIMIT, 0, emptyList())
            val list =
                listOf(
                    Playlist("pl_1", 42, "MMD 收藏精选", owner, added = null),
                    Playlist("pl_2", 9, "稍后再看", owner, added = null),
                    Playlist("pl_3", 27, "镜头与灯光参考合集（双行超长播单名称排版检查）", owner, added = null),
                    Playlist("pl_4", 15, "Blender 布料解算", owner, added = null),
                    Playlist("pl_5", 64, "年度最佳舞台", owner, added = null),
                )
            Pager(list.size, LAB_PAGE_LIMIT, 0, list)
        }
        "getPlaylist" -> {
            val page = arguments[1] as Int
            val total = if (empty) 0 else 42
            val playlist = Playlist("pl_1", total, "MMD 收藏精选", owner, added = null)
            val start = page * LAB_PAGE_LIMIT
            val count = (total - start).coerceIn(0, LAB_PAGE_LIMIT)
            PlaylistPager(
                count = total,
                limit = LAB_PAGE_LIMIT,
                page = page,
                results = List(count) { fakeVideo(start + it) },
                playlist = playlist,
            )
        }
        "getFavoriteVideos" -> {
            val page = arguments[0] as Int
            val total = if (empty) 0 else 86
            val start = page * LAB_PAGE_LIMIT
            val count = (total - start).coerceIn(0, LAB_PAGE_LIMIT)
            Pager(
                count = total,
                limit = LAB_PAGE_LIMIT,
                page = page,
                results =
                    List(count) {
                        val v = fakeVideo(start + it)
                        FavoriteVideo(start + it, now, owner, v)
                    },
            )
        }
        "getFavoriteImages" -> {
            val page = arguments[0] as Int
            val total = if (empty) 0 else 40
            val start = page * LAB_PAGE_LIMIT
            val count = (total - start).coerceIn(0, LAB_PAGE_LIMIT)
            Pager(
                count = total,
                limit = LAB_PAGE_LIMIT,
                page = page,
                results =
                    List(count) {
                        val img = fakeImage(start + it)
                        FavoriteImage(start + it, now, owner, img)
                    },
            )
        }
        else -> throw IOException("实验室未提供：$method")
    }
}
