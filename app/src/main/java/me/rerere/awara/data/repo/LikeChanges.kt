package me.rerere.awara.data.repo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 这次打开应用后点成的喜欢和取消。
 *
 * 列表里的作品是点之前拿到的，靠它跟着变。搜索接口把作品一律标成没喜欢过，也靠它认出刚点过的。
 * 只记在内存里，是当前账号的。退出登录或登录过期后由 `UserStoreProvider` 清掉。
 */
class LikeChanges {
    private val mutableEntries = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    /** 作品 id 对应最后点成的样子，true 是喜欢 */
    val entries: StateFlow<Map<String, Boolean>> = mutableEntries.asStateFlow()

    /** [workId] 已经改成 [liked] 了，正在显示的列表马上跟着变。 */
    fun record(workId: String, liked: Boolean) = mutableEntries.update { it + (workId to liked) }

    /** 全部忘掉，列表回到服务器给的样子。 */
    fun clear() {
        mutableEntries.value = emptyMap()
    }
}
