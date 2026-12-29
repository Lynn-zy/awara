package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.GenericShape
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import me.rerere.awara.ui.style.Awara

/**
 * 单源像素高度弹簧展开容器：
 * - 初次即为展开态时直接就位，不从 0 弹开；收起态初次展开从 0 连续增长；
 * - 展开、收起、中途反向以及已展开后内容增高或变矮均由同一弹簧平滑驱动，打断时衔接当前速度，下方内容不跳动；
 * - 展开/收起透明度独立于高度变化，已展开态下追加回复或切换尾部状态不会让可见内容闪暗；
 * - 放置阶段按当帧可见高度即时决定裁剪，内容变高首帧无溢出，展开落定后不裁剪以保留内部 48dp 外扩触控热区。
 *
 * @param expanded 当前是否应处于展开态
 * @param modifier 作用于外层裁剪布局的修饰符
 * @param containerModifier 附加在随高度变化的外层容器上的修饰符（如评论回复区的左侧连接竖线）
 * @param content 待展开与收起的内容子树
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

    LaunchedEffect(fadeSpec) {
        snapshotFlow { currentExpanded }
            .distinctUntilChanged()
            .collect { isExpanded ->
                val targetAlpha = if (isExpanded) 1f else 0f
                if (abs(visibilityAlpha.value - targetAlpha) <= 0.001f && !visibilityAlpha.isRunning) {
                    return@collect
                }
                launch {
                    visibilityAlpha.animateTo(
                        targetValue = targetAlpha,
                        animationSpec = fadeSpec,
                    )
                }
            }
    }

    LaunchedEffect(layoutSpec) {
        var generation = 0
        combine(
                snapshotFlow { currentExpanded },
                measuredHeightFlow,
            ) { isExpanded, measuredHeight ->
                // 收起态忽略子树卸载时的高度清零，避免重复触发 animateTo(0f) 令子树闪挂一帧
                if (isExpanded) true to measuredHeight else false to 0
            }
            .distinctUntilChanged()
            .collect { (isExpanded, measuredHeight) ->
                if (isExpanded && measuredHeight == 0) return@collect
                val target = if (isExpanded) measuredHeight.toFloat() else 0f
                if (!initialized) {
                    animatedHeightPx.snapTo(target)
                    initialized = true
                    settledExpanded = isExpanded
                    return@collect
                }
                if (abs(animatedHeightPx.value - target) <= 0.5f && !animatedHeightPx.isRunning) {
                    settledExpanded = isExpanded
                    return@collect
                }
                val currentGeneration = ++generation
                settledExpanded = false
                // 不提前 cancel 旧动画，让新 animateTo 读到当前速度并由 Animatable 内部互斥无缝接管
                launch {
                    animatedHeightPx.animateTo(targetValue = target, animationSpec = layoutSpec)
                    if (currentGeneration != generation) return@launch
                    if (!isExpanded) {
                        animatedHeightPx.snapTo(0f)
                    }
                    settledExpanded = isExpanded && abs(animatedHeightPx.value - target) <= 1f
                }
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
        modifier = modifier.fillMaxWidth().then(containerModifier()),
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
                placeable.placeRelativeWithLayer(0, 0) {
                    val shouldClip = displayHeight < fullHeight
                    clip = shouldClip
                    shape =
                        if (shouldClip) {
                            GenericShape { size, _ ->
                                addRect(Rect(0f, 0f, size.width, displayHeight.toFloat()))
                            }
                        } else {
                            RectangleShape
                        }
                }
            }
        }
    }
}
