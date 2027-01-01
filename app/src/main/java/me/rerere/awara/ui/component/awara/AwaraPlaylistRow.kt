package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.style.Awara

/**
 * 播单列表行：左侧 140×102dp 封面（右下角带播单图标与视频数角标），右侧为最多两行播单名称与视频数说明。
 *
 * 与 [AwaraVideoRow] 共享同一套行高、封面尺寸、边距与双风格按压反馈，供播单列表页与作者主页播单标签复用。
 *
 * @param title 播单名称，最多两行省略
 * @param coverModel 播单封面数据；为空时显示统一暗底播单占位图标
 * @param videoCount 播单内视频总数，用于封面右下角标
 * @param subtitle 名称下方的视频数说明文案（如「共 42 个视频」）
 * @param onClick 点击整行进入播单详情
 * @param workMode 是否启用工作模式封面遮罩，默认读取 [LocalWorkMode]
 */
@Composable
fun AwaraPlaylistRow(
    title: String,
    coverModel: Any?,
    videoCount: Int,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    workMode: Boolean = LocalWorkMode.current,
) {
    val colors = Awara.colors
    val cardStyle = currentMediaCardStyle()

    Row(
        modifier = modifier.mediaRowPress(onClick),
        horizontalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.RowContentGap),
        verticalAlignment = Alignment.Top,
    ) {
        AwaraMediaCover(
            coverModel = coverModel,
            shape = RoundedCornerShape(Awara.shapes.medium),
            bottomOverlay =
                CoverBottomOverlay.CountBadge(
                    text = videoCount.toString(),
                    icon = Awara.icons.playlist,
                    // 数量已在右侧说明行完整读出，封面角标不重复发声
                    contentDescription = "",
                ),
            fallbackIcon = Awara.icons.playlist,
            workMode = workMode,
            modifier =
                Modifier.width(AwaraMediaCardDefaults.RowCoverWidth)
                    .height(AwaraMediaCardDefaults.RowCoverHeight),
        )

        Column(modifier = Modifier.weight(1f).padding(vertical = 1.dp)) {
            AwaraText(
                text = title.trim(),
                style = AwaraMediaCardDefaults.RowTitleStyle,
                color = colors.label,
                maxLines = 2,
            )
            Spacer(modifier = Modifier.height(cardStyle.rowMetaTopSpacing))
            AwaraText(
                text = subtitle,
                style = AwaraMediaCardDefaults.RowMetaStyle,
                color = colors.labelSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * 单条播单行骨架，与 [AwaraPlaylistRow] 共享封面尺寸、内边距与文字行高。
 *
 * @param secondTitleLineWidth 标题第二行骨架宽度比例（`0f..1f`）
 * @param pulseAlpha 可选共享呼吸透明度状态，传入时整组骨架步调一致
 */
@Composable
fun AwaraPlaylistRowSkeleton(
    modifier: Modifier = Modifier,
    secondTitleLineWidth: Float = 0.62f,
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    val cardStyle = currentMediaCardStyle()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clearAndSetSemantics {}
                .padding(
                    horizontal = AwaraMediaCardDefaults.RowHorizontalPadding,
                    vertical = cardStyle.rowVerticalPadding,
                ),
        horizontalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.RowContentGap),
        verticalAlignment = Alignment.Top,
    ) {
        AwaraSkeleton(
            modifier =
                Modifier.width(AwaraMediaCardDefaults.RowCoverWidth)
                    .height(AwaraMediaCardDefaults.RowCoverHeight),
            shape = RoundedCornerShape(Awara.shapes.medium),
            pulseAlpha = pulseAlpha,
        )

        Column(modifier = Modifier.weight(1f).padding(vertical = 1.dp)) {
            AwaraSkeletonTextLines(
                widthFractions = listOf(0.86f, secondTitleLineWidth),
                style = AwaraMediaCardDefaults.RowTitleStyle,
                pulseAlpha = pulseAlpha,
            )
            Spacer(modifier = Modifier.height(cardStyle.rowMetaTopSpacing))
            AwaraSkeletonTextLine(
                widthFraction = 0.36f,
                style = AwaraMediaCardDefaults.RowMetaStyle,
                pulseAlpha = pulseAlpha,
            )
        }
    }
}

/**
 * 播单列表整块骨架屏。
 *
 * @param columns 列数，与真实列表列数保持一致
 * @param itemCount 展示的骨架行数
 */
@Composable
fun AwaraPlaylistListSkeleton(
    modifier: Modifier = Modifier,
    columns: Int = 1,
    itemCount: Int = columns * 6,
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    Column(modifier = modifier.fillMaxWidth()) {
        (0 until itemCount).chunked(columns).forEachIndexed { row, cells ->
            Row(modifier = Modifier.fillMaxWidth()) {
                cells.forEachIndexed { column, _ ->
                    AwaraPlaylistRowSkeleton(
                        secondTitleLineWidth = if ((row + column) % 2 == 1) 0.48f else 0.68f,
                        pulseAlpha = pulseAlpha,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - cells.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}
