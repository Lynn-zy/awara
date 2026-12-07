package me.rerere.awara.ui.component.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 播放器手势滑动与进度预览状态单元测试。 */
class SeekPreviewStateTest {

    /** 真实缓冲端点独立于拖动目标，未知时长和越界值均不会污染轨道。 */
    @Test
    fun playbackAndBufferedProgressClampWithoutIntegerOverflow() {
        assertEquals(0.25f, playerProgressFraction(15_000L, 60_000L), 0.0001f)
        assertEquals(0.75f, playerProgressFraction(45_000L, 60_000L), 0.0001f)
        assertEquals(0f, playerProgressFraction(-1L, 60_000L), 0f)
        assertEquals(0f, playerProgressFraction(10L, -9223372036854775807L), 0f)
        assertEquals(0f, playerProgressFraction(10L, 0L), 0f)
        assertEquals(1f, playerProgressFraction(Long.MAX_VALUE, 60_000L), 0f)
        assertEquals(1f, playerProgressFraction(Long.MAX_VALUE, Long.MAX_VALUE), 0f)
    }

    /** 本地 file/content 与已完整落盘缓存的网络视频均显示 100%，未完整缓存仍使用真实缓冲端点。 */
    @Test
    fun localSourceUsesFullBufferedTrackWhileNetworkSourceUsesBufferedPosition() {
        assertEquals(1f, playerBufferedProgressFraction(15_000L, 60_000L, "file:///video.mp4"), 0f)
        assertEquals(
            1f,
            playerBufferedProgressFraction(
                15_000L,
                60_000L,
                "file:///storage/emulated/0/Download/Awara/Iwara - 视频 [abc] [Source].mp4",
            ),
            0f,
        )
        assertEquals(
            1f,
            playerBufferedProgressFraction(15_000L, 60_000L, "content://media/video/1"),
            0f,
        )
        assertEquals(
            0.25f,
            playerBufferedProgressFraction(15_000L, 60_000L, "https://example.com/video.mp4"),
            0.0001f,
        )
        assertEquals(
            1f,
            playerBufferedProgressFraction(
                bufferedPositionMs = 15_000L,
                durationMs = 60_000L,
                sourceUri = "https://example.com/video.mp4",
                isSourceFullyCached = true,
            ),
            0f,
        )
        assertEquals(
            0f,
            playerBufferedProgressFraction(
                bufferedPositionMs = 0L,
                durationMs = 0L,
                sourceUri = "https://example.com/video.mp4",
                isSourceFullyCached = true,
            ),
            0f,
        )
        assertEquals(0.25f, playerBufferedProgressFraction(15_000L, 60_000L, null), 0.0001f)
    }

    /** 同排布局中的预览使用 Slider 的局部范围，而非把整屏误当作轨道。 */
    @Test
    fun thumbnailPreviewUsesMeasuredInlineSliderBounds() {
        assertEquals(
            226,
            calculateSeekPreviewLeft(
                1000,
                160,
                0.25f,
                12f,
                false,
                trackLeft = 100f,
                trackWidth = 800f,
            ),
        )
        assertEquals(
            614,
            calculateSeekPreviewLeft(
                1000,
                160,
                0.25f,
                12f,
                true,
                trackLeft = 100f,
                trackWidth = 800f,
            ),
        )
        assertEquals(
            32,
            calculateSeekPreviewLeft(1000, 160, 0f, 12f, false, trackLeft = 100f, trackWidth = 800f),
        )
        assertEquals(
            808,
            calculateSeekPreviewLeft(1000, 160, 1f, 12f, false, trackLeft = 100f, trackWidth = 800f),
        )
        assertEquals(
            420,
            calculateSeekPreviewLeft(
                1000,
                160,
                1f,
                12f,
                false,
                SeekPreviewPosition.Center,
                100f,
                800f,
            ),
        )
    }

    /** 非边缘位置的预览中心与滑块中心一致，不再固定于播放器正中。 */
    @Test
    fun thumbnailPreviewFollowsThumbAcrossTrack() {
        assertEquals(175, calculateSeekPreviewLeft(1000, 160, 0.25f, 10f, false))
        assertEquals(420, calculateSeekPreviewLeft(1000, 160, 0.5f, 10f, false))
        assertEquals(665, calculateSeekPreviewLeft(1000, 160, 0.75f, 10f, false))
    }

    /** 端点贴边时预览仍完整落在控制层宽度内。 */
    @Test
    fun thumbnailPreviewClampsBothEdges() {
        assertEquals(0, calculateSeekPreviewLeft(320, 160, 0f, 10f, false))
        assertEquals(160, calculateSeekPreviewLeft(320, 160, 1f, 10f, false))
        assertEquals(0, calculateSeekPreviewLeft(320, 160, -1f, 10f, false))
        assertEquals(160, calculateSeekPreviewLeft(320, 160, 2f, 10f, false))
    }

    /** RTL 下只反转进度方向，居中和边界夹紧规则保持一致。 */
    @Test
    fun thumbnailPreviewMirrorsTrackInRtl() {
        assertEquals(665, calculateSeekPreviewLeft(1000, 160, 0.25f, 10f, true))
        assertEquals(175, calculateSeekPreviewLeft(1000, 160, 0.75f, 10f, true))
        assertEquals(840, calculateSeekPreviewLeft(1000, 160, 0f, 10f, true))
        assertEquals(0, calculateSeekPreviewLeft(1000, 160, 1f, 10f, true))
    }

    /** 未测量、超窄或无效输入不会形成越界坐标或非有限值。 */
    @Test
    fun thumbnailPreviewHandlesUnavailableGeometry() {
        assertEquals(0, calculateSeekPreviewLeft(0, 160, 0.5f, 10f, false))
        assertEquals(0, calculateSeekPreviewLeft(100, 160, 0.5f, 10f, false))
        assertEquals(0, calculateSeekPreviewLeft(320, 160, Float.NaN, Float.NaN, false))
    }

    @Test
    fun invalidGestureInputCannotLeaveAnActivePreview() {
        val state = SeekPreviewState()
        assertTrue(state.startGesture(20_000L, 1000f, 120_000L))
        assertFalse(state.startGesture(20_000L, Float.NaN, 120_000L))
        assertFalse(state.isActive)
        assertNull(state.commit())
        assertNull(calculateSeekTarget(20_000L, Double.NaN, 1000f, 120_000L))
        assertNull(calculateSeekTarget(20_000L, 100.0, Float.POSITIVE_INFINITY, 120_000L))
    }

    @Test
    fun fractionalMovesUseTheirTotalDisplacementWithoutTruncation() {
        val state = SeekPreviewState()
        state.startGesture(10_000L, 1000f, 120_000L)
        repeat(200) { index -> state.updateGesture((index + 1) * 0.5) }
        assertEquals(16_000L, state.targetPositionMs)
        assertEquals(16_000L, calculateSeekTarget(10_000L, 100.0, 1000f, 120_000L))
        assertEquals(16_000L, state.commit())
        assertNull(state.commit())
    }

    @Test
    fun horizontalDominanceLocksGesture() {
        val touchSlop = 10f
        // 横向移动 15f，纵向移动 5f，满足 absX >= touchSlop 且 absX >= 1.5 * absY
        val decision = playerGestureDirection(dx = 15f, dy = 5f, slop = touchSlop)
        assertEquals(PlayerGestureDirection.Horizontal, decision)
    }

    @Test
    fun verticalDominanceLocksAndUnclearDirectionRejectsSequence() {
        val touchSlop = 10f
        // 纵向占优
        val verticalDominant = playerGestureDirection(dx = 2f, dy = 12f, slop = touchSlop)
        assertEquals(PlayerGestureDirection.Vertical, verticalDominant)

        // 横向虽大于 touchSlop，但未达到 1.5 倍纵向（12 < 1.5 * 10 = 15）
        val unclearDirection = playerGestureDirection(dx = 12f, dy = 10f, slop = touchSlop)
        assertEquals(PlayerGestureDirection.Rejected, unclearDirection)

        // 未达到 touchSlop
        val belowSlop = playerGestureDirection(dx = 5f, dy = 5f, slop = touchSlop)
        assertEquals(PlayerGestureDirection.Pending, belowSlop)
        assertEquals(
            PlayerGestureDirection.Rejected,
            playerGestureDirection(Float.NaN, 0f, touchSlop),
        )
    }

    @Test
    fun edgeProtectionRejectsBoundaryTouches() {
        val width = 1000f
        val height = 600f
        val edgeMargin = 24f

        // 顶边缘
        assertTrue(
            isWithinEdgeProtection(
                x = 500f,
                y = 10f,
                width = width,
                height = height,
                edgeMargin = edgeMargin,
            )
        )
        // 底边缘
        assertTrue(
            isWithinEdgeProtection(
                x = 500f,
                y = 590f,
                width = width,
                height = height,
                edgeMargin = edgeMargin,
            )
        )
        // 左边缘
        assertTrue(
            isWithinEdgeProtection(
                x = 10f,
                y = 300f,
                width = width,
                height = height,
                edgeMargin = edgeMargin,
            )
        )
        // 右边缘
        assertTrue(
            isWithinEdgeProtection(
                x = 990f,
                y = 300f,
                width = width,
                height = height,
                edgeMargin = edgeMargin,
            )
        )
        // 安全区域内部
        assertFalse(
            isWithinEdgeProtection(
                x = 500f,
                y = 300f,
                width = width,
                height = height,
                edgeMargin = edgeMargin,
            )
        )
    }

    @Test
    fun calculateSeekTargetMapsFullWidthAndClamps() {
        // 长视频：duration = 200s，fullWidth 对应 60s
        val duration = 200_000L
        val width = 1000f
        val startPos = 30_000L

        // 滑动半个屏幕宽（500px），对应 +30s
        val targetHalf =
            calculateSeekTarget(
                startPositionMs = startPos,
                accumulatedDx = 500.0,
                containerWidth = width,
                durationMs = duration,
            )
        assertEquals(60_000L, targetHalf)

        // 短视频：duration = 40s，fullWidth 对应 20s (duration / 2)
        val shortDuration = 40_000L
        val targetShort =
            calculateSeekTarget(
                startPositionMs = 10_000L,
                accumulatedDx = 1000.0, // 满宽
                containerWidth = width,
                durationMs = shortDuration,
            )
        assertEquals(30_000L, targetShort)

        // 左超界 clamp 到 0
        val targetUnderflow =
            calculateSeekTarget(
                startPositionMs = 10_000L,
                accumulatedDx = -1000.0, // -60s -> -50s
                containerWidth = width,
                durationMs = duration,
            )
        assertEquals(0L, targetUnderflow)

        // 右超界 clamp 到 duration
        val targetOverflow =
            calculateSeekTarget(
                startPositionMs = 180_000L,
                accumulatedDx = 1000.0, // +60s -> 240s
                containerWidth = width,
                durationMs = duration,
            )
        assertEquals(duration, targetOverflow)
    }

    @Test
    fun calculateSeekTargetRejectsInvalidDurationOrWidth() {
        val width = 1000f
        val startPos = 10_000L

        // 未知/非正时长
        assertNull(calculateSeekTarget(startPos, 100.0, width, 0L))
        assertNull(calculateSeekTarget(startPos, 100.0, width, -100L))

        // 非法宽度
        assertNull(calculateSeekTarget(startPos, 100.0, 0f, 100_000L))
        assertNull(calculateSeekTarget(startPos, 100.0, -100f, 100_000L))
    }

    @Test
    fun rapidReversalOverBoundaryPreservesBaselineWithoutDrift() {
        val duration = 100_000L
        val width = 1000f
        val startPos = 10_000L // 10s 起始，timeSpanMs = 50s (100s / 2)

        // 步骤 1：先向左滑 -500px，对应 -25s。rawTarget = -15s，clamp 到 0s
        val targetLeft =
            calculateSeekTarget(
                startPositionMs = startPos,
                accumulatedDx = -500.0,
                containerWidth = width,
                durationMs = duration,
            )
        assertEquals(0L, targetLeft)

        // 步骤 2：手势反向右滑，累计位移变为 -100px（相对起始点只偏左 100px），对应 -5s。
        // 因为累计位移从 startPos 计算，所以 rawTarget 应为 10s - 5s = 5s
        val targetReversed =
            calculateSeekTarget(
                startPositionMs = startPos,
                accumulatedDx = -100.0,
                containerWidth = width,
                durationMs = duration,
            )
        assertEquals(5_000L, targetReversed)
    }

    @Test
    fun seekPreviewStateTracksProgressAndHandlesCancel() {
        val state = SeekPreviewState()
        assertFalse(state.isActive)

        // 启动手势
        val started =
            state.startGesture(
                startPositionMs = 20_000L,
                containerWidth = 1000f,
                durationMs = 120_000L,
            )
        assertTrue(started)
        assertTrue(state.isActive)
        assertEquals(20_000L, state.startPositionMs)
        assertEquals(20_000L, state.targetPositionMs)

        // 滑动 +250px（对应 +15s）
        state.updateGesture(accumulatedDx = 250.0)
        assertEquals(35_000L, state.targetPositionMs)
        assertEquals(15_000L, state.deltaMs)
        assertEquals("+00:15", state.deltaTimeText)

        // 场景 A：手势取消（系统抢占/取消）
        state.cancel()
        assertFalse(state.isActive)
        assertNull(state.commit())

        // 场景 B：重新启动手势并正常提交
        state.startGesture(startPositionMs = 20_000L, containerWidth = 1000f, durationMs = 120_000L)
        state.updateGesture(accumulatedDx = 500.0) // +30s
        assertEquals(50_000L, state.targetPositionMs)

        val commitTarget = state.commit()
        assertEquals(50_000L, commitTarget)
        assertFalse(state.isActive)
        assertEquals(50_000L, state.pendingSeekTarget)
    }

    @Test
    fun sliderPreviewAndAntiReboundMechanism() {
        val state = SeekPreviewState()
        val duration = 60_000L

        // 启动 Slider 拖动
        assertTrue(state.startSlider(startPositionMs = 10_000L, durationMs = duration))
        assertTrue(state.isActive)
        assertEquals(SeekSource.Slider, state.source)

        // 拖动到 50% 位置（30s）
        state.updateSlider(0.5f)
        assertEquals(30_000L, state.targetPositionMs)
        assertEquals(20_000L, state.deltaMs)
        assertEquals("+00:20", state.deltaTimeText)
        assertEquals("00:30", state.targetTimeText)

        // 正常松手提交
        val seekPos = state.commit()
        assertEquals(30_000L, seekPos)
        assertEquals(30_000L, state.pendingSeekTarget)

        // 轮询到旧位置（由于播放器异步尚未跳到新位置，例如还在 10200ms），不清除 pending
        state.notifyCurrentPositionPolled(10_200L)
        assertEquals(30_000L, state.pendingSeekTarget)

        // 播放器跳转完成，轮询到 29_800ms（相差 200ms <= 600ms），自动清除 pending
        state.notifyCurrentPositionPolled(29_800L)
        assertNull(state.pendingSeekTarget)

        // 再次设置 pending 并模拟媒体切换/显式超时清除
        state.startSlider(10_000L, duration)
        state.commit()
        assertNotNull(state.pendingSeekTarget)
        state.clearPending()
        assertNull(state.pendingSeekTarget)
    }

    @Test
    fun previewPositionUsesStableKeysAndDefaultsToFollowingSlider() {
        assertEquals(SeekPreviewPosition.Center, SeekPreviewPosition.fromKey("center"))
        assertEquals(SeekPreviewPosition.FollowSlider, SeekPreviewPosition.fromKey("follow_slider"))
        assertEquals(SeekPreviewPosition.FollowSlider, SeekPreviewPosition.fromKey(null))
        assertEquals(SeekPreviewPosition.FollowSlider, SeekPreviewPosition.fromKey("invalid"))
    }

    @Test
    fun centeredPreviewIgnoresProgressAndLayoutDirection() {
        listOf(false, true).forEach { isRtl ->
            listOf(0f, 0.5f, 1f, Float.NaN).forEach { fraction ->
                assertEquals(
                    80,
                    calculateSeekPreviewLeft(
                        containerWidth = 320,
                        previewWidth = 160,
                        fraction = fraction,
                        thumbInset = 10f,
                        isRtl = isRtl,
                        position = SeekPreviewPosition.Center,
                    ),
                )
            }
        }
        assertEquals(
            0,
            calculateSeekPreviewLeft(80, 160, 0f, 10f, false, SeekPreviewPosition.Center),
        )
    }

    /** 拖动预览框宽高比自适应横屏、竖屏与方形视频，并在矮空间内等比缩放。 */
    @Test
    fun seekPreviewAspectRatioAndFrameSizeAdaptToPortraitAndLandscapeVideos() {
        // 1. 宽高比优先级：PlayerState.VideoSize > 已解码帧宽高 > 默认 16:9
        assertEquals(
            9f / 16f,
            resolveSeekPreviewAspectRatio(PlayerState.VideoSize(1080, 1920), 320, 180),
            0.0001f,
        )
        assertEquals(
            9f / 16f,
            resolveSeekPreviewAspectRatio(PlayerState.VideoSize.UNKNOWN, 180, 320),
            0.0001f,
        )
        assertEquals(
            16f / 9f,
            resolveSeekPreviewAspectRatio(PlayerState.VideoSize.UNKNOWN, 0, 0),
            0.0001f,
        )

        // 2. 横屏 16:9 在充足空间内为 160x90
        val landscape = calculateSeekPreviewFrameSize(16f / 9f, maxWidthDp = 240f, maxHeightDp = 240f)
        assertNotNull(landscape)
        assertEquals(160f, landscape!!.first, 0.01f)
        assertEquals(90f, landscape.second, 0.01f)

        // 3. 竖屏 9:16 在充足空间内自适应为 90x160（高大于宽，不再嵌在横屏框中变小）
        val portrait = calculateSeekPreviewFrameSize(9f / 16f, maxWidthDp = 240f, maxHeightDp = 240f)
        assertNotNull(portrait)
        assertEquals(90f, portrait!!.first, 0.01f)
        assertEquals(160f, portrait.second, 0.01f)
        assertTrue(portrait.second > portrait.first)

        // 4. 方形 1:1 限制在 120x120
        val square = calculateSeekPreviewFrameSize(1f, maxWidthDp = 240f, maxHeightDp = 240f)
        assertNotNull(square)
        assertEquals(120f, square!!.first, 0.01f)
        assertEquals(120f, square.second, 0.01f)

        // 5. 受限高度（如仅剩 80dp 高）下竖屏仍保持 9:16 比例等比缩小为 45x80，低于最小阈值则返回 null
        val constrainedPortrait =
            calculateSeekPreviewFrameSize(9f / 16f, maxWidthDp = 200f, maxHeightDp = 80f)
        assertNotNull(constrainedPortrait)
        assertEquals(45f, constrainedPortrait!!.first, 0.01f)
        assertEquals(80f, constrainedPortrait.second, 0.01f)
        assertNull(calculateSeekPreviewFrameSize(9f / 16f, maxWidthDp = 200f, maxHeightDp = 20f))
    }
}
