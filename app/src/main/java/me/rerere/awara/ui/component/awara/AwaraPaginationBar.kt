package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.unit.Dp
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

// 原型按 390 宽的屏幕画，页码条宽 195、高 44，占屏幕的一半。手机多是 360dp 宽，照抄会显大，这里等比收小
private val PAGINATION_CAPSULE_HEIGHT = 40.dp
private val PAGINATION_CAPSULE_PADDING = 2.dp
private val PAGINATION_ACTION_WIDTH = 38.dp
private val PAGINATION_ACTION_VISUAL_SIZE = 34.dp
private val PAGINATION_SEPARATOR_HEIGHT = 16.dp
private val PAGINATION_SEPARATOR_MARGIN = 3.dp
private val PAGINATION_NUMBER_MIN_WIDTH = 56.dp
private val PAGINATION_NUMBER_PADDING = 4.dp
private const val PAGINATION_RESERVED_PAGE = 99
private val PAGINATION_SPINNER_SIZE = 14.dp
private val PAGINATION_SPINNER_GAP = 5.dp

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
    val iconSize: Dp,
    val useRipple: Boolean,
)

@Composable
private fun rememberPaginationBarStyleSpec(): PaginationBarStyleSpec {
    val colors = Awara.colors
    val plainFamily = Awara.typography.footnote.fontFamily
    val isDarkSurface = colors.background.luminance() < 0.5f
    return when (Awara.style) {
        AwaraStyle.Material3 ->
            PaginationBarStyleSpec(
                containerColor = if (isDarkSurface) colors.lifted else colors.elevated,
                numberFontFamily = AwaraFonts.Brand,
                numberAccentColor = colors.accent,
                iconSize = 18.dp,
                useRipple = true,
            )
        AwaraStyle.Apple ->
            PaginationBarStyleSpec(
                containerColor = colors.elevated,
                numberFontFamily = plainFamily,
                numberAccentColor = colors.label,
                iconSize = 16.dp,
                useRipple = false,
            )
    }
}

/**
 * 列表右下角悬浮页码条：「↑ | ‹ 当前页 / 总页数 ›」。
 *
 * 视觉胶囊高 40dp，按钮触控区高 48dp、宽 38dp，互不覆盖；第一页与最后一页对应箭头不可点，
 * 总页数只是估算值时，往后的箭头一直可点。
 * 翻页时立即展示 [currentPage]，加载超过 300ms 才出现转圈且出现后至少停留 400ms。
 * 转圈只替换「/ 总页数」，页码和两边的按钮都不动。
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
        // 视觉胶囊固定 40dp 高，按钮外层维持 48dp 高以兼顾精致外框与完整触控区
        Box(
            modifier =
                Modifier.matchParentSize()
                    .padding(vertical = (TOUCH_TARGET_MIN_SIZE - PAGINATION_CAPSULE_HEIGHT) / 2)
                    .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(styleSpec.containerColor)
        )
        Row(
            modifier =
                Modifier.height(TOUCH_TARGET_MIN_SIZE)
                    .padding(horizontal = PAGINATION_CAPSULE_PADDING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaginationIconAction(
                icon = Awara.icons.scrollToTop,
                contentDescription = scrollToTopDesc,
                enabled = true,
                iconSize = styleSpec.iconSize,
                useRipple = styleSpec.useRipple,
                onClick = onScrollToTop,
            )
            Box(
                modifier =
                    Modifier.padding(horizontal = PAGINATION_SEPARATOR_MARGIN)
                        .width(Awara.spacing.hairline)
                        .height(PAGINATION_SEPARATOR_HEIGHT)
                        .background(colors.separator)
            )
            PaginationIconAction(
                icon = Awara.icons.chevronLeft,
                contentDescription = prevPageDesc,
                enabled = canGoPrev,
                iconSize = styleSpec.iconSize,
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
                iconSize = styleSpec.iconSize,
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
    iconSize: Dp,
    useRipple: Boolean,
    onClick: () -> Unit,
) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier =
            Modifier.size(width = PAGINATION_ACTION_WIDTH, height = TOUCH_TARGET_MIN_SIZE)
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
                modifier = Modifier.size(iconSize),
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
        Awara.typography.footnote.copy(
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
                    .padding(horizontal = PAGINATION_NUMBER_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            // 按最大的页码留宽，翻到两位数、三位数时两边的按钮才不会挪。
            // 首页的总页数是估算的，会跟着翻页从 9 变成 10，所以至少留两位数
            val widestPage = maxOf(currentPage, totalPages, PAGINATION_RESERVED_PAGE)
            PageFraction(
                currentPage = widestPage,
                totalPages = widestPage,
                showSpinner = false,
                textStyle = pageTextStyle,
                accentColor = styleSpec.numberAccentColor,
                modifier = Modifier.alpha(0f),
            )
            PageFraction(
                currentPage = currentPage,
                totalPages = totalPages,
                showSpinner = showSpinner,
                textStyle = pageTextStyle,
                accentColor = styleSpec.numberAccentColor,
            )
        }
    }
}

/** 「当前页 / 总页数」。[showSpinner] 时「/ 总页数」淡出换成转圈，它占的宽度不变。 */
@Composable
private fun PageFraction(
    currentPage: Int,
    totalPages: Int,
    showSpinner: Boolean,
    textStyle: TextStyle,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val spinnerAlpha =
        animateFloatAsState(
            targetValue = if (showSpinner) 1f else 0f,
            animationSpec = Awara.motion.fade.spec(),
            label = "pagination_spinner_alpha",
        )
    val spinnerVisible by remember { derivedStateOf { spinnerAlpha.value > 0f } }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AwaraText(
            text = currentPage.toString(),
            modifier = Modifier.clearAndSetSemantics {},
            style = textStyle.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1,
        )
        Box(
            modifier =
                Modifier.defaultMinSize(minWidth = PAGINATION_SPINNER_GAP + PAGINATION_SPINNER_SIZE),
            contentAlignment = Alignment.CenterStart,
        ) {
            AwaraText(
                text = " / $totalPages",
                modifier =
                    Modifier.graphicsLayer { alpha = 1f - spinnerAlpha.value }
                        .clearAndSetSemantics {},
                style = textStyle.copy(fontWeight = FontWeight.Medium),
                color = Awara.colors.labelSecondary,
                maxLines = 1,
            )
            if (showSpinner || spinnerVisible) {
                PaginationInlineSpinner(
                    Modifier.padding(start = PAGINATION_SPINNER_GAP)
                        .graphicsLayer { alpha = spinnerAlpha.value }
                )
            }
        }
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
private fun PaginationInlineSpinner(modifier: Modifier = Modifier) {
    val colors = Awara.colors
    val reduced = Awara.motion.reduced
    val angle = if (reduced) null else rememberSpinnerAngleState()
    val breatheAlpha = if (reduced) rememberBreathingAlphaState() else null

    Canvas(
        modifier =
            modifier
                .testTag(PAGINATION_SPINNER_TEST_TAG)
                .size(PAGINATION_SPINNER_SIZE)
                .clearAndSetSemantics {
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                }
                .graphicsLayer { alpha = breatheAlpha?.value ?: 1f }
    ) {
        drawSpinnerRing(
            // 使用半透明分隔色作底轨，确保深色页码胶囊（lifted 底色与 fill 相同）下圆环轨道清晰可见
            trackColor = colors.separator,
            arcColor = colors.accent,
            strokeWidth = 2.dp,
            startAngle = angle?.value ?: 0f,
            sweepAngle = 100f,
        )
    }
}
