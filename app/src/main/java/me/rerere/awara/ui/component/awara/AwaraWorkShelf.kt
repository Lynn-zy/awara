package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val WORK_SHELF_CARD_WIDTH = 150.dp
private val WORK_SHELF_COVER_HEIGHT = 84.dp
private val WORK_SHELF_ITEM_GAP = 12.dp
private val WORK_SHELF_HEADER_MIN_HEIGHT = 48.dp
private const val SHELF_SKELETON_COUNT = 3

/**
 * 横排作品货架中的单个作品数据。
 *
 * @property id 作品唯一标识
 * @property title 作品标题（最多两行省略）
 * @property coverModel 封面数据（URL、本地文件、Drawable 等）
 * @property duration 可选时长文案，显示在封面右下角
 * @property isPrivate 是否为私享作品
 */
data class AwaraWorkShelfItem(
    val id: String,
    val title: String,
    val coverModel: Any?,
    val duration: String? = null,
    val isPrivate: Boolean = false,
)

/**
 * 横排作品货架头部（视频简介「作者的其他视频」与已下载「作者专辑」共用）。
 *
 * 整行最小高度 48dp；传入 [onActionClick] 时整行可点，并在行尾展示强调色 [actionLabel]。
 *
 * @param title 分节或作者标题（超长时自动省略，不挤压右侧操作文案）
 * @param actionLabel 行尾操作文案（默认「查看全部」；传 `null` 不显示）
 * @param onActionClick 点击整行或右侧操作的回调
 * @param leading 可选左侧槽位（如已下载作者专辑的头像）
 * @param subtitle 可选标题下方说明（如已下载作者专辑的作品数与体积）
 */
@Composable
fun AwaraWorkShelfHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = stringResource(R.string.video_shelf_view_all),
    onActionClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val clickableModifier =
        if (onActionClick != null) {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = if (isMaterial) ripple(bounded = true, color = colors.label) else null,
                role = Role.Button,
                onClick = onActionClick,
            )
        } else {
            Modifier
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .applePressOverlay(active = !isMaterial && onActionClick != null && pressed)
                .then(clickableModifier)
                .defaultMinSize(minHeight = WORK_SHELF_HEADER_MIN_HEIGHT)
                .padding(horizontal = Awara.spacing.pageEdge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AwaraText(
                text = title,
                style = Awara.typography.headline,
                color = colors.label,
                maxLines = 1,
            )
            if (!subtitle.isNullOrBlank()) {
                AwaraText(
                    text = subtitle,
                    style = Awara.typography.footnote,
                    color = colors.labelSecondary,
                    maxLines = 1,
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            AwaraText(
                text = actionLabel,
                style = Awara.typography.subhead.copy(fontWeight = FontWeight.Bold),
                color = colors.accent,
                maxLines = 1,
            )
        }
    }
}

private const val TWO_LINE_HEIGHT_SAMPLE = "国Ag\n国Ag"

@Composable
private fun shelfTitleTextStyle() = Awara.typography.footnote.copy(fontWeight = FontWeight.Medium)

/**
 * 使用含中文字形与拉丁升降部的固定两行样本测量货架标题高度，
 * 确保任意界面语言下混排单行/两行、中/日/英标题时货架高度严格恒定。
 */
@Composable
private fun rememberShelfTwoLineTitleHeight(): Dp {
    val style = shelfTitleTextStyle()
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(style, textMeasurer, density) {
        val heightPx =
            textMeasurer.measure(TWO_LINE_HEIGHT_SAMPLE, style = style, maxLines = 2).size.height
        with(density) { heightPx.toDp() }
    }
}

/** 货架里的一部作品：150×84dp 封面（带右下时长角标与工作模式遮罩）和固定两行高的标题。 */
@Composable
private fun ShelfWorkCard(
    item: AwaraWorkShelfItem,
    onClick: () -> Unit,
    titleMinHeight: Dp,
    workMode: Boolean,
) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val coverShape = RoundedCornerShape(Awara.shapes.medium)
    val cardClipShape =
        RoundedCornerShape(
            topStart = Awara.shapes.medium,
            topEnd = Awara.shapes.medium,
            bottomStart = Awara.shapes.small,
            bottomEnd = Awara.shapes.small,
        )
    val durationOverlay =
        item.duration?.takeIf { it.isNotBlank() }?.let { CoverBottomOverlay.DurationBadge(it) }
            ?: CoverBottomOverlay.None

    Column(
        modifier =
            Modifier.width(WORK_SHELF_CARD_WIDTH)
                .awaraPressScale(pressed, Awara.press.cardScale)
                .clip(cardClipShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .then(
                    if (isMaterial) {
                        Modifier.indication(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true),
                        )
                    } else {
                        Modifier
                    }
                )
    ) {
        AwaraMediaCover(
            coverModel = item.coverModel,
            shape = coverShape,
            isPrivate = item.isPrivate,
            bottomOverlay = durationOverlay,
            workMode = workMode,
            modifier = Modifier.width(WORK_SHELF_CARD_WIDTH).height(WORK_SHELF_COVER_HEIGHT),
        )
        Spacer(modifier = Modifier.height(6.dp))
        AwaraText(
            text = item.title.trim(),
            style = shelfTitleTextStyle(),
            color = Awara.colors.label,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth().heightIn(min = titleMinHeight),
        )
    }
}

@Composable
private fun shelfRowPadding() =
    PaddingValues(
        start = Awara.spacing.pageEdge,
        end = Awara.spacing.pageEdge,
        top = 4.dp,
        bottom = 2.dp,
    )

/**
 * 横排作品货架滚动行：置于 [AwaraPager] 内部时，横向拖动优先滚动货架，滚到尽头继续拖才交由分页器翻页。
 * 货架还在滑时竖着滑，页面立刻跟手，见 [ShelfFling]。
 *
 * @param items 作品条目列表
 * @param onItemClick 点击单个作品回调
 * @param state 可选外部托管的 [LazyListState]
 * @param contentPadding 左右及上下内边距，默认左右贴齐页面边距
 * @param workMode 是否启用工作模式封面遮罩
 */
@Composable
fun AwaraWorkShelfRow(
    items: List<AwaraWorkShelfItem>,
    onItemClick: (AwaraWorkShelfItem) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = shelfRowPadding(),
    workMode: Boolean = LocalWorkMode.current,
) {
    val titleMinHeight = rememberShelfTwoLineTitleHeight()
    val fling = rememberShelfFling(state)
    LazyRow(
        modifier =
            modifier
                .fillMaxWidth()
                .registerNestedHorizontalScrollRegion()
                .then(fling.stopsOnTouch),
        state = state,
        flingBehavior = fling.behavior,
        overscrollEffect = fling.edgeEffect,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(WORK_SHELF_ITEM_GAP),
    ) {
        items(items = items, key = { it.id }) { item ->
            ShelfWorkCard(
                item = item,
                onClick = { onItemClick(item) },
                titleMinHeight = titleMinHeight,
                workMode = workMode,
            )
        }
    }
}

/**
 * 带标题行的完整横排作品货架（「作者的其他视频」与已下载「作者专辑」共用）。
 *
 * @param title 货架标题
 * @param items 作品条目列表；为空时不渲染
 * @param onItemClick 点击单个作品回调
 * @param actionLabel 标题行右侧操作文案；为 `null` 时不显示
 * @param onActionClick 点击标题行或右侧操作回调
 * @param leading 可选标题行左侧槽位（如作者头像）
 * @param subtitle 可选标题行副标题
 * @param listState 可选外部托管的货架滚动状态
 * @param workMode 是否启用工作模式封面遮罩
 */
@Composable
fun AwaraWorkShelf(
    title: String,
    items: List<AwaraWorkShelfItem>,
    onItemClick: (AwaraWorkShelfItem) -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = stringResource(R.string.video_shelf_view_all),
    onActionClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    subtitle: String? = null,
    listState: LazyListState = rememberLazyListState(),
    workMode: Boolean = LocalWorkMode.current,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        AwaraWorkShelfHeader(
            title = title,
            actionLabel = actionLabel,
            onActionClick = onActionClick,
            leading = leading,
            subtitle = subtitle,
        )
        AwaraWorkShelfRow(
            items = items,
            onItemClick = onItemClick,
            state = listState,
            workMode = workMode,
        )
    }
}

/** 横排作品货架的骨架屏，标题行和作品的位置、高度和 [AwaraWorkShelf] 一致。 */
@Composable
fun AwaraWorkShelfSkeleton(modifier: Modifier = Modifier) {
    val pulseAlpha = rememberSkeletonPulseAlphaState()
    val titleHeight = rememberShelfTwoLineTitleHeight()
    val titleStyle = shelfTitleTextStyle()
    Column(modifier = modifier.fillMaxWidth().clipToBounds()) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = WORK_SHELF_HEADER_MIN_HEIGHT)
                    .padding(horizontal = Awara.spacing.pageEdge, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            AwaraSkeletonTextLine(
                widthFraction = 0.36f,
                style = Awara.typography.headline,
                pulseAlpha = pulseAlpha,
            )
        }
        Row(
            modifier =
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                    .padding(shelfRowPadding()),
            horizontalArrangement = Arrangement.spacedBy(WORK_SHELF_ITEM_GAP),
        ) {
            repeat(SHELF_SKELETON_COUNT) {
                Column(Modifier.width(WORK_SHELF_CARD_WIDTH)) {
                    AwaraSkeleton(
                        modifier = Modifier.fillMaxWidth().height(WORK_SHELF_COVER_HEIGHT),
                        shape = RoundedCornerShape(Awara.shapes.medium),
                        pulseAlpha = pulseAlpha,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    AwaraSkeletonTextLines(
                        widthFractions = listOf(0.92f, 0.56f),
                        style = titleStyle,
                        modifier = Modifier.heightIn(min = titleHeight),
                        pulseAlpha = pulseAlpha,
                    )
                }
            }
        }
    }
}
