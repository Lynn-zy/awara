package me.rerere.awara.ui.page.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.memory.MemoryCache
import java.time.Instant
import kotlinx.coroutines.delay
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.component.awara.AwaraCommentAuthorRole
import me.rerere.awara.ui.component.awara.AwaraCommentComposer
import me.rerere.awara.ui.component.awara.AwaraCommentItemData
import me.rerere.awara.ui.component.awara.AwaraCommentListSkeleton
import me.rerere.awara.ui.component.awara.AwaraCommentRepliesTail
import me.rerere.awara.ui.component.awara.AwaraCommentThread
import me.rerere.awara.ui.component.awara.AwaraComposerAvatar
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.ext.plus
import me.rerere.awara.ui.component.iwara.rememberUserRoleLabelBadges
import me.rerere.awara.ui.style.Awara

private const val DEMO_IMAGE_OK_URL = "https://preview.awara.local/comment-demo-scene.png"
private const val DEMO_IMAGE_FAIL_URL = "https://preview.awara.local/comment-demo-broken.png"

private enum class DemoRepliesTailMode(val label: String) {
    HasMore("查看更多"),
    Loading("加载中"),
    Error("加载失败"),
    None("全部展开"),
}

private fun demoUser(role: String, premium: Boolean = false): User =
    User(
        id = "comment-demo-$role-$premium",
        username = "demo_$role",
        name = "Demo",
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        deletedAt = null,
        followedBy = false,
        following = false,
        friend = false,
        premium = premium,
        role = role,
        seenAt = null,
        avatar = null,
    )

/**
 * 组件展示页「评论」标签页：逐个展示并可交互验证评论条目、身份徽标与作者/我标记、
 * Markdown 与内嵌图片（关闭自动加载 / 加载中 / 失败重试 / 大图预览）、
 * 缩进回复展开区（连续可打断高度动画、加载中、失败重试、查看更多）、评论骨架屏以及底部输入栏。
 *
 * @param env 预览环境配置（深浅色、壁纸取色、减少动态效果与工作模式）
 * @param listState 展示页列表滚动状态
 * @param contentPadding 外层页面安全区内边距
 * @param snackbarState 交互提示条状态
 */
@Composable
internal fun CommentControlsShowcase(
    env: GalleryPreviewEnv,
    listState: LazyListState,
    contentPadding: PaddingValues,
    snackbarState: AwaraSnackbarState,
) {
    val context = LocalContext.current
    // 往 Coil 内存缓存预埋一张示例图，保证展示页离线也能点开真实大图预览；失败 URL 不预埋，便于演示加载失败与重试
    LaunchedEffect(context) {
        val memoryCache = context.imageLoader.memoryCache ?: return@LaunchedEffect
        val key = MemoryCache.Key(DEMO_IMAGE_OK_URL)
        if (memoryCache[key] == null) {
            memoryCache[key] = MemoryCache.Value(buildCommentDemoBitmap())
        }
    }

    var showSkeleton by remember { mutableStateOf(false) }
    var autoLoadImages by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(true) }
    var showComposerAvatar by remember { mutableStateOf(true) }
    var tailMode by remember { mutableStateOf(DemoRepliesTailMode.HasMore) }

    var thread1Expanded by remember { mutableStateOf(true) }
    var thread2Expanded by remember { mutableStateOf(false) }
    var openMoreCommentId by remember { mutableStateOf<String?>(null) }

    var draft by remember { mutableStateOf("") }
    var replyTargetName by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val composerFocus = remember { FocusRequester() }

    val officerBadges =
        rememberUserRoleLabelBadges(user = remember { demoUser(role = "officer", premium = true) })
    val adminBadges =
        rememberUserRoleLabelBadges(user = remember { demoUser(role = "admin", premium = true) })
    val modBadges =
        rememberUserRoleLabelBadges(user = remember { demoUser(role = "moderator") })

    val demoReplies =
        remember(officerBadges, modBadges) {
            mutableStateListOf(
                AwaraCommentItemData(
                    id = "r1",
                    authorName = "AoiRender",
                    roleBadges = officerBadges,
                    authorRole = AwaraCommentAuthorRole.Author,
                    relativeTimeText = "1 小时前",
                    body =
                        "用的是 **Ray-MMD 1.5.2**，天空盒和夜景材质整理在 [材质配布帖](https://www.iwara.tv/video/k3J9xQ) 里啦。",
                ),
                AwaraCommentItemData(
                    id = "r2",
                    authorName = "当前登录用户（我）",
                    roleBadges = modBadges,
                    authorRole = AwaraCommentAuthorRole.Self,
                    relativeTimeText = "40 分钟前",
                    body = "收到！已实测渲染效果，发张对比截图看看：\n![夜景渲染对比]($DEMO_IMAGE_OK_URL)",
                ),
            )
        }

    LaunchedEffect(sending) {
        if (!sending) return@LaunchedEffect
        delay(800)
        val trimmed = draft.trim()
        if (trimmed.isNotEmpty()) {
            if (replyTargetName != null) {
                demoReplies.add(
                    AwaraCommentItemData(
                        id = "r-new-${demoReplies.size}",
                        authorName = "当前登录用户（我）",
                        authorRole = AwaraCommentAuthorRole.Self,
                        relativeTimeText = "刚刚",
                        body = trimmed,
                    )
                )
                thread1Expanded = true
            }
            snackbarState.show(
                if (replyTargetName != null) "已回复 $replyTargetName" else "已发表评论"
            )
            draft = ""
            replyTargetName = null
        }
        sending = false
    }

    val thread1Comment =
        remember {
            AwaraCommentItemData(
                id = "c1",
                authorName = "Hinata_MMD",
                relativeTimeText = "2 小时前",
                body =
                    "雪夜布光好绝，镜头推进到副歌那一下很舒服！请问是哪个版本的 Ray-MMD？\n" +
                        "参考链接：https://www.patreon.com/snow",
            )
        }

    val thread2Comment =
        remember(adminBadges) {
            AwaraCommentItemData(
                id = "c2",
                authorName = "VeryLongCreatorDisplayName_For360dpOverflowTesting_Official",
                roleBadges = adminBadges,
                authorRole = AwaraCommentAuthorRole.Author,
                relativeTimeText = "3 小时前",
                body = "演示超长用户名叠加多徽标、相对时间与内嵌失败图重试：\n![损坏示例图]($DEMO_IMAGE_FAIL_URL)",
            )
        }

    val thread3DeletedComment =
        remember {
            AwaraCommentItemData(
                id = "c3",
                authorName = null,
                authorDeleted = true,
                relativeTimeText = "2 天前",
                body = "已注销账号评论：无头像占位且禁止点击头像与昵称进入主页。",
            )
        }

    val activeRepliesTail =
        when (tailMode) {
            DemoRepliesTailMode.HasMore ->
                AwaraCommentRepliesTail.HasMore(
                    remainingCount = 3,
                    onLoadMore = {
                        demoReplies.add(
                            AwaraCommentItemData(
                                id = "r-more-${demoReplies.size}",
                                authorName = "Yuki3D",
                                relativeTimeText = "25 分钟前",
                                body = "刚加载出来的第 ${demoReplies.size + 1} 条回复，展开区高度连续过渡不跳动。",
                            )
                        )
                        tailMode = DemoRepliesTailMode.None
                    },
                )
            DemoRepliesTailMode.Loading -> AwaraCommentRepliesTail.Loading
            DemoRepliesTailMode.Error ->
                AwaraCommentRepliesTail.Error(
                    message = "连接超时，回复加载失败",
                    onRetry = {
                        tailMode = DemoRepliesTailMode.Loading
                        snackbarState.show("正在重试加载回复")
                    },
                )
            DemoRepliesTailMode.None -> AwaraCommentRepliesTail.None
        }

    Box(modifier = Modifier.fillMaxSize().background(Awara.colors.backgroundPlain)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding + PaddingValues(top = Awara.spacing.content, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(Awara.spacing.content),
        ) {
            item {
                Box(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
                    ThemePreviewPanel(env = env)
                }
            }

            item {
                Box(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
                    AwaraListGroup(title = "评论控件预览控制") {
                        customItem {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AwaraText(
                                    text = "内容状态",
                                    style = Awara.typography.subhead,
                                    color = Awara.colors.labelSecondary,
                                )
                                AwaraSegmentedControl(
                                    options = listOf("真实评论", "骨架屏"),
                                    selectedIndex = if (showSkeleton) 1 else 0,
                                    onSelect = { showSkeleton = it == 1 },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        customItem {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AwaraText(
                                    text = "回复展开区尾部状态",
                                    style = Awara.typography.subhead,
                                    color = Awara.colors.labelSecondary,
                                )
                                AwaraSegmentedControl(
                                    options = DemoRepliesTailMode.entries.map { it.label },
                                    selectedIndex = tailMode.ordinal,
                                    onSelect = { tailMode = DemoRepliesTailMode.entries[it] },
                                    compact = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        switchItem(
                            title = "自动加载评论图片",
                            subtitle = "关闭时显示「加载图片」按钮，点击后再加载",
                            checked = autoLoadImages,
                            onCheckedChange = { autoLoadImages = it },
                        )
                        switchItem(
                            title = "已登录态输入栏",
                            subtitle = "关闭后底部切换为「登录后发表评论」",
                            checked = loggedIn,
                            onCheckedChange = { loggedIn = it },
                        )
                        switchItem(
                            title = "输入栏显示头像",
                            subtitle = "评论与留言带头像；私信对话可关闭头像",
                            checked = showComposerAvatar,
                            onCheckedChange = { showComposerAvatar = it },
                        )
                    }
                }
            }

            if (showSkeleton) {
                item {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AwaraText(
                            text = "评论骨架屏",
                            style = Awara.typography.headline,
                            modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        AwaraCommentListSkeleton(itemCount = 4)
                    }
                }
            } else {
                item {
                    val onOpenAuthor: (AwaraCommentItemData) -> Unit = { target ->
                        snackbarState.show("打开主页：${target.authorName}")
                    }
                    val deletedUserLabel = stringResource(R.string.comment_user_deleted)
                    val unknownUserLabel = stringResource(R.string.user_unknown)
                    val onReplyTo: (AwaraCommentItemData) -> Unit = { target ->
                        if (!loggedIn) {
                            snackbarState.show("请先登录后再回复")
                        } else {
                            replyTargetName =
                                when {
                                    target.authorDeleted -> deletedUserLabel
                                    !target.authorName.isNullOrBlank() -> target.authorName
                                    else -> unknownUserLabel
                                }
                            composerFocus.requestFocus()
                        }
                    }
                    val moreMenuSlot: @Composable (AwaraCommentItemData) -> Unit = { target ->
                        val isSelf = target.authorRole == AwaraCommentAuthorRole.Self
                        val copyLabel = stringResource(android.R.string.copy)
                        val editLabel = stringResource(R.string.comment_action_edit)
                        val deleteLabel = stringResource(R.string.comment_action_delete)
                        val icons = Awara.icons
                        AwaraDropdownMenu(
                            expanded = openMoreCommentId == target.id,
                            onDismissRequest = { openMoreCommentId = null },
                        ) {
                            if (isSelf) {
                                item(
                                    label = editLabel,
                                    icon = icons.edit,
                                    onClick = {
                                        openMoreCommentId = null
                                        snackbarState.show("编辑评论：${target.id}")
                                    },
                                )
                            }
                            item(
                                label = copyLabel,
                                icon = icons.copy,
                                onClick = {
                                    openMoreCommentId = null
                                    snackbarState.show("已复制评论内容")
                                },
                            )
                            if (isSelf) {
                                divider()
                                item(
                                    label = deleteLabel,
                                    icon = icons.delete,
                                    destructive = true,
                                    onClick = {
                                        openMoreCommentId = null
                                        snackbarState.show("删除评论：${target.id}")
                                    },
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        AwaraCommentThread(
                            comment = thread1Comment,
                            onLinkClick = { url -> snackbarState.show("打开链接：$url") },
                            replies = demoReplies,
                            replyCount = demoReplies.size + if (tailMode == DemoRepliesTailMode.HasMore) 3 else 0,
                            repliesExpanded = thread1Expanded,
                            repliesTail = activeRepliesTail,
                            showTopDivider = false,
                            autoLoadImages = autoLoadImages,
                            onAuthorClick = onOpenAuthor,
                            onReplyClick = onReplyTo,
                            onMoreClick = { openMoreCommentId = it.id },
                            moreMenu = moreMenuSlot,
                            onToggleReplies = { thread1Expanded = !thread1Expanded },
                        )

                        AwaraCommentThread(
                            comment = thread2Comment,
                            onLinkClick = { url -> snackbarState.show("打开链接：$url") },
                            replies = emptyList(),
                            replyCount = 2,
                            repliesExpanded = thread2Expanded,
                            repliesTail =
                                if (thread2Expanded) {
                                    AwaraCommentRepliesTail.Error(
                                        message = "无法连接服务器",
                                        onRetry = { snackbarState.show("重试展开第 2 组回复") },
                                    )
                                } else {
                                    AwaraCommentRepliesTail.None
                                },
                            showTopDivider = true,
                            autoLoadImages = autoLoadImages,
                            onAuthorClick = onOpenAuthor,
                            onReplyClick = onReplyTo,
                            onMoreClick = { openMoreCommentId = it.id },
                            moreMenu = moreMenuSlot,
                            onToggleReplies = { thread2Expanded = !thread2Expanded },
                        )

                        AwaraCommentThread(
                            comment = thread3DeletedComment,
                            onLinkClick = { url -> snackbarState.show("打开链接：$url") },
                            showTopDivider = true,
                            autoLoadImages = autoLoadImages,
                            onAuthorClick = onOpenAuthor,
                            onReplyClick = onReplyTo,
                            onMoreClick = { openMoreCommentId = it.id },
                            moreMenu = moreMenuSlot,
                        )
                    }
                }
            }
        }

        AwaraCommentComposer(
            value = draft,
            onValueChange = { draft = it },
            onSend = { sending = true },
            loggedIn = loggedIn,
            onLoginClick = {
                loggedIn = true
                snackbarState.show("已模拟登录")
            },
            avatar =
                if (showComposerAvatar) AwaraComposerAvatar(model = null, displayName = "我")
                else null,
            replyTargetName = replyTargetName,
            onCancelReply = { replyTargetName = null },
            sending = sending,
            focusRequester = composerFocus,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .imePadding()
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        bottom = contentPadding.calculateBottomPadding() + 8.dp,
                    ),
        )
    }
}

private fun buildCommentDemoBitmap(): Bitmap {
    val width = 400
    val height = 240
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                LinearGradient(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    Color(0xFF1E3A8A).toArgb(),
                    Color(0xFF9333EA).toArgb(),
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    return bitmap
}
