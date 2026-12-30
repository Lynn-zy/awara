package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

/** 小距离快速向下甩动的最小速度阈值（dp/s），保证全屏表单短距快甩同样干脆关闭。 */
private val SHEET_MIN_FLICK_VELOCITY = 650.dp

/** 底部抽屉向下延伸的背景余量，防止弹簧轻微回弹或向上轻拉时露底缝。 */
private val SHEET_BOTTOM_SKIRT_HEIGHT = 64.dp

/** 抽屉与全屏表单在紧凑高度下至少要留给正文输入行的可见高度。 */
private val SHEET_MIN_VISIBLE_BODY_HEIGHT = 104.dp

/**
 * 抽屉与全屏表单外壳的物理行为与表面形态配置。
 */
@Immutable
internal data class SheetWindowConfig(
    val allowUpwardRubberBand: Boolean,
    val dismissOnScrimTap: Boolean,
    val dismissOnBackPress: Boolean,
    val clampTopOvershoot: Boolean,
    val containerColor: Color,
    val topCornerRadius: Dp,
    val liftedContainerColor: Color = containerColor,
    val liftedTopCornerRadius: Dp = topCornerRadius,
    val liftRange: Dp = 56.dp,
    val drawBottomSkirt: Boolean = false,
)

/**
 * 底部抽屉与全屏表单共用的浮层外壳：管理挂载生命周期、暗幕联动、弹簧开合、拖拽打断与减动效淡入淡出。
 *
 * @param visible 是否展示浮层
 * @param onDismissRequest 请求关闭浮层的回调
 * @param config 抽屉表面形态与拖拽物理配置
 * @param viewportInsetsModifier 应用于抽屉可视区域的系统栏与软键盘 Insets 修饰符
 * @param sheetModifier 应用于抽屉面板容器的修饰符（宽度、语义等）
 * @param snackbarHost 可选叠加在抽屉窗口顶层的提示条槽位
 * @param content 抽屉内部布局，提供拖拽控制器与统一关闭回调
 */
@Composable
internal fun AwaraSheetWindowHost(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    config: SheetWindowConfig,
    viewportInsetsModifier: Modifier = Modifier,
    sheetModifier: Modifier = Modifier,
    snackbarHost: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(controller: SheetDragController, close: () -> Unit) -> Unit,
) {
    var isRendered by remember { mutableStateOf(visible) }
    if (visible) isRendered = true
    if (!isRendered) return

    val currentKeyboardController by rememberUpdatedState(LocalSoftwareKeyboardController.current)
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentVisible by rememberUpdatedState(visible)
    // 所有关闭入口（拖拽松手、点遮罩、系统返回、无障碍操作）共享可见态守卫，防止并发重复回调
    val closeWithKeyboardHide = remember {
        {
            if (currentVisible) {
                currentKeyboardController?.hide()
                currentOnDismiss()
            }
        }
    }

    val density = LocalDensity.current
    val minFlickVelocityPx = with(density) { SHEET_MIN_FLICK_VELOCITY.toPx() }
    val liftRangePx = with(density) { config.liftRange.toPx() }.coerceAtLeast(1f)
    val skirtHeightPx = with(density) { SHEET_BOTTOM_SKIRT_HEIGHT.toPx() }

    val controller =
        remember(config.allowUpwardRubberBand, minFlickVelocityPx) {
            SheetDragController(
                allowUpwardRubberBand = config.allowUpwardRubberBand,
                minFlickVelocityPx = minFlickVelocityPx,
                onDismiss = closeWithKeyboardHide,
            )
        }

    val motion = Awara.motion
    val reduced = motion.reduced
    val settleSpec =
        remember(motion.sheet, motion.fade, reduced) {
            if (reduced) motion.fade.spec(OVERLAY_PROGRESS_THRESHOLD)
            else motion.sheet.spec(OVERLAY_PROGRESS_THRESHOLD)
        }

    controller.openProgress.SettleEffect(
        spec = settleSpec,
        onSettled = { if (!visible) isRendered = false },
    ) {
        if (visible) 1f else 0f
    }

    LaunchedEffect(visible) {
        if (!visible) currentKeyboardController?.hide()
    }

    val closeDescription = stringResource(R.string.close_sheet)

    AwaraOverlayDialog(
        interactive = visible,
        onDismissRequest = {
            if (config.dismissOnBackPress) closeWithKeyboardHide()
        },
        dismissOnBackPress = config.dismissOnBackPress,
    ) {
        Box(modifier = Modifier.fillMaxSize().ignoreOverlayTouches(!visible)) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = controller.openProgress.value.coerceIn(0f, 1f) }
                        .background(Awara.colors.scrim)
                        .then(
                            if (config.dismissOnScrimTap) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures { closeWithKeyboardHide() }
                                }
                            } else {
                                Modifier
                            }
                        )
            )
            Box(modifier = Modifier.fillMaxSize().then(viewportInsetsModifier)) {
                SheetSurfaceWrapper(
                    controller = controller,
                    reduced = reduced,
                    config = config,
                    liftRangePx = liftRangePx,
                    skirtHeightPx = skirtHeightPx,
                    modifier =
                        sheetModifier
                            .align(Alignment.BottomCenter)
                            .semantics {
                                dismiss(label = closeDescription) {
                                    closeWithKeyboardHide()
                                    true
                                }
                            },
                ) {
                    content(controller, closeWithKeyboardHide)
                }
            }
            if (snackbarHost != null) {
                // 抽屉拥有独立窗口，重置页面级底栏避让基准，由提示条自身对齐系统导航栏与软键盘
                CompositionLocalProvider(LocalAwaraSnackbarBaseClearance provides null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        snackbarHost()
                    }
                }
            }
        }
    }
}

/**
 * 底部抽屉与全屏表单共用的三段式内容排布（顶栏 + 可滚主体 + 可选底部操作栏）。
 *
 * 高度紧缩（如横屏弹出软键盘）时优先保证主体输入行可见，底栏与顶栏依次让位且不重建主体子树。
 *
 * @param controller 垂直拖拽控制器，用于串联内部嵌套滚动与底栏拖拽关闭
 * @param scrollable 内容区是否由外壳提供纵向滚动；内部已含 `LazyColumn` 等滚动容器时传 false
 * @param fillBodyHeight 内容区是否撑满剩余视口高度（全屏表单为 true，底部抽屉自适应为 false）
 * @param noFooterBottomPadding 无底栏时的底部内边距
 * @param topPaddingWhenHeaderHidden 顶栏在紧凑高度让位隐藏时主体顶部保留的安全距离
 * @param footerDownwardOnlyDrag 底栏拖拽是否仅接受向下方向
 * @param header 顶栏或抓手标题区
 * @param footer 可选固定底部操作栏；软键盘弹出时紧贴键盘上沿
 * @param content 抽屉或表单主体内容
 */
@Composable
internal fun AwaraSheetScaffoldContent(
    controller: SheetDragController,
    scrollable: Boolean,
    fillBodyHeight: Boolean,
    noFooterBottomPadding: Dp,
    topPaddingWhenHeaderHidden: Dp,
    footerDownwardOnlyDrag: Boolean,
    header: @Composable () -> Unit,
    footer: (@Composable RowScope.() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = Awara.spacing
    val scrollState = rememberScrollState()
    OverlayHeaderBodyFooterLayout(
        minBodyHeight = SHEET_MIN_VISIBLE_BODY_HEIGHT,
        fillBodyHeight = fillBodyHeight,
        modifier = if (fillBodyHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
        topPaddingWhenHeaderHidden = topPaddingWhenHeaderHidden,
        bottomPaddingWhenFooterHidden = 8.dp,
        header = header,
        body = {
            val bodyModifier =
                Modifier.fillMaxWidth()
                    .nestedScroll(controller.nestedScrollConnection)
                    .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                    .then(
                        if (footer == null) {
                            Modifier.windowInsetsPadding(
                                    WindowInsets.navigationBars.exclude(WindowInsets.ime)
                                )
                                .padding(bottom = noFooterBottomPadding)
                        } else {
                            Modifier
                        }
                    )
            Column(modifier = bodyModifier, content = content)
        },
        footer =
            footer?.let { footerContent ->
                {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .sheetVerticalDragHandle(
                                    controller = controller,
                                    acceptsDownwardOnly = footerDownwardOnlyDrag,
                                )
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars.exclude(WindowInsets.ime)
                                )
                                .padding(horizontal = spacing.pageEdge, vertical = spacing.content),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = footerContent,
                    )
                }
            },
    )
}

@Composable
private fun BoxScope.SheetSurfaceWrapper(
    controller: SheetDragController,
    reduced: Boolean,
    config: SheetWindowConfig,
    liftRangePx: Float,
    skirtHeightPx: Float,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hasDynamicLift =
        !reduced &&
            (config.liftedContainerColor != config.containerColor ||
                config.liftedTopCornerRadius != config.topCornerRadius)
    val restShape =
        remember(config.topCornerRadius) {
            RoundedCornerShape(
                topStart = config.topCornerRadius.coerceAtLeast(0.dp),
                topEnd = config.topCornerRadius.coerceAtLeast(0.dp),
            )
        }
    val liftedShape =
        remember(config.liftedTopCornerRadius) {
            RoundedCornerShape(
                topStart = config.liftedTopCornerRadius.coerceAtLeast(0.dp),
                topEnd = config.liftedTopCornerRadius.coerceAtLeast(0.dp),
            )
        }

    fun currentLift(): Float =
        if (hasDynamicLift) (controller.offsetPx / liftRangePx).coerceIn(0f, 1f) else 0f

    fun currentSurfaceColor(lift: Float): Color =
        if (lift == 0f) config.containerColor
        else lerp(config.containerColor, config.liftedContainerColor, lift)

    // 位置、圆角与抬升底色全部在 graphicsLayer / drawBehind 绘制阶段读取，拖拽与弹簧期间零重组
    Column(
        modifier =
            modifier
                .onSizeChanged { controller.heightPx = it.height }
                .then(if (reduced) Modifier else Modifier.catchesMovingSheet(controller))
                .graphicsLayer {
                    val progress = controller.openProgress.value
                    if (reduced) {
                        translationY = 0f
                        alpha = progress.coerceIn(0f, 1f)
                    } else {
                        val rawFraction = 1f - progress
                        val fraction =
                            if (config.clampTopOvershoot) rawFraction.coerceAtLeast(0f) else rawFraction
                        translationY = fraction * size.height
                        alpha = 1f
                    }
                    controller.renderedTranslationY = translationY
                }
                .then(
                    if (config.drawBottomSkirt) {
                        Modifier.drawBehind {
                            drawRect(
                                color = currentSurfaceColor(currentLift()),
                                topLeft = Offset(0f, size.height - 1f),
                                size = Size(size.width, skirtHeightPx + 1f),
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    val lift = currentLift()
                    shape =
                        when {
                            lift <= 0f -> restShape
                            lift >= 1f -> liftedShape
                            else -> {
                                val radius =
                                    (config.topCornerRadius +
                                            (config.liftedTopCornerRadius - config.topCornerRadius) *
                                                lift)
                                        .coerceAtLeast(0.dp)
                                RoundedCornerShape(topStart = radius, topEnd = radius)
                            }
                        }
                    clip = true
                }
                .drawBehind { drawRect(color = currentSurfaceColor(currentLift())) }
                .blockBackgroundTap(),
        content = content,
    )
}
