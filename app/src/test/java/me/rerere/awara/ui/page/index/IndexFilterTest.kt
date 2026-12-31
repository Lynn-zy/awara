package me.rerere.awara.ui.page.index

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import java.lang.reflect.Proxy
import java.time.Instant
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.AppUpdateCheckResult
import me.rerere.awara.data.source.AppUpdatePreferences
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.UpdateAPI
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import me.rerere.awara.ui.component.iwara.param.addNormalizedFilter
import me.rerere.awara.ui.component.iwara.param.normalizedFilters
import me.rerere.awara.ui.component.iwara.param.toParams
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 验证首页视频与图片筛选条件的归一化去重、互斥替换，以及确认/清空筛选和切换排序后重置回第 1 页的行为。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class IndexFilterTest {
    private val videoQueries = mutableListOf<Map<String, String>>()
    private val imageQueries = mutableListOf<Map<String, String>>()

    @Test
    fun addNormalizedFilterDeduplicatesTagsAndReplacesSingleValueKeys() {
        val filters = mutableListOf<FilterValue>()

        assertFalse(filters.addNormalizedFilter(FilterValue(FilterKeys.TAGS, "   ")))
        assertTrue(filters.addNormalizedFilter(FilterValue(FilterKeys.TAGS, " hatsune_miku ")))
        assertFalse(filters.addNormalizedFilter(FilterValue(FilterKeys.TAGS, "hatsune_miku")))
        assertTrue(filters.addNormalizedFilter(FilterValue(FilterKeys.TAGS, "dance")))

        assertTrue(filters.addNormalizedFilter(FilterValue(FilterKeys.DATE, "2025")))
        assertTrue(filters.addNormalizedFilter(FilterValue(FilterKeys.DATE, "2026-3")))
        assertFalse(filters.addNormalizedFilter(FilterValue(FilterKeys.DATE, "2026-3")))

        assertTrue(filters.addNormalizedFilter(FilterValue(FilterKeys.RATING, "general")))
        assertTrue(filters.addNormalizedFilter(FilterValue(FilterKeys.RATING, "ecchi")))

        assertEquals(
            mapOf(
                FilterKeys.TAGS to "hatsune_miku,dance",
                FilterKeys.DATE to "2026-3",
                FilterKeys.RATING to "ecchi",
            ),
            filters.toParams(),
        )
        assertEquals(4, filters.size)
        assertEquals(
            filters.toList(),
            listOf(
                FilterValue(FilterKeys.TAGS, " hatsune_miku "),
                FilterValue(FilterKeys.TAGS, "hatsune_miku"),
                FilterValue(FilterKeys.TAGS, "dance"),
                FilterValue(FilterKeys.DATE, "2025"),
                FilterValue(FilterKeys.DATE, "2026-3"),
                FilterValue(FilterKeys.RATING, "general"),
                FilterValue(FilterKeys.RATING, "ecchi"),
            ).normalizedFilters(),
        )
    }

    @Test
    fun indexVmDeduplicatesFiltersAndResetsPageToFirstOnApplyClearAndSort() {
        val vm = createViewModel()
        shadowOf(Looper.getMainLooper()).idle()

        // 翻到第 2 页后再提交视频筛选，确认应用时应自动去重/覆盖单值键并重置回第 1 页
        vm.videoLoader.jumpPage(2)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, vm.state.videos.page)
        assertEquals("1", videoQueries.last()["page"])

        vm.applyVideoFilters(
            listOf(
                FilterValue(FilterKeys.TAGS, "hatsune_miku"),
                FilterValue(FilterKeys.TAGS, "hatsune_miku"),
                FilterValue(FilterKeys.TAGS, "dance"),
                FilterValue(FilterKeys.DATE, "2025"),
                FilterValue(FilterKeys.DATE, "2026-5"),
                FilterValue(FilterKeys.RATING, "ecchi"),
            )
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(4, vm.videoFilters.size)
        assertEquals(1, vm.state.videos.page)
        val filteredVideoQuery = videoQueries.last()
        assertEquals("0", filteredVideoQuery["page"])
        assertEquals("hatsune_miku,dance", filteredVideoQuery[FilterKeys.TAGS])
        assertEquals("2026-5", filteredVideoQuery[FilterKeys.DATE])
        assertEquals("ecchi", filteredVideoQuery[FilterKeys.RATING])

        // 翻到第 2 页后切换排序，也应重置回第 1 页
        vm.videoLoader.jumpPage(2)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, vm.state.videos.page)

        vm.updateVideoSort("likes")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, vm.state.videos.page)
        assertEquals("0", videoQueries.last()["page"])
        assertEquals("likes", videoQueries.last()["sort"])

        // 传入空列表清空筛选并重新应用后，不应再携带旧筛选参数
        vm.videoLoader.jumpPage(2)
        shadowOf(Looper.getMainLooper()).idle()
        vm.applyVideoFilters(emptyList())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, vm.state.videos.page)
        assertTrue(vm.videoFilters.isEmpty())
        assertNull(videoQueries.last()[FilterKeys.TAGS])
        assertNull(videoQueries.last()[FilterKeys.DATE])
        assertNull(videoQueries.last()[FilterKeys.RATING])

        // 图片页共用筛选逻辑，同样验证去重与回第 1 页
        vm.imageLoader.jumpPage(2)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, vm.state.images.page)

        vm.applyImageFilters(
            listOf(
                FilterValue(FilterKeys.TAGS, "genshin_impact"),
                FilterValue(FilterKeys.TAGS, "genshin_impact"),
            )
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, vm.state.images.page)
        assertEquals("0", imageQueries.last()["page"])
        assertEquals("genshin_impact", imageQueries.last()[FilterKeys.TAGS])
    }

    private fun createViewModel(): IndexVM {
        val fakeIwaraApi =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, args ->
                @Suppress("UNCHECKED_CAST")
                val queryMap = args?.firstOrNull() as? Map<String, String> ?: emptyMap()
                when (method.name) {
                    "getVideoList" -> {
                        if (queryMap["subscribed"] != "true") {
                            videoQueries.add(queryMap)
                        }
                        Pager(
                            count = 48,
                            limit = 24,
                            page = queryMap["page"]?.toIntOrNull() ?: 0,
                            results = listOf(sampleVideo("vid-${queryMap["page"]}")),
                        )
                    }

                    "getImageList" -> {
                        if (queryMap["subscribed"] != "true") {
                            imageQueries.add(queryMap)
                        }
                        Pager(
                            count = 48,
                            limit = 24,
                            page = queryMap["page"]?.toIntOrNull() ?: 0,
                            results = listOf(sampleImage("img-${queryMap["page"]}")),
                        )
                    }

                    else -> error("Unexpected IwaraAPI call: ${method.name}")
                }
            } as IwaraAPI
        val fakeUpdateApi =
            object : UpdateAPI {
                override suspend fun checkLatestUpdate(
                    currentVersion: String,
                    supportedAbis: List<String>,
                ): AppUpdateCheckResult = AppUpdateCheckResult.UpToDate
            }
        val preferences =
            AppUpdatePreferences(
                readAutoCheckEnabled = { false },
                readIgnoredVersion = { "" },
                writeIgnoredVersion = {},
            )
        return IndexVM(
            SavedStateHandle(),
            userRepo = UserRepo(fakeIwaraApi),
            mediaRepo = MediaRepo(OkHttpClient(), fakeIwaraApi),
            updateChecker = fakeUpdateApi,
            updatePreferences = preferences,
            browseMode = BrowseModeStore(readValue = { BrowseMode.Paged.value }, writeValue = {}),
            blocklist = UserBlocklist(readText = { "" }, writeText = {}),
        )
    }

    private fun sampleVideo(id: String) =
        Video(
            id = id,
            title = "Video $id",
            liked = false,
            numComments = 0,
            numLikes = 0,
            numViews = 0,
            body = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user = null,
            tags = emptyList(),
            private = false,
            rating = "general",
            status = "active",
            embedUrl = null,
            file = null,
            fileUrl = null,
            thumbnail = 0,
        )

    private fun sampleImage(id: String) =
        Image(
            id = id,
            title = "Image $id",
            liked = false,
            numComments = 0,
            numLikes = 0,
            numViews = 0,
            body = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            slug = null,
            user =
                User(
                    id = "author-1",
                    username = "author",
                    name = "Author",
                    createdAt = Instant.EPOCH,
                    deletedAt = null,
                    followedBy = false,
                    following = false,
                    friend = false,
                    premium = false,
                    role = "user",
                    seenAt = null,
                    status = "active",
                    updatedAt = Instant.EPOCH,
                    avatar = null,
                ),
            tags = emptyList(),
            rating = "general",
            numImages = 1,
            files = emptyList(),
            thumbnail =
                File(
                    id = "thumb-$id",
                    mime = "image/jpeg",
                    name = "thumb.jpg",
                    path = "/thumb.jpg",
                    type = "image",
                    duration = null,
                ),
        )
}
