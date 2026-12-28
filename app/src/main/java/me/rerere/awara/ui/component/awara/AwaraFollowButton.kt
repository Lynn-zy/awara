package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

internal val FOLLOW_BUTTON_TOUCH_HEIGHT = 48.dp
internal val FOLLOW_BUTTON_VISUAL_HEIGHT_M3 = 36.dp
internal val FOLLOW_BUTTON_VISUAL_HEIGHT_APPLE = 34.dp
private val FOLLOW_BUTTON_MIN_WIDTH = 76.dp
private val FOLLOW_BUTTON_HORIZONTAL_PADDING = 14.dp
private val FOLLOW_LOADING_SIZE = 18.dp

/** 关注按钮的三种状态。 */
enum class AwaraFollowState {
    /** 未关注（实心强调按钮）。 */
    NotFollowing,

    /** 已关注（中性浅灰按钮）。 */
    Following,

    /** 请求中（居中显示轻量加载指示，不可重复点按）。 */
    Loading,
}

private data class FollowButtonSpec(
    val containerColor: Color,
    val contentColor: Color,
    val visibleLabel: String?,
    val accessibilityLabel: String,
    val accessibilityState: String,
    val selected: Boolean?,
)

/**
 * 计算当前语言下关注按钮在「关注」「已关注」「请求中」三种状态间共用且不跳变的锁定宽度。
 *
 * 骨架屏同步调用本函数，保证加载完成后宽度不发生跳动。
 */
@Composable
internal fun rememberFollowButtonWidth(): Dp {
    val followLabel = stringResource(R.string.follow_action)
    val followingLabel = stringResource(R.string.follow_state_following)
    val textStyle = followButtonTextStyle()
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(followLabel, followingLabel, textStyle, textMeasurer, density) {
        val followWidthPx = textMeasurer.measure(followLabel, style = textStyle, maxLines = 1).size.width
        val followingWidthPx =
            textMeasurer.measure(followingLabel, style = textStyle, maxLines = 1).size.width
        val textWidthDp = with(density) { ceil(maxOf(followWidthPx, followingWidthPx).toFloat()).toDp() }
        (textWidthDp + FOLLOW_BUTTON_HORIZONTAL_PADDING * 2).coerceAtLeast(FOLLOW_BUTTON_MIN_WIDTH)
    }
}

@Composable
private fun followButtonTextStyle() =
    Awara.typography.subhead.copy(
        fontWeight =
            if (Awara.style == AwaraStyle.Material3) FontWeight.Bold else FontWeight.SemiBold,
    )

/**
 * 全站共用的关注按钮（视频作者卡片、点赞列表、关注/粉丝列表与搜索用户列表统一复用）。
 *
 * - 支持未关注、已关注、请求中三种状态；
 * - 依据当前语言实测「关注 / 已关注」较宽文案锁定宽度，三种状态切换时宽度不变；
 * - 触控热区高度固定不小于 48dp，并为读屏明确播报当前状态。
 *
 * @param state 当前关注状态
 * @param onClick 点击回调（[AwaraFollowState.Loading] 状态下自动禁用点按）
 */
@Composable
fun AwaraFollowButton(
    state: AwaraFollowState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val isMaterial = Awara.style == AwaraStyle.Material3
    val reduced = Awara.motion.reduced
    val enabled = state != AwaraFollowState.Loading

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val followLabel = stringResource(R.string.follow_action)
    val followingLabel = stringResource(R.string.follow_state_following)
    val notFollowingStateDesc = stringResource(R.string.follow_state_not_following)
    val loadingStateDesc = stringResource(R.string.follow_state_loading)
    val loadingContentDesc = stringResource(R.string.follow_loading_accessibility)

    val spec =
        when (state) {
            AwaraFollowState.NotFollowing ->
                FollowButtonSpec(
                    containerColor = colors.accentFill,
                    contentColor = colors.onAccent,
                    visibleLabel = followLabel,
                    accessibilityLabel = followLabel,
                    accessibilityState = notFollowingStateDesc,
                    selected = false,
                )
            AwaraFollowState.Following ->
                FollowButtonSpec(
                    containerColor = colors.fillSecondary,
                    contentColor = colors.label,
                    visibleLabel = followingLabel,
                    accessibilityLabel = followingLabel,
                    accessibilityState = followingLabel,
                    selected = true,
                )
            AwaraFollowState.Loading ->
                FollowButtonSpec(
                    containerColor = colors.fillSecondary,
                    contentColor = colors.label,
                    visibleLabel = null,
                    accessibilityLabel = loadingContentDesc,
                    accessibilityState = loadingStateDesc,
                    selected = null,
                )
        }

    val stableWidth = rememberFollowButtonWidth()
    val visualHeight =
        if (isMaterial) FOLLOW_BUTTON_VISUAL_HEIGHT_M3 else FOLLOW_BUTTON_VISUAL_HEIGHT_APPLE
    val restingCorner = visualHeight / 2
    val cornerRadius by
        animateDpAsState(
            targetValue =
                if (isMaterial && pressed && enabled && !reduced) shapes.small else restingCorner,
            animationSpec = Awara.motion.control.spec(),
            label = "follow_button_corner",
        )
    val backgroundColor by
        animateColorAsState(
            targetValue = spec.containerColor,
            animationSpec = Awara.motion.fade.spec(),
            label = "follow_button_bg",
        )
    val contentColor by
        animateColorAsState(
            targetValue = spec.contentColor,
            animationSpec = Awara.motion.fade.spec(),
            label = "follow_button_fg",
        )
    val shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp))
    val textStyle = followButtonTextStyle()

    Box(
        modifier =
            modifier
                .width(stableWidth)
                .defaultMinSize(
                    minWidth = FOLLOW_BUTTON_TOUCH_HEIGHT,
                    minHeight = FOLLOW_BUTTON_TOUCH_HEIGHT,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = spec.accessibilityLabel
                    stateDescription = spec.accessibilityState
                    if (spec.selected != null) {
                        selected = spec.selected
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(visualHeight)
                    .awaraPressScale(pressed && enabled, Awara.press.controlScale)
                    .clip(shape)
                    .background(backgroundColor)
                    .then(
                        if (isMaterial) {
                            Modifier.indication(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true, color = contentColor),
                            )
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = FOLLOW_BUTTON_HORIZONTAL_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            if (spec.visibleLabel == null) {
                AwaraLoadingIndicator(
                    modifier = Modifier.size(FOLLOW_LOADING_SIZE),
                    prominent = false,
                )
            } else {
                AwaraText(
                    text = spec.visibleLabel,
                    style = textStyle,
                    color = contentColor,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}
