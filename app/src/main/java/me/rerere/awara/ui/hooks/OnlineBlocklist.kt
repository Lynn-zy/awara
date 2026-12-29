package me.rerere.awara.ui.hooks

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.common.UiState
import org.koin.compose.koinInject

/** 一个人的作品或评论在在线列表里怎么显示。 */
enum class BlockedDisplay {
    /** 不在黑名单里，照常显示 */
    Shown,

    /** 在黑名单里，换成占位，点开还能看 */
    Folded,

    /** 在黑名单里，完全不显示 */
    Hidden,
}

/** 按 id 查一个人的内容怎么显示。拉黑、解除或切换「完全隐藏」后跟着变。 */
@Composable
fun rememberBlockedDisplay(
    blocklist: UserBlocklist = koinInject()
): (userId: String?) -> BlockedDisplay {
    val entries by blocklist.entries.collectAsState()
    val hidesContent by blocklist.hidesContent.collectAsState()
    return remember(entries, hidesContent) {
        val blockedIds = entries.mapTo(mutableSetOf()) { it.user.id }
        val blocked = if (hidesContent) BlockedDisplay.Hidden else BlockedDisplay.Folded
        { userId -> if (userId in blockedIds) blocked else BlockedDisplay.Shown }
    }
}

/**
 * 在线作品列表里要排出来的作品，去掉完全隐藏的，不修改原始响应和分页总数。只供主页之外的列表使用。
 *
 * 选了不完全隐藏时黑名单作者的作品也在里面，画的时候用 [rememberBlockedDisplay] 换成占位卡片。
 *
 * @param items 当前页原始作品或收藏包装对象
 * @param blocklist 本机名单；测试可直接注入，生产使用应用单例
 * @param authorId 提取作品作者，而不是收藏者或播单创建者
 */
@Composable
fun <Item> rememberListedWorks(
    items: List<Item>,
    blocklist: UserBlocklist = koinInject(),
    authorId: (Item) -> String?,
): List<Item> {
    val displayOf = rememberBlockedDisplay(blocklist)
    return remember(items, displayOf, authorId) {
        items.filter { displayOf(authorId(it)) != BlockedDisplay.Hidden }
    }
}

/** 这个人现在在不在本地黑名单里，拉黑和解除后跟着变。 */
@Composable
fun rememberIsBlocked(userId: String?, blocklist: UserBlocklist = koinInject()): Boolean {
    val entries by blocklist.entries.collectAsState()
    return remember(userId, entries) { blocklist.isBlocked(userId) }
}

/** 派生空态不改动服务端分页，整页隐藏时用户仍可正常翻到下一页。 */
fun onlineWorksState(state: UiState, hasVisibleWorks: Boolean): UiState =
    if (state == UiState.Success && !hasVisibleWorks) UiState.Empty else state

/** 在线过滤空态只陈述当前页，不误报服务器已没有作品。 */
@Composable
fun OnlineWorksEmptyStatus() {
    Text(stringResource(R.string.blocklist_filtered_empty))
}
