package me.rerere.awara.ui.page.video.layout

import java.time.Instant
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Video
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.util.JsonInstance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 视频详情页的播放器该有多高。 */
class VideoPlayerBoxSizingTest {

    @Test
    fun fileJsonDeserializesOptionalWidthAndHeight() {
        val withDimensions =
            JsonInstance.decodeFromString(
                File.serializer(),
                """{"id":"f1","mime":"video/mp4","name":"a.mp4","path":"/a.mp4","type":"video","duration":90,"width":1080,"height":1920}""",
            )
        assertEquals(1080, withDimensions.width)
        assertEquals(1920, withDimensions.height)

        val withoutDimensions =
            JsonInstance.decodeFromString(
                File.serializer(),
                """{"id":"f2","mime":"video/mp4","name":"b.mp4","path":"/b.mp4","type":"video"}""",
            )
        assertNull(withoutDimensions.width)
        assertNull(withoutDimensions.height)
    }

    @Test
    fun videoSizeComesFromTheMostAccurateSource() {
        val unknown = PlayerState.VideoSize.UNKNOWN
        val portrait = PlayerState.VideoSize(1080, 1920)
        val landscape = PlayerState.VideoSize(1920, 1080)

        assertEquals("刚打开时只有路由带来的", portrait, resolveEffectiveVideoSize(unknown, null, portrait))
        assertEquals(
            "视频信息比路由准",
            landscape,
            resolveEffectiveVideoSize(unknown, sampleVideo(1920, 1080), portrait),
        )
        assertEquals(
            "解码出来的最准，例如画面是转过方向的",
            portrait,
            resolveEffectiveVideoSize(portrait, sampleVideo(1920, 1080), landscape),
        )
        assertEquals(unknown, resolveEffectiveVideoSize(unknown, sampleVideo(null, null), unknown))
        assertTrue(portrait.isPortrait)
        assertFalse(landscape.isPortrait)
        assertFalse(PlayerState.VideoSize(1080, 1080).isPortrait)
        assertFalse(unknown.isPortrait)
    }

    @Test
    fun portraitPlayerLeavesRoomForTheIntroBelow() {
        val tall = PlayerState.VideoSize(1080, 1920)
        fun height(size: PlayerState.VideoSize, available: Int, reserved: Int) =
            portraitPlayerHeightPx(size, widthPx = 1080, availablePx = available, reservedPx = reserved)

        assertEquals("下面正好露出要留的内容", 1400, height(tall, available = 2200, reserved = 800))
        assertEquals("不超过画面铺满宽度的高度", 1920, height(tall, available = 3200, reserved = 800))
        assertEquals(1440, height(PlayerState.VideoSize(1080, 1440), available = 3200, reserved = 800))
        assertEquals("屏幕太矮也不低于 16:9", 608, height(tall, available = 1200, reserved = 800))
        assertEquals("手机横过来放不下 16:9", 500, landscapePlayerHeightPx(1080, availablePx = 500))
    }

    private fun sampleVideo(width: Int?, height: Int?) =
        Video(
            id = "v1",
            title = "测试视频",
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
            file =
                File(
                    id = "f1",
                    mime = "video/mp4",
                    name = "v.mp4",
                    path = "/v.mp4",
                    type = "video",
                    width = width,
                    height = height,
                ),
            fileUrl = null,
            thumbnail = 0,
        )
}
