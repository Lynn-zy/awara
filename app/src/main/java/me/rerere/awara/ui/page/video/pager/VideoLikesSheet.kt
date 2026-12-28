package me.rerere.awara.ui.page.video.pager

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.common.TwoStageBottomSheet
import me.rerere.awara.ui.component.iwara.Avatar
import me.rerere.awara.ui.component.iwara.AwaraUserRoleBadges
import me.rerere.awara.ui.page.video.VideoVM

/**
 * 视频详情页「谁喜欢了这个视频」底部抽屉，支持分页浏览点赞用户并点击进入用户主页。
 *
 * @param vm 视频详情页 ViewModel，提供点赞用户分页状态与加载入口
 * @param fallbackTotalCount 分页接口尚未返回前的兜底点赞总数
 * @param onDismissRequest 抽屉关闭回调
 */
@Composable
internal fun VideoLikesSheet(
    vm: VideoVM,
    fallbackTotalCount: Int,
    onDismissRequest: () -> Unit,
) {
    val likesState = vm.state.videoLikes
    val router = LocalRouterProvider.current
    val configuration = LocalConfiguration.current
    val sheetContentHeight =
        calculatePlaylistSheetContentHeightDp(
                screenWidthDp = configuration.screenWidthDp,
                screenHeightDp = configuration.screenHeightDp,
            )
            .dp
    val listState = rememberLazyListState()
    var lastRequestedPage by remember { mutableIntStateOf(likesState.page) }

    LaunchedEffect(Unit) {
        lastRequestedPage = likesState.page
        vm.loadVideoLikes(page = likesState.page)
    }
    LaunchedEffect(likesState.loadedPage) {
        if (likesState.loadedPage != null && listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    val displayTotal =
        if (likesState.loadedPage != null) likesState.totalCount else fallbackTotalCount.coerceAtLeast(0)

    TwoStageBottomSheet(
        halfContentHeight = sheetContentHeight,
        isListAtTop = {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        },
        onDismissRequest = onDismissRequest,
    ) { sheetScope ->
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            VideoLikesSheetHeader(
                totalCount = displayTotal,
                onClose = { sheetScope.dismiss() },
            )
            Divider()

            if (likesState.loading && likesState.users.isNotEmpty()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (likesState.error != null && likesState.users.isNotEmpty()) {
                VideoLikesInlineErrorBanner(
                    errorMessage = likesState.error,
                    onRetry = { vm.loadVideoLikes(page = lastRequestedPage, force = true) },
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    likesState.loading && likesState.users.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    likesState.error != null && likesState.users.isEmpty() -> {
                        VideoLikesErrorState(
                            errorMessage = likesState.error,
                            onRetry = { vm.loadVideoLikes(page = lastRequestedPage, force = true) },
                        )
                    }

                    likesState.loadedPage != null && likesState.users.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.video_liked_users_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                        ) {
                            items(
                                items = likesState.users,
                                key = { user -> user.id.ifBlank { user.username.orEmpty() } },
                            ) { user ->
                                VideoLikedUserRow(
                                    user = user,
                                    onClick = { profileId ->
                                        onDismissRequest()
                                        router.navigate("user/$profileId")
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (likesState.loadedPage != null && likesState.totalPages > 1) {
                Divider()
                VideoLikesPaginationBar(
                    page = likesState.page,
                    totalPages = likesState.totalPages,
                    loading = likesState.loading,
                    onPageChange = { targetPage ->
                        lastRequestedPage = targetPage
                        vm.loadVideoLikes(page = targetPage)
                    },
                )
            }
        }
    }
}

@Composable
private fun VideoLikesSheetHeader(
    totalCount: Int,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Favorite,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.video_liked_users_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Text(
                text = totalCount.toString(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cancel),
            )
        }
    }
}

@Composable
private fun VideoLikedUserRow(
    user: User,
    onClick: (profileId: String) -> Unit,
) {
    val profileId = user.profileIdentifier
    val displayName =
        user.name?.takeIf { it.isNotBlank() }
            ?: user.username?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.user_unknown)

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .then(
                    if (profileId != null) {
                        Modifier.clickable { onClick(profileId) }
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(
            user = user,
            modifier = Modifier.size(40.dp),
            onClick = { profileId?.let(onClick) },
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!user.username.isNullOrBlank()) {
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AwaraUserRoleBadges(user = user)
    }
}

@Composable
private fun VideoLikesInlineErrorBanner(
    errorMessage: String,
    onRetry: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text =
                    errorMessage.ifBlank { stringResource(R.string.load_failed) },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text(text = stringResource(R.string.retry)) }
        }
    }
}

@Composable
private fun VideoLikesErrorState(
    errorMessage: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.load_failed),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        if (errorMessage.isNotBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
        }
        OutlinedButton(onClick = onRetry) { Text(text = stringResource(R.string.retry)) }
    }
}

@Composable
private fun VideoLikesPaginationBar(
    page: Int,
    totalPages: Int,
    loading: Boolean,
    onPageChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.video_liked_users_page_indicator, page, totalPages),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onPageChange(page - 1) },
                enabled = page > 1 && !loading,
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.video_liked_users_prev_page),
                )
            }
            IconButton(
                onClick = { onPageChange(page + 1) },
                enabled = page < totalPages && !loading,
            ) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.video_liked_users_next_page),
                )
            }
        }
    }
}
