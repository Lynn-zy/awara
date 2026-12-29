package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import me.rerere.awara.ui.component.iwara.RichTextTheme
import me.rerere.awara.ui.style.Awara

/** 按当前 [Awara] 主题构建富文本标题与链接样式，供折叠简介与评论正文共用。 */
@Composable
internal fun rememberAwaraRichTextTheme(): RichTextTheme {
    val accent = Awara.colors.accent
    val typography = Awara.typography
    return remember(accent, typography) {
        RichTextTheme(
            title1 = typography.title3.toSpanStyle(),
            title2 = typography.headline.toSpanStyle(),
            title3 = typography.callout.copy(fontWeight = FontWeight.SemiBold).toSpanStyle(),
            link = SpanStyle(color = accent, fontWeight = FontWeight.SemiBold),
        )
    }
}

/**
 * 单源像素高度弹簧展开容器：
 * - 初次即为展开态时直接就位，不从 0 弹开；收起态初次展开从 0 连续增长；
 * - 展开、收起、中途反向以及已展开后内容增高或变矮均由同一弹簧平滑驱动，下方内容不跳动；
 * - 展开/收起透明度独立于高度变化，已展开态下追加回复或切换尾部状态不会让可见内容闪暗；
 * - 动画期间裁切溢出防文字重叠，展开落定后取消裁切以保留内部 48dp 外扩触控热区。
 */
@Composable
internal fun SmoothExpandableBox(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    containerModifier: @Composable () -> Modifier = { Modifier },
    content: @Composable () -> Unit,
) {
    val layoutSpec = Awara.motion.layout.spec(0.5f)
    val fadeSpec = Awara.motion.fade.spec<Float>()
    val currentExpanded by rememberUpdatedState(expanded)
    var initialized by remember { mutableStateOf(!expanded) }
    var settledExpanded by remember { mutableStateOf(expanded) }
    val measuredHeightFlow = remember { MutableStateFlow(0) }
    val animatedHeightPx = remember { Animatable(0f) }
    val visibilityAlpha = remember { Animatable(if (expanded) 1f else 0f) }

    // 高度归零且收起动画不在进行时卸载内容，避免欠阻尼微回弹闪现
    val shouldCompose = expanded || animatedHeightPx.value > 0.5f || animatedHeightPx.isRunning

    LaunchedEffect(expanded, fadeSpec) {
        if (!initialized && expanded) {
            visibilityAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        visibilityAlpha.animateTo(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = fadeSpec,
        )
    }

    LaunchedEffect(layoutSpec) {
        combine(
                snapshotFlow { currentExpanded },
                measuredHeightFlow,
            ) { isExpanded, measuredHeight ->
                isExpanded to measuredHeight
            }
            .collectLatest { (isExpanded, measuredHeight) ->
                if (isExpanded && measuredHeight == 0) return@collectLatest
                val target = if (isExpanded) measuredHeight.toFloat() else 0f
                if (!initialized) {
                    animatedHeightPx.snapTo(target)
                    initialized = true
                    settledExpanded = isExpanded
                    return@collectLatest
                }
                settledExpanded = false
                animatedHeightPx.animateTo(targetValue = target, animationSpec = layoutSpec)
                if (!isExpanded) {
                    animatedHeightPx.snapTo(0f)
                }
                settledExpanded = isExpanded && abs(animatedHeightPx.value - target) <= 1f
            }
    }

    if (!shouldCompose) {
        DisposableEffect(Unit) {
            measuredHeightFlow.value = 0
            onDispose {}
        }
        return
    }

    Layout(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (settledExpanded) Modifier else Modifier.clipToBounds())
                .then(containerModifier()),
        content = {
            Box(
                modifier =
                    Modifier.fillMaxWidth().graphicsLayer {
                        alpha = if (settledExpanded) 1f else visibilityAlpha.value.coerceIn(0f, 1f)
                    }
            ) {
                content()
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minHeight = 0))
        val fullHeight = placeable.height
        if (measuredHeightFlow.value != fullHeight) {
            measuredHeightFlow.value = fullHeight
        }
        // 不把高度钳制到新 fullHeight，确保已展开状态下内容变矮（如删除回复或错态切回加载中）也能平滑收缩
        val displayHeight =
            when {
                !initialized && expanded -> fullHeight
                settledExpanded && abs(animatedHeightPx.value - fullHeight) <= 1f -> fullHeight
                else -> animatedHeightPx.value.roundToInt().coerceAtLeast(0)
            }
        layout(placeable.width, displayHeight) {
            if (displayHeight > 0) {
                placeable.placeRelative(0, 0)
            }
        }
    }
}

/**
 * 对外保持 [visualWidth] × [visualHeight] 的视觉占位，内部居中放置至少 48×48dp 的实际可点容器。
 */
@Composable
internal fun ExpandedTouchContainer(
    visualWidth: Dp,
    visualHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(modifier = modifier, content = content) { measurables, constraints ->
        // 放开宽高上限，避免父级紧约束把内部 48dp 触控热区压扁
        val placeable = measurables.first().measure(Constraints())
        val width = visualWidth.roundToPx().coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = visualHeight.roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            placeable.placeRelative(
                x = (width - placeable.width) / 2,
                y = (height - placeable.height) / 2,
            )
        }
    }
}
