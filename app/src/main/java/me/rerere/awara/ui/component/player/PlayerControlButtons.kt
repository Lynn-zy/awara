package me.rerere.awara.ui.component.player

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraOnMediaDefaults
import me.rerere.awara.ui.component.awara.AwaraOnMediaIconButton
import me.rerere.awara.ui.component.awara.AwaraOnMediaText
import me.rerere.awara.ui.component.awara.DISABLED_CONTENT_ALPHA
import me.rerere.awara.ui.component.awara.onMediaPress
import me.rerere.awara.ui.style.Awara

/**
 * 播放器控件的大小。
 *
 * @property slotSize 每个按钮可点的高度，也是顶栏、底栏一行的高度
 * @property iconSize 图标大小
 * @property playIconSize 播放、暂停和上一个、下一个的图标大小
 */
internal data class PlayerControlDimensions(
    val slotSize: Dp,
    val iconSize: Dp,
    val playIconSize: Dp,
)

private val HalfscreenControls =
    PlayerControlDimensions(slotSize = 38.dp, iconSize = 22.dp, playIconSize = 24.dp)

private val FullscreenControls =
    PlayerControlDimensions(slotSize = 46.dp, iconSize = 24.dp, playIconSize = 28.dp)

internal val LocalPlayerControlDimensions = staticCompositionLocalOf { HalfscreenControls }

/** 半屏紧凑，全屏放大。 */
internal fun resolvePlayerControlDimensions(fullscreen: Boolean): PlayerControlDimensions =
    if (fullscreen) FullscreenControls else HalfscreenControls

/**
 * 顶栏和底栏的图标按钮。
 *
 * @param slotWidth 可点的宽度，底栏放了上一个、下一个时收窄
 * @param dimmed 画得淡一些，表示功能关着，仍然能点
 */
@Composable
internal fun PlayerControlIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = LocalPlayerControlDimensions.current.iconSize,
    slotWidth: Dp = LocalPlayerControlDimensions.current.slotSize,
    enabled: Boolean = true,
    dimmed: Boolean = false,
) {
    AwaraOnMediaIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        touchSize = DpSize(slotWidth, LocalPlayerControlDimensions.current.slotSize),
        iconSize = iconSize,
        modifier = modifier,
        enabled = enabled,
        dimmed = dimmed,
    )
}

/** 左上角的返回按钮。 */
@Composable
internal fun PlayerBackIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    PlayerControlIconButton(
        icon = Awara.icons.back,
        contentDescription = stringResource(R.string.navigate_back),
        onClick = onClick,
        modifier = modifier,
    )
}

/** 右下角的全屏按钮，全屏时是退出全屏。 */
@Composable
internal fun PlayerFullscreenIconButton(
    fullscreen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerControlIconButton(
        icon = if (fullscreen) Awara.icons.fullscreenExit else Awara.icons.fullscreen,
        contentDescription =
            stringResource(
                if (fullscreen) R.string.player_exit_fullscreen else R.string.player_enter_fullscreen
            ),
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 写着当前选项的按钮，点开是菜单：倍速、清晰度。
 *
 * @param text 当前选项，读屏时作为状态读出来
 * @param description 这个按钮是选什么的
 * @param outlined 描一圈边，清晰度用
 */
@Composable
internal fun PlayerOptionButton(
    text: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
) {
    val slotSize = LocalPlayerControlDimensions.current.slotSize
    val outline =
        if (outlined) {
            Modifier.heightIn(min = 26.dp)
                .border(
                    width = 1.5.dp,
                    color = AwaraOnMediaDefaults.ContentColor.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(Awara.shapes.extraSmall),
                )
                .padding(horizontal = 8.dp)
        } else {
            Modifier
        }
    Box(
        modifier =
            modifier
                .height(slotSize)
                .widthIn(min = slotSize)
                .onMediaPress(enabled, onClick)
                .semantics {
                    contentDescription = description
                    stateDescription = text
                }
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
                .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = outline, contentAlignment = Alignment.Center) {
            AwaraOnMediaText(text)
        }
    }
}
