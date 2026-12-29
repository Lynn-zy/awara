package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraCountPill
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraFollowButton
import me.rerere.awara.ui.component.awara.AwaraFollowState
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraUserListSkeleton
import me.rerere.awara.ui.component.awara.AwaraUserRow
import me.rerere.awara.ui.component.awara.AwaraUserRowDivider
import me.rerere.awara.ui.component.awara.performToggle
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.iwara.rememberUserRoleLabelBadges
import me.rerere.awara.ui.hooks.currentAccountGate
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.canChangeFollowing
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatCompactCount

private val LIKES_PLACEHOLDER_MIN_HEIGHT = 280.dp

/**
 * 视频详情页「谁喜欢了这个视频」底部抽屉。
 *
 * - 标题旁展示点赞总数，每行展示头像、名字、身份徽标、`@用户名` 与关注按钮（自己那一行不显示关注按钮）；
 * - 列表内关注走乐观更新，点了立刻变、连点只补发最后一次、失败变回原态并在抽屉内提示；
 * - 超过一页时在底部提供翻页栏，翻页期间保留旧页，新页到达后滚回开头；只有一页时不显示翻页栏；
 * - 点击用户行收起抽屉并进入其主页。
 *
 * @param visible 是否展示抽屉
 * @param vm 视频详情页 ViewModel
 * @param fallbackTotalCount 点赞列表接口尚未返回时的兜底点赞数
 * @param snackbar 页面级提示条，用于抽屉收起后仍迟到的关注失败兜底提示
 * @param onDismissRequest 请求关闭抽屉回调
 */
@Composable
internal fun VideoLikesSheet(
    visible: Boolean,
    vm: VideoVM,
    fallbackTotalCount: Int,
    snackbar: AwaraSnackbarState,
    onDismissRequest: () -> Unit,
) {
    val likesState = vm.state.videoLikes
    val router = LocalRouterProvider.current
    val context = LocalContext.current
    val account = currentAccountGate()
    val haptics = LocalHapticFeedback.current
    val icons = Awara.icons
    val sheetSnackbar = rememberAwaraSnackbarState()
    val listState = rememberLazyListState()
    val currentVisible by rememberUpdatedState(visible)

    LaunchedEffect(visible, vm.id) {
        if (visible) {
            sheetSnackbar.dismiss()
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.scrollToItem(0)
            }
            vm.openVideoLikes()
        }
    }

    LaunchedEffect(likesState.pageRevision) {
        if (
            likesState.loadedPage != null &&
                (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
        ) {
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(vm.likesPageFailures) {
        vm.likesPageFailures.collect { failure ->
            if (!currentVisible) return@collect
            val detail = failure.reason.ifBlank { context.getString(R.string.unknown_error) }
            sheetSnackbar.show(
                message = context.getString(R.string.video_liked_users_page_failed, detail),
                actionLabel = context.getString(R.string.retry),
                onAction = { vm.loadVideoLikes(page = failure.targetPage, force = true) },
                icon = icons.warning,
            )
        }
    }

    LaunchedEffect(vm.likesFollowFailures) {
        vm.likesFollowFailures.collect { failure ->
            val template =
                if (failure.following) R.string.video_follow_failed
                else R.string.video_unfollow_failed
            val message = context.getString(template, failure.reason.asString(context))
            if (currentVisible) {
                sheetSnackbar.show(message = message, icon = icons.warning)
            } else {
                snackbar.show(message = message, icon = icons.warning)
            }
        }
    }

    // 点赞列表包含视频作者时共用作者的关注请求，抽屉打开期间的失败同步显示在抽屉顶层
    LaunchedEffect(vm.events) {
        vm.events.collect { event ->
            if (event is VideoVM.VideoEvent.FollowFailed && currentVisible) {
                val template =
                    if (event.following) R.string.video_follow_failed
                    else R.string.video_unfollow_failed
                val message = context.getString(template, event.reason.asString(context))
                sheetSnackbar.show(message = message, icon = icons.warning)
            }
        }
    }

    val displayTotal =
        if (likesState.loadedPage != null) likesState.totalCount
        else fallbackTotalCount.coerceAtLeast(0)
    val showPagination = likesState.loadedPage != null && likesState.totalPages > 1

    AwaraBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.video_liked_users_title),
        headerAction = { AwaraCountPill(text = formatCompactCount(displayTotal)) },
        footer =
            if (showPagination) {
                {
                    LikesPaginationFooter(
                        page = likesState.page,
                        totalPages = likesState.totalPages,
                        loading = likesState.loading,
                        onPageChange = { targetPage -> vm.loadVideoLikes(page = targetPage) },
                    )
                }
            } else {
                null
            },
        scrollable = false,
        snackbarHost = { AwaraSnackbarHost(sheetSnackbar) },
    ) {
        when {
            (likesState.loading || likesState.loadedPage == null) &&
                likesState.users.isEmpty() &&
                likesState.error == null ->
                AwaraUserListSkeleton(
                    modifier = Modifier.heightIn(min = LIKES_PLACEHOLDER_MIN_HEIGHT),
                )
            likesState.error != null && likesState.users.isEmpty() ->
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = LIKES_PLACEHOLDER_MIN_HEIGHT)
                            .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraErrorState(
                        reason = likesState.error,
                        onRetry = {
                            vm.loadVideoLikes(page = likesState.failedPage ?: 1, force = true)
                        },
                        scrollable = false,
                    )
                }
            likesState.loadedPage != null && likesState.users.isEmpty() ->
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = LIKES_PLACEHOLDER_MIN_HEIGHT)
                            .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraEmptyState(
                        message = stringResource(R.string.video_liked_users_empty),
                        icon = Awara.icons.like,
                        scrollable = false,
                    )
                }
            else ->
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    itemsIndexed(
                        items = likesState.users,
                        key = { index, user ->
                            user.id.ifBlank { user.username.orEmpty() }.ifBlank { "idx_$index" }
                        },
                    ) { index, user ->
                        val isSelf = account.userId != null && user.id == account.userId
                        val isFollowing = vm.isLikedUserFollowing(user)
                        val showFollow =
                            account.hasAccount &&
                                !isSelf &&
                                user.deletedAt == null &&
                                canChangeFollowing(user, isFollowing)
                        LikedUserItem(
                            user = user,
                            isSelf = isSelf,
                            followState =
                                if (showFollow) {
                                    if (isFollowing) AwaraFollowState.Following
                                    else AwaraFollowState.NotFollowing
                                } else {
                                    null
                                },
                            onFollowClick = {
                                account.run {
                                    haptics.performToggle(!isFollowing)
                                    vm.toggleLikedUserFollow(user)
                                }
                            },
                            onUserClick = { profileId ->
                                if (currentVisible) {
                                    onDismissRequest()
                                    router.navigate("user/$profileId")
                                }
                            },
                        )
                        if (index < likesState.users.lastIndex) {
                            AwaraUserRowDivider()
                        }
                    }
                }
        }
    }
}

@Composable
private fun LikedUserItem(
    user: User,
    isSelf: Boolean,
    followState: AwaraFollowState?,
    onFollowClick: () -> Unit,
    onUserClick: (profileId: String) -> Unit,
) {
    val displayName = resolveUserDisplayName(user) ?: stringResource(R.string.user_unknown)
    val handle = user.username?.takeIf { it.isNotBlank() }
    val subtitle =
        when {
            isSelf && handle != null ->
                stringResource(R.string.video_liked_users_self_subtitle, handle)
            isSelf -> stringResource(R.string.video_liked_users_self_only)
            handle != null -> "@$handle"
            else -> null
        }
    val profileId = user.profileIdentifier

    AwaraUserRow(
        name = displayName,
        avatarModel = user.avatar?.toAvatarUrl(),
        badges = rememberUserRoleLabelBadges(user),
        subtitle = subtitle,
        trailing =
            followState?.let { state ->
                {
                    AwaraFollowButton(
                        state = state,
                        onClick = onFollowClick,
                    )
                }
            },
        onClick = profileId?.let { { onUserClick(it) } },
    )
}

@Composable
private fun RowScope.LikesPaginationFooter(
    page: Int,
    totalPages: Int,
    loading: Boolean,
    onPageChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = stringResource(R.string.video_liked_users_page_indicator, page, totalPages),
            style = Awara.typography.footnote.copy(fontFeatureSettings = "tnum"),
            color = Awara.colors.labelSecondary,
            maxLines = 1,
        )
        if (loading) {
            AwaraLoadingIndicator(
                modifier = Modifier.size(16.dp),
                prominent = false,
            )
        }
    }
    AwaraIconButton(
        icon = Awara.icons.chevronLeft,
        contentDescription = stringResource(R.string.video_liked_users_prev_page),
        enabled = page > 1 && !loading,
        onClick = { onPageChange(page - 1) },
    )
    AwaraIconButton(
        icon = Awara.icons.chevronRight,
        contentDescription = stringResource(R.string.video_liked_users_next_page),
        enabled = page < totalPages && !loading,
        onClick = { onPageChange(page + 1) },
    )
}
