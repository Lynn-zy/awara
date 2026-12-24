package me.rerere.awara.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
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

private const val PAGE_MILLIS = 300
private const val POP_FADE_MILLIS = 100
private const val PAGE_SHIFT_PX = 1000

/** 手势返回从头走到尾的时长，其中拖动最多占 [PREVIEW_TIMELINE_SHARE] */
private const val GESTURE_MILLIS = 400
private const val PREVIEW_SCALE = 0.9f
private val PREVIEW_SHIFT = 18.dp
private val LEAVE_SHIFT = 64.dp
private const val LEAVE_SCALE = 0.92f

/** 离开走到四分之三时已经完全透明，最后一段不留残影 */
private const val LEAVE_FADE_SPEED = 1.35f

/** 减少动态效果时，拖到底当前页还剩多少不透明度 */
private const val REDUCED_PREVIEW_ALPHA = 0.75f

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
    RelayedBackGestures {
        NavHost(
            navController = navController,
            startDestination = startRoute,
            // 防止夜间模式下切换页面闪白屏
            modifier = modifier.background(MaterialTheme.colorScheme.background),
            enterTransition = {
                val fade = fadeIn(animationSpec = tween(PAGE_MILLIS))
                if (reducedMotion) fade
                else slideInVertically(tween(PAGE_MILLIS)) { PAGE_SHIFT_PX } + fade
            },
            exitTransition = { fadeOut(animationSpec = tween(PAGE_MILLIS)) },
            popEnterTransition = { fadeIn(animationSpec = tween(PAGE_MILLIS)) },
            popExitTransition = {
                val fade = fadeOut(animationSpec = tween(POP_FADE_MILLIS))
                if (reducedMotion) fade
                else slideOutVertically(tween(PAGE_MILLIS)) { PAGE_SHIFT_PX } + fade
            },
            // 手势返回时两页都由 BackPreviewFrame 来画，这里只让当前页留到动画结束
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.KeepUntilTransitionsFinished },
            builder = pages,
        )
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
    composable(route, arguments) { entry -> BackPreviewFrame { content(entry) } }
}

/**
 * 手势返回走到了哪一步。
 *
 * @property preview 预览的程度，0 是原样，1 是手指拖到底
 * @property leave 松手后离开的程度，1 是完全离开；拖动和取消时一直是 0
 * @property previewed 手指拖动过，已经看得到预览
 */
private class BackPose(val preview: Float, val leave: Float, val previewed: Boolean) {
    /** 没有预览时，松手后过了多久 */
    val leaveMillis
        get() = leave * GESTURE_MILLIS
}

/**
 * 由转场的时间线算出这一刻的画面。
 *
 * 拖动时时间线跟着手指，松手离开时从 [reached] 走到 1，取消时退回 0。
 *
 * @param timeline 时间线走到的位置，0–1
 * @param reached 手指最后把时间线拖到的位置，最多到 [PREVIEW_TIMELINE_SHARE]
 * @param dragging 手指还没有松开
 */
private fun backPose(timeline: Float, reached: Float, dragging: Boolean): BackPose =
    BackPose(
        preview = (if (dragging) reached else minOf(timeline, reached)) / PREVIEW_TIMELINE_SHARE,
        leave = if (dragging || timeline <= reached) 0f else (timeline - reached) / (1f - reached),
        previewed = reached / PREVIEW_TIMELINE_SHARE > 0.01f,
    )

/**
 * 手势返回时一页的画法。
 *
 * 有的手机只报告手势的开始和结束，中间的进度一直是 0。这时没有预览可以接着播，松手后和按返回按钮画得一样。
 */
@Composable
private fun AnimatedContentScope.BackPreviewFrame(content: @Composable () -> Unit) {
    val dispatcher =
        checkNotNull(LocalNavigationEventDispatcherOwner.current) { "没有返回事件的分发器" }
            .navigationEventDispatcher
    val gesture by dispatcher.transitionState.collectAsState()
    val finger = (gesture as? NavigationEventTransitionState.InProgress)?.latestEvent
    val leaving = transition.targetState == EnterExitState.PostExit
    val moving = transition.currentState != transition.targetState
    // 普通进出的途中也可能开始返回手势，只有手势发起的转场才用这里的画法
    val byGesture = remember(transition.targetState) { finger != null }
    // 松手后手势已经结束，页面还在动，要记住手指最后走到了哪里
    var lastFinger by remember { mutableStateOf<NavigationEvent?>(null) }
    LaunchedEffect(finger, moving) {
        if (!moving) lastFinger = null else if (finger != null) lastFinger = finger
    }
    val hidden by
        transition.animateFloat(
            transitionSpec = {
                if (byGesture) tween(GESTURE_MILLIS, easing = LinearEasing) else snap()
            },
            label = "back_gesture",
        ) {
            if (it == EnterExitState.Visible) 0f else 1f
        }
    val event = finger ?: lastFinger
    val look =
        if (event == null || !moving || !byGesture) {
            Modifier
        } else {
            val timeline = if (leaving) hidden else 1f - hidden
            val pose = backPose(timeline, event.progress, dragging = finger != null)
            if (leaving) Modifier.leavingPage(pose, event.swipeEdge) else Modifier.revealedPage(pose)
        }
    Box(Modifier.fillMaxSize().then(look)) { SystemBackGestures(content) }
}

/** 要离开的那一页：跟着手指缩成圆角卡片，松手后继续往外移并淡出。 */
@Composable
private fun Modifier.leavingPage(pose: BackPose, swipeEdge: Int): Modifier {
    val reducedMotion = Awara.motion.reduced
    val corner = Awara.shapes.sheet
    return graphicsLayer {
        if (!pose.previewed) {
            alpha = 1f - popEasing(pose.leaveMillis / POP_FADE_MILLIS)
            if (!reducedMotion) {
                translationY = PAGE_SHIFT_PX * popEasing(pose.leaveMillis / PAGE_MILLIS)
            }
            return@graphicsLayer
        }
        val fade = (1f - pose.leave * LEAVE_FADE_SPEED).coerceAtLeast(0f)
        if (reducedMotion) {
            alpha = fade * lerp(1f, REDUCED_PREVIEW_ALPHA, pose.preview)
            return@graphicsLayer
        }
        val out = LinearOutSlowInEasing.transform(pose.leave)
        val direction = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1 else 1
        alpha = fade
        scaleX = lerp(1f, PREVIEW_SCALE, pose.preview) * lerp(1f, LEAVE_SCALE, out)
        scaleY = scaleX
        translationX = direction * (PREVIEW_SHIFT * pose.preview + LEAVE_SHIFT * out).toPx()
        shape = RoundedCornerShape(corner * maxOf(pose.preview, pose.leave))
        clip = true
    }
}

/** 露出来的上一页：预览时盖着遮罩，松手后遮罩退掉。 */
@Composable
private fun Modifier.revealedPage(pose: BackPose): Modifier {
    if (!pose.previewed) {
        return graphicsLayer { alpha = popEasing(pose.leaveMillis / PAGE_MILLIS) }
    }
    val scrim = Awara.colors.scrim
    return drawWithContent {
        drawContent()
        drawRect(scrim, alpha = PREVIEW_SCRIM * (1f - pose.leave))
    }
}

private fun popEasing(fraction: Float) = FastOutSlowInEasing.transform(fraction.coerceAtMost(1f))
