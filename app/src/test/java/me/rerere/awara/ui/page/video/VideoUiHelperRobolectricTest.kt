package me.rerere.awara.ui.page.video

import java.time.Instant
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.VideoSrc
import me.rerere.awara.ui.component.common.TwoStageSheetDetent
import me.rerere.awara.ui.component.common.TwoStageSheetSettleConfig
import me.rerere.awara.ui.component.common.calculateBottomOverscrollScaleY
import me.rerere.awara.ui.component.common.calculateTwoStageSheetDetentHeightsPx
import me.rerere.awara.ui.component.common.resolveTwoStageSheetSettleDetent
import me.rerere.awara.ui.page.video.VideoVM.OnlineUrlsState
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.pager.parseExternalDownloadUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 验证播放器条目解析、外链下载 URL 校验及既有抽屉计算工具的行为契约。 */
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

    @Test
    fun twoStageSheetSettleEnforcesTwoStageExpandAndCollapse() {
        val config =
            TwoStageSheetSettleConfig(
                halfHeightPx = 500f,
                fullHeightPx = 1000f,
                flingVelocityThresholdPx = 420f,
                maxDismissDistanceThresholdPx = 120f,
            )

        // 半屏上滑超过阈值或快速上甩 -> 展开铺满
        assertEquals(
            TwoStageSheetDetent.FULL,
            resolveTwoStageSheetSettleDetent(
                startDetent = TwoStageSheetDetent.HALF,
                currentHeightPx = 660f,
                dismissTranslationPx = 0f,
                velocityYPxPerSec = 0f,
                config = config,
            ),
        )
        assertEquals(
            TwoStageSheetDetent.FULL,
            resolveTwoStageSheetSettleDetent(
                startDetent = TwoStageSheetDetent.HALF,
                currentHeightPx = 530f,
                dismissTranslationPx = 0f,
                velocityYPxPerSec = -800f,
                config = config,
            ),
        )

        // 铺满态快速或大幅下拉 -> 仅回到半屏，绝不在单次手势中直接收起
        assertEquals(
            TwoStageSheetDetent.HALF,
            resolveTwoStageSheetSettleDetent(
                startDetent = TwoStageSheetDetent.FULL,
                currentHeightPx = 500f,
                dismissTranslationPx = 300f,
                velocityYPxPerSec = 2000f,
                config = config,
            ),
        )

        // 铺满态轻微下拉未达阈值且无下滑速度 -> 回弹铺满
        assertEquals(
            TwoStageSheetDetent.FULL,
            resolveTwoStageSheetSettleDetent(
                startDetent = TwoStageSheetDetent.FULL,
                currentHeightPx = 950f,
                dismissTranslationPx = 0f,
                velocityYPxPerSec = 0f,
                config = config,
            ),
        )

        // 回到半屏后再次下拉超过阈值或快速下甩 -> 收起关闭
        assertEquals(
            TwoStageSheetDetent.HIDDEN,
            resolveTwoStageSheetSettleDetent(
                startDetent = TwoStageSheetDetent.HALF,
                currentHeightPx = 500f,
                dismissTranslationPx = 140f,
                velocityYPxPerSec = 0f,
                config = config,
            ),
        )
        assertEquals(
            TwoStageSheetDetent.HIDDEN,
            resolveTwoStageSheetSettleDetent(
                startDetent = TwoStageSheetDetent.HALF,
                currentHeightPx = 500f,
                dismissTranslationPx = 20f,
                velocityYPxPerSec = 900f,
                config = config,
            ),
        )
    }

    @Test
    fun twoStageSheetDetentHeightsStayValidUnderCompactImeViewport() {
        // 模拟软键盘弹出后剩余可用高度极矮（fullHeightPx = 200px < minHalfHeightPx = 660px），不得越界崩溃
        val compact =
            calculateTwoStageSheetDetentHeightsPx(
                containerHeightPx = 260f,
                statusBarTopPx = 60f,
                navBarBottomPx = 0f,
                halfContentHeightPx = 600f,
                dragHandleReservedPx = 144f,
                minHalfHeightPx = 660f,
            )
        assertEquals(200f, compact.fullHeightPx, 0.01f)
        assertTrue(compact.halfHeightPx in 1f..compact.fullHeightPx)
        assertEquals(164f, compact.halfHeightPx, 0.01f)
    }

    @Test
    fun twoStageSheetBottomOverscrollScaleIsMonotonicAndBounded() {
        assertEquals(1f, calculateBottomOverscrollScaleY(0f, 180f), 0.0001f)
        assertEquals(1f, calculateBottomOverscrollScaleY(-50f, 180f), 0.0001f)
        val slight = calculateBottomOverscrollScaleY(60f, 180f)
        val medium = calculateBottomOverscrollScaleY(200f, 180f)
        val extreme = calculateBottomOverscrollScaleY(10_000f, 180f)
        assertTrue(slight > 1f)
        assertTrue(medium > slight)
        assertTrue(extreme > medium)
        assertTrue(extreme <= 1.075f + 0.0001f)
    }
}
