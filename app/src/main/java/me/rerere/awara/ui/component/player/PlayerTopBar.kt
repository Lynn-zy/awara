package me.rerere.awara.ui.component.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.diagnostics.CdnConnectionSnapshot
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.common.CdnConnectionDebugText
import me.rerere.awara.ui.style.Awara

/**
 * 播放器顶栏：返回、标题、清晰度；全屏时多出缩放、旋转、A-B 循环和播完行为。
 *
 * 收起时仍占着原来的高度，画面中间的提示不会跟着上下移动。
 *
 * @param stacked 竖屏全屏时分两行，标题一行，全屏多出的按钮靠右放第二行；一行放不下标题
 * @param connections 打开「CDN 连接调试」时显示连着哪些节点
 * @param actions 最右边的清晰度按钮
 */
@Composable
internal fun PlayerTopControlBar(
    state: PlayerState,
    fullscreen: Boolean,
    stacked: Boolean,
    topVisible: Boolean,
    showsEndBehavior: Boolean,
    loopMenuExpanded: Boolean,
    connections: CdnConnectionSnapshot?,
    navigationIcon: (@Composable () -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    onCycleScaleMode: () -> Unit,
    onLoopMenuExpandedChange: (Boolean) -> Unit,
    onSetAbLoopPointA: () -> Unit,
    onToggleAbLoopPointB: () -> Unit,
    onClearAbLoop: () -> Unit,
    onCycleEndBehavior: () -> Unit,
    onRotateClick: (() -> Unit)?,
) {
    val rowHeight = LocalPlayerControlDimensions.current.slotSize
    val fade = Awara.motion.fade
    val fullscreenTools: @Composable () -> Unit = {
        PlayerScaleModeButton(state.videoTransform, onCycleScaleMode)
        if (onRotateClick != null) {
            PlayerControlIconButton(
                icon = Awara.icons.screenRotate,
                contentDescription = stringResource(R.string.player_rotate_screen),
                onClick = onRotateClick,
                modifier = Modifier.testTag("player_rotate_screen_button"),
            )
        }
        PlayerAbLoopSelector(
            abLoop = state.abLoopState,
            canSetAbLoop = state.duration > 0L && state.player.isCurrentMediaItemSeekable,
            expanded = loopMenuExpanded,
            onExpandedChange = onLoopMenuExpandedChange,
            onSetPointA = onSetAbLoopPointA,
            onTogglePointB = onToggleAbLoopPointB,
            onClearAbLoop = onClearAbLoop,
        )
        if (showsEndBehavior) {
            PlayerEndBehaviorButton(state.effectiveEndBehavior, onCycleEndBehavior)
        }
    }
    Box(modifier = Modifier.fillMaxWidth().heightIn(min = if (stacked) rowHeight * 2 else rowHeight)) {
        AnimatedVisibility(
            visible = topVisible,
            enter = fadeIn(fade.spec()),
            exit = fadeOut(fade.spec()),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.fillMaxWidth().testTag("player_top_controls")) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = rowHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    navigationIcon?.invoke()
                    PlayerTitle(state, large = fullscreen && !stacked, Modifier.weight(1f))
                    if (fullscreen && !stacked) fullscreenTools()
                    actions()
                }
                if (stacked) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = rowHeight),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        connections?.let { PlayerCdnDebugBadge(it) }
                        Spacer(Modifier.weight(1f))
                        fullscreenTools()
                    }
                }
            }
        }
        if (!topVisible) {
            connections?.let { PlayerCdnDebugBadge(it, Modifier.align(Alignment.TopStart)) }
        }
    }

    if (topVisible && !stacked) connections?.let { PlayerCdnDebugBadge(it) }
}

@Composable
private fun PlayerTitle(state: PlayerState, large: Boolean, modifier: Modifier) {
    val typography = Awara.typography
    AwaraText(
        text = state.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty(),
        modifier = modifier.padding(horizontal = 4.dp).testTag("player_title"),
        style =
            (if (large) typography.callout else typography.subhead).copy(
                fontWeight = FontWeight.SemiBold,
                shadow = AwaraOnMediaDefaults.TextShadow,
            ),
        color = AwaraOnMediaDefaults.ContentColor,
        maxLines = 1,
    )
}

/** 按一下换一档；双指缩放过以后先复位，图标也换成复位的。 */
@Composable
private fun PlayerScaleModeButton(transform: PlayerVideoTransformState, onClick: () -> Unit) {
    val current =
        if (transform.isCustomTransform) {
            stringResource(R.string.player_gesture_zoom, transform.gestureScale)
        } else {
            stringResource(transform.scaleMode.label)
        }
    PlayerControlIconButton(
        icon = if (transform.isCustomTransform) Awara.icons.reset else Awara.icons.aspectRatio,
        contentDescription = stringResource(R.string.player_scale_mode_action),
        onClick = onClick,
        modifier =
            Modifier.testTag("player_scale_mode_button").semantics { stateDescription = current },
    )
}

@Composable
private fun PlayerCdnDebugBadge(connections: CdnConnectionSnapshot, modifier: Modifier = Modifier) {
    CdnConnectionDebugText(
        connections,
        modifier
            .background(
                AwaraOnMediaDefaults.PillColor,
                RoundedCornerShape(Awara.shapes.extraSmall),
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("player_cdn_debug"),
        stacked = true,
    )
}
