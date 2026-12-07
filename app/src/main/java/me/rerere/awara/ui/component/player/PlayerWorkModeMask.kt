package me.rerere.awara.ui.component.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.rerere.awara.R

internal const val PLAYER_WORK_MODE_MASK_TEST_TAG = "player_work_mode_mask"
internal const val PLAYER_WORK_MODE_MASK_HINT_TEST_TAG = "player_work_mode_mask_hint"

/**
 * 工作模式下的播放器未起播首帧遮罩层，位于 [PlayerBase] 之上、[PlayerController] 之下。
 *
 * 因底层视频渲染使用 `SurfaceView` 无法直接应用 Compose 模糊，采用不透明深色遮罩完全隐藏未起播首帧；
 * 入场无延迟以避免首帧解码瞬间闪现，媒体就绪待播时展示低调提示，用户点击起播后短促淡出。
 *
 * @param state 播放器运行状态
 * @param workMode 是否已开启全局工作模式
 * @param modifier 作用于外层容器的修饰符
 */
@Composable
internal fun PlayerWorkModeMask(
    state: PlayerState,
    workMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val visible =
        shouldShowPlayerWorkModeMask(
            workMode = workMode,
            hasStartedPlayback = state.hasStartedPlayback,
            playing = state.playing,
            playWhenReady = state.playWhenReady,
            playbackError = state.playbackError,
        )
    val showHint =
        shouldShowPlayerWorkModeMaskHint(
            playbackState = state.state,
            showLoading = state.showLoading,
            playbackError = state.playbackError,
        )
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(durationMillis = 150)),
        modifier = modifier,
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(Color.Black)
                    .testTag(PLAYER_WORK_MODE_MASK_TEST_TAG),
            contentAlignment = Alignment.Center,
        ) {
            if (showHint) {
                Column(
                    modifier =
                        Modifier.padding(horizontal = 24.dp)
                            .testTag(PLAYER_WORK_MODE_MASK_HINT_TEST_TAG),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(R.string.work_mode_player_mask_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
