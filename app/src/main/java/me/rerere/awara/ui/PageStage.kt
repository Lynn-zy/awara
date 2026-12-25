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

/** 推开不到这么多时，下面那一页只露出窄窄一条，直接摆正也看不出来 */
private const val HIDES_BELOW = 0.15f

/** 一页此刻的样子。推入、返回和返回手势都只改这一份，中途换方向时从现在的位置和速度接着走。 */
@Stable
internal class PageMotion(entry: NavBackStackEntry, startsAside: Boolean, below: PageMotion?) {
    val id = entry.id

    /** 同一页换了参数时，导航库会给一个 id 不变的新条目 */
    var entry by mutableStateOf(entry)

    /** 它盖着的那一页，离开时露出来的也是那一页。两页之间可能还夹着没收走的 */
    var below by mutableStateOf(below)

    /** 整页往侧面推开了多少，0 是原位，1 是在屏幕外 */
    val aside = Animatable(if (startsAside) 1f else 0f, THRESHOLD)

    /** 手指把它拖到了预览的哪一步，0 是原样，1 是到底 */
    var preview by mutableFloatStateOf(0f)

    /** 手势松手后离开了多少，1 是完全离开 */
    val leave = Animatable(0f, THRESHOLD)

    /** 从哪一侧拖的，取值见 [NavigationEvent] */
    var swipeEdge by mutableIntStateOf(NavigationEvent.EDGE_NONE)

    /** 下面那一页跟着它错开多少，1 是照常。手势返回时它不会往旁边走，下面那一页要摆正，旁边才没有空白 */
    var parallax by mutableFloatStateOf(1f)

    /** 停稳了，把下面的页面盖得严严实实 */
    var isCovering by mutableStateOf(!startsAside)

    /** 已经返回，走完就收走 */
    var isLeaving by mutableStateOf(false)

    /** 打开上面那一页时顺便关掉了它：留在原位，等上面盖严再收走 */
    var isReplaced = false

    /** 按返回按钮离开的动画 */
    var departure: Job? = null

    /** 预览往回收的动画 */
    var recovery: Job? = null

    /** 把下面那一页摆正的动画 */
    var centering: Job? = null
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

    fun isCurrent(page: PageMotion): Boolean = page == top

    /** 看得见的页面，从下到上。被盖严的不用显示 */
    val visiblePages: List<PageMotion> by derivedStateOf {
        pages.drop(pages.indexOfLast { it.isCovering && !it.isLeaving }.coerceAtLeast(0))
    }

    /**
     * 直接盖着 [page] 的页面，[page] 的错位和遮罩跟着它们变。
     *
     * 返回后马上打开新页面时有两个：还没收走的旧页面和正在推进来的新页面。
     */
    fun above(page: PageMotion): List<PageMotion> {
        val index = pages.indexOf(page)
        return pages.drop(index + 1).filter { above ->
            pages.indexOfFirst { it == above.below } in 0..index
        }
    }

    /** 跟上导航库现在的返回栈：新打开的从侧面推进来，已经返回的离开。 */
    fun sync() {
        val backStack = navigator.backStack.value
        val current = backStack.lastOrNull() ?: return
        val oldTop = top
        val gone = pages.filter { page -> !page.isLeaving && backStack.none { it.id == page.id } }
        for (page in gone) {
            if (page == oldTop && isShowing(page)) pushOut(page) else skip(page)
        }
        for (entry in backStack) {
            val known = pages.firstOrNull { it.id == entry.id }
            if (known != null) {
                known.entry = entry
            } else {
                val opens = oldTop != null && entry == current
                val page = PageMotion(entry, startsAside = opens, below = top)
                pages.add(page)
                if (opens) {
                    // 导航库可能先报告关掉旧页面，再报告打开新页面，这时旧页面刚要离开、还没动
                    pages.filter { it.isLeaving && it.aside.value == 0f && it.preview == 0f }
                        .forEach(::hold)
                    oldTop?.let(::recover)
                    pushIn(page)
                }
            }
        }
        finishIfStill()
    }

    /** 上面没有别的页面，或者上面的页面都已经挪开了一点 */
    private fun isShowing(page: PageMotion): Boolean =
        above(page).all { it.aside.value > 0f || it.preview > 0f }

    private fun pushIn(page: PageMotion) {
        scope.launch {
            page.aside.animateTo(0f, spec(THRESHOLD))
            settle(page)
        }
    }

    private fun pushOut(page: PageMotion) {
        removeReplaced()
        page.isLeaving = true
        page.departure =
            scope.launch {
                page.aside.animateTo(1f, spec(THRESHOLD))
                remove(page)
            }
    }

    /** 一次退多层时，中间的 [page] 本来就看不见，直接收走。盖着它的改为盖着它下面那一页 */
    private fun skip(page: PageMotion) {
        pages.filter { it.below == page }.forEach { it.below = page.below }
        remove(page)
    }

    private fun hold(page: PageMotion) {
        page.departure?.cancel()
        page.isReplaced = true
    }

    private fun removeReplaced() = pages.filter { it.isReplaced }.forEach(::remove)

    /** 手指把当前页拖到了预览的 [preview] */
    fun drag(preview: Float, swipeEdge: Int) {
        val page = top ?: return
        removeReplaced()
        if (page.isCovering) {
            page.isCovering = false
            visiblePages.filter { !it.isLeaving }.forEach { navigator.prepare(it.entry) }
        }
        page.recovery?.cancel()
        page.preview = preview
        page.swipeEdge = swipeEdge
        centerBelow(page)
    }

    private fun centerBelow(page: PageMotion) {
        if (page.parallax == 0f || page.centering?.isActive == true) return
        if (page.aside.value < HIDES_BELOW) {
            page.parallax = 0f
            return
        }
        page.centering =
            scope.launch {
                animate(page.parallax, 0f, animationSpec = spec(THRESHOLD)) { value, _ ->
                    page.parallax = value
                }
            }
    }

    /** 没有返回，当前页从预览里收回来。 */
    fun cancelDrag() {
        top?.let(::recover)
    }

    private fun recover(page: PageMotion) {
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
        page.centering?.cancel()
        page.parallax = 1f
        if (page == top) removeReplaced()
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
