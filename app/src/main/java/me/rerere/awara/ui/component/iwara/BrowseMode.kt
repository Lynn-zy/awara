package me.rerere.awara.ui.component.iwara

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 列表的浏览方式。
 *
 * @property value 保存到本地的整数值
 */
enum class BrowseMode(val value: Int) {
    /** 一次只显示一页，用页码条翻页 */
    Paged(0),

    /** 一直往下滑，自动接上下一页 */
    Waterfall(1);

    companion object {
        /** 读取保存的值；认不出的值按分页处理。 */
        fun fromValue(value: Int): BrowseMode = entries.firstOrNull { it.value == value } ?: Paged
    }
}

/**
 * 全站共用的浏览方式设置，在任何一页切换，其他页都跟着变。
 *
 * @param readValue 读取上次保存的值
 * @param writeValue 保存新的值
 */
class BrowseModeStore(readValue: () -> Int, private val writeValue: (Int) -> Unit) {
    private val mutableMode = MutableStateFlow(BrowseMode.fromValue(readValue()))
    val mode: StateFlow<BrowseMode> = mutableMode.asStateFlow()

    /** 保存并立即通知所有正在使用的列表。 */
    fun select(mode: BrowseMode) {
        writeValue(mode.value)
        mutableMode.value = mode
    }
}

/** 瀑布列表末尾的状态。 */
sealed interface FeedTail {
    /** 还有下一页，滑到接近末尾时自动加载 */
    data object Ready : FeedTail

    data object Loading : FeedTail

    data class Failed(val message: UiText) : FeedTail

    /** 连续几页都没有可显示的内容，不再自动加载，等用户点继续 */
    data object Paused : FeedTail

    data object End : FeedTail
}

/**
 * 列表支持瀑布浏览时需要的信息。
 *
 * @param mode 当前的浏览方式，来自 [BrowseModeStore.mode]
 * @param keyOf 每一条的唯一标识，用来去掉前后两页重复的内容
 * @param isVisible 这一条会不会显示；被本地黑名单过滤掉的返回 false
 */
class WaterfallOptions<in T>(
    val mode: StateFlow<BrowseMode>,
    val keyOf: (T) -> Any,
    val isVisible: (T) -> Boolean = { true },
)
