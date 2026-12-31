package me.rerere.awara.ui.component.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.component.awara.AwaraOnMediaIconButton
import me.rerere.awara.ui.component.awara.AwaraOnMediaLoading
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara

private val ReplayButtonSize = DpSize(56.dp, 56.dp)
private val StartButtonSize = DpSize(56.dp, 40.dp)

/**
 * 画面正中的状态：缓冲中、放不了、播完可以重播。
 *
 * @param showsLoading 缓冲得够久了，该显示加载圈
 * @param isSuppressed 正在拖进度或调亮度、音量，中间要让给它们的提示
 */
@Composable
internal fun PlayerCenterStatus(
    state: PlayerState,
    showsLoading: Boolean,
    isSuppressed: Boolean,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isSuppressed) return
    val error = state.playbackError
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            error != null -> PlaybackErrorPanel(error, onRetry = { state.retry() })
            state.state == PlayerState.State.ENDED && state.duration > 0 ->
                AwaraOnMediaIconButton(
                    icon = Awara.icons.reset,
                    contentDescription = stringResource(R.string.player_replay),
                    onClick = onReplay,
                    touchSize = ReplayButtonSize,
                    iconSize = 28.dp,
                    modifier =
                        Modifier.background(AwaraOnMediaDefaults.PillColor, CircleShape)
                            .testTag("player_center_replay_button"),
                )
            state.showLoading && showsLoading -> AwaraOnMediaLoading()
        }
    }
}

@Composable
private fun PlaybackErrorPanel(error: PlayerState.PlaybackError, onRetry: () -> Unit) {
    Column(
        modifier =
            Modifier.widthIn(max = 280.dp)
                .background(
                    AwaraOnMediaDefaults.PanelColor,
                    RoundedCornerShape(Awara.shapes.large),
                )
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .testTag("player_error_overlay"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Awara.icons.warning,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = AwaraOnMediaDefaults.ContentColor,
        )
        AwaraText(
            text = stringResource(R.string.player_playback_failed, error.message),
            style = Awara.typography.subhead.copy(textAlign = TextAlign.Center),
            color = AwaraOnMediaDefaults.ContentColor,
            maxLines = 3,
        )
        AwaraButton(
            text = stringResource(R.string.retry),
            onClick = onRetry,
            modifier = Modifier.testTag("player_retry_button"),
            variant = AwaraButtonVariant.Secondary,
            size = AwaraButtonSize.Small,
            icon = Awara.icons.refresh,
        )
    }
}

/**
 * 还没放过时右下角的播放按钮。
 *
 * 点画面任何地方都是开始放，手指点到它上面也一样，所以它不接触摸，只给读屏一个能点的东西。
 */
@Composable
internal fun PlayerStartButton(onStart: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.player_play)
    Box(
        modifier =
            modifier
                .size(StartButtonSize)
                .background(AwaraOnMediaDefaults.PillColor, CircleShape)
                .testTag("player_start_button")
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick {
                        onStart()
                        true
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Awara.icons.playFilled,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = AwaraOnMediaDefaults.ContentColor,
        )
    }
}
