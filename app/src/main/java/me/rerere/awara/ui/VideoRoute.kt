package me.rerere.awara.ui

import androidx.navigation.NavType
import androidx.navigation.navArgument
import me.rerere.awara.data.entity.Video

/** 视频详情页的路由。宽高可以不带，那时要等视频信息到了才知道是横是竖 */
internal const val VIDEO_ROUTE = "video/{id}?width={width}&height={height}"

internal val videoRouteArguments =
    listOf(
        navArgument("id") { type = NavType.StringType },
        navArgument("width") {
            type = NavType.IntType
            defaultValue = 0
        },
        navArgument("height") {
            type = NavType.IntType
            defaultValue = 0
        },
    )

/**
 * 打开视频详情页的路由。带上宽高，详情页第一帧就能把播放器排成对的高度。
 *
 * @param id 视频 ID，有特殊字符时先编码
 * @param width 视频文件的宽，不知道就不传
 * @param height 视频文件的高，不知道就不传
 */
fun videoRoute(id: String, width: Int? = null, height: Int? = null): String =
    if (width != null && height != null && width > 0 && height > 0) {
        "video/$id?width=$width&height=$height"
    } else {
        "video/$id"
    }

/** 打开这个视频的详情页的路由。 */
fun Video.detailRoute(): String = videoRoute(id, file?.width, file?.height)
