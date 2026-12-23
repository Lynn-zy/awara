package me.rerere.awara.ui.theme.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private val IconDefaultFill = SolidColor(Color.Black)

/**
 * 懒加载构建并缓存标准 24dp Compose [ImageVector]，避免应用启动时一次性解析全部矢量路径。
 *
 * 路径字符串通过 Compose 官方 [addPathNodes] 解析，保留原始视口精度并在必要时平移坐标原点
 * （例如 Material Symbols 默认的 `viewBox="0 -960 960 960"`）。
 *
 * @param name 矢量图标唯一标识名
 * @param viewportWidth 原始 SVG 视口宽度
 * @param viewportHeight 原始 SVG 视口高度
 * @param paths 原始 SVG `<path d="..."/>` 路径数据集合
 * @param translationY 视口纵向原点修正偏移（非零时通过外层矢量组平移）
 * @param autoMirror 在 RTL 布局下是否自动水平镜像
 * @return 线程安全的懒加载 [ImageVector] 委托
 */
internal fun lazyAwaraIcon(
    name: String,
    viewportWidth: Float,
    viewportHeight: Float,
    vararg paths: String,
    translationY: Float = 0f,
    autoMirror: Boolean = false,
): Lazy<ImageVector> =
    lazy(LazyThreadSafetyMode.PUBLICATION) {
        val builder =
            ImageVector.Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                autoMirror = autoMirror,
            )
        if (translationY != 0f) {
            builder.addGroup(translationY = translationY)
        }
        for (pathData in paths) {
            builder.addPath(
                pathData = addPathNodes(pathData),
                fill = IconDefaultFill,
            )
        }
        if (translationY != 0f) {
            builder.clearGroup()
        }
        builder.build()
    }
