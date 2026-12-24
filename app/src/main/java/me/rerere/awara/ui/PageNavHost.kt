package me.rerere.awara.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import me.rerere.awara.ui.style.Awara

private const val PREVIEW_MILLIS = 300
private const val PREVIEW_SCALE = 0.9f
private val PREVIEW_SHIFT = 18.dp

/** 上一页刚露出来时的遮罩，相对浮层遮罩的浓度 */
private const val PREVIEW_SCRIM = 0.4f

/**
 * 应用的页面容器：页面进出的转场，以及返回手势进行中的预览。
 *
 * 拖动返回时当前页跟着手指缩小，露出上一页；松手离开，拖回去取消。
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
    val reducedMotion = Awara.motion.reduced
    val previewShift = with(LocalDensity.current) { PREVIEW_SHIFT.roundToPx() }
    NavHost(
        navController = navController,
        startDestination = startRoute,
        // 防止夜间模式下切换页面闪白屏
        modifier = modifier.background(MaterialTheme.colorScheme.background),
        enterTransition = {
            val fade = fadeIn(animationSpec = tween(300))
            if (reducedMotion) fade
            else slideInVertically(initialOffsetY = { 1000 }, animationSpec = tween(300)) + fade
        },
        exitTransition = { fadeOut(animationSpec = tween(300)) },
        popEnterTransition = { fadeIn(animationSpec = tween(300)) },
        popExitTransition = {
            val fade = fadeOut(animationSpec = tween(100))
            if (reducedMotion) fade
            else slideOutVertically(targetOffsetY = { 1000 }, animationSpec = tween(300)) + fade
        },
        predictivePopEnterTransition = { EnterTransition.None },
        // 手势走到哪，动画就停在哪，所以位移和缩放用匀速；淡出留在最后一段，拖动时页面一直看得清
        predictivePopExitTransition = { swipeEdge ->
            if (reducedMotion) {
                // 拖动时只略微变淡，两页叠在一起才不会看成重影
                fadeOut(
                    keyframes {
                        durationMillis = PREVIEW_MILLIS
                        0.75f at PREVIEW_MILLIS * 2 / 3 using LinearEasing
                    }
                )
            } else {
                val direction = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1 else 1
                scaleOut(tween(PREVIEW_MILLIS, easing = LinearEasing), PREVIEW_SCALE) +
                    slideOutHorizontally(tween(PREVIEW_MILLIS, easing = LinearEasing)) {
                        direction * previewShift
                    } +
                    fadeOut(tween(PREVIEW_MILLIS / 3, delayMillis = PREVIEW_MILLIS * 2 / 3))
            }
        },
        builder = pages,
    )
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
    composable(route, arguments) { entry -> BackPreviewFrame { content(entry) } }
}

/** 返回手势进行中的画法：要离开的那一页裁成圆角卡片，露出来的上一页盖一层遮罩。 */
@Composable
private fun AnimatedContentScope.BackPreviewFrame(content: @Composable () -> Unit) {
    val dispatcher =
        checkNotNull(LocalNavigationEventDispatcherOwner.current) { "没有返回事件的分发器" }
            .navigationEventDispatcher
    val gesture by dispatcher.transitionState.collectAsState()
    val gestureRunning = gesture is NavigationEventTransitionState.InProgress
    val leaving = transition.targetState == EnterExitState.PostExit
    // 松手后手势已经结束，页面还在退场，圆角要留到它消失
    var takenByGesture by remember { mutableStateOf(false) }
    LaunchedEffect(leaving, gestureRunning) {
        if (!leaving) takenByGesture = false else if (gestureRunning) takenByGesture = true
    }
    val corner by
        animateDpAsState(
            targetValue = if (takenByGesture) Awara.shapes.sheet else 0.dp,
            animationSpec = Awara.motion.fade.spec(),
            label = "back_preview_corner",
        )
    val revealing = gestureRunning && transition.currentState == EnterExitState.PreEnter
    val scrim = Awara.colors.scrim
    val scrimStrength by
        animateFloatAsState(
            targetValue = if (revealing) PREVIEW_SCRIM else 0f,
            animationSpec = Awara.motion.fade.spec(),
            label = "back_preview_scrim",
        )
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                shape = RoundedCornerShape(corner)
                clip = corner > 0.dp
            }
            .drawWithContent {
                drawContent()
                if (scrimStrength > 0f) drawRect(scrim, alpha = scrimStrength)
            }
    ) {
        content()
    }
}
