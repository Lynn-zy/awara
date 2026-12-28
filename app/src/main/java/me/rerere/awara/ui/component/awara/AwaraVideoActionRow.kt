package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

internal val VIDEO_ACTION_ROW_SPACING = 8.dp
internal val VIDEO_ACTION_BUTTON_MIN_HEIGHT = 50.dp
private val VIDEO_ACTION_ICON_SIZE = 20.dp
private const val LIKE_POP_INITIAL_SCALE = 0.6f

/** 视频简介「下载」操作按钮的三种视觉状态。 */
enum class AwaraVideoDownloadState {
    /** 未下载。 */
    NotDownloaded,

    /** 正在下载或排队中。 */
    Downloading,

    /** 已下载完成。 */
    Downloaded,
}

private data class ActionButtonAppearance(
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val emphasized: Boolean,
    val tabularNumber: Boolean = false,
)

private data class ActionButtonSemantics(
    val contentDescription: String,
    val stateDescription: String? = null,
    val selected: Boolean? = null,
)

/**
 * 视频简介区一行四个等宽操作按钮：喜欢、播单、下载、分享。
 *
 * - 四格等宽（`weight(1f)`），点喜欢改变数字时按钮宽度保持不变；
 * - Material 3 统一使用 16dp 圆角（`Awara.shapes.large`），通过柔和语义容器色与描边/实心图标区分状态；
 * - 点喜欢由未喜欢变为已喜欢时图标按 `Awara.motion.pop` 弹簧轻弹（减少动态效果时关闭）；
 * - 每个按钮高度不小于 50dp、宽不小于 48dp，并为读屏明确播报按钮名称与状态。
 *
 * @param likeCountText 点赞数量展示文案（如 `"942"`、`"1.2K"`）
 * @param liked 当前是否已喜欢
 * @param inPlaylist 当前视频是否已加入任一播单
 * @param downloadState 当前下载状态
 * @param onLikeClick 点击喜欢回调
 * @param onPlaylistClick 点击播单回调
 * @param onDownloadClick 点击下载回调
 * @param onShareClick 点击分享回调
 * @param likeEnabled 喜欢按钮是否可点
 * @param playlistEnabled 播单按钮是否可点
 * @param downloadEnabled 下载按钮是否可点
 * @param shareEnabled 分享按钮是否可点
 */
@Composable
fun AwaraVideoActionRow(
    likeCountText: String,
    liked: Boolean,
    inPlaylist: Boolean,
    downloadState: AwaraVideoDownloadState,
    onLikeClick: () -> Unit,
    onPlaylistClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
    likeEnabled: Boolean = true,
    playlistEnabled: Boolean = true,
    downloadEnabled: Boolean = true,
    shareEnabled: Boolean = true,
) {
    val colors = Awara.colors
    val icons = Awara.icons
    val isMaterial = Awara.style == AwaraStyle.Material3
    val defaultFill = if (isMaterial) colors.fillSecondary else colors.fillQuaternary
    val reducedMotion = Awara.motion.reduced
    val popSpec = Awara.motion.pop.spec(0.002f)

    val likePopScale = remember { Animatable(1f) }
    var previousLiked by remember { mutableStateOf(liked) }
    LaunchedEffect(liked, reducedMotion, popSpec) {
        val becameLiked = liked && !previousLiked
        previousLiked = liked
        when {
            reducedMotion -> likePopScale.snapTo(1f)
            becameLiked -> {
                likePopScale.snapTo(LIKE_POP_INITIAL_SCALE)
                likePopScale.animateTo(1f, animationSpec = popSpec)
            }
            likePopScale.value != 1f -> {
                likePopScale.animateTo(1f, animationSpec = popSpec)
            }
        }
    }

    val likeDisplayCount = likeCountText.ifBlank { "0" }
    val likeContentDesc = stringResource(R.string.video_action_like_a11y, likeDisplayCount)
    val likeStateDesc =
        stringResource(
            if (liked) R.string.video_action_liked_state else R.string.video_action_not_liked_state
        )

    val playlistLabel = stringResource(R.string.video_action_playlist)
    val playlistStateDesc =
        stringResource(
            if (inPlaylist) R.string.video_action_playlist_added_state
            else R.string.video_action_playlist_not_added_state
        )

    val downloadLabel =
        stringResource(
            when (downloadState) {
                AwaraVideoDownloadState.NotDownloaded -> R.string.video_action_download
                AwaraVideoDownloadState.Downloading -> R.string.video_action_downloading
                AwaraVideoDownloadState.Downloaded -> R.string.video_action_downloaded
            }
        )
    val downloadStateDesc =
        stringResource(
            when (downloadState) {
                AwaraVideoDownloadState.NotDownloaded -> R.string.video_action_not_downloaded_state
                AwaraVideoDownloadState.Downloading -> R.string.video_action_downloading
                AwaraVideoDownloadState.Downloaded -> R.string.video_action_downloaded
            }
        )

    val shareLabel = stringResource(R.string.video_action_share)

    Row(
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(VIDEO_ACTION_ROW_SPACING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VideoActionButton(
            label = likeDisplayCount,
            appearance =
                ActionButtonAppearance(
                    icon = if (liked) icons.likeFilled else icons.like,
                    containerColor = if (liked) colors.likeSoft else defaultFill,
                    contentColor = if (liked) colors.onLikeSoft else colors.label,
                    emphasized = liked,
                    tabularNumber = true,
                ),
            a11y =
                ActionButtonSemantics(
                    contentDescription = likeContentDesc,
                    stateDescription = likeStateDesc,
                    selected = liked,
                ),
            enabled = likeEnabled,
            iconScaleProvider = { likePopScale.value },
            onClick = onLikeClick,
            modifier = Modifier.weight(1f),
        )

        val playlistIcon =
            if (isMaterial) {
                if (inPlaylist) icons.playlistCheck else icons.playlistAdd
            } else {
                if (inPlaylist) icons.playlistFilled else icons.playlist
            }
        VideoActionButton(
            label = playlistLabel,
            appearance =
                ActionButtonAppearance(
                    icon = playlistIcon,
                    containerColor = if (inPlaylist) colors.accentSoft else defaultFill,
                    contentColor = if (inPlaylist) colors.onAccentSoft else colors.label,
                    emphasized = inPlaylist,
                ),
            a11y =
                ActionButtonSemantics(
                    contentDescription = playlistLabel,
                    stateDescription = playlistStateDesc,
                    selected = inPlaylist,
                ),
            enabled = playlistEnabled,
            onClick = onPlaylistClick,
            modifier = Modifier.weight(1f),
        )

        val downloadAppearance =
            when (downloadState) {
                AwaraVideoDownloadState.NotDownloaded ->
                    ActionButtonAppearance(
                        icon = icons.download,
                        containerColor = defaultFill,
                        contentColor = colors.label,
                        emphasized = false,
                    )
                AwaraVideoDownloadState.Downloading ->
                    ActionButtonAppearance(
                        icon = icons.downloadingFilled,
                        containerColor = colors.accentContainer,
                        contentColor = colors.onAccentContainer,
                        emphasized = true,
                    )
                AwaraVideoDownloadState.Downloaded ->
                    ActionButtonAppearance(
                        icon = icons.checkCircleFilled,
                        containerColor = colors.successSoft,
                        contentColor = colors.onSuccessSoft,
                        emphasized = true,
                    )
            }
        VideoActionButton(
            label = downloadLabel,
            appearance = downloadAppearance,
            a11y =
                ActionButtonSemantics(
                    contentDescription = stringResource(R.string.video_action_download),
                    stateDescription = downloadStateDesc,
                ),
            enabled = downloadEnabled,
            onClick = onDownloadClick,
            modifier = Modifier.weight(1f),
        )

        VideoActionButton(
            label = shareLabel,
            appearance =
                ActionButtonAppearance(
                    icon = icons.share,
                    containerColor = defaultFill,
                    contentColor = colors.label,
                    emphasized = false,
                ),
            a11y = ActionButtonSemantics(contentDescription = shareLabel),
            enabled = shareEnabled,
            onClick = onShareClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun VideoActionButton(
    label: String,
    appearance: ActionButtonAppearance,
    a11y: ActionButtonSemantics,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconScaleProvider: (() -> Float)? = null,
) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val shape =
        RoundedCornerShape(
            if (isMaterial) Awara.shapes.large else Awara.shapes.extraLarge
        )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val animatedBg by
        animateColorAsState(
            targetValue = appearance.containerColor,
            animationSpec = Awara.motion.fade.spec(),
            label = "video_action_bg",
        )
    val animatedFg by
        animateColorAsState(
            targetValue = appearance.contentColor,
            animationSpec = Awara.motion.fade.spec(),
            label = "video_action_fg",
        )

    val labelStyle =
        Awara.typography.caption.copy(
            fontWeight = if (appearance.emphasized) FontWeight.Bold else FontWeight.SemiBold,
            fontFeatureSettings = if (appearance.tabularNumber) TABULAR_NUMS_FEATURE else null,
            textAlign = TextAlign.Center,
            color = animatedFg,
        )

    Column(
        modifier =
            modifier
                .defaultMinSize(minWidth = 48.dp)
                .heightIn(min = VIDEO_ACTION_BUTTON_MIN_HEIGHT)
                .fillMaxHeight()
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
                .semantics(mergeDescendants = true) {
                    this.contentDescription = a11y.contentDescription
                    if (a11y.stateDescription != null) {
                        this.stateDescription = a11y.stateDescription
                    }
                    if (a11y.selected != null) {
                        this.selected = a11y.selected
                    }
                }
                .awaraPressScale(pressed && enabled, Awara.press.controlScale)
                .clip(shape)
                .background(animatedBg)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .then(
                    if (isMaterial) {
                        Modifier.indication(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = animatedFg),
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = appearance.icon,
            contentDescription = null,
            tint = animatedFg,
            modifier =
                Modifier.size(VIDEO_ACTION_ICON_SIZE)
                    .then(
                        if (iconScaleProvider != null) {
                            Modifier.graphicsLayer {
                                val s = iconScaleProvider()
                                scaleX = s
                                scaleY = s
                            }
                        } else {
                            Modifier
                        }
                    ),
        )
        BasicText(
            text = label,
            style = labelStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = Awara.typography.caption2.fontSize,
                    maxFontSize = Awara.typography.caption.fontSize,
                    stepSize = 0.5.sp,
                ),
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
