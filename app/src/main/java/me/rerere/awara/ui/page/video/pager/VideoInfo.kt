package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAuthorCard
import me.rerere.awara.ui.component.awara.AwaraFoldableText
import me.rerere.awara.ui.component.awara.AwaraFollowState
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraVideoActionRow
import me.rerere.awara.ui.component.awara.AwaraVideoDownloadState
import me.rerere.awara.ui.component.awara.AwaraVideoIntroDefaults
import me.rerere.awara.ui.component.awara.performToggle
import me.rerere.awara.ui.component.iwara.WorkTags
import me.rerere.awara.ui.component.iwara.rememberUserRoleLabelBadges
import me.rerere.awara.ui.hooks.currentAccountGate
import me.rerere.awara.ui.page.video.VideoSection
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.canChangeFollowing
import me.rerere.awara.ui.page.video.followClick
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.util.formatCompactCount
import me.rerere.awara.util.formatPublishedAgo
import me.rerere.awara.util.openUrl
import me.rerere.awara.util.shareLink

/**
 * 「简介」最上面的一段：标题、播放数据、简介、四个按钮、作者和标签。
 *
 * 间距和文字样式取自 [AwaraVideoIntroDefaults]，和骨架屏一致，加载完不跳。
 *
 * @param video 界面上的视频信息，来自 [VideoVM.VideoState.shownVideo]
 * @param snackbar 页面级提示条，供播单保存与点赞关注失败兜底展示
 * @param onDownloadClick 点「下载」时做什么，来自 [VideoDownloadHost]
 */
@Composable
internal fun VideoInfo(
    vm: VideoVM,
    video: Video,
    snackbar: AwaraSnackbarState,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = AwaraVideoIntroDefaults.HorizontalPadding)
            .padding(
                top = AwaraVideoIntroDefaults.TopPadding,
                bottom = AwaraVideoIntroDefaults.TagFlowBottomSpacing,
            )
    ) {
        AwaraText(text = video.title.trim(), style = AwaraVideoIntroDefaults.TitleStyle)
        Spacer(Modifier.height(AwaraVideoIntroDefaults.StatTopSpacing))
        VideoStats(vm, video, snackbar)
        val description = video.body.orEmpty().trim()
        if (description.isNotEmpty()) {
            Spacer(Modifier.height(AwaraVideoIntroDefaults.DescriptionTopSpacing))
            AwaraFoldableText(
                text = description,
                expanded = isExpanded,
                onExpandedChange = { isExpanded = it },
                onLinkClick = context::openUrl,
                style = AwaraVideoIntroDefaults.DescriptionStyle,
                fadeColor = Awara.colors.backgroundPlain,
            )
        }
        Spacer(Modifier.height(AwaraVideoIntroDefaults.ActionRowTopSpacing))
        VideoActions(vm, video, snackbar, onDownloadClick)
        Spacer(Modifier.height(AwaraVideoIntroDefaults.ActionRowBottomSpacing))
        val author = video.user
        if (author == null || author.deletedAt != null) {
            UnavailableAuthor(author)
        } else {
            VideoAuthor(vm, author)
        }
        if (video.tags.isNotEmpty()) {
            Spacer(Modifier.height(AwaraVideoIntroDefaults.AuthorToTagFlowSpacing))
            WorkTags(video.tags)
        }
    }
}

/** 播放次数、发布时间和点赞数。点「N 人喜欢」看是谁，没登录时看不了。 */
@Composable
private fun VideoStats(vm: VideoVM, video: Video, snackbar: AwaraSnackbarState) {
    var showsLikers by remember { mutableStateOf(false) }
    val views = formatCompactCount(video.numViews)
    val stats = stringResource(R.string.video_stats, views, formatPublishedAgo(video.createdAt))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = "$stats ·",
            style = AwaraVideoIntroDefaults.StatStyle,
            color = Awara.colors.labelSecondary,
        )
        val likes = stringResource(R.string.video_stat_likes, formatCompactCount(video.numLikes))
        if (currentAccountGate().hasAccount) {
            LikersLink(likes, onClick = { showsLikers = true })
        } else {
            AwaraText(
                text = likes,
                style = AwaraVideoIntroDefaults.StatStyle,
                color = Awara.colors.labelSecondary,
            )
        }
    }
    VideoLikesSheet(
        visible = showsLikers,
        vm = vm,
        fallbackTotalCount = video.numLikes,
        snackbar = snackbar,
        onDismissRequest = { showsLikers = false },
    )
}

/** 只有一行字高，点按范围靠平台自动扩到 48dp，上下都没有别的可点的东西。 */
@Composable
private fun LikersLink(text: String, onClick: () -> Unit) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    Row(
        modifier =
            Modifier.clickable(
                    interactionSource = interactions,
                    indication = null,
                    onClickLabel = stringResource(R.string.video_liked_users_title),
                    role = Role.Button,
                    onClick = onClick,
                )
                .alpha(if (isPressed) Awara.press.dimAlpha else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = text,
            style =
                AwaraVideoIntroDefaults.StatStyle.copy(
                    fontWeight = if (isMaterial) FontWeight.Bold else FontWeight.Medium
                ),
            color = Awara.colors.accent,
        )
        if (!isMaterial) {
            Image(
                imageVector = Awara.icons.chevronRight,
                contentDescription = null,
                colorFilter = ColorFilter.tint(Awara.colors.accent),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun VideoActions(
    vm: VideoVM,
    video: Video,
    snackbar: AwaraSnackbarState,
    onDownloadClick: () -> Unit,
) {
    val state = vm.state
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val account = currentAccountGate()
    var showsPlaylists by remember { mutableStateOf(false) }
    AwaraVideoActionRow(
        likeCountText = formatCompactCount(video.numLikes),
        liked = video.liked,
        inPlaylist = state.playlist.any { it.added == true },
        downloadState =
            when {
                state.download.taskStatus != null -> AwaraVideoDownloadState.Downloading
                state.download.downloadedQuality != null -> AwaraVideoDownloadState.Downloaded
                else -> AwaraVideoDownloadState.NotDownloaded
            },
        onLikeClick = {
            account.run {
                haptics.performToggle(!video.liked)
                vm.likeOrUnlike()
            }
        },
        onPlaylistClick = { account.run { showsPlaylists = true } },
        onDownloadClick = onDownloadClick,
        onShareClick = { context.shareLink("https://www.iwara.tv/video/${vm.id}") },
    )
    PlaylistSheet(
        visible = showsPlaylists,
        vm = vm,
        snackbar = snackbar,
        onDismissRequest = { showsPlaylists = false },
    )
}

@Composable
private fun VideoAuthor(vm: VideoVM, author: User) {
    val state = vm.state
    val router = LocalRouterProvider.current
    AwaraAuthorCard(
        name = resolveUserDisplayName(author) ?: stringResource(R.string.download_unknown_author),
        avatarModel = author.avatar?.toAvatarUrl(),
        badges = rememberUserRoleLabelBadges(author),
        followerCount = state.shownFollowers,
        worksCount = (state.authorVideos as? VideoSection.Loaded)?.total,
        isStatsLoading = state.followers == null || state.authorVideos is VideoSection.Waiting,
        followState =
            when {
                !canChangeFollowing(author, state.isFollowing) -> null
                state.isFollowing -> AwaraFollowState.Following
                else -> AwaraFollowState.NotFollowing
            },
        onFollowClick = followClick(vm),
        onClick = author.profileIdentifier?.let { { router.navigate("user/$it") } },
    )
}

/** 作者注销了，或者站上没有给出作者。 */
@Composable
private fun UnavailableAuthor(author: User?) {
    val name = resolveUserDisplayName(author)
    val unavailable = stringResource(R.string.video_author_unavailable)
    val icon = Awara.icons.userOff
    AwaraListGroup {
        item(
            title = name ?: unavailable,
            subtitle = if (name == null) null else unavailable,
            leadingIcon = icon,
            leadingTone = AwaraItemTone.Neutral,
        )
    }
}
