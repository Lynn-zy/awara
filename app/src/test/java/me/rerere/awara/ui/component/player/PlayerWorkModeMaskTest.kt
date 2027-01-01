package me.rerere.awara.ui.component.player

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 验证播放器工作模式未起播首帧遮罩策略及状态流转。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PlayerWorkModeMaskTest {

    @Test
    fun shouldShowPlayerWorkModeMaskOnlyBeforeInitialPlaybackWithoutError() {
        assertFalse(
            shouldShowPlayerWorkModeMask(
                workMode = false,
                hasStartedPlayback = false,
                playing = false,
                playWhenReady = false,
            )
        )
        assertTrue(
            shouldShowPlayerWorkModeMask(
                workMode = true,
                hasStartedPlayback = false,
                playing = false,
                playWhenReady = false,
            )
        )
        assertFalse(
            "开启自动播放（playWhenReady=true）时不应被遮罩阻挡",
            shouldShowPlayerWorkModeMask(
                workMode = true,
                hasStartedPlayback = false,
                playing = false,
                playWhenReady = true,
            ),
        )
        assertFalse(
            "正在播放时不应显示遮罩",
            shouldShowPlayerWorkModeMask(
                workMode = true,
                hasStartedPlayback = true,
                playing = true,
                playWhenReady = true,
            ),
        )
        assertFalse(
            "起播后手动暂停不应重新遮挡画面",
            shouldShowPlayerWorkModeMask(
                workMode = true,
                hasStartedPlayback = true,
                playing = false,
                playWhenReady = false,
            ),
        )
        assertFalse(
            "播放出错时应让位给错误重试浮层",
            shouldShowPlayerWorkModeMask(
                workMode = true,
                hasStartedPlayback = false,
                playing = false,
                playWhenReady = false,
                playbackError = PlayerState.PlaybackError(errorCode = 2001, message = "network error"),
            ),
        )
        assertTrue(
            shouldShowPlayerWorkModeMaskHint(
                playbackState = PlayerState.State.READY,
                showLoading = false,
            )
        )
        assertFalse(
            shouldShowPlayerWorkModeMaskHint(
                playbackState = PlayerState.State.BUFFERING,
                showLoading = true,
            )
        )
        assertFalse(
            shouldShowPlayerWorkModeMaskHint(
                playbackState = PlayerState.State.READY,
                showLoading = false,
                playbackError = PlayerState.PlaybackError(errorCode = 2001, message = "network error"),
            )
        )
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun playerWorkModeMaskHidesHintWhileLoadingAndDismissesPermanentlyAfterPlay() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val (mockPlayer, handler) = createMockPlayer(durationValue = 60_000L)
        handler.playbackStateValue = Player.STATE_BUFFERING
        handler.playWhenReadyValue = false
        handler.isPlayingValue = false

        val state =
            PlayerState(
                player = mockPlayer,
                initialQuality = "Source",
                saveQualityPreference = {},
            )
        state.updatePlayerItems(
            items =
                listOf(
                    PlayerState.PlayerItem(
                        quality = "Source",
                        mediaItem = MediaItem.Builder().setMediaId("vid_work_mode").build(),
                    )
                ),
            targetPlayWhenReady = false,
        )
        state.playbackListener.onPlaybackStateChanged(Player.STATE_BUFFERING)

        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + clock)
        val recomposer = Recomposer(scope.coroutineContext as CoroutineContext)
        val wrappedContext = wrapTestResourcesContext(activity)
        val composeView = ComposeView(activity)
        composeView.setParentCompositionContext(recomposer)
        composeView.setContent {
            CompositionLocalProvider(LocalContext provides wrappedContext) {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = true, reducedMotion = false) {
                    PlayerWorkModeMask(
                        state = state,
                        workMode = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        activity.setContentView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        val recomposerJob = scope.launch { recomposer.runRecomposeAndApplyChanges() }
        val decorView = activity.window.decorView
        val widthSpec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        var frameTimeNanos = 1_000_000_000L

        fun pumpUi(frames: Int = 6) {
            repeat(frames) {
                Snapshot.sendApplyNotifications()
                frameTimeNanos += 50_000_000L
                clock.sendFrame(frameTimeNanos)
                shadowOf(Looper.getMainLooper()).idle()
                decorView.measure(widthSpec, heightSpec)
                decorView.layout(0, 0, 1080, 1920)
                (composeView.getChildAt(0) as? RootForTest)?.measureAndLayoutForTest()
            }
        }

        fun hasTag(tag: String): Boolean {
            val root =
                (composeView.getChildAt(0) as? RootForTest)?.semanticsOwner?.unmergedRootSemanticsNode
                    ?: return false
            return containsTag(root, tag)
        }

        try {
            pumpUi()
            assertTrue("缓冲待播期应立即存在纯色底遮罩防闪帧", hasTag(PLAYER_WORK_MODE_MASK_TEST_TAG))
            assertFalse("缓冲加载期不应展示中心提示文案，避免与转圈重叠", hasTag(PLAYER_WORK_MODE_MASK_HINT_TEST_TAG))

            handler.playbackStateValue = Player.STATE_READY
            state.playbackListener.onPlaybackStateChanged(Player.STATE_READY)
            state.playbackListener.onRenderedFirstFrame()
            pumpUi()
            assertTrue("首帧就绪待播期应保持工作模式遮罩", hasTag(PLAYER_WORK_MODE_MASK_TEST_TAG))
            assertTrue("首帧就绪待播期应展示提示图标与文案", hasTag(PLAYER_WORK_MODE_MASK_HINT_TEST_TAG))

            state.play()
            handler.isPlayingValue = true
            state.playbackListener.onIsPlayingChanged(true)
            pumpUi(frames = 10)
            assertFalse("点击起播后工作模式遮罩必须隐藏", hasTag(PLAYER_WORK_MODE_MASK_TEST_TAG))

            state.pause()
            handler.isPlayingValue = false
            state.playbackListener.onIsPlayingChanged(false)
            pumpUi(frames = 6)
            assertFalse("起播后暂停不应重新展示工作模式遮罩", hasTag(PLAYER_WORK_MODE_MASK_TEST_TAG))
        } finally {
            recomposer.cancel()
            recomposerJob.cancel()
            scope.cancel()
            runCatching { controller.destroy() }
        }
    }

    private fun containsTag(node: SemanticsNode, tag: String): Boolean {
        if (node.config.getOrNull(SemanticsProperties.TestTag) == tag) return true
        return node.children.any { containsTag(it, tag) }
    }
}
