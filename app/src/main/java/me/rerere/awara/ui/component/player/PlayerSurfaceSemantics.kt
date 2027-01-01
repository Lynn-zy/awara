package me.rerere.awara.ui.component.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import me.rerere.awara.R

/**
 * 读屏时画面上能做的事：点一下和手指点一样，另外能快退、快进，不用双击。
 *
 * 控件收起以后画面上没有别的东西能点，要靠它把控件叫出来。
 */
@Composable
internal fun Modifier.playerSurfaceSemantics(
    state: PlayerState,
    session: PlayerFeedbackSessionState,
    interaction: PlayerTapInteractionState,
): Modifier {
    val surface = stringResource(R.string.player_surface)
    val tapLabel =
        when (interaction.tapAction) {
            PlayerTapAction.None -> null
            PlayerTapAction.Start -> stringResource(R.string.player_play)
            PlayerTapAction.Replay -> stringResource(R.string.player_replay)
            PlayerTapAction.ToggleControls ->
                stringResource(
                    if (state.controllerState.bottomVisible) R.string.player_hide_controls
                    else R.string.player_show_controls
                )
        }
    val stepSeconds = (resolveDoubleTapSeekStepMs(state.duration) / 1000).toInt()
    val rewind = stringResource(R.string.player_rewind_seconds, stepSeconds)
    val forward = stringResource(R.string.player_forward_seconds, stepSeconds)
    return semantics {
        contentDescription = surface
        if (tapLabel != null) {
            onClick(tapLabel) {
                session.handleSingleTap(state, interaction, Offset.Unspecified)
                true
            }
        }
        if (stepSeconds > 0) {
            customActions =
                listOf(
                    CustomAccessibilityAction(rewind) {
                        session.triggerSideDoubleTapSeek(
                            state,
                            PlayerDoubleTapZone.LEFT,
                            Offset.Unspecified,
                        )
                        true
                    },
                    CustomAccessibilityAction(forward) {
                        session.triggerSideDoubleTapSeek(
                            state,
                            PlayerDoubleTapZone.RIGHT,
                            Offset.Unspecified,
                        )
                        true
                    },
                )
        }
    }
}
