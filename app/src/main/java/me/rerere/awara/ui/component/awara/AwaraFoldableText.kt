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
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.roundToInt
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private const val MAX_DISPLAY_URL_CODE_POINTS = 28
internal val FOLD_TOGGLE_TOUCH_MIN_SIZE = 48.dp
private val FOLD_FADE_WIDTH = 36.dp
private val FOLD_SOLID_CUSHION = 4.dp
private val FOLD_EXPANDED_TOGGLE_GAP = 4.dp

private val FOLDABLE_URL_REGEX =
    Regex("""(?i)\bhttps?://[^\s<>"'`，。；！？、（）【】]+""")
private val PROTOCOL_AND_WWW_PREFIX_REGEX = Regex("""(?i)^https?://(?:www\.)?""")

internal data class FoldableUrlMatch(
    val start: Int,
    val end: Int,
    val url: String,
    val displayLabel: String,
)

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

/** 从纯文本中扫描安全 `http`/`https` 网址并剥离非成对尾部标点。 */
internal fun findFoldableUrls(text: String): List<FoldableUrlMatch> {
    if (text.isEmpty()) return emptyList()
    val matches = mutableListOf<FoldableUrlMatch>()
    for (match in FOLDABLE_URL_REGEX.findAll(text)) {
        val start = match.range.first
        var url = match.value
        while (
            url.isNotEmpty() &&
                (url.endsWith('.') ||
                    url.endsWith(',') ||
                    url.endsWith(';') ||
                    (url.endsWith(')') && url.count { it == ')' } > url.count { it == '(' }) ||
                    (url.endsWith(']') && url.count { it == ']' } > url.count { it == '[' }) ||
                    url.endsWith('"') ||
                    url.endsWith('\''))
        ) {
            url = url.dropLast(1)
        }
        val bare = url.replace(PROTOCOL_AND_WWW_PREFIX_REGEX, "")
        if (bare.isNotEmpty()) {
            matches.add(
                FoldableUrlMatch(
                    start = start,
                    end = start + url.length,
                    url = url,
                    displayLabel = formatFoldableUrlLabel(url),
                )
            )
        }
    }
    return matches
}

/**
 * 将纯文本构造成带可点击网页链接注解的 [AnnotatedString]。
 *
 * @param text 原始正文
 * @param linkColor 链接文字强调色
 * @param onLinkClick 点击网址时的回调，传入完整原始 URL
 */
internal fun buildFoldableAnnotatedText(
    text: String,
    linkColor: Color,
    onLinkClick: (String) -> Unit,
): AnnotatedString {
    val matches = findFoldableUrls(text)
    if (matches.isEmpty()) return AnnotatedString(text)
    val linkStyles =
        TextLinkStyles(
            style = SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold),
        )
    return buildAnnotatedString {
        var cursor = 0
        for (match in matches) {
            if (match.start > cursor) {
                append(text.substring(cursor, match.start))
            }
            pushLink(
                LinkAnnotation.Clickable(
                    tag = match.url,
                    styles = linkStyles,
                    linkInteractionListener = { onLinkClick(match.url) },
                )
            )
            append(match.displayLabel)
            pop()
            cursor = match.end
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}

private enum class FoldableSlot {
    Text,
    Fade,
    Toggle,
}

/**
 * 可折叠长文本（视频简介、作者简介共用）：
 * - 默认最多展示 [collapsedMaxLines] 行（默认 2 行），放得下时不显示「展开」按钮；
 * - 放不下时第二行末尾渐隐并显示「展开」，展开和收起时高度用布局弹簧连续变化，中途可随时反向；
 * - 文本中的 `http`/`https` 网址可点，展示时去掉协议前缀且超过 28 字截短；
 * - 正文支持长按选中复制；「展开 / 收起」按钮触控热区不小于 48dp 且严格收在组件边界内，
 *   展开态位于末行正文下方，不遮挡末行网址点按与文本选择。
 *
 * @param text 原始正文文本；为空白时不渲染
 * @param expanded 当前是否处于展开态，由页面或 ViewModel 持有
 * @param onExpandedChange 点击「展开 / 收起」时回调目标状态
 * @param onLinkClick 点击正文中网址时回调，参数为完整原始 URL
 * @param collapsedMaxLines 折叠态最多显示行数，默认 2
 * @param style 正文字阶，默认 [Awara.typography.subhead]
 * @param color 正文字色，默认 [Awara.colors.label]
 * @param fadeColor 第二行末尾渐隐遮罩的目标背景色；在卡片内使用时传入卡片底色
 */
@Composable
fun AwaraFoldableText(
    text: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    collapsedMaxLines: Int = 2,
    style: TextStyle = Awara.typography.subhead,
    color: Color = Awara.colors.label,
    fadeColor: Color =
        if (Awara.style == AwaraStyle.Material3) Awara.colors.background
        else Awara.colors.backgroundPlain,
) {
    require(collapsedMaxLines >= 1) { "collapsedMaxLines 必须至少为 1" }
    val normalizedText = remember(text) { text.trimEnd() }
    if (normalizedText.isBlank()) return

    val colors = Awara.colors
    val layoutSpec = Awara.motion.layout.spec(0.001f)
    val resolvedStyle = remember(style, color) { style.copy(color = color) }
    val annotatedText =
        remember(normalizedText, colors.accent, onLinkClick) {
            buildFoldableAnnotatedText(
                text = normalizedText,
                linkColor = colors.accent,
                onLinkClick = onLinkClick,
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
        val canExpand = fullMeasure.lineCount > collapsedMaxLines
        val collapsedTextHeightPx =
            if (canExpand) {
                ceil(fullMeasure.getLineBottom(collapsedMaxLines - 1)).toInt()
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
                                maxLines = if (showFullText) Int.MAX_VALUE else collapsedMaxLines,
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

        // 折叠态高度至少保底 48dp（底部自带透明触控补白），展开态按钮完全落于正文下方，永不探出边界
        val collapsedTotalHeightPx = maxOf(collapsedTextHeightPx, minTouchPx)
        val expandedTotalHeightPx = fullMeasure.size.height + minTouchPx
        val totalHeightPx =
            lerp(
                    collapsedTotalHeightPx.toFloat(),
                    expandedTotalHeightPx.toFloat(),
                    rawProgress.coerceAtLeast(0f),
                )
                .roundToInt()
                .coerceAtLeast(collapsedTotalHeightPx)

        val toggleVisualTopPx =
            lerp(
                    (collapsedTextHeightPx - toggleVisualHeightPx).coerceAtLeast(0),
                    fullMeasure.size.height + expandedToggleGapPx,
                    clampedProgress,
                )
                .coerceAtLeast(0)
        val touchTopPx =
            lerp(0, fullMeasure.size.height, clampedProgress)
                .coerceIn(0, (totalHeightPx - minTouchPx).coerceAtLeast(0))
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
