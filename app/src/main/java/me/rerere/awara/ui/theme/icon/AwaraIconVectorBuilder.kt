package me.rerere.awara.ui.theme.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private val IconDefaultFill = SolidColor(Color.Black)

/**
 * 将上游官方 SVG 路径数据构建为标准 24dp Compose [ImageVector]。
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
 * @return 构建完成的 [ImageVector]
 */
internal fun buildAwaraIconVector(
    name: String,
    viewportWidth: Float,
    viewportHeight: Float,
    vararg paths: String,
    translationY: Float = 0f,
    autoMirror: Boolean = false,
): ImageVector {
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
            pathFillType = PathFillType.NonZero,
            fill = IconDefaultFill,
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
        )
    }
    if (translationY != 0f) {
        builder.clearGroup()
    }
    return builder.build()
}

/**
 * 懒加载构建并缓存单个 [ImageVector]，避免应用启动时一次性解析全部矢量路径。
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
        buildAwaraIconVector(
            name = name,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            paths = paths,
            translationY = translationY,
            autoMirror = autoMirror,
        )
    }
