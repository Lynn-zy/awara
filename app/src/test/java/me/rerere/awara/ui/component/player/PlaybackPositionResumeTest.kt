package me.rerere.awara.ui.component.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import me.rerere.awara.data.PlaybackEndBehavior
import me.rerere.awara.data.history.HistoryRetentionPeriod
import me.rerere.awara.data.playback.PlaybackPositionRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 已下载的视频每次退出或换一个，都会先清空播放器。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class PlaybackPositionResumeTest {
    private val positions =
        PlaybackPositionRepository(
            storage = InMemoryPlaybackPositionStorage(),
            retentionProvider = { HistoryRetentionPeriod.FOREVER },
            nowEpochSeconds = { 1_700_000_000L },
        )
    private var autoPlayNextCount = 0
    private val mock = createMockPlayer(currentPositionValue = 0L, durationValue = 120_000L)
    private val handler = mock.second
    private val state =
        PlayerState(
            player = mock.first,
            initialQuality = "Source",
            initialPlaybackEndBehavior = PlaybackEndBehavior.PLAY_NEXT,
            allowPlayNext = true,
            saveQualityPreference = {},
            savePlaybackEndBehaviorPreference = {},
            isRememberPlaybackPositionEnabled = { true },
            playbackPositionStore = positions,
            onAutoPlayNext = { autoPlayNextCount++ },
        )

    private fun open(id: String) {
        val media = MediaItem.Builder().setMediaId(id).setUri("file:///$id.mp4").build()
        state.updatePlayerItems(listOf(PlayerState.PlayerItem("Source", media)))
        handler.playbackStateValue = Player.STATE_READY
        state.playbackListener.onPlaybackStateChanged(Player.STATE_READY)
    }

    private fun leave() = state.updatePlayerItems(emptyList())

    @Test
    fun leavingHalfwayResumesFromTheSamePlace() {
        open("a")
        handler.currentPositionValue = 42_000L
        leave()
        open("b")
        assertNull("另一个视频从头放", positions.getSavedPosition("b"))
        leave()
        open("a")
        assertEquals(42_000L, handler.lastSetPositionMs)
    }

    @Test
    fun aFinishedVideoStartsOver() {
        open("a")
        handler.currentPositionValue = 42_000L
        state.pause()
        assertEquals(42_000L, positions.getSavedPosition("a"))
        handler.currentPositionValue = 120_000L
        handler.playbackStateValue = Player.STATE_ENDED
        state.playbackListener.onPlaybackStateChanged(Player.STATE_ENDED)
        leave()
        assertNull(positions.getSavedPosition("a"))
    }

    @Test
    fun onlyReachingTheEndPlaysTheNextVideo() {
        open("a")
        handler.currentPositionValue = 42_000L
        leave()
        assertEquals("退出不算播完", 0, autoPlayNextCount)
        open("a")
        handler.playbackStateValue = Player.STATE_ENDED
        state.playbackListener.onPlaybackStateChanged(Player.STATE_ENDED)
        assertEquals(1, autoPlayNextCount)
    }
}
