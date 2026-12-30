package me.rerere.awara.ui.hooks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.numLikesWhen
import me.rerere.awara.data.repo.LikeChanges
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.stores.hasAccount
import org.koin.compose.koinInject

/**
 * 列表里的一部作品显示多少喜欢。
 *
 * @property isLiked 自己喜欢过，没登录时一律不算
 */
data class ShownLikes(val count: Int, val isLiked: Boolean)

/** [media] 在列表里的喜欢状态。在详情页点了喜欢或取消，回到列表时已经变了。 */
@Composable
fun shownLikesOf(media: Media, changes: LikeChanges = koinInject()): ShownLikes {
    val hasAccount = LocalUserStore.current.collectAsState().hasAccount
    val changed by changes.entries.collectAsState()
    val isLiked = changed[media.id] ?: media.liked
    return ShownLikes(media.numLikesWhen(isLiked), isLiked && hasAccount)
}
