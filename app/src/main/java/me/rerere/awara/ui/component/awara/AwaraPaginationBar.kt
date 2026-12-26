package me.rerere.awara.ui.component.awara

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

internal const val PAGINATION_SPINNER_DELAY_MS = 300L
internal const val PAGINATION_SPINNER_MIN_DISPLAY_MS = 400L
internal const val PAGINATION_SPINNER_TEST_TAG = "awara_pagination_spinner"

private val TOUCH_TARGET_MIN_SIZE = 48.dp
private val PAGINATION_CAPSULE_HEIGHT = 44.dp
private val PAGINATION_ACTION_VISUAL_SIZE = 36.dp
private val PAGINATION_ICON_SIZE = 20.dp
private val PAGINATION_SEPARATOR_HEIGHT = 18.dp
private val PAGINATION_NUMBER_MIN_WIDTH = 64.dp
private val PAGINATION_SPINNER_SIZE = 15.dp

private class DelayedLoadingHolder {
    var minHoldElapsed: Boolean = true
    var delayJob: Job? = null
    var holdJob: Job? = null

    fun cancelAll() {
        delayJob?.cancel()
        delayJob = null
        holdJob?.cancel()
        holdJob = null
    }
}

/**
 * 延迟显示且具备最短停留时间的加载态控制器：
 * - [isLoading] 对最新 [requestKey] 持续超过 [delayMillis] 后才返回 `true`（未显示期间切换请求会重计延迟）；
 * - 一旦显示，至少保持 [minDisplayMillis] 后才允许切回 `false`，避免转圈一闪而过；
 * - 最短停留期内再次进入加载态时无缝保持显示，不闪断。
 */
@Composable
internal fun rememberDelayedLoadingVisibility(
    isLoading: Boolean,
    requestKey: Any = Unit,
    delayMillis: Long = PAGINATION_SPINNER_DELAY_MS,
    minDisplayMillis: Long = PAGINATION_SPINNER_MIN_DISPLAY_MS,
): Boolean {
    var visible by remember { mutableStateOf(false) }
    val holder = remember { DelayedLoadingHolder() }
    val latestLoading by rememberUpdatedState(isLoading)
    val scope = rememberCoroutineScope()

    DisposableEffect(holder) { onDispose { holder.cancelAll() } }

    LaunchedEffect(isLoading, requestKey) {
        if (isLoading) {
            if (!visible) {
                holder.delayJob?.cancel()
                holder.delayJob =
                    scope.launch {
                        delay(delayMillis)
                        holder.delayJob = null
                        if (!latestLoading) return@launch
                        visible = true
                        holder.minHoldElapsed = false
                        holder.holdJob?.cancel()
                        holder.holdJob =
                            scope.launch {
                                delay(minDisplayMillis)
                                holder.holdJob = null
                                holder.minHoldElapsed = true
                                if (!latestLoading) visible = false
                            }
                    }
            }
        } else {
            holder.delayJob?.cancel()
            holder.delayJob = null
            if (visible && holder.minHoldElapsed) {
                visible = false
            }
        }
    }
    return visible
}

private data class PaginationBarStyleSpec(
    val containerColor: Color,
    val numberFontFamily: FontFamily?,
    val numberAccentColor: Color,
    val useRipple: Boolean,
)

@Composable
private fun rememberPaginationBarStyleSpec(): PaginationBarStyleSpec {
    val colors = Awara.colors
    val subheadFamily = Awara.typography.subhead.fontFamily
    val isDarkSurface = colors.background.luminance() < 0.5f
    return when (Awara.style) {
        AwaraStyle.Material3 ->
            PaginationBarStyleSpec(
                containerColor = if (isDarkSurface) colors.lifted else colors.elevated,
                numberFontFamily = AwaraFonts.Brand,
                numberAccentColor = colors.accent,
                useRipple = true,
            )
        AwaraStyle.Apple ->
            PaginationBarStyleSpec(
                containerColor = colors.elevated,
                numberFontFamily = subheadFamily,
                numberAccentColor = colors.label,
                useRipple = false,
            )
    }
}

/**
 * 列表右下角悬浮页码条：「↑ | ‹ 当前页 / 总页数 ›」。
 *
 * 视觉胶囊高 44dp，内部四个按钮触控区均不小于 48dp 且互不覆盖；第一页与最后一页对应箭头不可点，
 * 总页数只是估算值时，往后的箭头一直可点。
 * 翻页时立即展示 [currentPage]，加载超过 300ms 才出现转圈且出现后至少停留 400ms，转圈切换保持胶囊等宽不跳动。
 *
 * @param currentPage 当前或目标页码（从 1 开始），翻页请求发出时应由外部立刻更新为目标页
 * @param totalPages 总页数
 * @param onPageChange 点击上一页、下一页或在跳页弹窗确认有效页码时调用
 * @param onScrollToTop 点击左侧回顶按钮时调用
 * @param isLoading 是否正在加载目标页；用于驱动延迟转圈
 * @param allowProbeBeyondMaxPage 是否允许用箭头或跳页弹窗探测超出已知总页数的页码
 * @param loadedPage 当前已加载页码（仅在 [allowProbeBeyondMaxPage] 为 true 时用于判断是否已有下一页）
 * @param onJumpClick 可选自定义点页码回调；传 null 时默认弹出 [AwaraJumpPageDialog]
 */
@Composable
fun AwaraPaginationBar(
    currentPage: Int,
    totalPages: Int,
    onPageChange: (Int) -> Unit,
    onScrollToTop: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    allowProbeBeyondMaxPage: Boolean = false,
    loadedPage: Int = currentPage,
    onJumpClick: (() -> Unit)? = null,
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    val safeCurrent =
        if (allowProbeBeyondMaxPage) currentPage.coerceAtLeast(1)
        else currentPage.coerceIn(1, safeTotal)
    val showSpinner = rememberDelayedLoadingVisibility(isLoading = isLoading, requestKey = safeCurrent)
    var jumpDialogVisible by remember { mutableStateOf(false) }

    val colors = Awara.colors
    val styleSpec = rememberPaginationBarStyleSpec()
    val estimatedTotal = hasEstimatedMorePages(loadedPage, safeTotal, allowProbeBeyondMaxPage)
    val canGoPrev = safeCurrent > 1
    // 总数是估算的，后面还有多少页要翻过去才知道，不能在它这里停住
    val canGoNext = safeCurrent < safeTotal || estimatedTotal

    val scrollToTopDesc = stringResource(R.string.feed_scroll_to_top)
    val prevPageDesc = stringResource(R.string.pagination_prev_page)
    val nextPageDesc = stringResource(R.string.pagination_next_page)
    val pageA11y =
        when {
            showSpinner && estimatedTotal ->
                stringResource(
                    R.string.pagination_loading_page_at_least_accessibility,
                    safeCurrent,
                    safeTotal,
                )
            showSpinner ->
                stringResource(
                    R.string.pagination_loading_page_accessibility,
                    safeCurrent,
                    safeTotal,
                )
            estimatedTotal ->
                stringResource(
                    R.string.pagination_page_at_least_accessibility,
                    safeCurrent,
                    safeTotal,
                )
            else ->
                stringResource(R.string.pagination_page_accessibility, safeCurrent, safeTotal)
        }

    Box(
        modifier = modifier.height(TOUCH_TARGET_MIN_SIZE),
        contentAlignment = Alignment.Center,
    ) {
        // 视觉胶囊固定 44dp 高，按钮外层维持 48dp 高以兼顾精致外框与完整触控区
        Box(
            modifier =
                Modifier.matchParentSize()
                    .padding(vertical = (TOUCH_TARGET_MIN_SIZE - PAGINATION_CAPSULE_HEIGHT) / 2)
                    .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(styleSpec.containerColor)
        )
        Row(
            modifier = Modifier.height(TOUCH_TARGET_MIN_SIZE).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaginationIconAction(
                icon = Awara.icons.scrollToTop,
                contentDescription = scrollToTopDesc,
                enabled = true,
                useRipple = styleSpec.useRipple,
                onClick = onScrollToTop,
            )
            Box(
                modifier =
                    Modifier.padding(horizontal = 2.dp)
                        .width(Awara.spacing.hairline)
                        .height(PAGINATION_SEPARATOR_HEIGHT)
                        .background(colors.separator)
            )
            PaginationIconAction(
                icon = Awara.icons.chevronLeft,
                contentDescription = prevPageDesc,
                enabled = canGoPrev,
                useRipple = styleSpec.useRipple,
                onClick = { if (canGoPrev) onPageChange(safeCurrent - 1) },
            )
            PaginationPageButton(
                currentPage = safeCurrent,
                totalPages = safeTotal,
                showSpinner = showSpinner,
                contentDescription = pageA11y,
                styleSpec = styleSpec,
                onClick = {
                    if (onJumpClick != null) onJumpClick() else jumpDialogVisible = true
                },
            )
            PaginationIconAction(
                icon = Awara.icons.chevronRight,
                contentDescription = nextPageDesc,
                enabled = canGoNext,
                useRipple = styleSpec.useRipple,
                onClick = { if (canGoNext) onPageChange(safeCurrent + 1) },
            )
        }
    }

    if (onJumpClick == null) {
        AwaraJumpPageDialog(
            visible = jumpDialogVisible,
            currentPage = loadedPage,
            totalPages = safeTotal,
            allowProbeBeyondMaxPage = allowProbeBeyondMaxPage,
            onDismissRequest = { jumpDialogVisible = false },
            onJump = onPageChange,
        )
    }
}

@Composable
private fun PaginationIconAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    useRipple: Boolean,
    onClick: () -> Unit,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier =
            Modifier.size(TOUCH_TARGET_MIN_SIZE)
                .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.size(PAGINATION_ACTION_VISUAL_SIZE)
                    .awaraPressScale(pressed && enabled, Awara.press.iconScale)
                    .clip(CircleShape)
                    .paginationPressSurface(
                        useRipple = useRipple,
                        pressed = pressed && enabled,
                        interactionSource = interactionSource,
                        rippleColor = colors.label,
                        pressedColor = colors.pressed,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(PAGINATION_ICON_SIZE),
                tint = colors.label,
            )
        }
    }
}

@Composable
private fun PaginationPageButton(
    currentPage: Int,
    totalPages: Int,
    showSpinner: Boolean,
    contentDescription: String,
    styleSpec: PaginationBarStyleSpec,
    onClick: () -> Unit,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pageTextStyle =
        Awara.typography.subhead.copy(
            fontFamily = styleSpec.numberFontFamily,
            fontFeatureSettings = "tnum",
        )

    Box(
        modifier =
            Modifier.defaultMinSize(
                    minWidth = PAGINATION_NUMBER_MIN_WIDTH,
                    minHeight = TOUCH_TARGET_MIN_SIZE,
                )
                .semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.defaultMinSize(minWidth = PAGINATION_NUMBER_MIN_WIDTH)
                    .height(PAGINATION_ACTION_VISUAL_SIZE)
                    .clip(CircleShape)
                    .paginationPressSurface(
                        useRipple = styleSpec.useRipple,
                        pressed = pressed,
                        interactionSource = interactionSource,
                        rippleColor = colors.label,
                        pressedColor = colors.pressed,
                    )
                    .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            // 同槽放置不可见的完整页码文本作为宽度基准，避免转圈显隐引起页码条左右跳宽
            PageFractionRow(
                currentPage = currentPage,
                totalPages = totalPages,
                textStyle = pageTextStyle,
                accentColor = styleSpec.numberAccentColor,
                secondaryColor = colors.labelSecondary,
                modifier = Modifier.alpha(0f).clearAndSetSemantics {},
            )
            Crossfade(
                targetState = showSpinner,
                animationSpec = Awara.motion.fade.spec(),
                label = "pagination_spinner_crossfade",
            ) { spinning ->
                Box(contentAlignment = Alignment.Center) {
                    if (spinning) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PaginationInlineSpinner()
                            AwaraText(
                                text = currentPage.toString(),
                                modifier = Modifier.clearAndSetSemantics {},
                                style = pageTextStyle.copy(fontWeight = FontWeight.Bold),
                                color = styleSpec.numberAccentColor,
                                maxLines = 1,
                            )
                        }
                    } else {
                        PageFractionRow(
                            currentPage = currentPage,
                            totalPages = totalPages,
                            textStyle = pageTextStyle,
                            accentColor = styleSpec.numberAccentColor,
                            secondaryColor = colors.labelSecondary,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageFractionRow(
    currentPage: Int,
    totalPages: Int,
    textStyle: TextStyle,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AwaraText(
            text = currentPage.toString(),
            style = textStyle.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1,
        )
        AwaraText(
            text = " / $totalPages",
            style = textStyle.copy(fontWeight = FontWeight.Medium),
            color = secondaryColor,
            maxLines = 1,
        )
    }
}

private fun Modifier.paginationPressSurface(
    useRipple: Boolean,
    pressed: Boolean,
    interactionSource: MutableInteractionSource,
    rippleColor: Color,
    pressedColor: Color,
): Modifier =
    if (useRipple) {
        indication(
            interactionSource = interactionSource,
            indication = ripple(bounded = true, color = rippleColor),
        )
    } else {
        background(if (pressed) pressedColor else Color.Transparent)
    }

@Composable
private fun PaginationInlineSpinner() {
    val colors = Awara.colors
    val reduced = Awara.motion.reduced
    val angle = if (reduced) null else rememberSpinnerAngleState()
    val breatheAlpha = if (reduced) rememberBreathingAlphaState() else null

    Canvas(
        modifier =
            Modifier.testTag(PAGINATION_SPINNER_TEST_TAG)
                .size(PAGINATION_SPINNER_SIZE)
                .clearAndSetSemantics {
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                }
                .graphicsLayer { alpha = breatheAlpha?.value ?: 1f }
    ) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        // 使用半透明分隔色作底轨，确保深色页码胶囊（lifted 底色与 fill 相同）下圆环轨道清晰可见
        drawCircle(color = colors.separator, style = stroke)
        rotate(degrees = (angle?.value ?: 0f) - 90f) {
            drawArc(
                color = colors.accent,
                startAngle = 0f,
                sweepAngle = 100f,
                useCenter = false,
                style = stroke,
            )
        }
    }
}
