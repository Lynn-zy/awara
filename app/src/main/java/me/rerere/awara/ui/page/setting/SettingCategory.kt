package me.rerere.awara.ui.page.setting

/**
 * 设置页一级分组枚举，对应三个二级设置页面路由。
 *
 * @property routeSegment 二级路由片段（拼装为 `setting/<routeSegment>`）
 */
enum class SettingCategory(val routeSegment: String) {
    APPEARANCE("appearance"),
    PLAYER("player"),
    DOWNLOAD_STORAGE("download");

    /** 完整导航路由路径。 */
    val route: String
        get() = "setting/$routeSegment"

    companion object {
        /** 根据路由片段解析设置分组，未匹配时回退至外观与浏览分组。 */
        fun fromRouteSegment(segment: String?): SettingCategory =
            entries.firstOrNull { it.routeSegment == segment } ?: APPEARANCE
    }
}
