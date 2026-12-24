package me.rerere.awara.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavOptions
import androidx.navigation.Navigator
import kotlinx.coroutines.flow.StateFlow

/**
 * 应用自己的页面类型。导航库只管返回栈、参数、保存状态和生命周期，页面怎么进出由 [PageStage] 决定。
 *
 * 没有用导航库自带的页面容器：它按转场的时间收走页面，中途换方向时会提前收走，动画还没走完就断了。
 */
@Navigator.Name("page")
internal class PageNavigator : Navigator<PageNavigator.Page>() {
    /** 返回栈里的页面，最后一个是当前页 */
    val backStack: StateFlow<List<NavBackStackEntry>>
        get() = state.backStack

    override fun createDestination(): Page = Page(this) {}

    override fun navigate(
        entries: List<NavBackStackEntry>,
        navOptions: NavOptions?,
        navigatorExtras: Extras?,
    ) = entries.forEach(state::pushWithTransition)

    override fun popBackStack(popUpTo: NavBackStackEntry, savedState: Boolean) =
        state.popWithTransition(popUpTo, savedState)

    /** [entry] 要露出来了，但还不能操作 */
    fun prepare(entry: NavBackStackEntry) = state.prepareForTransition(entry)

    /** [entry] 已经走完。不在返回栈里的会被销毁 */
    fun finish(entry: NavBackStackEntry) = state.markTransitionComplete(entry)

    /** 所有页面都停稳了，当前页可以操作 */
    fun finishAll() = state.transitionsInProgress.value.forEach(state::markTransitionComplete)

    class Page(
        navigator: PageNavigator,
        val content: @Composable (NavBackStackEntry) -> Unit,
    ) : NavDestination(navigator)
}
