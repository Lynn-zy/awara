package me.rerere.awara.ui.page.user

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState as collectFlowAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import me.rerere.awara.R
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.source.stringResource as apiStringResource
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.HandlePageBack
import me.rerere.awara.ui.component.common.BackButton
import me.rerere.awara.ui.component.common.ErrorStatus
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.comment.CommentImagePreviewDialog
import me.rerere.awara.ui.page.follow.FollowTab
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.util.shareLink
import org.koin.androidx.compose.koinViewModel

private const val AUTHOR_SEARCH_DEBOUNCE_MS = 400L

/**
 * 用户主页路由入口，协调沉浸式头部资料展示、顶栏搜索与社交操作、四标签分页内容及 ViewModel 事件反馈。
 *
 * @param vm 用户主页 ViewModel，默认由 Koin 注入
 */
@Composable
fun UserPage(vm: UserVM = koinViewModel()) {
    val context = LocalContext.current
    val router = LocalRouterProvider.current
    val profileState = vm.state.profile
    val blockedUsers by vm.blockedUsers.collectFlowAsState()
    val userStoreState = LocalUserStore.current.collectAsState()

    var expand by rememberSaveable { mutableStateOf(false) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchInput by rememberSaveable { mutableStateOf("") }
    // 不跨详情页返回/屏幕旋转持久化，确保仅在用户主动点开搜索时聚焦一次
    var pendingFocusSearch by remember { mutableStateOf(false) }
    var collapseHeaderTrigger by rememberSaveable { mutableIntStateOf(0) }
    var previewImageUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var previewImageTitle by rememberSaveable { mutableStateOf("") }
    val conversationDialogState = rememberUserConversationDialogState()

    val currentUser = userStoreState.user
    val targetUser = profileState?.user
    val targetUsername = targetUser?.username?.takeIf { it.isNotBlank() }
    val interactionState =
        resolveUserInteractionUiState(
            currentUser = currentUser,
            targetUser = targetUser,
            blockedUsers = blockedUsers,
            unfollowFailed = vm.state.unfollowFailed,
        )
    // 用户或黑名单状态变化时自动丢弃旧确认弹窗，避免对相反状态误操作
    var showBlockConfirm by
        rememberSaveable(targetUser?.id, interactionState.isBlocked) { mutableStateOf(false) }

    fun submitAuthorSearch(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            collapseHeaderTrigger = 0
            vm.applyAuthorSearch("")
            return
        }
        if (vm.state.searchKeyword.isEmpty()) {
            collapseHeaderTrigger++
        }
        vm.applyAuthorSearch(trimmed)
    }

    fun exitAuthorSearch() {
        searchActive = false
        pendingFocusSearch = false
        searchInput = ""
        collapseHeaderTrigger = 0
        vm.applyAuthorSearch("")
    }

    HandlePageBack(enabled = searchActive) { exitAuthorSearch() }

    // 作者内搜索输入防抖：清空时立即退出搜索态，非空输入停顿 400ms 后提交并收起头部
    LaunchedEffect(searchInput, targetUsername) {
        if (targetUsername == null) return@LaunchedEffect
        val trimmed = searchInput.trim()
        if (trimmed.isEmpty()) {
            submitAuthorSearch("")
            return@LaunchedEffect
        }
        delay(AUTHOR_SEARCH_DEBOUNCE_MS)
        submitAuthorSearch(trimmed)
    }

    UserPageEventEffect(
        vm = vm,
        onConversationCreated = { conversationDialogState.resetOnCreated() },
    )

    UserConversationDialog(
        state = conversationDialogState,
        creating = vm.state.conversationCreating,
        senderUserId = currentUser?.id,
        onSubmit = { title, body -> vm.createConversation(title = title, body = body) },
    )

    val blockActionLoading = vm.state.blockLoading || vm.state.followLoading
    if (showBlockConfirm && targetUser != null && interactionState.canShowBlockAction) {
        val confirmName = resolveBlockActionDisplayName(targetUser)
        if (interactionState.isBlocked) {
            UnblockUserConfirmation(
                displayName = confirmName,
                enabled = !blockActionLoading,
                onDismiss = { showBlockConfirm = false },
                onConfirm = {
                    showBlockConfirm = false
                    vm.unblockUser()
                },
            )
        } else {
            BlockUserConfirmation(
                displayName = confirmName,
                enabled = !blockActionLoading,
                onDismiss = { showBlockConfirm = false },
                onConfirm = {
                    showBlockConfirm = false
                    vm.blockUser()
                },
            )
        }
    }

    previewImageUrl?.let { url ->
        CommentImagePreviewDialog(
            imageUrl = url,
            alt = previewImageTitle,
            onDismiss = { previewImageUrl = null },
        )
    }

    val profileDisplayName =
        resolveUserDisplayName(targetUser) ?: stringResource(R.string.user_unknown)

    // 用 Surface 承接背景色以自动提供深浅色主题的 LocalContentColor，避免未显式指定颜色的文本落回黑色
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (profileState == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(text = profileDisplayName) },
                    navigationIcon = { BackButton() },
                )
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (vm.state.loading) {
                        CircularProgressIndicator()
                    } else {
                        ErrorStatus(
                            message =
                                vm.state.profileError?.asString() ?: stringResource(R.string.retry),
                            onRetry = { vm.loadUser() },
                        )
                    }
                }
            }
        } else {
            UserHeaderPagerLayout(
                modifier = Modifier.fillMaxSize(),
                collapseHeaderTrigger = collapseHeaderTrigger,
                topBar = { collapseFraction ->
                    UserImmersiveTopBar(
                        displayName = profileDisplayName,
                        targetUser = targetUser,
                        collapseFraction = collapseFraction,
                        interactionState = interactionState,
                        blockActionLoading = blockActionLoading,
                        searchState =
                            AuthorSearchBarState(
                                active = searchActive,
                                input = searchInput,
                                canSearch = targetUsername != null,
                                pendingFocus = pendingFocusSearch,
                                onToggle = { active ->
                                    if (active) {
                                        searchActive = true
                                        pendingFocusSearch = true
                                    } else {
                                        exitAuthorSearch()
                                    }
                                },
                                onInputChange = { searchInput = it },
                                onSubmit = { submitAuthorSearch(searchInput) },
                                onFocusConsumed = { pendingFocusSearch = false },
                            ),
                        onShare =
                            targetUsername?.let { username ->
                                {
                                    context.shareLink(
                                        "https://www.iwara.tv/profile/${Uri.encode(username)}"
                                    )
                                }
                            },
                        onRequestBlockDialog = { showBlockConfirm = true },
                        onRetryUnfollow = vm::blockUser,
                        onOpenConversation = { conversationDialogState.open() },
                    )
                },
                header = {
                    UserHeaderContent(
                        profileState = profileState,
                        interactionState = interactionState,
                        followerCount = vm.state.followerCount,
                        followingCount = vm.state.followingCount,
                        friendStatus = vm.state.friendStatus,
                        friendLoading = vm.state.friendLoading,
                        followLoading = vm.state.followLoading,
                        blockActionLoading = blockActionLoading,
                        expand = expand,
                        onChangeExpand = { expand = it },
                        onFollow = { vm.followOrUnfollow() },
                        onFriend = { vm.addOrRemoveFriend() },
                        onBlockedPillClick = { showBlockConfirm = true },
                        onFollowersClick = {
                            targetUser?.id?.let { userId ->
                                router.navigate(FollowTab.FOLLOWER.route(userId))
                            }
                        },
                        onFollowingClick = {
                            targetUser?.id?.let { userId ->
                                router.navigate(FollowTab.FOLLOWING.route(userId))
                            }
                        },
                        onPreviewImage = { url, title ->
                            previewImageUrl = url
                            previewImageTitle = title
                        },
                    )
                },
                pager = {
                    UserProfileTabsPager(
                        isSearchActive =
                            vm.state.searchKeyword.isNotBlank() && targetUsername != null,
                        videoTab =
                            AuthorMediaTabBinding(
                                feed = vm.state.videos,
                                sort = vm.state.videoSort,
                                filters = vm.state.videoFilters,
                                onPageChange = { vm.changeVideoPage(it) },
                                onRetry = { vm.loadVideoList(force = true) },
                                onRefresh = {
                                    vm.loadVideoList(refresh = true)?.await()
                                        ?: RefreshResult.Ignored
                                },
                                onSortChange = vm::updateVideoSort,
                                onFiltersApply = { vm.applyVideoFilters(it) },
                            ),
                        imageTab =
                            AuthorMediaTabBinding(
                                feed = vm.state.images,
                                sort = vm.state.imageSort,
                                filters = vm.state.imageFilters,
                                onPageChange = { vm.changeImagePage(it) },
                                onRetry = { vm.loadImageList(force = true) },
                                onRefresh = {
                                    vm.loadImageList(refresh = true)?.await()
                                        ?: RefreshResult.Ignored
                                },
                                onSortChange = vm::updateImageSort,
                                onFiltersApply = { vm.applyImageFilters(it) },
                            ),
                        playlistTab =
                            AuthorPlaylistTabBinding(
                                feed = vm.state.playlists,
                                onPageChange = { vm.changePlaylistPage(it) },
                                onRetry = { vm.loadPlaylistList(force = true) },
                                onRefresh = {
                                    vm.loadPlaylistList(refresh = true)?.await()
                                        ?: RefreshResult.Ignored
                                },
                            ),
                        commentTab =
                            AuthorCommentTabBinding(
                                state =
                                    resolveCommentDisplayState(
                                        commentState = vm.state.commentState,
                                        commentPosting = vm.state.commentPosting,
                                    ),
                                onPageChange = { vm.jumpCommentPage(it) },
                                onBack = { vm.popComment() },
                                onPush = { vm.pushComment(it) },
                                onPost = { vm.postComment(it) },
                                onEdit = { id, content -> vm.editComment(id, content) },
                                onDelete = { id -> vm.deleteComment(id) },
                            ),
                    )
                },
            )
        }
    }
}

@Composable
private fun UserPageEventEffect(
    vm: UserVM,
    onConversationCreated: () -> Unit,
) {
    val message = LocalMessageProvider.current
    val navController = LocalRouterProvider.current
    val currentOnConversationCreated by rememberUpdatedState(onConversationCreated)

    LaunchedEffect(vm) {
        vm.events.collectLatest { event ->
            when (event) {
                is UserVM.UserVMEvent.BlocklistUpdated -> {
                    message.success {
                        Text(
                            stringResource(
                                if (event.blocked) R.string.blocklist_blocked
                                else R.string.blocklist_unblocked
                            )
                        )
                    }
                }
                UserVM.UserVMEvent.BlockUnfollowFailed -> {
                    message.error { Text(stringResource(R.string.blocklist_unfollow_failed)) }
                }
                is UserVM.UserVMEvent.BlocklistException -> {
                    message.error { Text(stringResource(R.string.blocklist_save_failed)) }
                }
                is UserVM.UserVMEvent.CommentPosted -> {
                    message.success { Text(stringResource(R.string.comment_success)) }
                }
                is UserVM.UserVMEvent.CommentLoadFailed -> {
                    message.error {
                        Text(
                            stringResource(
                                R.string.comment_load_failed,
                                apiStringResource(event.error),
                            )
                        )
                    }
                }
                is UserVM.UserVMEvent.CommentLoadException -> {
                    message.error {
                        Text(
                            stringResource(
                                R.string.comment_load_failed,
                                event.throwable.localizedMessage.orEmpty(),
                            )
                        )
                    }
                }
                is UserVM.UserVMEvent.CommentPostFailed -> {
                    message.error {
                        Text(
                            stringResource(R.string.comment_failed, apiStringResource(event.error))
                        )
                    }
                }
                is UserVM.UserVMEvent.CommentPostException -> {
                    message.error {
                        Text(
                            stringResource(
                                R.string.comment_failed,
                                event.throwable.fallbackDisplayMessage(),
                            )
                        )
                    }
                }
                is UserVM.UserVMEvent.ConversationCreated -> {
                    currentOnConversationCreated()
                    navController.navigate("conversation/${event.conversationId}/messages")
                    message.success { Text(stringResource(R.string.conversation_create_success)) }
                }
                is UserVM.UserVMEvent.ConversationCreateFailed -> {
                    // 创建失败：保留草稿与弹窗，显示错误信息
                    message.error {
                        Text(
                            stringResource(
                                R.string.conversation_create_failed,
                                apiStringResource(event.error),
                            )
                        )
                    }
                }
                is UserVM.UserVMEvent.ConversationCreateException -> {
                    // 异常失败：保留草稿与弹窗，显示异常信息
                    message.error {
                        Text(
                            stringResource(
                                R.string.conversation_create_failed,
                                event.throwable.fallbackDisplayMessage(),
                            )
                        )
                    }
                }
                is UserVM.UserVMEvent.ProfileLoadFailed -> {
                    message.error { Text(apiStringResource(event.error)) }
                }
                is UserVM.UserVMEvent.ProfileLoadException -> {
                    message.error { Text(event.throwable.localizedMessage.orEmpty()) }
                }
            }
        }
    }
}

private fun Throwable.fallbackDisplayMessage(): String = message ?: javaClass.simpleName
