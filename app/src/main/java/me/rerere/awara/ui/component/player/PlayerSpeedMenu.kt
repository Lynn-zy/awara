package me.rerere.awara.ui.component.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu

/** 倍速按钮上和菜单里的写法。长按时的临时倍速不写在这里。 */
internal fun playbackSpeedLabel(speed: Float): String = if (speed == 2f) "2x" else "${speed}x"

/**
 * 底栏的倍速按钮和它的菜单。
 *
 * @param onSpeedSelected 返回有没有调成。没调成时菜单不收，在最后一行说明
 */
@Composable
internal fun PlayerSpeedSelector(
    currentSpeed: Float,
    expanded: Boolean,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSpeedSelected: (Float) -> Boolean,
) {
    var failed by remember(expanded) { mutableStateOf(false) }
    val title = stringResource(R.string.player_playback_speed)
    val failedLabel = stringResource(R.string.player_speed_change_failed)
    Box {
        PlayerOptionButton(
            text = playbackSpeedLabel(currentSpeed),
            description = title,
            onClick = { onExpandedChange(true) },
            modifier = Modifier.testTag("player_speed_selector"),
            enabled = enabled,
        )
        AwaraDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.testTag("player_speed_menu"),
            title = title,
        ) {
            PlayerPlaybackSpeeds.forEach { speed ->
                item(
                    label = playbackSpeedLabel(speed),
                    selected = speed == currentSpeed,
                    onClick = {
                        if (!onSpeedSelected(speed)) {
                            failed = true
                            onExpandedChange(true)
                        }
                    },
                )
            }
            if (failed) item(label = failedLabel, onClick = {}, enabled = false)
        }
    }
}
