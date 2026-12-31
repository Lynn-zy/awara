package me.rerere.awara.ui.page.user

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.time.Instant
import me.rerere.awara.R
import me.rerere.awara.data.dto.FriendStatus
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.data.entity.toHeaderUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.common.WorkModeCoverBox
import me.rerere.awara.ui.component.image.LocalImagePreview
import me.rerere.awara.ui.component.image.PreviewImage
import me.rerere.awara.ui.component.image.imagePreviewSource
import me.rerere.awara.ui.component.image.rememberImagePreviewSource
import me.rerere.awara.ui.component.iwara.Avatar
import me.rerere.awara.ui.component.iwara.RichText
import me.rerere.awara.ui.component.iwara.AwaraUserRoleBadges
import me.rerere.awara.util.formatCompactCount
import me.rerere.awara.util.formatShortDateTime
import me.rerere.awara.util.openUrl
import me.rerere.awara.util.writeToClipboard

private val BANNER_CONTENT_HEIGHT = 128.dp
private val AVATAR_SIZE = 74.dp
private val AVATAR_OVERLAP_BANNER = 22.dp
private val AVATAR_BORDER_WIDTH = 3.5.dp
private val ACTION_BUTTON_TOP_BREATHING = 14.dp
private val ACTION_BUTTON_HEIGHT = 36.dp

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
 * 用户主页沉浸式悬浮顶栏：展开态在头图上呈透明半黑圆底图标，随头部向上收起平滑渐变为实底并浮现迷你头像与昵称；
 * 右侧操作按「私信 → 搜索 → 更多（分享、拉黑/解除拉黑）」排布，并支持切换内联搜索态。
 *
 * @param displayName 顶部收起态展示的作者昵称
 * @param targetUser 当前主页目标用户实体
 * @param collapseFraction 当前头部滚动折叠进度（`0f` 完全展开，`1f` 完全吸顶）
 * @param interactionState 社交交互权限与黑名单状态
 * @param blockActionLoading 拉黑或关注状态切换中的加载锁
 * @param searchState 顶栏内联搜索状态与回调封装
 * @param onShare 系统分享作者主页链接回调；无有效用户名时为 `null`
 * @param onRequestBlockDialog 打开拉黑或解除拉黑二次确认弹窗回调
 * @param onRetryUnfollow 拉黑后远端取关失败时的重试回调
 * @param onOpenConversation 打开发起私信弹窗回调
 */
@Composable
internal fun UserImmersiveTopBar(
    displayName: String,
    targetUser: User?,
    collapseFraction: Float,
    interactionState: UserInteractionUiState,
    blockActionLoading: Boolean,
    searchState: AuthorSearchBarState,
    onShare: (() -> Unit)?,
    onRequestBlockDialog: () -> Unit,
    onRetryUnfollow: () -> Unit,
    onOpenConversation: () -> Unit,
) {
    val router = LocalRouterProvider.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val dividerColor = MaterialTheme.colorScheme.outlineVariant

    if (searchState.active) {
        val focusRequester = remember { FocusRequester() }
        // 仅在用户主动点击搜索按钮进入搜索态时请求一次焦点，避免从详情页返回或旋转时重复弹键盘
        LaunchedEffect(searchState.pendingFocus) {
            if (searchState.pendingFocus) {
                focusRequester.requestFocus()
                searchState.onFocusConsumed()
            }
        }
        Column(modifier = Modifier.fillMaxWidth().background(surfaceColor).statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { searchState.onToggle(false) }) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.close),
                        tint = onSurfaceColor,
                    )
                }
                Box(
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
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
                            MaterialTheme.typography.bodyLarge.copy(color = onSurfaceColor),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { searchState.onSubmit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }
                if (searchState.input.isNotEmpty()) {
                    IconButton(onClick = { searchState.onInputChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = onSurfaceColor,
                        )
                    }
                }
            }
            Divider(thickness = 0.5.dp, color = dividerColor.copy(alpha = 0.6f))
        }
        return
    }

    val barAlpha = ((collapseFraction - 0.30f) / 0.42f).coerceIn(0f, 1f)
    val identityAlpha = ((collapseFraction - 0.52f) / 0.30f).coerceIn(0f, 1f)
    val iconTint = lerp(Color.White, onSurfaceColor, barAlpha)
    val pillBackground = Color.Black.copy(alpha = 0.36f * (1f - barAlpha))
    var moreExpanded by remember { mutableStateOf(false) }

    val showBlockMenuItem = interactionState.canShowBlockAction
    val hasMoreMenuItems = onShare != null || showBlockMenuItem

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .background(surfaceColor.copy(alpha = barAlpha))
                .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ImmersiveTopBarIconButton(
                icon = Icons.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.close),
                iconTint = iconTint,
                pillBackground = pillBackground,
                onClick = { router.popBackStack() },
            )

            Row(
                modifier = Modifier.weight(1f).alpha(identityAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (targetUser != null) {
                    Avatar(
                        user = targetUser,
                        showOnlineStatus = false,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurfaceColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (interactionState.canStartConversation) {
                ImmersiveTopBarIconButton(
                    icon = Icons.Outlined.Message,
                    contentDescription = stringResource(R.string.conversation_new),
                    iconTint = iconTint,
                    pillBackground = pillBackground,
                    onClick = onOpenConversation,
                )
            }

            if (searchState.canSearch) {
                ImmersiveTopBarIconButton(
                    icon = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.user_search_works),
                    iconTint = iconTint,
                    pillBackground = pillBackground,
                    onClick = { searchState.onToggle(true) },
                )
            }

            if (hasMoreMenuItems) {
                Box {
                    ImmersiveTopBarIconButton(
                        icon = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.user_more_actions),
                        iconTint = iconTint,
                        pillBackground = pillBackground,
                        onClick = { moreExpanded = true },
                    )
                    DropdownMenu(
                        expanded = moreExpanded,
                        onDismissRequest = { moreExpanded = false },
                    ) {
                        if (onShare != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.user_share_profile)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Share, contentDescription = null)
                                },
                                onClick = {
                                    moreExpanded = false
                                    onShare()
                                },
                            )
                        }
                        if (showBlockMenuItem) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (interactionState.isBlocked) R.string.user_unblock
                                            else R.string.user_block
                                        )
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector =
                                            if (interactionState.isBlocked) Icons.Outlined.Block
                                            else Icons.Outlined.PersonOff,
                                        contentDescription = null,
                                    )
                                },
                                enabled = !blockActionLoading,
                                onClick = {
                                    moreExpanded = false
                                    onRequestBlockDialog()
                                },
                            )
                            if (interactionState.isBlocked && interactionState.retryUnfollow) {
                                DropdownMenuItem(
                                    text = {
                                        Text(stringResource(R.string.blocklist_retry_unfollow))
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Replay, contentDescription = null)
                                    },
                                    enabled = !blockActionLoading,
                                    onClick = {
                                        moreExpanded = false
                                        onRetryUnfollow()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        val dividerAlpha = ((barAlpha - 0.85f) / 0.15f).coerceIn(0f, 1f) * 0.6f
        // 分隔线常驻仅调透明度，避免滚过阈值时改变顶栏测量高度引起跳变
        Divider(thickness = 0.5.dp, color = dividerColor.copy(alpha = dividerAlpha))
    }
}

@Composable
private fun ImmersiveTopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    iconTint: Color,
    pillBackground: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier.size(38.dp)
                .clip(CircleShape)
                .background(pillBackground)
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(21.dp),
        )
    }
}

/**
 * 用户主页可折叠头部内容：沉浸式头图（无头图时采用头像氛围高斯模糊/柔和主题渐变兜底）、
 * 破框大头像与呼吸留白「好友/关注」双按钮、清晰五层资料层级（昵称与轻量化角色徽章、独立 `@username`、
 * 个人简介、强字重对比粉丝/关注数、移出头图的加入与在线元信息）。
 *
 * @param profileState 用户资料实体
 * @param interactionState 社交交互可见性状态
 * @param followerCount 作者粉丝总数，未加载完成时为 `null`
 * @param followingCount 作者关注总数，未加载完成时为 `null`
 * @param friendStatus 当前好友关系状态
 * @param friendLoading 好友请求操作加载中状态
 * @param followLoading 关注/取关操作加载中状态
 * @param blockActionLoading 拉黑或解除拉黑加载中状态
 * @param expand 个人简介是否展开全文
 * @param onChangeExpand 切换个人简介展开状态回调
 * @param onFollow 点击关注/取关回调
 * @param onFriend 点击添加/移除好友回调
 * @param onBlockedPillClick 点击「已拉黑」徽章打开解除确认回调
 * @param onFollowersClick 点击粉丝数跳转粉丝列表回调
 * @param onFollowingClick 点击关注数跳转关注列表回调
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserHeaderContent(
    profileState: ProfileDto,
    interactionState: UserInteractionUiState,
    followerCount: Int?,
    followingCount: Int?,
    friendStatus: FriendStatus,
    friendLoading: Boolean,
    followLoading: Boolean,
    blockActionLoading: Boolean,
    expand: Boolean,
    onChangeExpand: (Boolean) -> Unit,
    onFollow: () -> Unit,
    onFriend: () -> Unit,
    onBlockedPillClick: () -> Unit,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
) {
    val context = LocalContext.current
    val preview = LocalImagePreview.current
    val user = profileState.user
    val headerTitle = stringResource(R.string.user_header_image)
    val copyableName = resolveUserDisplayName(user)
    val displayName = copyableName ?: stringResource(R.string.user_unknown)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bannerHeight = statusBarTop + BANNER_CONTENT_HEIGHT

    val copyText: (String, String) -> Unit = { label, value ->
        context.writeToClipboard(label, value)
        Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
    }

    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        // 顶层 Box 统一承接头图与破框大头像/按钮行，避免负 offset 导致裁切或点击热区偏移
        Box(modifier = Modifier.fillMaxWidth()) {
            UserImmersiveBanner(
                profileState = profileState,
                bannerHeight = bannerHeight,
                headerTitle = headerTitle,
            )

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(
                            top = bannerHeight - AVATAR_OVERLAP_BANNER,
                            start = 16.dp,
                            end = 16.dp,
                        ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier =
                        Modifier.size(AVATAR_SIZE)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(AVATAR_BORDER_WIDTH),
                    contentAlignment = Alignment.Center,
                ) {
                    val avatarSource = rememberImagePreviewSource()
                    Avatar(
                        user = user,
                        modifier =
                            Modifier.fillMaxSize().imagePreviewSource(avatarSource, Dp.Infinity),
                        indication = null,
                        onClick = {
                            preview.open(
                                PreviewImage(user?.avatar.toAvatarUrl(), displayName),
                                avatarSource,
                            )
                        },
                    )
                }

                if (interactionState.canShowBlockAction) {
                    UserRelationshipButtons(
                        following = user?.following == true,
                        showFollowButton = interactionState.showFollowButton,
                        friendStatus = friendStatus,
                        friendLoading = friendLoading,
                        followLoading = followLoading,
                        onFollow = onFollow,
                        onFriend = onFriend,
                        modifier =
                            Modifier.padding(
                                top = AVATAR_OVERLAP_BANNER + ACTION_BUTTON_TOP_BREATHING
                            ),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        if (copyableName != null) {
                            Modifier.clickable { copyText("user_name", copyableName) }
                        } else {
                            Modifier
                        },
                )
                user?.let {
                    AwaraUserRoleBadges(
                        user = it,
                        showLimited = true,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
                if (interactionState.isBlocked && interactionState.canShowBlockAction) {
                    Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                        UserBlockedPill(loading = blockActionLoading, onClick = onBlockedPillClick)
                    }
                }
            }

            user?.username?.takeIf { it.isNotBlank() }?.let { username ->
                Text(
                    text = "@$username",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { copyText("username", username) },
                )
            }

            val bio = profileState.body.orEmpty().trim()
            if (bio.isNotEmpty()) {
                UserBioSection(
                    bio = bio,
                    expand = expand,
                    onToggleExpand = { onChangeExpand(!expand) },
                )
            }

            if (user != null) {
                UserFollowStatsRow(
                    followerCount = followerCount,
                    followingCount = followingCount,
                    onFollowersClick = onFollowersClick,
                    onFollowingClick = onFollowingClick,
                )

                UserMetadataRow(createdAt = user.createdAt, seenAt = user.seenAt)
            }
        }
    }
}

@Composable
private fun UserImmersiveBanner(
    profileState: ProfileDto,
    bannerHeight: Dp,
    headerTitle: String,
) {
    val preview = LocalImagePreview.current
    val headerSource = rememberImagePreviewSource()
    val backgroundColor = MaterialTheme.colorScheme.background
    val hasCustomHeader = profileState.header != null
    val hasCustomAvatar = profileState.user?.avatar != null
    val bannerModifier =
        Modifier.fillMaxWidth()
            .height(bannerHeight)
            .then(
                if (hasCustomHeader) {
                    Modifier.clickable {
                        preview.open(
                            PreviewImage(profileState.header.toHeaderUrl(), headerTitle),
                            headerSource,
                        )
                    }
                } else {
                    Modifier
                }
            )

    Box(modifier = bannerModifier) {
        if (hasCustomHeader) {
            WorkModeCoverBox(
                modifier = Modifier.fillMaxSize().imagePreviewSource(headerSource)
            ) {
                AsyncImage(
                    model = profileState.header.toHeaderUrl(),
                    contentDescription = headerTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            // 顶部极轻暗角保证亮色头图上状态栏与按钮清晰可见
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(84.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent)
                            )
                        )
            )
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(32.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.24f))
                            )
                        )
            )
        } else if (hasCustomAvatar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // 无头图方案 A：Android 12+ 使用作者头像放大 + 原生高斯模糊形成专属氛围背景
            WorkModeCoverBox(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = profileState.user?.avatar.toAvatarUrl(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().blur(24.dp),
                    contentScale = ContentScale.Crop,
                )
            }
            Box(
                modifier =
                    Modifier.fillMaxSize().background(backgroundColor.copy(alpha = 0.30f))
            )
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(72.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.32f), Color.Transparent)
                            )
                        )
            )
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, backgroundColor)
                            )
                        )
            )
        } else {
            // Android 8–11（无 RenderEffect 模糊）或无头像时优雅回退为柔和主题色渐变
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors =
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.56f),
                                        backgroundColor,
                                    )
                            )
                        )
            )
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, backgroundColor)
                            )
                        )
            )
        }
    }
}

@Composable
private fun UserRelationshipButtons(
    following: Boolean,
    showFollowButton: Boolean,
    friendStatus: FriendStatus,
    friendLoading: Boolean,
    followLoading: Boolean,
    onFollow: () -> Unit,
    onFriend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val friendLabel =
            when (friendStatus) {
                FriendStatus.NONE -> stringResource(R.string.friends)
                FriendStatus.PENDING -> stringResource(R.string.friends_pending)
                FriendStatus.FRIENDS -> stringResource(R.string.friends_friends)
            }
        if (friendStatus == FriendStatus.NONE) {
            FilledTonalButton(
                onClick = onFriend,
                enabled = !friendLoading,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(ACTION_BUTTON_HEIGHT),
            ) {
                RelationshipButtonContent(loading = friendLoading, label = friendLabel)
            }
        } else {
            OutlinedButton(
                onClick = onFriend,
                enabled = !friendLoading,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(ACTION_BUTTON_HEIGHT),
            ) {
                RelationshipButtonContent(loading = friendLoading, label = friendLabel)
            }
        }

        if (showFollowButton) {
            val followLabel =
                stringResource(if (following) R.string.user_followed else R.string.user_follow)
            if (following) {
                OutlinedButton(
                    onClick = onFollow,
                    enabled = !followLoading,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(ACTION_BUTTON_HEIGHT),
                ) {
                    RelationshipButtonContent(loading = followLoading, label = followLabel)
                }
            } else {
                Button(
                    onClick = onFollow,
                    enabled = !followLoading,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(ACTION_BUTTON_HEIGHT),
                ) {
                    RelationshipButtonContent(
                        loading = followLoading,
                        label = followLabel,
                        spinnerColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RelationshipButtonContent(
    loading: Boolean,
    label: String,
    spinnerColor: Color = MaterialTheme.colorScheme.primary,
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = spinnerColor,
        )
    } else {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun UserBioSection(
    bio: String,
    expand: Boolean,
    onToggleExpand: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SelectionContainer(modifier = Modifier.weight(1f)) {
            RichText(
                text = bio,
                onLinkClick = { url -> context.openUrl(url) },
                maxLines = if (expand) Int.MAX_VALUE else 2,
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier =
                Modifier.size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleExpand),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector =
                    if (expand) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription =
                    stringResource(
                        if (expand) R.string.hide_description else R.string.show_description
                    ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun UserFollowStatsRow(
    followerCount: Int?,
    followingCount: Int?,
    onFollowersClick: () -> Unit,
    onFollowingClick: () -> Unit,
) {
    Row(
        modifier = Modifier.padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserStatItem(
            countText = followerCount?.let(::formatCompactCount) ?: "—",
            label = stringResource(R.string.user_followers_label),
            onClick = onFollowersClick,
        )
        UserStatItem(
            countText = followingCount?.let(::formatCompactCount) ?: "—",
            label = stringResource(R.string.following),
            onClick = onFollowingClick,
        )
    }
}

@Composable
private fun UserStatItem(
    countText: String,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = countText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserMetadataRow(
    createdAt: Instant,
    seenAt: Instant?,
) {
    val joinedDate = remember(createdAt) { formatUserJoinDate(createdAt) }
    val lastSeenText = remember(seenAt) { seenAt?.let { formatShortDateTime(it) } }
    val subtleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MetadataItem(
            icon = Icons.Outlined.CalendarToday,
            text = stringResource(R.string.user_joined_at, joinedDate),
            color = subtleColor,
        )
        if (lastSeenText != null) {
            MetadataItem(
                icon = Icons.Outlined.AccessTime,
                text = stringResource(R.string.user_last_seen_at, lastSeenText),
                color = subtleColor,
            )
        }
    }
}

@Composable
private fun MetadataItem(
    icon: ImageVector,
    text: String,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}
