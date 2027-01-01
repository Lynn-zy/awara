package me.rerere.awara.ui.component.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.PlaybackEndBehavior
import me.rerere.awara.ui.component.awara.AwaraOnMediaIcon
import me.rerere.awara.ui.component.awara.AwaraOnMediaPill
import me.rerere.awara.ui.component.awara.AwaraOnMediaText
import me.rerere.awara.ui.style.Awara

/** 换画面缩放档位的提示留多久（毫秒） */
internal const val SCALE_MODE_FEEDBACK_DURATION_MS = 1200L

/** 双指松开后，倍数的提示再留多久（毫秒） */
internal const val PINCH_ZOOM_FEEDBACK_HOLD_MS = 800L

/** 画面缩放的提示：换了档位，或者双指正在缩放。 */
internal sealed interface PlayerScaleFeedback {
    val version: Int

    data class Mode(val mode: PlayerScaleMode, override val version: Int) : PlayerScaleFeedback

    data class PinchZoom(
        val scale: Float,
        val active: Boolean,
        override val version: Int,
    ) : PlayerScaleFeedback
}

/** 播完行为和 A-B 循环的提示。 */
internal sealed interface PlayerLoopFeedback {
    val version: Int

    data class EndBehavior(
        val behavior: PlaybackEndBehavior,
        override val version: Int,
    ) : PlayerLoopFeedback

    data class AbPointASet(val startMs: Long, override val version: Int) : PlayerLoopFeedback

    data class AbLoopActivated(
        val startMs: Long,
        val endMs: Long,
        override val version: Int,
    ) : PlayerLoopFeedback

    data class AbPointBCleared(override val version: Int) : PlayerLoopFeedback

    data class AbLoopCleared(override val version: Int) : PlayerLoopFeedback

    data class AbInvalidEnd(override val version: Int) : PlayerLoopFeedback
}

/** 缩放档位的叫法。 */
internal val PlayerScaleMode.label: Int
    get() =
        when (this) {
            PlayerScaleMode.FIT -> R.string.player_scale_mode_fit
            PlayerScaleMode.FILL -> R.string.player_scale_mode_fill
            PlayerScaleMode.ORIGINAL -> R.string.player_scale_mode_original
        }

/** 播完行为的叫法。 */
internal val PlaybackEndBehavior.label: Int
    get() =
        when (this) {
            PlaybackEndBehavior.PAUSE -> R.string.player_end_behavior_pause
            PlaybackEndBehavior.AUTO_REPLAY -> R.string.player_end_behavior_loop
            PlaybackEndBehavior.PLAY_NEXT -> R.string.player_end_behavior_play_next
        }

@Composable
internal fun PlayerScaleNotice(feedback: PlayerScaleFeedback?, modifier: Modifier = Modifier) {
    PlayerNotice(feedback, modifier.testTag("player_scale_feedback")) {
        when (it) {
            is PlayerScaleFeedback.Mode -> NoticeText(stringResource(it.mode.label))
            is PlayerScaleFeedback.PinchZoom ->
                NoticeText(
                    stringResource(R.string.player_gesture_zoom, it.scale),
                    icon = Awara.icons.zoomIn,
                )
        }
    }
}

@Composable
internal fun PlayerLoopNotice(feedback: PlayerLoopFeedback?, modifier: Modifier = Modifier) {
    PlayerNotice(feedback, modifier.testTag("player_loop_feedback")) {
        NoticeText(
            when (it) {
                is PlayerLoopFeedback.EndBehavior -> stringResource(it.behavior.label)
                is PlayerLoopFeedback.AbPointASet ->
                    stringResource(R.string.player_ab_point_a_set, formatTime(it.startMs))
                is PlayerLoopFeedback.AbLoopActivated ->
                    stringResource(
                        R.string.player_ab_loop_active,
                        formatTime(it.startMs),
                        formatTime(it.endMs),
                    )
                is PlayerLoopFeedback.AbPointBCleared ->
                    stringResource(R.string.player_ab_point_b_cleared)
                is PlayerLoopFeedback.AbLoopCleared ->
                    stringResource(R.string.player_ab_loop_cleared)
                is PlayerLoopFeedback.AbInvalidEnd ->
                    stringResource(R.string.player_ab_invalid_end)
            }
        )
    }
}

/** 从上次的位置接着放时，左下角的「已定位到 01:12」。 */
@Composable
internal fun PlayerResumedNotice(
    notice: PlayerState.ResumedPositionNotice?,
    modifier: Modifier = Modifier,
) {
    PlayerNotice(notice, modifier.testTag("player_resumed_position_notice")) {
        NoticeText(stringResource(R.string.player_resumed_position, formatTime(it.positionMs)))
    }
}

/** 一句话的提示：马上出现，收起时淡出。[value] 变成空以后，淡出的过程里还写着原来的话。 */
@Composable
private fun <T : Any> PlayerNotice(
    value: T?,
    modifier: Modifier,
    content: @Composable (T) -> Unit,
) {
    var lastValue by remember { mutableStateOf(value) }
    if (value != null) lastValue = value
    AnimatedVisibility(
        visible = value != null,
        modifier = modifier,
        enter = EnterTransition.None,
        exit = fadeOut(Awara.motion.fade.spec()),
    ) {
        AwaraOnMediaPill { lastValue?.let { content(it) } }
    }
}

@Composable
private fun NoticeText(text: String, icon: ImageVector? = null) {
    if (icon != null) AwaraOnMediaIcon(icon)
    AwaraOnMediaText(text)
}
