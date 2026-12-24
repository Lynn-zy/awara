package me.rerere.awara.ui

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.unveilIn
import androidx.compose.animation.veilOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigationevent.NavigationEvent
import me.rerere.awara.ui.style.Awara

/** 下面那一页错开屏宽的多少 */
private const val PARALLAX = 0.24f

/** 盖在下面那一页上的遮罩，相对浮层遮罩的浓度 */
private const val PAGE_SCRIM = 0.4f
private val PAGE_ELEVATION = 8.dp

/** 手势返回的时间线从头到尾的时长，其中拖动最多占 [PREVIEW_TIMELINE_SHARE] */
private const val GESTURE_MILLIS = 400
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
private const val REDUCED_LEAVE_MILLIS = 100f

/**
 * 应用的页面容器：页面进出的转场，以及返回手势进行中的预览。曲线和取值照 Material 3 原型。
 *
 * 打开页面时从侧面推进来，下面那一页错开一点并变暗，返回时反过来。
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
    val motion = Awara.motion
    val slide = motion.page.spec(IntOffset.VisibilityThreshold)
    val veil = motion.page.spec<Color>()
    val veilColor = Awara.colors.scrim.let { it.copy(alpha = it.alpha * PAGE_SCRIM) }
    val crossfade = motion.fade.spec<Float>()
    RelayedBackGestures {
        NavHost(
            navController = navController,
            startDestination = startRoute,
            // 防止夜间模式下切换页面闪白屏
            modifier = modifier.background(MaterialTheme.colorScheme.background),
            enterTransition = {
                if (motion.reduced) fadeIn(crossfade)
                else
                    slideIntoContainer(SlideDirection.Start, slide) +
                        fadeIn(tween(130, easing = LinearEasing))
            },
            exitTransition = {
                if (motion.reduced) fadeOut(crossfade)
                else
                    slideOutOfContainer(SlideDirection.Start, slide) { (it * PARALLAX).toInt() } +
                        veilOut(veil, veilColor)
            },
            popEnterTransition = {
                if (motion.reduced) fadeIn(crossfade)
                else
                    slideIntoContainer(SlideDirection.End, slide) { (it * PARALLAX).toInt() } +
                        unveilIn(veil, veilColor)
            },
            popExitTransition = {
                if (motion.reduced) fadeOut(crossfade)
                else
                    slideOutOfContainer(SlideDirection.End, slide) +
                        fadeOut(tween(200, delayMillis = 60, easing = EaseOutQuad))
            },
            // 手势返回时两页都由 PageFrame 来画，这里只让当前页留到动画结束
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
    composable(route, arguments) { entry -> PageFrame { content(entry) } }
}

/**
 * 手势返回走到了哪一步。
 *
 * @property preview 预览的程度，0 是原样，1 是到底
 * @property leave 松手后离开的程度，1 是完全离开；拖动和取消时一直是 0
 * @property leaveMillis 松手后过了多久
 */
private class BackPose(val preview: Float, val leave: Float, val leaveMillis: Float)

/**
 * 由转场的时间线算出这一刻的画面。
 *
 * 拖动时时间线停在手指的位置，松手离开时从那里匀速走到 1，取消时退回 0。
 * 离开用 [spring] 的曲线，接着手指松开时的速度往外走。
 *
 * @param timeline 时间线走到的位置，0–1
 */
private fun BackGesture.poseAt(timeline: Float, spring: FiniteAnimationSpec<Float>): BackPose {
    if (isDragging) return BackPose(preview, leave = 0f, leaveMillis = 0f)
    val reached = preview * PREVIEW_TIMELINE_SHARE
    if (timeline <= reached) return BackPose(timeline / PREVIEW_TIMELINE_SHARE, 0f, 0f)
    val leaveMillis = (timeline - reached) * GESTURE_MILLIS
    val leave =
        TargetBasedAnimation(spring, Float.VectorConverter, 0f, 1f, releaseVelocity)
            .getValueFromNanos((leaveMillis * 1_000_000).toLong())
    return BackPose(preview, leave.coerceIn(0f, 1f), leaveMillis)
}

/** 每一页外面的一层：进出时画边缘的阴影，手势返回时画预览。 */
@Composable
private fun AnimatedContentScope.PageFrame(content: @Composable () -> Unit) {
    val gesture = LocalBackGesture.current
    val leaving = transition.targetState == EnterExitState.PostExit
    val moving = transition.currentState != transition.targetState
    // 普通进出的途中也可能开始返回手势，只有手势发起的转场才画预览
    val byGesture = remember(transition.targetState) { gesture.isDragging }
    val hidden by
        transition.animateFloat(
            transitionSpec = {
                if (byGesture) tween(GESTURE_MILLIS, easing = LinearEasing) else snap()
            },
            label = "back_gesture",
        ) {
            if (it == EnterExitState.Visible) 0f else 1f
        }
    val look =
        when {
            !moving -> Modifier
            !byGesture ->
                if (Awara.motion.reduced) Modifier
                else Modifier.graphicsLayer { shadowElevation = PAGE_ELEVATION.toPx() }
            else -> {
                val timeline = if (leaving) hidden else 1f - hidden
                val pose = gesture.poseAt(timeline, Awara.motion.page.spec())
                if (leaving) Modifier.leavingPage(pose, gesture.swipeEdge)
                else Modifier.revealedPage(pose)
            }
        }
    Box(Modifier.fillMaxSize().then(look)) { SystemBackGestures(content) }
}

/** 要离开的那一页：跟着手指缩成圆角卡片，松手后继续往外移并淡出。 */
@Composable
private fun Modifier.leavingPage(pose: BackPose, swipeEdge: Int): Modifier {
    val reducedMotion = Awara.motion.reduced
    val corner = Awara.shapes.sheet
    return graphicsLayer {
        if (reducedMotion) {
            val left = (1f - pose.leaveMillis / REDUCED_LEAVE_MILLIS).coerceAtLeast(0f)
            alpha = left * lerp(1f, REDUCED_PREVIEW_ALPHA, pose.preview)
            return@graphicsLayer
        }
        val direction = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1 else 1
        alpha = (1f - pose.leave * LEAVE_FADE_SPEED).coerceAtLeast(0f)
        scaleX = lerp(1f, PREVIEW_SCALE, pose.preview) * lerp(1f, LEAVE_SCALE, pose.leave)
        scaleY = scaleX
        translationX =
            direction * (PREVIEW_SHIFT * pose.preview + LEAVE_SHIFT * pose.leave).toPx()
        shape = RoundedCornerShape(corner * maxOf(pose.preview, pose.leave))
        clip = true
        shadowElevation = PAGE_ELEVATION.toPx() * alpha
    }
}

/** 露出来的上一页：遮罩随着预览变淡，松手后退掉。 */
@Composable
private fun Modifier.revealedPage(pose: BackPose): Modifier {
    val scrim = Awara.colors.scrim
    return drawWithContent {
        drawContent()
        val strength = lerp(1f, PREVIEW_SCRIM_LEFT, pose.preview) * (1f - pose.leave)
        drawRect(scrim, alpha = PAGE_SCRIM * strength)
    }
}
