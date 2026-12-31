package me.rerere.awara.ui.component.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.PlaybackEndBehavior
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.onMediaPress
import me.rerere.awara.ui.style.Awara

/** A-B 循环的黄色：按钮、进度条上的区间和小旗。和进度条的强调色分得开 */
internal val PlayerAbLoopColor = Color(0xFFFFCA28)

/** [PlayerAbLoopColor] 上的字 */
internal val OnPlayerAbLoopColor = Color(0xFF1A1C22)

/** 播完行为按钮，按一下换一档。播完暂停时画得淡，表示没有开循环。 */
@Composable
internal fun PlayerEndBehaviorButton(
    behavior: PlaybackEndBehavior,
    onCycle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = stringResource(behavior.label)
    PlayerControlIconButton(
        icon =
            when (behavior) {
                PlaybackEndBehavior.PAUSE -> Awara.icons.repeat
                PlaybackEndBehavior.AUTO_REPLAY -> Awara.icons.repeatOne
                PlaybackEndBehavior.PLAY_NEXT -> Awara.icons.autoPlayNext
            },
        contentDescription = stringResource(R.string.player_end_behavior_action),
        onClick = onCycle,
        modifier =
            modifier.testTag("player_end_behavior_button").semantics { stateDescription = current },
        dimmed = behavior == PlaybackEndBehavior.PAUSE,
    )
}

/** 按钮上的字：只设了 A 点时是「A-」。 */
internal fun resolveAbLoopButtonLabel(abLoop: PlayerAbLoopState): String =
    if (abLoop.hasStart && !abLoop.isActive) "A-" else "A-B"

/**
 * 全屏顶栏的 A-B 循环按钮和它的菜单。
 *
 * 没设时是白框，只设了 A 点是黄框，循环中是黄底。
 *
 * @param canSetAbLoop 视频还没准备好、或者不能跳转时不能设点
 * @param onTogglePointB 没有 B 点时设 B 点，已经有了就取消它、留着 A 点
 */
@Composable
internal fun PlayerAbLoopSelector(
    abLoop: PlayerAbLoopState,
    canSetAbLoop: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSetPointA: () -> Unit,
    onTogglePointB: () -> Unit,
    onClearAbLoop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.player_ab_loop_action)
    val pointA = abLoop.startMs?.let { stringResource(R.string.player_ab_point_a_value, formatTime(it)) }
    val pointB = abLoop.endMs?.let { stringResource(R.string.player_ab_point_b_value, formatTime(it)) }
    val setA = stringResource(R.string.player_ab_set_a)
    val setB = stringResource(R.string.player_ab_set_b)
    val clear = stringResource(R.string.player_ab_clear)
    val notSet = stringResource(R.string.player_ab_not_set)
    Box(modifier) {
        Box(
            modifier =
                Modifier.size(LocalPlayerControlDimensions.current.slotSize)
                    .onMediaPress { onExpandedChange(!expanded) }
                    .testTag("player_ab_loop_selector")
                    .semantics {
                        contentDescription = title
                        stateDescription =
                            listOfNotNull(pointA, pointB).joinToString().ifEmpty { notSet }
                    },
            contentAlignment = Alignment.Center,
        ) {
            AbLoopBadge(abLoop)
        }
        AwaraDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.testTag("player_ab_loop_menu"),
            title = title,
        ) {
            item(
                label = pointA ?: setA,
                onClick = onSetPointA,
                selected = abLoop.hasStart,
                enabled = canSetAbLoop,
            )
            item(
                label = pointB ?: setB,
                onClick = onTogglePointB,
                selected = abLoop.hasEnd,
                enabled = abLoop.hasEnd || (canSetAbLoop && abLoop.hasStart),
            )
            divider()
            item(
                label = clear,
                onClick = onClearAbLoop,
                destructive = true,
                enabled = abLoop.hasStart,
            )
        }
    }
}

@Composable
private fun AbLoopBadge(abLoop: PlayerAbLoopState) {
    val shape = RoundedCornerShape(Awara.shapes.extraSmall)
    val color =
        if (abLoop.hasStart) PlayerAbLoopColor
        else AwaraOnMediaDefaults.ContentColor.copy(alpha = 0.85f)
    val background =
        when {
            abLoop.isActive -> PlayerAbLoopColor
            abLoop.hasStart -> PlayerAbLoopColor.copy(alpha = 0.16f)
            else -> Color.Transparent
        }
    Box(
        modifier =
            Modifier.defaultMinSize(minWidth = 30.dp, minHeight = 20.dp)
                .background(background, shape)
                .border(1.5.dp, color, shape)
                .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        AwaraText(
            text = resolveAbLoopButtonLabel(abLoop),
            style = Awara.typography.caption2.copy(fontWeight = FontWeight.Bold),
            color = if (abLoop.isActive) OnPlayerAbLoopColor else color,
            maxLines = 1,
        )
    }
}
