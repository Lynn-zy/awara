package me.rerere.awara.ui.component.iwara.comment

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraBrowseModeControl
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.LocalPullOffset
import me.rerere.awara.ui.component.awara.RowFeedScroll
import me.rerere.awara.ui.component.awara.dragsList
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.awara.rememberOutsideDragState
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.FeedDisplay
import me.rerere.awara.ui.component.iwara.FeedFloatingBar
import me.rerere.awara.ui.component.iwara.WorkFeedFloatingBarDefaults
import me.rerere.awara.ui.component.iwara.display
import me.rerere.awara.ui.hooks.BlockedDisplay
import me.rerere.awara.ui.hooks.rememberBlockedDisplay
import me.rerere.awara.ui.style.Awara

private val TOOL_ROW_HEIGHT = 48.dp

/** 同一套评论区，放在视频下面叫「评论」，放在作者主页叫「留言」。 */
enum class CommentWording(
    @param:PluralsRes val count: Int,
    @param:StringRes val empty: Int,
    @param:StringRes val placeholder: Int,
    @param:StringRes val login: Int,
    @param:StringRes val folded: Int,
    @param:StringRes val allHidden: Int,
) {
    Comments(
        R.plurals.comment_count,
        R.string.comment_empty,
        R.string.comment_composer_placeholder,
        R.string.comment_login_to_post,
        R.string.blocked_comment,
        R.string.blocked_comments_only,
    ),
    Guestbook(
        R.plurals.guestbook_count,
        R.string.guestbook_empty,
        R.string.guestbook_composer_placeholder,
        R.string.guestbook_login_to_post,
        R.string.blocked_guestbook,
        R.string.blocked_guestbook_only,
    ),
}

/**
 * 一整块评论区：列表、底部输入栏、页码条和提示条。
 *
 * @param scroll 滚动位置，由页面持有，换布局时不丢
 * @param authorId 视频或主页的作者，他的评论标上「作者」
 * @param isActive 正停在评论这一页。离开时收起键盘
 * @param listModifier 挂在列表外面、下拉刷新里面
 * @param onStartTyping 开始写评论时调用，页面据此收起播放器或头图，给列表让出地方
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommentSection(
    threads: CommentThreads,
    scroll: RowFeedScroll,
    wording: CommentWording,
    authorId: String?,
    access: CommentAccess,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    onStartTyping: () -> Unit = {},
) {
    val feed = threads.feed
    val list = scroll.rows
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val typing = remember { CommentTyping() }
    val snackbar = rememberAwaraSnackbarState()
    var composerHeight by remember { mutableIntStateOf(0) }
    val composerClearance = with(LocalDensity.current) { composerHeight.toDp() }
    val blockedDisplay = rememberBlockedDisplay()
    val displayOf =
        remember(blockedDisplay, wording, authorId) {
            { userId: String? ->
                // 主动进到他的主页来看，他自己写的照常显示
                val isHost = wording == CommentWording.Guestbook && userId == authorId
                if (isHost) BlockedDisplay.Shown else blockedDisplay(userId)
            }
        }
    val roots =
        remember(feed.items, displayOf) {
            feed.items.filter { displayOf(it.user?.id) != BlockedDisplay.Hidden }
        }
    val showsList = feed.display(hasVisibleItems = roots.isNotEmpty()) == FeedDisplay.Items
    val hasPageBar = feed.mode == BrowseMode.Paged && feed.maxPage > 1
    val returning = Awara.motion.page
    val barGap = Awara.spacing.content
    val barClearance = WorkFeedFloatingBarDefaults.clearance

    val startTyping by rememberUpdatedState(onStartTyping)
    LaunchedEffect(typing.isTyping) { if (typing.isTyping) startTyping() }
    LaunchedEffect(isActive) { if (!isActive) focus.clearFocus() }
    CommentNotices(threads, snackbar::show) { notice ->
        when {
            notice.rootId != null -> typing.postedReply = notice.id
            // 前面多出一条时，列表默认停在原来的第一条上，新评论会落在屏幕上方
            scroll.isAtStart -> scroll.requestStart()
            else -> scroll.returnToStart(returning)
        }
    }

    Box(modifier.fillMaxSize().clipToBounds()) {
        AwaraPullToRefresh(
            onRefresh = threads::refresh,
            listState = list,
            enabled = !feed.waitsForFirstBatch,
            indicatorTop = TOOL_ROW_HEIGHT,
        ) {
            Box(listModifier.fillMaxSize().stopsTyping(typing, focus::clearFocus)) {
                CompositionLocalProvider(LocalClipboard provides rememberSelectionClipboard()) {
                    CommentList(
                        threads = threads,
                        roots = roots,
                        displayOf = displayOf,
                        scroll = scroll,
                        typing = typing,
                        wording = wording,
                        authorId = authorId,
                        canWrite = access == CommentAccess.Open,
                        topPadding = TOOL_ROW_HEIGHT,
                        bottomPadding = composerClearance + barClearance,
                        onNotice = snackbar::show,
                    )
                }
                CommentToolRow(threads, wording, list, scrollsAway = showsList)
            }
        }
        val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val belowComposer = max(navigationBar, COMPOSER_KEYBOARD_GAP)
        FeedFloatingBar(
            feed = feed,
            scroll = scroll,
            showsList = showsList,
            onPageChange = threads::jumpPage,
            onReturnToTop = { scope.launch { scroll.returnToStart(returning) } },
            // 不跟着键盘上移，写评论时被键盘盖住
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(
                        end = COMPOSER_SIDE_GAP,
                        bottom = belowComposer + composerClearance + barGap,
                    ),
        )
        CommentInput(
            threads = threads,
            typing = typing,
            wording = wording,
            access = access,
            onHeightChange = { composerHeight = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        AwaraSnackbarHost(
            state = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
            extraBottomPadding =
                composerClearance +
                    when {
                        WindowInsets.isImeVisible -> COMPOSER_KEYBOARD_GAP
                        hasPageBar -> barClearance - barGap
                        else -> belowComposer - navigationBar
                    },
        )
    }
}

/** 发出去、没发出去和没刷新出来，各自震动和提示。 */
@Composable
private fun CommentNotices(
    threads: CommentThreads,
    show: (String) -> Unit,
    onPosted: suspend (CommentNotice.Posted) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val showNotice by rememberUpdatedState(show)
    val posted by rememberUpdatedState(onPosted)
    LaunchedEffect(threads) {
        threads.notices.collect { notice ->
            when (notice) {
                is CommentNotice.Posted -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    launch { posted(notice) }
                }
                is CommentNotice.PostFailed -> {
                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    showNotice(
                        context.getString(R.string.comment_failed, notice.reason.asString(context))
                    )
                }
                is CommentNotice.RefreshFailed ->
                    showNotice(
                        context.getString(
                            R.string.comment_refresh_failed,
                            notice.reason.asString(context),
                        )
                    )
            }
        }
    }
}

/** 「N 条评论」和「瀑布 | 分页」。跟着列表一起滚走，下拉刷新时留在原地。 */
@Composable
private fun CommentToolRow(
    threads: CommentThreads,
    wording: CommentWording,
    list: LazyListState,
    scrollsAway: Boolean,
) {
    val pullOffset = LocalPullOffset.current
    val count = threads.count
    Row(
        Modifier.fillMaxWidth()
            .height(TOOL_ROW_HEIGHT)
            .graphicsLayer {
                translationY = -pullOffset() - if (scrollsAway) list.scrolledUpTo(size.height) else 0f
            }
            .dragsList(rememberOutsideDragState(list))
            .padding(horizontal = Awara.spacing.pageEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(
            text = if (count == null) "" else pluralStringResource(wording.count, count, count),
            style = Awara.typography.footnote,
            color = Awara.colors.labelSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        AwaraBrowseModeControl(threads.feed.mode, threads::selectBrowseMode)
    }
}

/** 往下滚了多少像素，超过 [height] 就按 [height] 算。 */
private fun LazyListState.scrolledUpTo(height: Float): Float =
    if (firstVisibleItemIndex > 0) height
    else firstVisibleItemScrollOffset.toFloat().coerceAtMost(height)
