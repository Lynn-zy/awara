package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private const val SKELETON_PULSE_HALF_PERIOD_MS = 800
private const val SKELETON_MIN_ALPHA = 0.52f
private const val SKELETON_LINE_BAR_RATIO = 0.78f
private val STATUS_ICON_SIZE = 48.dp

// 对齐原型图片瀑布流骨架左右两列交错比例
private val DefaultMasonrySkeletonColumns =
    listOf(
        listOf(0.75f, 1.3f, 0.8f),
        listOf(1.25f, 0.72f, 1.0f),
    )

/** 为同一组骨架屏提供共享呼吸透明度状态；开启减少动态效果时返回 `null` 保持静止。 */
@Composable
internal fun rememberSkeletonPulseAlphaState(): State<Float>? {
    if (Awara.motion.reduced) return null
    val transition = rememberInfiniteTransition(label = "awara_skeleton_pulse")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = SKELETON_MIN_ALPHA,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = SKELETON_PULSE_HALF_PERIOD_MS),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "awara_skeleton_alpha",
    )
}

/**
 * 通用骨架占位块，不可点击并对读屏静默。
 *
 * @param shape 占位块圆角形状，默认取 [Awara.shapes.extraSmall]
 * @param pulseAlpha 可选共享呼吸透明度状态，传入时同一组骨架屏步调一致
 */
@Composable
fun AwaraSkeleton(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Awara.shapes.extraSmall),
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    val fillColor =
        when (Awara.style) {
            AwaraStyle.Material3 -> Awara.colors.fillSecondary
            AwaraStyle.Apple -> Awara.colors.fillTertiary
        }
    Box(
        modifier =
            modifier
                .clearAndSetSemantics {}
                .graphicsLayer { alpha = pulseAlpha?.value ?: 1f }
                .clip(shape)
                .background(fillColor)
    )
}

/**
 * 与指定 [style] 真实文本渲染高度逐像素一致的单行文字骨架条，保证骨架替换为真实文字后纵向不跳动。
 *
 * @param widthFraction 骨架条占父容器宽度的比例（`0f..1f`）
 * @param style 对应真实文字使用的 [TextStyle]
 * @param pulseAlpha 可选共享呼吸透明度状态
 */
@Composable
fun AwaraSkeletonTextLine(
    widthFraction: Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    AwaraSkeletonTextLines(
        widthFractions = listOf(widthFraction),
        style = style,
        modifier = modifier,
        pulseAlpha = pulseAlpha,
    )
}

/**
 * 与指定 [style] 真实多行文本排版高度逐像素一致的多行骨架条，供视频简介与列表卡片骨架复用。
 *
 * @param widthFractions 每一行骨架条占父容器宽度的比例列表（`0f..1f`）
 * @param style 对应真实文本使用的 [TextStyle]
 * @param pulseAlpha 可选共享呼吸透明度状态
 */
@Composable
internal fun AwaraSkeletonTextLines(
    widthFractions: List<Float>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    if (widthFractions.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val lineCount = widthFractions.size
    val sampleText = remember(lineCount) { List(lineCount) { "国" }.joinToString("\n") }
    val measured =
        remember(textMeasurer, density, style, sampleText) {
            textMeasurer.measure(text = sampleText, style = style, maxLines = lineCount)
        }
    val totalHeightDp = with(density) { measured.size.height.toDp() }
    val fallbackFontSize = Awara.typography.subhead.fontSize
    val barHeightDp =
        with(density) {
            (style.fontSize.takeIf { it.isSp } ?: fallbackFontSize).toDp() * SKELETON_LINE_BAR_RATIO
        }

    Column(
        modifier = modifier.fillMaxWidth().height(totalHeightDp).clearAndSetSemantics {},
    ) {
        widthFractions.forEachIndexed { index, widthFraction ->
            val slotHeightPx =
                (measured.getLineBottom(index) - measured.getLineTop(index)).coerceAtLeast(1f)
            val slotHeightDp = with(density) { slotHeightPx.toDp() }
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .then(
                            if (index == widthFractions.lastIndex) Modifier.weight(1f)
                            else Modifier.height(slotHeightDp)
                        ),
                contentAlignment = Alignment.CenterStart,
            ) {
                AwaraSkeleton(
                    modifier =
                        Modifier.fillMaxWidth(widthFraction.coerceIn(0.05f, 1f))
                            .height(barHeightDp),
                    shape = RoundedCornerShape(Awara.shapes.extraSmall),
                    pulseAlpha = pulseAlpha,
                )
            }
        }
    }
}

/**
 * 双列视频卡片骨架，与 [AwaraVideoCard] 共享同一套封面比例、间距与行高常量。
 *
 * @param secondTitleLineWidth 标题第二行骨架宽度比例（`0f..1f`）
 * @param pulseAlpha 可选共享呼吸透明度状态
 */
@Composable
fun AwaraVideoCardSkeleton(
    modifier: Modifier = Modifier,
    secondTitleLineWidth: Float = 0.66f,
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    MediaGridCardSkeletonFrame(
        coverAspectRatio = AwaraMediaCardDefaults.GridCoverAspectRatio,
        titleLines = listOf(0.92f, secondTitleLineWidth),
        pulseAlpha = pulseAlpha,
        modifier = modifier,
    )
}

/**
 * 双列图片卡片骨架，与 [AwaraImageCard] 共享同一套圆角、间距与行高常量。
 *
 * @param coverAspectRatio 封面占位宽高比
 * @param titleLineCount 标题占位行数（默认 1 行，对齐图片瀑布流原型；两行标题场景可传 2）
 * @param pulseAlpha 可选共享呼吸透明度状态
 */
@Composable
fun AwaraImageCardSkeleton(
    modifier: Modifier = Modifier,
    coverAspectRatio: Float = AwaraMediaCardDefaults.GridCoverAspectRatio,
    titleLineCount: Int = 1,
    pulseAlpha: State<Float>? = rememberSkeletonPulseAlphaState(),
) {
    val titleLines = if (titleLineCount >= 2) listOf(0.88f, 0.56f) else listOf(0.82f)
    MediaGridCardSkeletonFrame(
        coverAspectRatio = coverAspectRatio,
        titleLines = titleLines,
        pulseAlpha = pulseAlpha,
        modifier = modifier,
    )
}

/**
 * 单列作品行骨架，与 [AwaraVideoRow] 共享 140×102dp 封面尺寸、内边距与各行高度。
 *
 * @param secondTitleLineWidth 标题第二行骨架宽度比例
 * @param pulseAlpha 可选共享呼吸透明度状态
 */
@Composable
fun AwaraVideoRowSkeleton(
    modifier: Modifier = Modifier,
    secondTitleLineWidth: Float = 0.68f,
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
                widthFractions = listOf(0.92f, secondTitleLineWidth),
                style = AwaraMediaCardDefaults.RowTitleStyle,
                pulseAlpha = pulseAlpha,
            )

            Spacer(modifier = Modifier.height(cardStyle.rowAuthorTopSpacing))
            SkeletonAuthorLine(
                textStyle = AwaraMediaCardDefaults.RowAuthorStyle,
                nameWidthFraction = 0.42f,
                pulseAlpha = pulseAlpha,
            )

            Spacer(modifier = Modifier.height(cardStyle.rowMetaTopSpacing))
            AwaraSkeletonTextLine(
                widthFraction = 0.38f,
                style = AwaraMediaCardDefaults.RowMetaStyle,
                pulseAlpha = pulseAlpha,
            )
        }
    }
}

/**
 * 双列视频列表整块骨架屏，直接复用 [AwaraMediaCardDefaults] 网格边距与行列间距。
 *
 * @param columns 列数，和加载完成后的列表一致，宽屏上会多于 2
 * @param itemCount 展示的骨架卡片数量，默认 3 行
 */
@Composable
fun AwaraVideoGridSkeleton(
    modifier: Modifier = Modifier,
    columns: Int = 2,
    itemCount: Int = columns * 3,
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = AwaraMediaCardDefaults.GridHorizontalPadding,
                    end = AwaraMediaCardDefaults.GridHorizontalPadding,
                    top = AwaraMediaCardDefaults.GridTopPadding,
                ),
        verticalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.GridRowSpacing),
    ) {
        (0 until itemCount).chunked(columns).forEachIndexed { row, cells ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.spacedBy(AwaraMediaCardDefaults.GridColumnSpacing),
            ) {
                cells.forEachIndexed { column, _ ->
                    AwaraVideoCardSkeleton(
                        secondTitleLineWidth = if ((row + column) % 2 == 0) 0.66f else 0.48f,
                        pulseAlpha = pulseAlpha,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - cells.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * 单列作品列表整块骨架屏。
 *
 * @param columns 列数，和加载完成后的列表一致，宽屏上会多于 1
 * @param itemCount 骨架作品数，默认 6 行
 */
@Composable
fun AwaraVideoListSkeleton(
    modifier: Modifier = Modifier,
    columns: Int = 1,
    itemCount: Int = columns * 6,
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    Column(modifier = modifier.fillMaxWidth()) {
        (0 until itemCount).chunked(columns).forEachIndexed { row, cells ->
            Row(modifier = Modifier.fillMaxWidth()) {
                cells.forEachIndexed { column, _ ->
                    AwaraVideoRowSkeleton(
                        secondTitleLineWidth = if ((row + column) % 2 == 1) 0.52f else 0.72f,
                        pulseAlpha = pulseAlpha,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - cells.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * 双列图片瀑布流骨架屏，采用高低错落比例模拟真实图集加载态。
 *
 * @param columns 列数，和加载完成后的列表一致，宽屏上会多于 2
 * @param columnAspectRatios 各列卡片的宽高比，默认按原型交错比例每列展示 3 张
 */
@Composable
fun AwaraImageMasonrySkeleton(
    modifier: Modifier = Modifier,
    columns: Int = 2,
    columnAspectRatios: List<List<Float>> =
        List(columns) { DefaultMasonrySkeletonColumns[it % DefaultMasonrySkeletonColumns.size] },
) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = AwaraMediaCardDefaults.GridHorizontalPadding,
                    end = AwaraMediaCardDefaults.GridHorizontalPadding,
                    top = AwaraMediaCardDefaults.GridTopPadding,
                ),
        horizontalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.GridColumnSpacing),
        verticalAlignment = Alignment.Top,
    ) {
        columnAspectRatios.forEach { columnRatios ->
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement =
                    Arrangement.spacedBy(AwaraMediaCardDefaults.MasonryVerticalSpacing),
            ) {
                columnRatios.forEach { ratio ->
                    AwaraImageCardSkeleton(
                        coverAspectRatio = ratio,
                        pulseAlpha = pulseAlpha,
                    )
                }
            }
        }
    }
}

/**
 * 列表通用空状态：48dp 图标、说明文案与可选操作按钮。
 *
 * 默认支持垂直滚动，接入 [AwaraPullToRefresh] 时可直接下拉刷新；嵌入到已有滚动容器时传 `scrollable = false`。
 *
 * @param message 主说明文案
 * @param icon 状态图标，默认使用影片图标
 * @param description 可选补充说明
 * @param actionLabel 可选操作按钮文案（需同时传入 [onAction] 才会显示）
 * @param onAction 可选操作按钮回调
 * @param scrollable 是否允许自身垂直滚动以支持下拉刷新
 */
@Composable
fun AwaraEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Awara.icons.movie,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    scrollable: Boolean = true,
) {
    val colors = Awara.colors
    StatusContainer(modifier = modifier, scrollable = scrollable) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.labelTertiary,
            modifier = Modifier.size(STATUS_ICON_SIZE),
        )
        Spacer(modifier = Modifier.height(10.dp))
        AwaraText(
            text = message,
            style = Awara.typography.callout.copy(textAlign = TextAlign.Center),
            color = colors.labelSecondary,
        )
        if (!description.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            AwaraText(
                text = description,
                style = Awara.typography.subhead.copy(textAlign = TextAlign.Center),
                color = colors.labelSecondary,
            )
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            // 中号按钮自带上下各 6dp 触控补白，叠加 4dp 间距后视觉间距对齐原型 10dp
            Spacer(modifier = Modifier.height(4.dp))
            AwaraButton(
                text = actionLabel,
                onClick = onAction,
                variant = AwaraButtonVariant.Secondary,
            )
        }
    }
}

/**
 * 列表通用加载失败状态：断网图标、标题、失败原因与「重试」按钮。
 *
 * 默认支持垂直滚动，确保在 [AwaraPullToRefresh] 中既可点「重试」也可下拉重试。
 *
 * @param reason 具体失败原因说明
 * @param onRetry 点击「重试」按钮回调
 * @param title 标题，默认取「加载失败」
 * @param retryLabel 重试按钮文案，默认取「重试」
 * @param icon 状态图标，默认使用断网图标
 * @param scrollable 是否允许自身垂直滚动以支持下拉刷新
 */
@Composable
fun AwaraErrorState(
    reason: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.load_failed),
    retryLabel: String = stringResource(R.string.retry),
    icon: ImageVector = Awara.icons.wifiOff,
    scrollable: Boolean = true,
) {
    val colors = Awara.colors
    StatusContainer(modifier = modifier, scrollable = scrollable) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.labelTertiary,
            modifier = Modifier.size(STATUS_ICON_SIZE),
        )
        Spacer(modifier = Modifier.height(10.dp))
        AwaraText(
            text = title,
            style = Awara.typography.headline.copy(textAlign = TextAlign.Center),
            color = colors.label,
        )
        if (reason.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            AwaraText(
                text = reason,
                style = Awara.typography.subhead.copy(textAlign = TextAlign.Center),
                color = colors.labelSecondary,
            )
        }
        // 中号按钮自带顶部 6dp 透明触控补白，叠加 12dp 后视觉间距对齐原型 18dp
        Spacer(modifier = Modifier.height(12.dp))
        AwaraButton(
            text = retryLabel,
            onClick = onRetry,
            variant = AwaraButtonVariant.Secondary,
            icon = Awara.icons.refresh,
        )
    }
}

@Composable
private fun MediaGridCardSkeletonFrame(
    coverAspectRatio: Float,
    titleLines: List<Float>,
    pulseAlpha: State<Float>?,
    modifier: Modifier,
) {
    val cardStyle = currentMediaCardStyle()
    Column(modifier = modifier.fillMaxWidth().clearAndSetSemantics {}) {
        AwaraSkeleton(
            modifier = Modifier.fillMaxWidth().aspectRatio(coverAspectRatio),
            shape = RoundedCornerShape(Awara.shapes.large),
            pulseAlpha = pulseAlpha,
        )
        Spacer(modifier = Modifier.height(cardStyle.gridTitleTopSpacing))
        AwaraSkeletonTextLines(
            widthFractions = titleLines,
            style = AwaraMediaCardDefaults.GridTitleStyle,
            pulseAlpha = pulseAlpha,
            modifier = Modifier.padding(horizontal = cardStyle.gridTitleHorizontalPadding),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(cardStyle.gridAuthorPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CARD_AUTHOR_GAP),
        ) {
            AwaraSkeleton(
                modifier = Modifier.size(CARD_AUTHOR_AVATAR_SIZE),
                shape = CircleShape,
                pulseAlpha = pulseAlpha,
            )
            Column(Modifier.weight(1f)) {
                AwaraSkeletonTextLine(
                    widthFraction = 0.62f,
                    style = AwaraMediaCardDefaults.GridAuthorStyle,
                    pulseAlpha = pulseAlpha,
                )
                AwaraSkeletonTextLine(
                    widthFraction = 0.4f,
                    style = AwaraMediaCardDefaults.GridTimeStyle,
                    pulseAlpha = pulseAlpha,
                )
            }
        }
    }
}

@Composable
private fun SkeletonAuthorLine(
    textStyle: TextStyle,
    nameWidthFraction: Float,
    pulseAlpha: State<Float>?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ROW_AUTHOR_GAP),
    ) {
        AwaraSkeleton(
            modifier = Modifier.size(ROW_AUTHOR_AVATAR_SIZE),
            shape = CircleShape,
            pulseAlpha = pulseAlpha,
        )
        AwaraSkeletonTextLine(
            widthFraction = nameWidthFraction,
            style = textStyle,
            pulseAlpha = pulseAlpha,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatusContainer(
    modifier: Modifier,
    scrollable: Boolean,
    content: @Composable () -> Unit,
) {
    val containerModifier =
        if (scrollable) {
            modifier.fillMaxSize().verticalScroll(rememberScrollState())
        } else {
            modifier.fillMaxWidth()
        }
    Box(modifier = containerModifier, contentAlignment = Alignment.Center) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = if (scrollable) 64.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
    }
}
