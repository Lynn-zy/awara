package me.rerere.awara.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.LocalOwnersProvider
import androidx.navigation.createGraph
import androidx.navigation.get
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import me.rerere.awara.ui.component.awara.LocalIsCurrentPage
import me.rerere.awara.ui.component.image.ImagePreviewHost
import me.rerere.awara.ui.style.Awara

/** 推入时下面那一页错开屏宽的多少 */
private const val PARALLAX = 0.24f

/** 盖在下面那一页上的遮罩，相对浮层遮罩的浓度 */
private const val PAGE_SCRIM = 0.4f
private val PAGE_ELEVATION = 8.dp

/** 推开到三成以内时完全不透明，再往外才变淡 */
private const val ASIDE_FADE_SPEED = 1.4f
private const val PREVIEW_SCALE = 0.9f
private val PREVIEW_SHIFT = 18.dp

/** 预览到底时，下面那一页的遮罩还剩多少 */
private const val PREVIEW_SCRIM_LEFT = 0.35f

private const val LEAVE_SCALE = 0.92f
private val LEAVE_SHIFT = 64.dp

/** 离开走到四分之三时已经完全透明 */
private const val LEAVE_FADE_SPEED = 1.35f

/** 减少动态效果时，预览到底当前页还剩多少不透明度 */
private const val REDUCED_PREVIEW_ALPHA = 0.75f

/**
 * 应用的页面容器：页面进出的转场，以及返回手势进行中的预览。曲线和取值照 Material 3 原型。
 *
 * 打开页面时从侧面推进来，下面那一页错开一点并变暗，返回时反过来。
 * 拖动返回时当前页跟着手指缩小，露出上一页；松手离开，拖回去取消。走到一半随时可以换方向。
 *
 * @param startRoute 首页的路由
 * @param pages 用 [page] 逐个声明页面
 */
@Composable
internal fun PageNavHost(
    navController: NavHostController,
    startRoute: String,
    modifier: Modifier = Modifier,
    pages: NavGraphBuilder.() -> Unit,
) {
    val navigator =
        remember(navController) {
            PageNavigator().also(navController.navigatorProvider::addNavigator)
        }
    navController.setViewModelStore(checkNotNull(LocalViewModelStoreOwner.current).viewModelStore)
    navController.graph =
        remember(navController) { navController.createGraph(startRoute, builder = pages) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        navController.setLifecycleOwner(lifecycleOwner)
        onDispose {}
    }

    val motion = Awara.motion
    val spring = if (motion.reduced) motion.fade else motion.page
    val scope = rememberCoroutineScope()
    val stage = remember(navigator) { PageStage(navigator, scope, spring::spec) }
    SideEffect { stage.spec = spring::spec }
    LaunchedEffect(stage) { navigator.backStack.collect { stage.sync() } }
    DisposableEffect(stage) { onDispose { navigator.finishAll() } }
    HandleBack(stage, navigator, goBack = { navController.popBackStack() })

    val savedStates = rememberSaveableStateHolder()
    // 防止夜间模式下切换页面闪白屏
    Box(modifier.background(MaterialTheme.colorScheme.background)) {
        for (page in stage.visiblePages) {
            key(page.id) {
                Box(Modifier.fillMaxSize().drawnBy(stage, page).ignoreTouches(page.isLeaving)) {
                    page.entry.LocalOwnersProvider(savedStates) {
                        CompositionLocalProvider(LocalIsCurrentPage provides stage.isCurrent(page)) {
                            ImagePreviewHost {
                                (page.entry.destination as PageNavigator.Page).content(page.entry)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 接系统的返回。放在页面内容之前，页面里自己拦截返回的才会排在前面。 */
@Composable
private fun HandleBack(stage: PageStage, navigator: PageNavigator, goBack: () -> Unit) {
    val dispatcher =
        checkNotNull(LocalNavigationEventDispatcherOwner.current) { "没有返回事件的分发器" }
            .navigationEventDispatcher
    val handler = remember(stage) {
        PageBackHandler(stage, canGoBack = { navigator.backStack.value.size > 1 }, goBack)
    }
    DisposableEffect(dispatcher, handler) {
        dispatcher.addHandler(handler)
        onDispose(handler::remove)
    }
    val backStack by navigator.backStack.collectAsState()
    val canGoBack = backStack.size > 1
    LifecycleStartEffect(handler, canGoBack) {
        handler.isBackEnabled = canGoBack
        onStopOrDispose { handler.isBackEnabled = false }
    }
}

/**
 * 声明一个页面。
 *
 * @param route 路由模板
 * @param arguments 路由里的参数
 * @param content 页面内容，参数是它在返回栈里的条目
 */
internal fun NavGraphBuilder.page(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    val page = PageNavigator.Page(provider[PageNavigator::class], content)
    page.route = route
    arguments.forEach { (name, argument) -> page.addArgument(name, argument) }
    addDestination(page)
}

/** 按 [page] 和它上面那一页此刻的状态来画。 */
@Composable
private fun Modifier.drawnBy(stage: PageStage, page: PageMotion): Modifier {
    val reducedMotion = Awara.motion.reduced
    val corner = Awara.shapes.sheet
    val scrim = Awara.colors.scrim
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return layout { measurable, constraints ->
            val content = measurable.measure(constraints)
            layout(content.width, content.height) {
                // 完全看不见的页面不摆出来，免得挡住下面那一页的点按
                if (page.opacity(reducedMotion) > 0f) content.place(0, 0)
            }
        }
        .graphicsLayer {
            alpha = page.opacity(reducedMotion)
            if (reducedMotion) return@graphicsLayer

            val dragged = if (page.swipeEdge == NavigationEvent.EDGE_RIGHT) -1 else 1
            translationX =
                forward * size.width * (page.aside.value.coerceAtLeast(0f) - stage.shift(page)) +
                    dragged *
                        (PREVIEW_SHIFT * page.preview + LEAVE_SHIFT * page.leave.value).toPx()
            scaleX =
                lerp(1f, PREVIEW_SCALE, page.preview) * lerp(1f, LEAVE_SCALE, page.leave.value)
            scaleY = scaleX
            shape = RoundedCornerShape(corner * maxOf(page.preview, page.leave.value))
            clip = page.preview > 0f
            if (page.aside.value > 0f || page.preview > 0f) {
                shadowElevation = PAGE_ELEVATION.toPx() * alpha
            }
        }
        .drawWithContent {
            drawContent()
            if (!reducedMotion) drawRect(scrim, alpha = stage.dim(page))
        }
}

/** 正在离开的页面不再接收点按，免得它的菜单弹在露出来的页面上。 */
private fun Modifier.ignoreTouches(ignores: Boolean): Modifier =
    if (!ignores) {
        this
    } else {
        pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
    }

private fun PageMotion.opacity(reducedMotion: Boolean): Float {
    val opacity =
        if (reducedMotion) {
            (1f - aside.value) * lerp(1f, REDUCED_PREVIEW_ALPHA, preview) * (1f - leave.value)
        } else {
            ((1f - aside.value) * ASIDE_FADE_SPEED).coerceAtMost(1f) *
                (1f - leave.value * LEAVE_FADE_SPEED)
        }
    return opacity.coerceIn(0f, 1f)
}

/** [page] 因为上面有页面而错开了屏宽的多少 */
private fun PageStage.shift(page: PageMotion): Float =
    PARALLAX * strongest(page) { (1f - it.aside.value) * it.parallax }

/** [page] 因为上面有页面而盖上的遮罩有多浓 */
private fun PageStage.dim(page: PageMotion): Float =
    PAGE_SCRIM *
        strongest(page) {
            (1f - it.aside.value) *
                lerp(1f, PREVIEW_SCRIM_LEFT, it.preview) *
                (1f - it.leave.value)
        }

/** 上面同时有几页时听影响最大的，其中一页收走时才不会跳 */
private fun PageStage.strongest(page: PageMotion, effect: (PageMotion) -> Float): Float =
    (above(page).maxOfOrNull(effect) ?: 0f).coerceIn(0f, 1f)
