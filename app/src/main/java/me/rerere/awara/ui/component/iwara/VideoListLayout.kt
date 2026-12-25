package me.rerere.awara.ui.component.iwara

import androidx.compose.runtime.Composable
import me.rerere.awara.ui.page.setting.SettingKeys
import me.rerere.compose_setting.preference.rememberIntPreference

/**
 * 视频作品列表的排法，全站共用一个设置。图片列表固定用瀑布流，已下载列表固定用单列，都不受它影响。
 *
 * @property value 保存到本地的整数值
 */
enum class VideoListLayout(val value: Int) {
    /** 双列卡片，宽屏上列数更多 */
    Cards(0),

    /** 单列列表，封面在左、文字在右 */
    Rows(1);

    companion object {
        /** 读取保存的值；认不出的值按双列卡片处理。 */
        fun fromValue(value: Int): VideoListLayout =
            entries.firstOrNull { it.value == value } ?: Cards
    }
}

/** 当前的「作品列表布局」设置，改了以后所有正在显示的列表立即跟着变。 */
@Composable
fun rememberVideoListLayout(): VideoListLayout =
    VideoListLayout.fromValue(
        rememberIntPreference(SettingKeys.VIDEO_LIST_LAYOUT, VideoListLayout.Cards.value).value
    )
