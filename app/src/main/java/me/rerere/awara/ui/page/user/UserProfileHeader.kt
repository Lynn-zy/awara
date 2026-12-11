package me.rerere.awara.ui.page.user

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import me.rerere.awara.R
import me.rerere.awara.data.dto.FriendStatus
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.data.entity.toHeaderUrl
import me.rerere.awara.ui.component.common.BackButton
import me.rerere.awara.ui.component.common.Button
import me.rerere.awara.ui.component.common.ButtonType
import me.rerere.awara.ui.component.common.WorkModeCoverBox
import me.rerere.awara.ui.component.iwara.Avatar
import me.rerere.awara.ui.component.iwara.RichText
import me.rerere.awara.ui.component.iwara.UserStatus
import me.rerere.awara.util.openUrl
import me.rerere.awara.util.toLocalDateTimeString
import me.rerere.awara.util.writeToClipboard

private val JOIN_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/**
 * 作者主页顶栏内联搜索态的状态与回调封装。
 *
 * @property active 当前是否处于搜索输入态
 * @property input 当前搜索框草稿文本
 * @property canSearch 当前作者是否具备可用于 `{author:...}` 搜索的有效用户名
 * @property pendingFocus 是否需要为刚展开的搜索框请求一次输入焦点（不跨配置变更持久化）
 * @property onToggle 展开或关闭搜索输入态回调
 * @property onInputChange 搜索框文本变化回调
 * @property onSubmit 键盘确认立即搜索回调
 * @property onFocusConsumed 已消费一次性聚焦请求后的复位回调
 */
internal data class AuthorSearchBarState(
    val active: Boolean,
    val input: String,
    val canSearch: Boolean,
    val pendingFocus: Boolean,
    val onToggle: (Boolean) -> Unit,
    val onInputChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onFocusConsumed: () -> Unit,
)

/**
 * 用户主页顶部应用栏，支持普通态（展示昵称与搜索/分享/拉黑/私信入口）与内联搜索态切换。
 *
 * @param displayName 顶部标题栏展示的用户名称
 * @param targetUser 当前主页目标用户实体
 * @param interactionState 社交交互权限与黑名单状态
 * @param blockActionLoading 拉黑或关注状态切换中的加载锁
 * @param searchState 顶栏内联搜索状态与回调封装
 * @param onShare 系统分享作者主页链接回调；无有效用户名时为 `null`
 * @param onBlock 触发本地拉黑及取关回调
 * @param onUnblock 触发本地解除拉黑回调
 * @param onOpenConversation 打开发起私信弹窗回调
 */
@Composable
internal fun UserTopAppBar(
    displayName: String,
    targetUser: User?,
    interactionState: UserInteractionUiState,
    blockActionLoading: Boolean,
    searchState: AuthorSearchBarState,
    onShare: (() -> Unit)?,
    onBlock: () -> Unit,
    onUnblock: () -> Unit,
    onOpenConversation: () -> Unit,
) {
    if (searchState.active) {
        val focusRequester = remember { FocusRequester() }
        // 仅在用户主动点击搜索按钮进入搜索态时请求一次焦点，避免从详情页返回或旋转时重复弹键盘
        LaunchedEffect(searchState.pendingFocus) {
            if (searchState.pendingFocus) {
                focusRequester.requestFocus()
                searchState.onFocusConsumed()
            }
        }
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = { searchState.onToggle(false) }) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.close),
                    )
                }
            },
            title = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchState.input.isEmpty()) {
                        Text(
                            text = stringResource(R.string.user_search_works_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = searchState.input,
                        onValueChange = searchState.onInputChange,
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { searchState.onSubmit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }
            },
            actions = {
                if (searchState.input.isNotEmpty()) {
                    IconButton(onClick = { searchState.onInputChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.close),
                        )
                    }
                }
            },
        )
        return
    }

    TopAppBar(
        title = {
            Text(text = displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = { BackButton() },
        actions = {
            if (searchState.canSearch) {
                IconButton(onClick = { searchState.onToggle(true) }) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.user_search_works),
                    )
                }
            }
            if (onShare != null) {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.user_share_profile),
                    )
                }
            }
            // 拉黑入口仅在有效的其他用户主页出现，作品列表保持原样
            if (interactionState.canShowBlockAction && targetUser != null) {
                UserBlockAction(
                    userId = targetUser.id,
                    displayName = resolveBlockActionDisplayName(targetUser),
                    blocked = interactionState.isBlocked,
                    loading = blockActionLoading,
                    retryUnfollow = interactionState.retryUnfollow,
                    onBlock = onBlock,
                    onUnblock = onUnblock,
                )
            }
            IconButton(
                onClick = onOpenConversation,
                enabled = interactionState.canStartConversation,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Message,
                    contentDescription = stringResource(R.string.conversation_new),
                )
            }
        },
    )
}

/**
 * 用户主页可折叠头部内容：头图默认常驻顶部并叠加加入/在线时间标签，支持头图/头像大图预览、
 * 昵称与 `@username` 点击复制、粉丝与关注数跳转以及个人简介独立展开收起。
 *
 * @param profileState 用户资料实体
 * @param interactionState 社交交互可见性状态
 * @param followerCount 作者粉丝总数，未加载完成时为 `null`
 * @param followingCount 作者关注总数，未加载完成时为 `null`
 * @param friendStatus 当前好友关系状态
 * @param friendLoading 好友请求操作加载中状态
 * @param followLoading 关注/取关操作加载中状态
 * @param expand 个人简介是否展开全文
 * @param onChangeExpand 切换个人简介展开状态回调
 * @param onFollow 点击关注/取关回调
 * @param onFriend 点击添加/移除好友回调
 * @param onFollowersClick 点击粉丝数跳转粉丝列表回调
 * @param onFollowingClick 点击关注数跳转关注列表回调
 * @param onPreviewImage 点击头图或头像打开大图预览弹窗回调（参数为图片 URL 与标题）
 */
@Composable
internal fun UserHeaderContent(
    profileState: ProfileDto,
    interactionState: UserInteractionUiState,
    followerCount: Int?,
    followingCount: Int?,
    friendStatus: FriendStatus,
    friendLoading: Boolean,
    followLoading: Boolean,
    expand: Boolean,
    onChangeExpand: (Boolean) -> Unit,
    onFollow: () -> Unit,
    onFriend: () -> Unit,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
    onPreviewImage: (imageUrl: String, title: String) -> Unit,
) {
    val user = profileState.user
    val headerTitle = stringResource(R.string.user_header_image)
    val avatarTitle = resolveUserDisplayName(user) ?: stringResource(R.string.user_unknown)

    Column(modifier = Modifier.fillMaxWidth()) {
        // 头图默认常驻于可折叠头部顶部，下滑列表时连同资料区自然滚走
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(150.dp)
                    .clickable { onPreviewImage(profileState.header.toHeaderUrl(), headerTitle) }
        ) {
            WorkModeCoverBox(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = profileState.header.toHeaderUrl(),
                    contentDescription = headerTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            if (user != null) {
                UserHeaderTimeBadges(
                    createdAt = user.createdAt,
                    seenAt = user.seenAt,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
            }
        }

        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UserIdentityRow(
                user = user,
                followerCount = followerCount,
                followingCount = followingCount,
                onAvatarClick = { onPreviewImage(user?.avatar.toAvatarUrl(), avatarTitle) },
                onFollowersClick = onFollowersClick,
                onFollowingClick = onFollowingClick,
            )
            UserRelationshipActions(
                following = user?.following == true,
                showFollowButton = interactionState.showFollowButton,
                friendStatus = friendStatus,
                friendLoading = friendLoading,
                followLoading = followLoading,
                onFollow = onFollow,
                onFriend = onFriend,
            )
            val bio = profileState.body.orEmpty().trim()
            if (bio.isNotEmpty()) {
                UserBioSection(
                    bio = bio,
                    expand = expand,
                    onToggleExpand = { onChangeExpand(!expand) },
                )
            }
        }
    }
}

@Composable
private fun UserHeaderTimeBadges(
    createdAt: Instant,
    seenAt: Instant?,
    modifier: Modifier = Modifier,
) {
    val joinedDate =
        remember(createdAt) {
            JOIN_DATE_FORMATTER.format(createdAt.atZone(ZoneId.systemDefault()))
        }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (seenAt != null) {
            HeaderOverlayBadge(
                icon = Icons.Outlined.AccessTime,
                text = stringResource(R.string.user_last_seen_at, seenAt.toLocalDateTimeString()),
            )
        }
        HeaderOverlayBadge(
            icon = Icons.Outlined.CalendarToday,
            text = stringResource(R.string.user_joined_at, joinedDate),
        )
    }
}

@Composable
private fun HeaderOverlayBadge(icon: ImageVector, text: String) {
    Row(
        modifier =
            Modifier.clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserIdentityRow(
    user: User?,
    followerCount: Int?,
    followingCount: Int?,
    onAvatarClick: () -> Unit,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
) {
    val context = LocalContext.current
    val copyText: (String, String) -> Unit = { label, value ->
        context.writeToClipboard(label, value)
        Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Avatar(user = user, modifier = Modifier.size(54.dp), onClick = onAvatarClick)

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val copyableName = resolveUserDisplayName(user)
                val displayName = copyableName ?: stringResource(R.string.user_unknown)
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier.weight(1f, fill = false)
                            .then(
                                if (copyableName != null) {
                                    Modifier.clickable { copyText("user_name", copyableName) }
                                } else {
                                    Modifier
                                }
                            ),
                )

                user?.let { UserStatus(user = it) }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                user?.username?.takeIf { it.isNotBlank() }?.let { username ->
                    Text(
                        text = "@$username",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { copyText("username", username) },
                    )
                }

                if (user != null) {
                    Text(
                        text =
                            stringResource(
                                R.string.user_follower_count,
                                followerCount?.let(::formatCompactCount) ?: "—",
                            ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onFollowersClick),
                    )

                    Text(
                        text =
                            stringResource(
                                R.string.user_following_count,
                                followingCount?.let(::formatCompactCount) ?: "—",
                            ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onFollowingClick),
                    )
                }
            }
        }
    }
}

@Composable
private fun UserRelationshipActions(
    following: Boolean,
    showFollowButton: Boolean,
    friendStatus: FriendStatus,
    friendLoading: Boolean,
    followLoading: Boolean,
    onFollow: () -> Unit,
    onFriend: () -> Unit,
) {
    // 好友与关注按钮独立成行并居右排布，避免长昵称压缩头像与用户信息
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onFriend,
            type =
                when (friendStatus) {
                    FriendStatus.NONE -> ButtonType.Default
                    FriendStatus.PENDING, FriendStatus.FRIENDS -> ButtonType.Outlined
                },
            loading = friendLoading,
        ) {
            Text(
                text =
                    when (friendStatus) {
                        FriendStatus.NONE -> stringResource(R.string.friends)
                        FriendStatus.PENDING -> stringResource(R.string.friends_pending)
                        FriendStatus.FRIENDS -> stringResource(R.string.friends_friends)
                    }
            )
        }

        if (showFollowButton) {
            Button(
                onClick = onFollow,
                type = if (following) ButtonType.Outlined else ButtonType.Default,
                loading = followLoading,
            ) {
                Text(
                    text =
                        stringResource(
                            if (following) R.string.user_followed else R.string.user_follow
                        )
                )
            }
        }
    }
}

@Composable
private fun UserBioSection(
    bio: String,
    expand: Boolean,
    onToggleExpand: () -> Unit,
) {
    val context = LocalContext.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // 用户简介使用 SelectionContainer 包裹，支持系统长按复制
        SelectionContainer(modifier = Modifier.weight(1f)) {
            RichText(
                text = bio,
                onLinkClick = { url -> context.openUrl(url) },
                maxLines = if (expand) Int.MAX_VALUE else 1,
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(onClick = onToggleExpand, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector =
                    if (expand) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription =
                    stringResource(
                        if (expand) R.string.hide_description else R.string.show_description
                    ),
            )
        }
    }
}
