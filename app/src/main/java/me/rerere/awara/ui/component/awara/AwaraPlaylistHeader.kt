package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.component.common.WorkModeCoverBox
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val MOSAIC_SIZE = 180.dp
private val MOSAIC_CELL_GAP = 2.dp
private val HEADER_TOP_PADDING = 14.dp
private val HEADER_BOTTOM_PADDING = 18.dp
private val MOSAIC_BOTTOM_GAP = 16.dp
private val TITLE_SUBTITLE_GAP = 4.dp
private val MATERIAL_MOSAIC_ELEVATION = 3.dp
private val APPLE_MOSAIC_ELEVATION = 8.dp

/**
 * 播单详情页顶部头部：居中的 180×180dp 封面拼图、播单名称与「作者　共 N 个视频」。
 *
 * 封面数量按 0 / 1 / 2 / 3 / 4 张自适应排布，内置工作模式遮罩；
 * 标题定位回调 [onTitleTopMeasured] 用于通知外层计算顶栏播单名称的淡入时机。
 *
 * @param title 播单名称，最多两行居中省略
 * @param subtitle 作者与视频总数的并排文案（调用方以 [joinFacts] 连接）
 * @param coverModels 拼图封面列表（最多取前 4 张）
 * @param onTitleTopMeasured 播单名称相对头部顶部的纵坐标（像素）
 * @param titleAlpha 播单名称不透明度，交接给顶栏时随滚动淡出并在低于 0.5 时交出读屏语义
 * @param workMode 是否启用工作模式封面遮罩，默认读取 [LocalWorkMode]
 */
@Composable
fun AwaraPlaylistHeader(
    title: String,
    subtitle: String,
    coverModels: List<Any?>,
    modifier: Modifier = Modifier,
    onTitleTopMeasured: (Float) -> Unit = {},
    titleAlpha: () -> Float = { 1f },
    workMode: Boolean = LocalWorkMode.current,
) {
    val colors = Awara.colors
    val currentTitleAlpha by rememberUpdatedState(titleAlpha)
    val exposesTitleSemantics by remember { derivedStateOf { currentTitleAlpha() >= 0.5f } }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = Awara.spacing.pageEdge,
                    top = HEADER_TOP_PADDING,
                    end = Awara.spacing.pageEdge,
                    bottom = HEADER_BOTTOM_PADDING,
                ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlaylistMosaic(coverModels = coverModels, workMode = workMode)
        Spacer(modifier = Modifier.height(MOSAIC_BOTTOM_GAP))
        AwaraText(
            text = title.trim(),
            style = Awara.typography.title2.copy(textAlign = TextAlign.Center),
            color = colors.label,
            maxLines = 2,
            modifier =
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        onTitleTopMeasured(coordinates.positionInParent().y)
                    }
                    .graphicsLayer { alpha = currentTitleAlpha().coerceIn(0f, 1f) }
                    .then(
                        if (exposesTitleSemantics) Modifier.semantics { heading() }
                        else Modifier.clearAndSetSemantics {}
                    ),
        )
        if (subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(TITLE_SUBTITLE_GAP))
            AwaraText(
                text = subtitle,
                style =
                    Awara.typography.subhead.copy(
                        textAlign = TextAlign.Center,
                        fontFeatureSettings = TABULAR_NUMS_FEATURE,
                    ),
                color = colors.labelSecondary,
                maxLines = 1,
            )
        }
    }
}

/** 播单详情顶部头部骨架，与 [AwaraPlaylistHeader] 共享同尺寸拼图与文字行高。 */
@Composable
fun AwaraPlaylistHeaderSkeleton(modifier: Modifier = Modifier) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    val mosaicShape = playlistMosaicShape()
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clearAndSetSemantics {}
                .padding(
                    start = Awara.spacing.pageEdge,
                    top = HEADER_TOP_PADDING,
                    end = Awara.spacing.pageEdge,
                    bottom = HEADER_BOTTOM_PADDING,
                ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AwaraSkeleton(
            modifier = Modifier.size(MOSAIC_SIZE),
            shape = mosaicShape,
            pulseAlpha = pulseAlpha,
        )
        Spacer(modifier = Modifier.height(MOSAIC_BOTTOM_GAP))
        Box(modifier = Modifier.fillMaxWidth(0.56f)) {
            AwaraSkeletonTextLine(
                widthFraction = 1f,
                style = Awara.typography.title2,
                pulseAlpha = pulseAlpha,
            )
        }
        Spacer(modifier = Modifier.height(TITLE_SUBTITLE_GAP))
        Box(modifier = Modifier.fillMaxWidth(0.42f)) {
            AwaraSkeletonTextLine(
                widthFraction = 1f,
                style = Awara.typography.subhead,
                pulseAlpha = pulseAlpha,
            )
        }
    }
}

@Composable
private fun playlistMosaicShape(): RoundedCornerShape =
    when (Awara.style) {
        AwaraStyle.Material3 -> RoundedCornerShape(Awara.shapes.extraLarge)
        AwaraStyle.Apple -> RoundedCornerShape(Awara.shapes.bubble)
    }

@Composable
private fun PlaylistMosaic(coverModels: List<Any?>, workMode: Boolean) {
    val shape = playlistMosaicShape()
    val covers = coverModels.filterNotNull().take(4)
    val shadowModifier =
        when (Awara.style) {
            AwaraStyle.Material3 -> Modifier.shadow(MATERIAL_MOSAIC_ELEVATION, shape, clip = false)
            AwaraStyle.Apple -> Modifier.shadow(APPLE_MOSAIC_ELEVATION, shape, clip = false)
        }

    Box(
        modifier =
            Modifier.size(MOSAIC_SIZE)
                .then(shadowModifier)
                .clip(shape)
                .background(Awara.colors.background)
    ) {
        if (covers.isEmpty()) {
            MosaicEmptyPlaceholder()
            return@Box
        }
        WorkModeCoverBox(modifier = Modifier.fillMaxSize(), enabled = workMode) {
            when (covers.size) {
                1 -> MosaicTile(model = covers[0], modifier = Modifier.fillMaxSize())
                2 ->
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(MOSAIC_CELL_GAP),
                    ) {
                        MosaicTile(model = covers[0], modifier = Modifier.weight(1f).fillMaxHeight())
                        MosaicTile(model = covers[1], modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                3 ->
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(MOSAIC_CELL_GAP),
                    ) {
                        MosaicTile(model = covers[0], modifier = Modifier.weight(1f).fillMaxHeight())
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(MOSAIC_CELL_GAP),
                        ) {
                            MosaicTile(
                                model = covers[1],
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                            MosaicTile(
                                model = covers[2],
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }
                else ->
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(MOSAIC_CELL_GAP),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(MOSAIC_CELL_GAP),
                        ) {
                            MosaicTile(
                                model = covers[0],
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            MosaicTile(
                                model = covers[1],
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(MOSAIC_CELL_GAP),
                        ) {
                            MosaicTile(
                                model = covers[2],
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                            MosaicTile(
                                model = covers[3],
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
            }
        }
    }
}

@Composable
private fun MosaicTile(model: Any?, modifier: Modifier) {
    AwaraAsyncImage(
        model = model,
        loadingShape = RoundedCornerShape(0.dp),
        fallback = { MosaicTileFallback() },
        modifier = modifier.clipToBounds().background(MediaCanvasBackground),
    )
}

@Composable
private fun MosaicTileFallback() {
    Box(
        modifier = Modifier.fillMaxSize().background(MediaCanvasBackground),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Awara.icons.video,
            contentDescription = null,
            tint = MediaFallbackIconTint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun MosaicEmptyPlaceholder() {
    Box(
        modifier = Modifier.fillMaxSize().background(MediaCanvasBackground),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Awara.icons.playlist,
            contentDescription = null,
            tint = MediaFallbackIconTint,
            modifier = Modifier.size(48.dp),
        )
    }
}
