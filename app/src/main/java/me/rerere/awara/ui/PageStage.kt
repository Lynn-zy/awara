package me.rerere.awara.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavBackStackEntry
import androidx.navigationevent.NavigationEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 离终点多近算停下，按屏宽算不到半个像素 */
private const val THRESHOLD = 0.0004f

/** 一页此刻的样子。推入、返回和返回手势都只改这一份，中途换方向时从现在的位置和速度接着走。 */
@Stable
internal class PageMotion(entry: NavBackStackEntry, startsAside: Boolean) {
    val id = entry.id

    /** 同一页换了参数时，导航库会给一个 id 不变的新条目 */
    var entry by mutableStateOf(entry)

    /** 整页往侧面推开了多少，0 是原位，1 是在屏幕外 */
    val aside = Animatable(if (startsAside) 1f else 0f, THRESHOLD)

    /** 手指把它拖到了预览的哪一步，0 是原样，1 是到底 */
    var preview by mutableFloatStateOf(0f)

    /** 手势松手后离开了多少，1 是完全离开 */
    val leave = Animatable(0f, THRESHOLD)

    /** 从哪一侧拖的，取值见 [NavigationEvent] */
    var swipeEdge by mutableIntStateOf(NavigationEvent.EDGE_NONE)

    /** 停稳了，把下面的页面盖得严严实实 */
    var isCovering by mutableStateOf(!startsAside)

    /** 已经返回，走完就收走 */
    var isLeaving by mutableStateOf(false)

    /** 打开上面那一页时顺便关掉了它，盖严以后收走 */
    var isReplaced = false

    /** 预览往回收的动画 */
    var recovery: Job? = null
}

/**
 * 所有页面从下到上的画面状态：返回栈里的每一页，加上已经返回但还没走完的。
 *
 * @param spec 页面动画的弹簧，参数是离终点多近算停下
 */
@Stable
internal class PageStage(
    private val navigator: PageNavigator,
    private val scope: CoroutineScope,
    var spec: (threshold: Float) -> FiniteAnimationSpec<Float>,
) {
    private val pages = mutableStateListOf<PageMotion>()

    /** 当前页，返回手势拖的就是它 */
    private val top: PageMotion?
        get() = pages.lastOrNull { !it.isLeaving }

    /** 看得见的页面，从下到上。被盖严的不用显示 */
    val visiblePages: List<PageMotion> by derivedStateOf {
        pages.drop(pages.indexOfLast { it.isCovering && !it.isLeaving }.coerceAtLeast(0))
    }

    /** 盖在 [page] 上面的一页，[page] 的错位和遮罩跟着它变 */
    fun above(page: PageMotion): PageMotion? = pages.getOrNull(pages.indexOf(page) + 1)

    /** 跟上导航库现在的返回栈：新打开的从侧面推进来，已经返回的离开。 */
    fun sync() {
        val backStack = navigator.backStack.value
        val current = backStack.lastOrNull() ?: return
        val oldTop = top
        val isGoingBack = pages.any { it.id == current.id }
        val gone = pages.filter { page -> !page.isLeaving && backStack.none { it.id == page.id } }
        for (page in gone) {
            when {
                !isGoingBack -> page.isReplaced = true
                page == oldTop && isShowing(page) -> pushOut(page)
                // 一次退多层时中间的页面本来就看不见
                else -> remove(page)
            }
        }
        for (entry in backStack) {
            val known = pages.firstOrNull { it.id == entry.id }
            if (known != null) {
                known.entry = entry
            } else {
                val opens = oldTop != null && entry == current
                val page = PageMotion(entry, startsAside = opens)
                pages.add(page)
                if (opens) {
                    oldTop?.let(::recover)
                    pushIn(page)
                }
            }
        }
        finishIfStill()
    }

    /** 上面没有别的页面，或者上面那一页已经挪开了一点 */
    private fun isShowing(page: PageMotion): Boolean {
        val above = above(page) ?: return true
        return above.aside.value > 0f || above.preview > 0f
    }

    private fun pushIn(page: PageMotion) {
        scope.launch {
            page.aside.animateTo(0f, spec(THRESHOLD))
            settle(page)
        }
    }

    private fun pushOut(page: PageMotion) {
        page.isLeaving = true
        scope.launch {
            page.aside.animateTo(1f, spec(THRESHOLD))
            remove(page)
        }
    }

    /** 手指把当前页拖到了预览的 [preview] */
    fun drag(preview: Float, swipeEdge: Int) {
        val page = top ?: return
        if (page.isCovering) {
            page.isCovering = false
            visiblePages.filter { !it.isLeaving }.forEach { navigator.prepare(it.entry) }
        }
        page.recovery?.cancel()
        page.preview = preview
        page.swipeEdge = swipeEdge
    }

    /** 没有返回，当前页从预览里收回来。 */
    fun cancelDrag() {
        top?.let(::recover)
    }

    private fun recover(page: PageMotion) {
        if (page.preview == 0f) return
        page.recovery?.cancel()
        page.recovery =
            scope.launch {
                animate(page.preview, 0f, animationSpec = spec(THRESHOLD)) { value, _ ->
                    page.preview = value
                }
                settle(page)
            }
    }

    /** 松手返回，当前页接着手指的速度离开。[velocity] 是每秒多少个屏宽。 */
    fun release(velocity: Float) {
        val page = top ?: return
        page.isLeaving = true
        scope.launch {
            page.leave.animateTo(1f, spec(THRESHOLD), velocity)
            remove(page)
        }
    }

    private fun settle(page: PageMotion) {
        if (page.isLeaving || page.aside.isRunning || page.preview > 0f) return
        page.isCovering = true
        pages.filter { it.isReplaced }.forEach(::remove)
        finishIfStill()
    }

    private fun remove(page: PageMotion) {
        pages.remove(page)
        navigator.finish(page.entry)
        finishIfStill()
    }

    private fun finishIfStill() {
        if (top?.isCovering == true && pages.none { it.isLeaving }) navigator.finishAll()
    }
}
