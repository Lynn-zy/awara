package me.rerere.awara.ui.component.iwara

import android.content.Context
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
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
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.hooks.currentAccountGate
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatCompactCount

private val PLACEHOLDER_MIN_HEIGHT = 280.dp

/**
 * 「谁喜欢了这个作品」抽屉，视频和图片详情页共用。
 *
 * 标题旁是总数，每行是一个人和关注按钮，自己那一行没有按钮。点一行收起抽屉、进他的主页。
 * 超过一页时底部有翻页栏，翻页时旧的一页留着，新的到了回到开头。
 *
 * 挂在不会被回收的地方：收起以后，关注失败还要靠它提示。
 *
 * @param title 抽屉标题，例如「谁喜欢了这个视频」
 * @param emptyMessage 还没有人喜欢时说什么
 * @param fallbackTotal 名单到之前先显示的总数
 * @param authorFollowFailures 作者的关注没办成。页面自己也会提示，但抽屉开着时会被挡住
 * @param pageSnackbar 页面上的提示条，收起以后才失败的关注显示在这里
 */
@Composable
internal fun WorkLikersSheet(
    visible: Boolean,
    likers: WorkLikers,
    title: String,
    emptyMessage: String,
    fallbackTotal: Int,
    authorFollowFailures: Flow<LikersFailure.Follow>,
    pageSnackbar: AwaraSnackbarState,
    onDismissRequest: () -> Unit,
) {
    val state = likers.state
    val router = LocalRouterProvider.current
    val context = LocalContext.current
    val warning = Awara.icons.warning
    val sheetSnackbar = rememberAwaraSnackbarState()
    val listState = rememberLazyListState()
    val isVisible by rememberUpdatedState(visible)

    LaunchedEffect(visible, likers) {
        if (visible) {
            sheetSnackbar.dismiss()
            listState.requestScrollToItem(0)
            likers.open()
        }
    }
    LaunchedEffect(state.page) { listState.requestScrollToItem(0) }
    LaunchedEffect(likers) {
        likers.failures.collect { failure ->
            when (failure) {
                is LikersFailure.TurnPage ->
                    if (isVisible) {
                        sheetSnackbar.show(
                            message = failure.message(context),
                            actionLabel = context.getString(R.string.retry),
                            onAction = { likers.loadPage(failure.page) },
                            icon = warning,
                        )
                    }
                is LikersFailure.Follow -> {
                    val snackbar = if (isVisible) sheetSnackbar else pageSnackbar
                    snackbar.show(failure.message(context), icon = warning)
                }
            }
        }
    }
    LaunchedEffect(authorFollowFailures) {
        authorFollowFailures.collect {
            if (isVisible) sheetSnackbar.show(it.message(context), icon = warning)
        }
    }

    AwaraBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = title,
        headerAction = {
            val total = if (state.page != null) state.total else fallbackTotal
            AwaraCountPill(text = formatCompactCount(total))
        },
        footer =
            if (state.page != null && state.totalPages > 1) {
                { PageTurner(state.page, state.totalPages, state.isLoading, likers::loadPage) }
            } else {
                null
            },
        scrollable = false,
        snackbarHost = { AwaraSnackbarHost(sheetSnackbar) },
    ) {
        when {
            state.error != null ->
                CenteredNotice {
                    AwaraErrorState(
                        reason = state.error.asString(),
                        onRetry = likers::open,
                        scrollable = false,
                    )
                }
            state.page == null ->
                AwaraUserListSkeleton(Modifier.heightIn(min = PLACEHOLDER_MIN_HEIGHT))
            state.users.isEmpty() ->
                CenteredNotice {
                    AwaraEmptyState(
                        message = emptyMessage,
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
                    itemsIndexed(state.users, key = { _, user -> user.id }) { index, user ->
                        LikerRow(
                            user = user,
                            isFollowing = likers.isFollowing(user),
                            onFollowClick = { likers.followOrUnfollow(user) },
                            onClick = { profile ->
                                // 抽屉正在收起时又点了一下，不再进第二个主页
                                if (isVisible) {
                                    onDismissRequest()
                                    router.navigate("user/$profile")
                                }
                            },
                        )
                        if (index < state.users.lastIndex) AwaraUserRowDivider()
                    }
                }
        }
    }
}

private fun LikersFailure.message(context: Context): String {
    val text =
        when (this) {
            is LikersFailure.TurnPage -> R.string.liked_users_page_failed
            is LikersFailure.Follow ->
                if (following) R.string.video_follow_failed else R.string.video_unfollow_failed
        }
    return context.getString(text, reason.asString(context))
}

/** 没加载出来、没有人喜欢时，在抽屉中间说明。 */
@Composable
private fun CenteredNotice(content: @Composable () -> Unit) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = PLACEHOLDER_MIN_HEIGHT)
                .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** @param onClick 点了这一行，参数是主页的名字。注销的账号没有主页，点不了 */
@Composable
private fun LikerRow(
    user: User,
    isFollowing: Boolean,
    onFollowClick: () -> Unit,
    onClick: (profile: String) -> Unit,
) {
    val isSelf = user.id == currentAccountGate().userId
    val handle = user.username?.takeIf { it.isNotBlank() }
    val canFollow = user.deletedAt == null && canChangeFollowing(user, isFollowing)
    AwaraUserRow(
        name = resolveUserDisplayName(user) ?: stringResource(R.string.user_unknown),
        avatarModel = user.avatar?.toAvatarUrl(),
        badges = rememberUserRoleLabelBadges(user),
        subtitle =
            when {
                isSelf && handle != null ->
                    stringResource(R.string.liked_users_self_subtitle, handle)
                isSelf -> stringResource(R.string.liked_users_self_only)
                else -> handle?.let { "@$it" }
            },
        trailing =
            if (canFollow) {
                {
                    AwaraFollowButton(
                        state =
                            if (isFollowing) AwaraFollowState.Following
                            else AwaraFollowState.NotFollowing,
                        onClick = reactionClick(isFollowing, onFollowClick),
                    )
                }
            } else {
                null
            },
        onClick = user.profileIdentifier?.let { { onClick(it) } },
    )
}

@Composable
private fun RowScope.PageTurner(
    page: Int,
    totalPages: Int,
    isLoading: Boolean,
    onPageChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = stringResource(R.string.liked_users_page_indicator, page, totalPages),
            style = Awara.typography.footnote.copy(fontFeatureSettings = "tnum"),
            color = Awara.colors.labelSecondary,
            maxLines = 1,
        )
        if (isLoading) {
            AwaraLoadingIndicator(modifier = Modifier.size(16.dp), prominent = false)
        }
    }
    AwaraIconButton(
        icon = Awara.icons.chevronLeft,
        contentDescription = stringResource(R.string.liked_users_prev_page),
        enabled = page > 1 && !isLoading,
        onClick = { onPageChange(page - 1) },
    )
    AwaraIconButton(
        icon = Awara.icons.chevronRight,
        contentDescription = stringResource(R.string.liked_users_next_page),
        enabled = page < totalPages && !isLoading,
        onClick = { onPageChange(page + 1) },
    )
}
