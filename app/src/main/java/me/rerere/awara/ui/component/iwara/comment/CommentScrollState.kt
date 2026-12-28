package me.rerere.awara.ui.component.iwara.comment

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

private const val ROOT_LAYER = "root"

/**
 * 评论列表和各条回复列表的滚动位置。
 *
 * 页面在旋转屏幕时会换布局、评论区会被重建，把它放在布局外面，滚动位置才不会丢。
 */
@Stable
class CommentScrollState
private constructor(private val layers: MutableMap<String, LazyListState>, shown: String) {
    constructor() : this(mutableMapOf(), ROOT_LAYER)

    private var shownLayer by mutableStateOf(shown)

    private val shownList: LazyListState
        get() = layer(shownLayer)

    /** 现在显示的这一层还在滑 */
    val isMoving: Boolean
        get() = shownList.isScrollInProgress

    /** 现在显示的这一层停在开头 */
    val isAtStart: Boolean
        get() = shownList.firstVisibleItemIndex == 0 && shownList.firstVisibleItemScrollOffset == 0

    /** @param parent 看的是哪条评论的回复，看全部评论时为空 */
    internal fun listFor(parent: String?): LazyListState = layer(parent ?: ROOT_LAYER)

    internal fun show(parent: String?) {
        shownLayer = parent ?: ROOT_LAYER
    }

    private fun layer(key: String) = layers.getOrPut(key) { LazyListState() }

    companion object {
        internal val Saver =
            listSaver<CommentScrollState, Any>(
                save = { state ->
                    listOf(state.shownLayer) +
                        state.layers.flatMap { (key, list) ->
                            listOf(key, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
                        }
                },
                restore = { saved ->
                    val layers =
                        saved.drop(1).chunked(3).associateTo(mutableMapOf()) { (key, index, offset) ->
                            key as String to LazyListState(index as Int, offset as Int)
                        }
                    CommentScrollState(layers, saved.first() as String)
                },
            )
    }
}

@Composable
fun rememberCommentScrollState(): CommentScrollState =
    rememberSaveable(saver = CommentScrollState.Saver) { CommentScrollState() }
