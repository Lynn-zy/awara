package me.rerere.awara.ui.page.video

import java.time.Instant
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.VideoSrc
import me.rerere.awara.ui.page.video.VideoVM.OnlineUrlsState
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.pager.parseExternalDownloadUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 验证播放器条目解析与外链下载 URL 校验的行为契约。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class VideoUiHelperRobolectricTest {

    @Test
    fun resolvePlayerSyncItemsSelectsLocalOnlineOrEmptyBasedOnDetailsState() {
        val validLocal =
            DownloadItem(
                title = "本地缓存",
                thumbnail = "",
                uri = "content://media/external/downloads/9",
                type = DownloadType.VIDEO,
                resourceId = "vid_sync",
                time = Instant.EPOCH,
                quality = "",
            )
        val localItems =
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details = VideoDetailsState.Local(item = validLocal, playingLocal = true),
            )
        assertNotNull(localItems)
        assertEquals(1, localItems!!.size)
        assertEquals("local", localItems.first().quality)
        assertEquals("content://media/external/downloads/9", localItems.first().mediaItem.localConfiguration?.uri?.toString())

        // 本地 URI 为空时跳过更新，避免误清空播放器
        val blankUriLocal = validLocal.copy(uri = "   ")
        assertNull(
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details = VideoDetailsState.Local(item = blankUriLocal, playingLocal = true),
            )
        )

        // 加载中返回 null，不打断当前播放状态
        assertNull(resolvePlayerSyncItems(videoId = "vid_sync", details = VideoDetailsState.Loading()))

        // 非本地播放且已解析在线地址时仅映射可播放清晰度条目
        val onlineVideo = VideoPlaybackLoadTest.createDummyVideo("vid_sync")
        val onlineFiles =
            listOf(
                VideoFile(
                    id = "f1",
                    name = "540",
                    type = "video/mp4",
                    src = VideoSrc(download = "//cdn.iwara.tv/dl/540", view = "//cdn.iwara.tv/view/540"),
                ),
                VideoFile(
                    id = "f2",
                    name = "preview",
                    type = "video/mp4",
                    src = VideoSrc(download = "//cdn.iwara.tv/dl/p", view = "//cdn.iwara.tv/view/p"),
                ),
            )
        val onlineItems =
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details =
                    VideoDetailsState.Online.Loaded(
                        localFileUnavailable = false,
                        video = onlineVideo,
                        onlineUrlsState = OnlineUrlsState.Loaded(onlineFiles),
                    ),
            )
        assertEquals(listOf("540"), onlineItems?.map { it.quality })
        assertEquals(
            "https://cdn.iwara.tv/view/540",
            onlineItems?.first()?.mediaItem?.localConfiguration?.uri?.toString(),
        )

        // 完成加载但既无本地又无在线源时清空播放器队列
        assertEquals(
            emptyList<Any>(),
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details =
                    VideoDetailsState.Online.Failed(
                        localFileUnavailable = false,
                        isOnlineRemoved = true,
                        errorReason = "errors.notFound",
                    ),
            ),
        )
    }

    @Test
    fun parseExternalDownloadUriAllowsOnlyHttpAndHttpsWithHost() {
        val validHttps = parseExternalDownloadUri("  https://files.iwara.tv/video.mp4?token=1  ")
        assertEquals("https://files.iwara.tv/video.mp4?token=1", validHttps?.toString())
        assertEquals("http", parseExternalDownloadUri("HTTP://example.com/a.mp4")?.scheme?.lowercase())

        assertNull(parseExternalDownloadUri(""))
        assertNull(parseExternalDownloadUri("   "))
        assertNull(parseExternalDownloadUri("https:///missing-host.mp4"))
        assertNull(parseExternalDownloadUri("file:///sdcard/movie.mp4"))
        assertNull(parseExternalDownloadUri("javascript:alert(1)"))
    }
}
