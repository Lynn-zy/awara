package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.roundToInt
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.RichTextTheme
import me.rerere.awara.ui.component.iwara.buildRichTextRenderModel
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private const val FOLD_COLLAPSED_MAX_LINES = 2
private const val MAX_DISPLAY_URL_CODE_POINTS = 28
private val FOLD_TOGGLE_TOUCH_MIN_SIZE = 48.dp
private val FOLD_FADE_WIDTH = 36.dp
private val FOLD_SOLID_CUSHION = 4.dp
private val FOLD_EXPANDED_TOGGLE_GAP = 4.dp
// 允许展开态 48dp 可点区向下伸出最多 16dp，贴合默认 16dp 区块间距，避免碰到下方操作按钮
private val FOLD_EXPANDED_OUTSIDE_TOUCH_REACH = 16.dp

private val PROTOCOL_AND_WWW_PREFIX_REGEX = Regex("""(?i)^https?://(?:www\.)?""")

/**
 * 将网页 URL 格式化为折叠文字内展示的简短标签：去掉 `http(s)://` 与可选 `www.` 前缀，
 * 超过 28 个字符时截取前 27 个字符并追加省略号。
 *
 * @param url 原始网页链接
 * @return 去掉协议前缀并按 28 字上限截短后的展示文本
 */
fun formatFoldableUrlLabel(url: String): String {
    val bare = url.trim().replace(PROTOCOL_AND_WWW_PREFIX_REGEX, "")
    val count = bare.codePointCount(0, bare.length)
    if (count <= MAX_DISPLAY_URL_CODE_POINTS) return bare
    val endIndex = bare.offsetByCodePoints(0, MAX_DISPLAY_URL_CODE_POINTS - 1)
    return "${bare.substring(0, endIndex)}…"
}

/**
 * 复用 [buildRichTextRenderModel] 解析 Markdown 与安全裸网址，并为全部安全链接挂载点击交互。
 *
 * 裸网址与同址 Markdown 链接按 [formatFoldableUrlLabel] 展示，具名 Markdown 链接保留其自有文字。
 *
 * @param text 原始 Markdown 或纯文本正文
 * @param richTextTheme 标题与链接样式
 * @param onLinkClick 点击链接时的回调，传入完整原始 URL
 */
internal fun buildFoldableAnnotatedText(
    text: String,
    richTextTheme: RichTextTheme,
    onLinkClick: (String) -> Unit,
): AnnotatedString {
    val rendered =
        buildRichTextRenderModel(
                text = text,
                theme = richTextTheme,
                formatBareWebUrl = ::formatFoldableUrlLabel,
                includeLinkIcons = false,
            )
            .text
    val links = rendered.getStringAnnotations("link", 0, rendered.length)
    if (links.isEmpty()) return rendered
    return AnnotatedString.Builder(rendered)
        .apply {
            for (link in links) {
                addLink(
                    clickable =
                        LinkAnnotation.Clickable(
                            tag = link.item,
                            styles = null,
                            linkInteractionListener = { onLinkClick(link.item) },
                        ),
                    start = link.start,
                    end = link.end,
                )
            }
        }
        .toAnnotatedString()
}

private enum class FoldableSlot {
    Text,
    Fade,
    Toggle,
}

/**
 * 可折叠长文本（视频简介、作者简介共用）：
 * - 复用 [me.rerere.awara.ui.component.iwara.RichText] 的 Markdown 与安全链接解析，
 *   具名链接展示自有文字，裸网址去掉协议前缀且超过 28 字截短；
 * - 默认最多展示 2 行，放得下时不显示「展开」按钮；
 * - 放不下时第二行末尾渐隐并显示「展开」，展开和收起时高度用布局弹簧连续变化，中途可随时反向；
 * - 组件布局高度仅计看得见的文字与展开态防撞预留，48dp 触控热区允许向下伸入标准 16dp 区块间距，
 *   确保短文与折叠态到下方操作按钮的视觉间距恒定；正文支持长按选中复制。
 *
 * @param text 原始 Markdown 或纯文本正文；为空白时不渲染
 * @param expanded 当前是否处于展开态，由页面或 ViewModel 持有
 * @param onExpandedChange 点击「展开 / 收起」时回调目标状态
 * @param onLinkClick 点击正文中安全链接时回调，参数为完整原始 URL
 * @param style 正文字阶，默认 [Awara.typography.subhead]
 * @param color 正文字色，默认 [Awara.colors.label]
 * @param fadeColor 第二行末尾渐隐遮罩的目标背景色；在卡片或灰底容器内使用时传入实际底色
 */
@Composable
fun AwaraFoldableText(
    text: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = Awara.typography.subhead,
    color: Color = Awara.colors.label,
    fadeColor: Color =
        if (Awara.style == AwaraStyle.Material3) Awara.colors.background
        else Awara.colors.backgroundPlain,
) {
    val normalizedText = remember(text) { text.trimEnd() }
    if (normalizedText.isBlank()) return

    val colors = Awara.colors
    val typography = Awara.typography
    val layoutSpec = Awara.motion.layout.spec(0.001f)
    val resolvedStyle = remember(style, color) { style.copy(color = color) }
    val richTextTheme =
        remember(colors.accent, typography) {
            RichTextTheme(
                title1 = typography.title3.toSpanStyle(),
                title2 = typography.headline.toSpanStyle(),
                title3 = typography.callout.copy(fontWeight = FontWeight.SemiBold).toSpanStyle(),
                link = SpanStyle(color = colors.accent, fontWeight = FontWeight.SemiBold),
            )
        }
    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val annotatedText =
        remember(normalizedText, richTextTheme) {
            buildFoldableAnnotatedText(
                text = normalizedText,
                richTextTheme = richTextTheme,
                onLinkClick = { url -> currentOnLinkClick(url) },
            )
        }
    val expandLabel = stringResource(R.string.text_expand)
    val collapseLabel = stringResource(R.string.text_collapse)
    val collapsedStateDesc = stringResource(R.string.text_expand_state_collapsed)
    val expandedStateDesc = stringResource(R.string.text_expand_state_expanded)
    val toggleStyle = remember(style) { style.copy(fontWeight = FontWeight.Bold) }

    val progress = remember { Animatable(if (expanded) 1f else 0f) }
    LaunchedEffect(expanded, layoutSpec) {
        progress.animateTo(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = layoutSpec,
        )
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val minTouchPx = with(density) { FOLD_TOGGLE_TOUCH_MIN_SIZE.roundToPx() }
    val fadeWidthPx = with(density) { FOLD_FADE_WIDTH.roundToPx() }
    val solidCushionPx = with(density) { FOLD_SOLID_CUSHION.roundToPx() }
    val expandedToggleGapPx = with(density) { FOLD_EXPANDED_TOGGLE_GAP.roundToPx() }
    val expandedOutsideReachPx = with(density) { FOLD_EXPANDED_OUTSIDE_TOUCH_REACH.roundToPx() }
    val activeLabel = if (expanded) collapseLabel else expandLabel
    val activeLabelWidthPx =
        remember(textMeasurer, toggleStyle, activeLabel) {
            ceil(textMeasurer.measure(activeLabel, style = toggleStyle, maxLines = 1).size.width.toFloat())
                .toInt()
        }
    val toggleVisualHeightPx =
        remember(textMeasurer, toggleStyle, expandLabel) {
            textMeasurer.measure(expandLabel, style = toggleStyle, maxLines = 1).size.height
        }

    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->
        val maxWidth = constraints.maxWidth
        val fullMeasure =
            textMeasurer.measure(
                text = annotatedText,
                style = resolvedStyle,
                constraints = Constraints(maxWidth = maxWidth),
            )
        val canExpand = fullMeasure.lineCount > FOLD_COLLAPSED_MAX_LINES
        val collapsedTextHeightPx =
            if (canExpand) {
                ceil(fullMeasure.getLineBottom(FOLD_COLLAPSED_MAX_LINES - 1)).toInt()
            } else {
                fullMeasure.size.height
            }

        val rawProgress = if (canExpand) progress.value else 0f
        val clampedProgress = rawProgress.coerceIn(0f, 1f)
        val showFullText = canExpand && (expanded || rawProgress > 0.001f)
        val textClipHeightPx =
            if (!canExpand) {
                fullMeasure.size.height
            } else {
                lerp(collapsedTextHeightPx, fullMeasure.size.height, clampedProgress)
                    .coerceAtLeast(collapsedTextHeightPx)
            }

        val textPlaceable =
            subcompose(FoldableSlot.Text) {
                    val clipHeightDp = with(density) { textClipHeightPx.toDp() }
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .then(
                                    if (canExpand) {
                                        Modifier.height(clipHeightDp).clipToBounds()
                                    } else {
                                        Modifier
                                    }
                                )
                    ) {
                        SelectionContainer {
                            BasicText(
                                text = annotatedText,
                                style = resolvedStyle,
                                maxLines = if (showFullText) Int.MAX_VALUE else FOLD_COLLAPSED_MAX_LINES,
                            )
                        }
                    }
                }
                .first()
                .measure(Constraints.fixedWidth(maxWidth))

        if (!canExpand) {
            return@SubcomposeLayout layout(maxWidth, textPlaceable.height) {
                textPlaceable.placeRelative(0, 0)
            }
        }

        // 折叠态高度等于可见两行正文；展开态保留至多伸出 16dp 间距区的 48dp 可点区，不压下方按钮
        val collapsedTotalHeightPx = collapsedTextHeightPx
        val expandedVisualHeightPx =
            fullMeasure.size.height + expandedToggleGapPx + toggleVisualHeightPx
        val expandedTotalHeightPx =
            maxOf(
                expandedVisualHeightPx,
                fullMeasure.size.height + (minTouchPx - expandedOutsideReachPx).coerceAtLeast(0),
            )
        val totalHeightPx =
            lerp(
                    collapsedTotalHeightPx.toFloat(),
                    expandedTotalHeightPx.toFloat(),
                    rawProgress.coerceAtLeast(0f),
                )
                .roundToInt()
                .coerceAtLeast(collapsedTotalHeightPx)

        val collapsedVisualTopPx = (collapsedTextHeightPx - toggleVisualHeightPx).coerceAtLeast(0)
        val collapsedTouchTopPx = (collapsedTextHeightPx - minTouchPx).coerceAtLeast(0)
        val expandedVisualTopPx = fullMeasure.size.height + expandedToggleGapPx
        val expandedTouchTopPx = fullMeasure.size.height
        val toggleVisualTopPx =
            lerp(collapsedVisualTopPx, expandedVisualTopPx, clampedProgress).coerceAtLeast(0)
        val touchTopPx = lerp(collapsedTouchTopPx, expandedTouchTopPx, clampedProgress).coerceAtLeast(0)
        val labelTopInBoxPx =
            (toggleVisualTopPx - touchTopPx).coerceIn(0, (minTouchPx - toggleVisualHeightPx).coerceAtLeast(0))
        val toggleHorizontalBias = lerp(1f, -1f, clampedProgress)

        val togglePlaceable =
            subcompose(FoldableSlot.Toggle) {
                    DisableSelection {
                        FoldableToggleButton(
                            label = activeLabel,
                            stateDescriptionText =
                                if (expanded) expandedStateDesc else collapsedStateDesc,
                            style = toggleStyle,
                            horizontalBias = toggleHorizontalBias,
                            labelTopOffset = with(density) { labelTopInBoxPx.toDp() },
                            onClick = { onExpandedChange(!expanded) },
                        )
                    }
                }
                .first()
                .measure(Constraints(maxWidth = maxWidth))

        val collapsedTouchLeftPx = (maxWidth - togglePlaceable.width).coerceAtLeast(0)
        val touchLeftPx = lerp(collapsedTouchLeftPx, 0, clampedProgress)

        // 只要按钮视觉区与裁剪正文仍有纵向重叠，就让遮罩紧随按钮位置并在脱离正文时自然淡出，消除重影
        val overlapPx = (textClipHeightPx - toggleVisualTopPx).coerceIn(0, toggleVisualHeightPx)
        val fadeAlpha =
            (overlapPx.toFloat() / (toggleVisualHeightPx * 0.45f).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val fadeBackdrop =
            if (fadeAlpha > 0.01f) {
                val extraTouchWidthPx = (togglePlaceable.width - activeLabelWidthPx).coerceAtLeast(0)
                val labelLeftPx =
                    (touchLeftPx + ((toggleHorizontalBias + 1f) * 0.5f * extraTouchWidthPx).roundToInt())
                        .coerceIn(0, (maxWidth - activeLabelWidthPx).coerceAtLeast(0))
                val labelRightPx = (labelLeftPx + activeLabelWidthPx).coerceAtMost(maxWidth)
                val leftFadePx = minOf(fadeWidthPx, (labelLeftPx - solidCushionPx).coerceAtLeast(0))
                val rightFadePx =
                    minOf(fadeWidthPx / 2, (maxWidth - labelRightPx - solidCushionPx).coerceAtLeast(0))
                val maskLeftPx = (labelLeftPx - solidCushionPx - leftFadePx).coerceAtLeast(0)
                val maskRightPx = (labelRightPx + solidCushionPx + rightFadePx).coerceAtMost(maxWidth)
                val maskWidthPx = (maskRightPx - maskLeftPx).coerceAtLeast(1)
                val leftStop = (leftFadePx.toFloat() / maskWidthPx).coerceIn(0f, 0.49f)
                val rightStop = (1f - rightFadePx.toFloat() / maskWidthPx).coerceIn(0.51f, 1f)
                val placeable =
                    subcompose(FoldableSlot.Fade) {
                            Box(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(with(density) { toggleVisualHeightPx.toDp() })
                                        .alpha(fadeAlpha)
                                        .background(
                                            Brush.horizontalGradient(
                                                0f to if (leftFadePx > 0) fadeColor.faded() else fadeColor,
                                                leftStop to fadeColor,
                                                rightStop to fadeColor,
                                                1f to if (rightFadePx > 0) fadeColor.faded() else fadeColor,
                                            )
                                        )
                            )
                        }
                        .first()
                        .measure(Constraints.fixed(maskWidthPx, toggleVisualHeightPx))
                maskLeftPx to placeable
            } else {
                null
            }

        layout(maxWidth, totalHeightPx) {
            textPlaceable.placeRelative(0, 0)
            if (fadeBackdrop != null) {
                fadeBackdrop.second.placeRelative(fadeBackdrop.first, toggleVisualTopPx)
            }
            togglePlaceable.placeRelative(touchLeftPx, touchTopPx)
        }
    }
}

@Composable
private fun FoldableToggleButton(
    label: String,
    stateDescriptionText: String,
    style: TextStyle,
    horizontalBias: Float,
    labelTopOffset: Dp,
    onClick: () -> Unit,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier =
            Modifier.defaultMinSize(minWidth = FOLD_TOGGLE_TOUCH_MIN_SIZE)
                .height(FOLD_TOGGLE_TOUCH_MIN_SIZE)
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    stateDescription = stateDescriptionText
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .alpha(if (pressed) Awara.press.dimAlpha else 1f)
                .padding(top = labelTopOffset),
        contentAlignment = BiasAlignment(horizontalBias = horizontalBias, verticalBias = -1f),
    ) {
        AwaraText(
            text = label,
            style = style,
            color = colors.accent,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
