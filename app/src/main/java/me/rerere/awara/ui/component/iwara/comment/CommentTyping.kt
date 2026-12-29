package me.rerere.awara.ui.component.iwara.comment

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import kotlin.math.exp
import kotlinx.coroutines.flow.first
import me.rerere.awara.ui.style.Awara

/** 要露出来的那一条和输入栏之间留多少，取自原型 `keyboard.js` 的 `REVEAL_GAP` */
private val REVEAL_GAP = 16.dp

/** 每过这么久，还差的距离少掉六成多。快到能跟上键盘，又不会一下跳过去 */
private const val FOLLOW_MILLIS = 60f

/** 连续这么多帧不用再动，才算露好了。刚发的回复那一组还在展开，头几帧是滚不动的 */
private const val CALM_FRAMES = 10

/** 写评论的时候，列表怎么和输入栏、键盘配合。 */
@Stable
internal class CommentTyping {
    val focus = FocusRequester()

    /** 光标在输入框里 */
    var isTyping by mutableStateOf(false)

    /** 焦点在列表里，也就是正选着某条评论里的字 */
    var isSelectingText by mutableStateOf(false)

    /** 刚发出去、要滚到看得见的回复 */
    var postedReply by mutableStateOf<String?>(null)

    var composer: LayoutCoordinates? = null
    private var revealed: LayoutCoordinates? = null
    private var thread: LayoutCoordinates? = null

    /** 挂在要露出来的那一条外面。 */
    fun Modifier.reveals(): Modifier = onGloballyPositioned { revealed = it }

    /** 挂在它所在的那一组外面。 */
    fun Modifier.holdsRevealed(): Modifier = onGloballyPositioned { thread = it }

    fun forgetRevealed() {
        revealed = null
    }

    val isRevealedLaidOut: Boolean
        get() = revealed?.isAttached == true

    /** 要露出来的那一条，还有多少像素被输入栏盖着。没排出来时为空 */
    fun covered(gapPx: Float): Float? {
        val row = revealed?.takeIf { it.isAttached } ?: return null
        val holder = thread?.takeIf { it.isAttached } ?: return null
        val bar = composer?.takeIf { it.isAttached } ?: return null
        // 那一组还在展开时，里面的已经排在最终位置，照着它滚会冲过头
        val bottom = minOf(row.bottomInRoot(), holder.bottomInRoot())
        return bottom - (bar.positionInRoot().y - gapPx)
    }
}

private fun LayoutCoordinates.bottomInRoot(): Float = positionInRoot().y + size.height

/**
 * 让 [id] 那一条一直露在输入栏上方：键盘弹起来、输入栏变高、那一组还在展开，都跟着滚。本来就看得见时不动。
 *
 * @param rootIndex 它在列表的第几项里，已经滚出屏幕时用来先滚回去。不在这一页时为空
 * @param isLoadingReplies 那一组的旧回复还没到
 */
@Composable
internal fun RevealEffect(
    typing: CommentTyping,
    id: String?,
    list: LazyListState,
    rootIndex: () -> Int?,
    isLoadingReplies: () -> Boolean,
) {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val isInstant = Awara.motion.reduced
    DisposableEffect(id) { onDispose { typing.forgetRevealed() } }
    LaunchedEffect(id) {
        if (id == null) return@LaunchedEffect
        repeat(2) { withFrameNanos {} }
        if (!typing.isRevealedLaidOut) {
            rootIndex()?.let { if (isInstant) list.scrollToItem(it) else list.animateScrollToItem(it) }
        }
        val gap = with(density) { REVEAL_GAP.toPx() }
        list.follow(isInstant) { typing.covered(gap) }
        if (id == typing.postedReply) {
            // 旧回复到了会插在它上面，把它往下推
            snapshotFlow { isLoadingReplies() }.first { !it }
            list.follow(isInstant) { typing.covered(gap) }
            typing.postedReply = null
            return@LaunchedEffect
        }
        fun space() = keyboard.getBottom(density) to typing.composer?.takeIf { it.isAttached }?.size
        while (true) {
            val settled = space()
            snapshotFlow { space() }.first { it != settled }
            list.follow(isInstant) { typing.covered(gap) }
        }
    }
}

/** 往下滚，直到 [covered] 不大于 0，途中它变了也跟得上。 */
private suspend fun LazyListState.follow(isInstant: Boolean, covered: () -> Float?) {
    var previous = withFrameNanos { it }
    var calm = 0
    while (calm < CALM_FRAMES) {
        val now = withFrameNanos { it }
        val elapsed = (now - previous) / 1_000_000f
        previous = now
        val distance = covered() ?: 0f
        val share = if (isInstant) 1f else 1f - exp(-elapsed / FOLLOW_MILLIS)
        val moved = if (distance > 1f) dispatchRawDelta(distance * share) else 0f
        calm = if (moved == 0f) calm + 1 else 0
    }
}

/** 点列表的空白处，或者开始用手指滚动，都不再输入；点一下也会取消选字。点按钮和网址不算。 */
internal fun Modifier.stopsTyping(typing: CommentTyping, stop: () -> Unit): Modifier =
    onFocusChanged { typing.isSelectingText = it.hasFocus }
        .nestedScroll(StopTypingConnection(typing, stop))
        .pointerInput(typing) {
            detectTapGestures { if (typing.isTyping || typing.isSelectingText) stop() }
        }

/** 复制选中的字以后选区没了，焦点却还留在列表里，会让下一次点评论没反应，这里一起放掉。 */
@Composable
internal fun rememberSelectionClipboard(): Clipboard {
    val system = LocalClipboard.current
    val focus = LocalFocusManager.current
    return remember(system, focus) {
        object : Clipboard by system {
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                system.setClipEntry(clipEntry)
                focus.clearFocus()
            }
        }
    }
}

private data class StopTypingConnection(val typing: CommentTyping, val stop: () -> Unit) :
    NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput) {
            typing.postedReply = null
            if (typing.isTyping) stop()
        }
        return Offset.Zero
    }
}
