package me.rerere.awara.ui.page.video.pager

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.comment.CommentAccess
import me.rerere.awara.ui.component.iwara.comment.CommentSection
import me.rerere.awara.ui.component.iwara.comment.CommentWording
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.layout.VideoPageState

/**
 * 「评论」这一页。
 *
 * @param isActive 正停在这一页，或者正往这一页翻
 * @param listModifier 挂在列表外面、下拉刷新里面
 * @param onStartTyping 开始写评论时调用
 */
@Composable
internal fun VideoCommentPage(
    vm: VideoVM,
    page: VideoPageState,
    isActive: Boolean,
    listModifier: Modifier = Modifier,
    onStartTyping: () -> Unit = {},
) {
    val details = vm.state.details
    val access =
        when {
            details.interactiveVideo != null -> CommentAccess.Open
            details.isLoading -> CommentAccess.Pending
            // 视频信息没拿到时，发出去的评论可能挂不到这个视频下面
            else -> CommentAccess.Closed(stringResource(R.string.comment_unavailable))
        }
    CommentSection(
        threads = vm.comments,
        scroll = page.comments,
        wording = CommentWording.Comments,
        // 离线时用下载时记下的作者
        authorId =
            details.displayVideo?.user?.id
                ?: details.localDownload?.authorId?.takeIf { it.isNotBlank() },
        access = access,
        isActive = isActive,
        listModifier = listModifier,
        onStartTyping = onStartTyping,
    )
}
