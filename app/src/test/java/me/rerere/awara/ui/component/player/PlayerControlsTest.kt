package me.rerere.awara.ui.component.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.graphics.Insets
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player as MediaPlayer
import java.lang.reflect.Proxy
import java.time.Instant
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.Video
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.page.video.VideoPlayerQualityAction
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.RecordingHaptics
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

/** 播放器画面上的控件：放不放得下、菜单、提示、震动和读屏操作。手势怎么判定在 [PlayerFullscreenGestureTest] 里。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w360dp-h780dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class PlayerControlsTest {
    private companion object {
        /** 360dp 宽的手机，每 dp 两个像素 */
        const val PHONE_WIDTH = 720
        const val PHONE_HEIGHT = 1560
        const val HALF_HEIGHT = 405
        const val DURATION = 200_000L
    }

    private val handler =
        MockPlayerInvocationHandler(currentPositionValue = 72_000L, durationValue = DURATION).apply {
            isPlayingValue = true
            playWhenReadyValue = true
            playbackStateValue = MediaPlayer.STATE_READY
            canSetSpeedAndPitch = true
        }
    private val player =
        Proxy.newProxyInstance(
            MediaPlayer::class.java.classLoader,
            arrayOf(MediaPlayer::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "isCurrentMediaItemSeekable" -> true
                "getCurrentMediaItem" -> handler.lastSetMediaItem
                else -> handler.invoke(proxy, method, args)
            }
        } as MediaPlayer
    private val haptics = RecordingHaptics()
    private var style by mutableStateOf(AwaraStyle.Material3)
    private var fullscreen by mutableStateOf(true)
    private var isDownloaded by mutableStateOf(false)
    private var darkTheme by mutableStateOf(true)

    private fun playerState(hasStarted: Boolean = true, allowPlayNext: Boolean = false) =
        PlayerState(
                player = player,
                initialQuality = "Source",
                saveQualityPreference = {},
                savePlaybackSpeedPreference = {},
                allowPlayNext = allowPlayNext,
            )
            .apply {
                val metadata = MediaMetadata.Builder().setTitle("【MMD】一个不算短的视频标题").build()
                val media =
                    MediaItem.Builder()
                        .setMediaId("v1")
                        .setUri("file:///v1.mp4")
                        .setMediaMetadata(metadata)
                        .build()
                updatePlayerItems(
                    listOf(PlayerState.PlayerItem("Source", media)),
                    targetPlayWhenReady = hasStarted,
                )
                if (hasStarted) markPlaybackStarted()
                state = PlayerState.State.READY
                playing = hasStarted
                duration = DURATION
                controllerState.show()
            }

    @Composable
    private fun Controls(state: PlayerState) {
        val focused =
            object : WindowInfo {
                override val isWindowFocused = true
            }
        CompositionLocalProvider(LocalWindowInfo provides focused, LocalHapticFeedback provides haptics) {
            AwaraStyleProvider(style, darkTheme, reducedMotion = false) {
                PlayerController(
                    modifier = Modifier.fillMaxSize(),
                    state = state,
                    fullscreen = fullscreen,
                    thumbnailEnabled = false,
                    navigationIcon = { PlayerBackIconButton(onClick = {}) },
                    onRotateScreen = {},
                    onPreviousVideo = if (isDownloaded) ({}) else null,
                    onNextVideo = if (isDownloaded) ({}) else null,
                    canSwitchAdjacentVideo = true,
                    actions = {
                        PlayerOptionButton("本地视频 · 原画", "播放清晰度", onClick = {}, outlined = true)
                    },
                    controllerTrail = { PlayerFullscreenIconButton(fullscreen, onClick = {}) },
                )
            }
        }
    }

    private fun show(
        state: PlayerState,
        height: Int = PHONE_HEIGHT,
        width: Int = PHONE_WIDTH,
        block: (OverlayTestScreen) -> Unit,
    ) =
        runOverlayCompose(width, height, content = { Controls(state) }) { screen ->
            state.controllerState.show()
            screen.settle()
            block(screen)
        }

    private fun OverlayTestScreen.button(description: String): SemanticsNode? =
        allNodes().firstOrNull {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(description) == true
        }

    private fun OverlayTestScreen.bounds(description: String): Rect =
        requireNotNull(button(description)) { "没有「$description」" }.boundsInRoot

    private fun SemanticsNode.click() = requireNotNull(config[SemanticsActions.OnClick].action).invoke()

    private fun SemanticsNode?.spokenState(): String? =
        this?.config?.getOrNull(SemanticsProperties.StateDescription)

    private fun OverlayTestScreen.press(description: String) {
        requireNotNull(button(description)) { "没有「$description」" }.click()
        settle()
    }

    private fun forEachStyle(block: () -> Unit) {
        for (each in AwaraStyle.entries) {
            style = each
            block()
        }
    }

    // ---- 放得下 ----

    @Test
    fun portraitFullscreenFitsEveryButtonAndTheTitleOnANarrowPhone() = forEachStyle {
        isDownloaded = true
        show(playerState(allowPlayNext = true)) { screen ->
            val density = screen.density()
            val firstRow = listOf("返回", "播放清晰度")
            val secondRow = listOf("画面缩放模式", "旋转屏幕", "A-B 循环", "播完行为")
            val lastRow = listOf("上一个视频", "暂停", "下一个视频", "播放倍速", "退出全屏")
            for (row in listOf(firstRow, secondRow, lastRow)) {
                val places = row.map { screen.bounds(it) }
                places.zipWithNext { left, right ->
                    assertTrue("$style $row 不重叠", left.right <= right.left + 1f)
                }
                assertTrue("$style $row 都在屏幕里", places.first().left >= 0f && places.last().right <= PHONE_WIDTH)
                assertTrue("$style $row 在同一行", places.map { it.center.y }.distinct().size == 1)
            }
            assertTrue(
                "$style 标题下面才是第二行按钮",
                screen.bounds("画面缩放模式").top >= screen.bounds("返回").bottom - 1f,
            )
            val title = requireNotNull(screen.findTag("player_title")).boundsInRoot
            assertTrue("$style 标题看得到大半，实际 ${title.width / density}dp", title.width >= 140 * density)
            val track = requireNotNull(screen.findTag("player_buffered_track")).boundsInRoot
            assertTrue("$style 进度条在按钮上面", track.bottom <= screen.bounds("暂停").top)
        }
    }

    @Test
    fun landscapeAndHalfscreenKeepOneRowAtTheTop() = forEachStyle {
        show(playerState(), height = PHONE_WIDTH, width = PHONE_HEIGHT) { screen ->
            val row = listOf("返回", "画面缩放模式", "旋转屏幕", "A-B 循环", "播完行为", "播放清晰度").map { screen.bounds(it) }
            assertEquals("$style 横屏一行", 1, row.map { it.center.y }.distinct().size)
            row.zipWithNext { left, right -> assertTrue("$style 从左到右 $left $right", left.right <= right.left + 1f) }
        }
        fullscreen = false
        show(playerState(), height = HALF_HEIGHT) { screen ->
            for (only in listOf("画面缩放模式", "旋转屏幕", "A-B 循环", "播完行为")) {
                assertNull("$style 半屏没有「$only」", screen.button(only))
            }
            assertNotNull("$style 半屏能进全屏", screen.button("全屏"))
            val track = requireNotNull(screen.findTag("player_buffered_track")).boundsInRoot
            val row = listOf(screen.bounds("暂停"), track, screen.bounds("播放倍速"), screen.bounds("全屏"))
            row.zipWithNext { left, right -> assertTrue("$style 从左到右 $left $right", left.right <= right.left + 1f) }
        }
        fullscreen = true
    }

    // ---- 菜单 ----

    @Test
    fun speedIsChosenFromAMenuThatStaysOpenWhenItFails() = forEachStyle {
        handler.canSetSpeedAndPitch = true
        val state = playerState()
        show(state) { screen ->
            assertEquals("1.0x", screen.button("播放倍速").spokenState())
            screen.press("播放倍速")
            screen.clickText("1.5x")
            screen.settle()
            assertEquals("$style", 1.5f, state.currentPlaybackSpeed)
            assertNull("$style 选完菜单就收起", screen.findText("0.5x"))

            // 换了倍速，控件跟着收起，再叫出来
            state.controllerState.show()
            screen.settle()
            assertEquals("$style 按钮上跟着变", "1.5x", screen.button("播放倍速").spokenState())
            screen.press("播放倍速")
            handler.canSetSpeedAndPitch = false
            screen.clickText("2x")
            screen.settle()
            assertNotNull("$style 没调成，菜单留着说明", screen.findText("暂时无法调整播放倍速"))
        }
    }

    @Test
    fun menusOverThePictureAreDarkEvenInTheLightTheme() = forEachStyle {
        darkTheme = false
        show(playerState()) { screen ->
            screen.press("播放倍速")
            val menu = requireNotNull(screen.findTag("player_speed_menu")).boundsInRoot
            val color = screen.captureTopWindow().getPixel(menu.center.x.toInt(), menu.top.toInt() + 6)
            assertTrue("$style 菜单底色 ${Integer.toHexString(color)}", Color(color).luminance() < 0.1f)
        }
    }

    @Test
    fun draggingTheProgressBarSeeksOnlyWhenTheFingerLifts() {
        fullscreen = false
        val state = playerState()
        show(state, height = HALF_HEIGHT) { screen ->
            var promised = ""
            fun drag(end: OverlayTestScreen.Finger.() -> Unit): Long? {
                handler.lastSeekPositionMs = null
                state.controllerState.show()
                screen.settle()
                val track = requireNotNull(screen.findTag("player_buffered_track")).boundsInRoot
                val finger = screen.press(track.left + 10f, track.center.y)
                finger.moveTo(track.left + track.width * 0.8f, track.center.y)
                val preview =
                    requireNotNull(screen.findTag("player_seek_preview_time")) { "拖的时候没有预览" }
                promised = preview.config[SemanticsProperties.Text].joinToString("") { it.text }
                assertNull("还没跳", handler.lastSeekPositionMs)
                finger.end()
                screen.settle()
                return handler.lastSeekPositionMs
            }
            assertNull("被系统打断就不跳", drag { cancel() })
            val target = requireNotNull(drag { lift() }) { "松手没有跳" }
            assertEquals("松手跳到预览写的那一刻", promised, formatTime(target))
            assertTrue("跟着手指往后跳了，实际 $target", target > DURATION / 2)
        }
    }

    @Test
    fun abLoopIsSetPointByPoint() {
        val state = playerState()
        show(state) { screen ->
            assertEquals("未设置", screen.button("A-B 循环").spokenState())
            screen.press("A-B 循环")
            val disabled = listOf("设 B 点", "清除 A-B 循环").map { screen.findText(it) }
            assertTrue(
                "没有 A 点时设不了 B 点，也没有可清除的",
                disabled.all { it!!.config.getOrNull(SemanticsProperties.Disabled) != null },
            )
            screen.clickText("设 A 点")
            screen.settle()
            assertNotNull(screen.findText("已设 A 点 01:12"))
            assertEquals("A 点 · 01:12", screen.button("A-B 循环").spokenState())
            assertNotNull("按钮上只写 A-", screen.findUnmergedText("A-"))

            handler.currentPositionValue = 100_000L
            screen.press("A-B 循环")
            screen.clickText("设 B 点")
            screen.settle()
            assertNotNull(screen.findText("A-B 循环：01:12 - 01:40"))
            assertTrue(state.abLoopState.isActive)
        }
    }

    @Test
    fun theQualityMenuNamesTheLocalFile() {
        val item =
            DownloadItem(
                title = "标题",
                thumbnail = "",
                uri = "file:///v1.mp4",
                type = DownloadType.VIDEO,
                resourceId = "v1",
                time = Instant.EPOCH,
                quality = "Source",
            )
        showQuality(VideoDetailsState.Local(item)) { screen ->
            assertEquals("本地视频 · 原画", screen.button("播放清晰度").spokenState())
            screen.press("播放清晰度")
            assertNotNull("本地文件写明画质", screen.findText("原画（本地视频）"))
        }
    }

    @Test
    fun retryingInTheQualityMenuKeepsItOpen() {
        val details =
            VideoDetailsState.Online.Loaded(
                localFileUnavailable = false,
                video = video(),
                onlineUrlsState = VideoVM.OnlineUrlsState.Failed("网络连接超时"),
            )
        var requests = 0
        showQuality(details, onRequestOnlineUrls = { requests++ }) { screen ->
            screen.press("播放清晰度")
            assertEquals("打开时就去拿", 1, requests)
            screen.clickText("重试")
            screen.settle()
            assertEquals(2, requests)
            assertNotNull("菜单不收，等着看结果", screen.findText("重试"))
        }
    }

    private fun showQuality(
        details: VideoDetailsState,
        onRequestOnlineUrls: () -> Unit = {},
        block: (OverlayTestScreen) -> Unit,
    ) {
        val state = playerState()
        runOverlayCompose(
            content = {
                AwaraStyleProvider(style, darkTheme = true, reducedMotion = false) {
                    Box {
                        VideoPlayerQualityAction(
                            videoId = "v1",
                            details = details,
                            playerState = state,
                            onRequestOnlineUrls = onRequestOnlineUrls,
                            onSelectLocalPlayback = {},
                            onSelectOnlinePlayback = {},
                        )
                    }
                }
            },
            block = block,
        )
    }

    private fun video() =
        Video(
            id = "v1",
            title = "标题",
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

    // ---- 提示 ----

    @Test
    fun endBehaviorTurnsOneStepAtATimeWithATick() {
        val online = playerState()
        val names = listOf("循环播放", "播完暂停", "循环播放")
        show(online) { screen ->
            for (name in names) {
                screen.press("播完行为")
                assertEquals(name, screen.button("播完行为").spokenState())
                assertNotNull("画面上也说一声", screen.findText(name))
            }
        }
        assertEquals(names.map { HapticFeedbackType.SegmentTick }, haptics.vibrations)

        handler.repeatModeValue = MediaPlayer.REPEAT_MODE_OFF
        show(playerState(allowPlayNext = true)) { screen ->
            repeat(2) { screen.press("播完行为") }
            assertEquals("自动连播", screen.button("播完行为").spokenState())
        }
    }

    @Test
    fun scaleModeTicksAndSaysWhereItIs() {
        val state = playerState()
        show(state) { screen ->
            assertEquals("适应", screen.button("画面缩放模式").spokenState())
            screen.press("画面缩放模式")
            assertEquals("填充", screen.button("画面缩放模式").spokenState())
            assertNotNull(screen.findText("填充"))
        }
        assertEquals(listOf(HapticFeedbackType.SegmentTick), haptics.vibrations)
    }

    @Test
    fun holdingBoostsWithALiftAndDoubleTappingIsSilent() {
        fullscreen = false
        val state = playerState()
        show(state, height = HALF_HEIGHT) { screen ->
            state.controllerState.hide()
            screen.settle()
            val finger = screen.press(PHONE_WIDTH / 2f, HALF_HEIGHT / 2f)
            finger.hold(700)
            assertNotNull(screen.findText("2.0x 倍速中"))
            assertEquals(listOf(HapticFeedbackType.LongPress), haptics.vibrations)
            finger.lift()
            screen.settle()
            assertNull("松手恢复", screen.findText("2.0x 倍速中"))

            haptics.vibrations.clear()
            repeat(2) {
                screen.press(PHONE_WIDTH * 0.85f, HALF_HEIGHT / 2f).lift()
                screen.advanceTime(60)
            }
            screen.frames(8)
            assertEquals("跳了 10 秒", 82_000L, handler.lastSeekPositionMs)
            assertNotNull(screen.findText("+10s"))
            assertNotNull("写跳到哪里", screen.findText("01:22"))
            assertTrue("双击不震", haptics.vibrations.isEmpty())
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w780dp-h360dp-land-xhdpi")
    fun theVolumeBarStaysClearOfASideCutout() {
        val state = playerState()
        show(state, height = PHONE_WIDTH, width = PHONE_HEIGHT) { screen ->
            val cutout = 110
            screen.setSystemInsets(displayCutout = Insets.of(cutout, 0, 0, 0))
            val finger = screen.press(PHONE_HEIGHT * 0.75f, PHONE_WIDTH / 2f)
            finger.moveTo(PHONE_HEIGHT * 0.75f, PHONE_WIDTH / 2f - 160f)
            val bar = requireNotNull(screen.findTag("player_control_feedback")).boundsInRoot
            assertTrue("音量条在左边，让开挖孔，实际从 ${bar.left} 开始", bar.left >= cutout)
            assertTrue("还在左半边", bar.right < PHONE_HEIGHT / 2f)
            finger.lift()
        }
    }

    @Test
    fun theFirstPlayHasItsOwnButton() {
        fullscreen = false
        handler.isPlayingValue = false
        handler.playWhenReadyValue = false
        val state = playerState(hasStarted = false)
        runOverlayCompose(PHONE_WIDTH, HALF_HEIGHT, content = { Controls(state) }) { screen ->
            state.controllerState.resetForNewMedia()
            screen.settle()
            assertNotNull("右下角有播放按钮", screen.findTag("player_start_button"))
            assertNull("还没有进度条", screen.button("播放进度"))
            screen.press(PHONE_WIDTH / 2f, HALF_HEIGHT / 2f).lift()
            screen.frames(3)
            assertTrue("点画面任何地方都是开始放", handler.playWhenReadyValue)
            assertFalse("控件一起收起", state.controllerState.anyVisible)
            assertNotNull("漾开一圈白光", screen.findTag("player_initial_play_veil"))
            screen.settle()
            assertNull("白光自己消失", screen.findTag("player_initial_play_veil"))
        }
    }

    @Test
    fun aFailureSaysWhyAndCanBeRetried() = forEachStyle {
        val state = playerState()
        show(state, height = HALF_HEIGHT) { screen ->
            state.playbackError = PlayerState.PlaybackError(errorCode = 2001, message = "网络连接超时")
            screen.settle()
            assertNotNull("$style", screen.findText("视频加载失败：网络连接超时"))
            val prepared = handler.prepareCount
            screen.clickText("重试")
            screen.settle()
            assertTrue("$style 重新加载", handler.prepareCount > prepared)
        }
    }

    // ---- 读屏 ----

    @Test
    fun aScreenReaderCanSeekAndBringControlsBack() {
        val state = playerState()
        show(state) { screen ->
            val position = screen.button("播放进度")
            assertEquals("01:12，共 03:20", position.spokenState())
            state.controllerState.hide()
            screen.settle()
            val surface = requireNotNull(screen.button("视频画面"))
            assertEquals("显示控件", surface.config[SemanticsActions.OnClick].label)
            val actions = surface.config[SemanticsActions.CustomActions]
            assertEquals(listOf("快退 10 秒", "快进 10 秒"), actions.map { it.label })
            actions.last().action()
            screen.settle()
            assertEquals(82_000L, handler.lastSeekPositionMs)
            surface.click()
            screen.settle()
            assertTrue("控件出来了", state.controllerState.bottomVisible)
        }
    }
}
