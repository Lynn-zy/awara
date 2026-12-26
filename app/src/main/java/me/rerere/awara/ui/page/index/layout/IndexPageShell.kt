package me.rerere.awara.ui.page.index.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.awara.BuildConfig
import me.rerere.awara.R
import me.rerere.awara.data.dto.NotificationCounts
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraBottomBar
import me.rerere.awara.ui.component.awara.AwaraBottomBarItem
import me.rerere.awara.ui.component.awara.AwaraCountBadge
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraNavigationRail
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.HandlePageBack
import me.rerere.awara.ui.component.awara.besideNavigationRail
import me.rerere.awara.ui.page.index.IndexTab
import me.rerere.awara.ui.page.index.IndexVM
import me.rerere.awara.ui.page.index.pager.IndexDiscoverPage
import me.rerere.awara.ui.page.index.pager.IndexSubscriptionPage
import me.rerere.awara.ui.page.index.rememberIndexTabsState
import me.rerere.awara.ui.page.library.LibraryPage
import me.rerere.awara.ui.page.me.MePage
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.stores.hasAccount
import me.rerere.awara.ui.style.Awara

/**
 * 首页外壳：一级页和切换它们的导航。手机用底部导航，宽屏用侧边导航，导航项相同。
 *
 * @param useNavigationRail 是否用侧边导航
 */
@Composable
internal fun IndexPageShell(vm: IndexVM, useNavigationRail: Boolean) {
    val userState = LocalUserStore.current.collectAsState()
    val userId = userState.user?.id
    LaunchedEffect(userId) { vm.syncAccount(userId) }
    // 刚换账号的那一帧还没同步，不能把上一个账号的内容画出来
    val index = vm.state.forAccount(userId)

    val state = rememberIndexTabsState()
    val hasAccount = userState.hasAccount
    val tabs = IndexTab.entries.filter { hasAccount || !it.needsAccount }
    // 换了账号，订阅列表不能停在上一个账号滚到的位置
    var scrolledBy by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(userId) {
        if (userId == null) return@LaunchedEffect
        if (scrolledBy != null && scrolledBy != userId) {
            state.subscriptionVideos.requestStart()
            state.subscriptionImages.requestStart()
        }
        scrolledBy = userId
    }
    // 刚启动时还不知道有没有账号，先不改选中项，免得恢复后回不到原来那一页
    LaunchedEffect(hasAccount, userState.refreshing) {
        if (!hasAccount && !userState.refreshing && state.selected.needsAccount) {
            state.selected = IndexTab.Discover
        }
    }
    val current = state.selected.takeIf { it in tabs } ?: IndexTab.Discover
    HandlePageBack(enabled = current != IndexTab.Discover) { state.selected = IndexTab.Discover }

    val scope = rememberCoroutineScope()
    val returnSpring = Awara.motion.page
    val returnToTop: () -> Unit = { 
        scope.launch { state.returnToTop(returnSpring, vm.state.subscriptionType) }
    }
    val select: (Int) -> Unit = { index ->
        val tab = tabs[index]
        val isReselected = tab == current
        state.selected = tab
        if (isReselected) returnToTop()
    }
    val counts = index.notificationCounts
    val hasUnread = userId != null && counts.messages + counts.notifications > 0
    val navigationItems =
        tabs.map { tab ->
            AwaraBottomBarItem(
                label = stringResource(tab.label),
                icon = tab.icon,
                selectedIcon = tab.selectedIcon,
                hasBadge = tab == IndexTab.Me && hasUnread,
            )
        }

    AwaraPage(
        bottomBar = {
            if (!useNavigationRail) {
                AwaraBottomBar(navigationItems, tabs.indexOf(current), onSelect = select)
            }
        }
    ) { innerPadding ->
        // 侧边导航时下面没有栏，由每一页自己避开系统导航条
        val barHeight = if (useNavigationRail) 0.dp else innerPadding.calculateBottomPadding()
        val barPadding = PaddingValues(bottom = barHeight)
        Row(Modifier.padding(barPadding).consumeWindowInsets(barPadding)) {
            if (useNavigationRail) {
                AwaraNavigationRail(navigationItems, tabs.indexOf(current), onSelect = select)
            }
            // 切走的页会拆掉，它的列表还要记得上次显示到第几批：别处换了浏览方式，回来时要在开头
            val pageStates = rememberSaveableStateHolder()
            val besideRail = if (useNavigationRail) Modifier.besideNavigationRail() else Modifier
            Box(Modifier.weight(1f).then(besideRail)) {
                pageStates.SaveableStateProvider(current) {
                    when (current) {
                        IndexTab.Discover ->
                            IndexDiscoverPage(vm, state, returnToTop) {
                                IndexTopActions(userId, counts)
                            }
                        IndexTab.Subscription ->
                            IndexSubscriptionPage(vm, index, state, returnToTop) {
                                IndexTopActions(userId, counts)
                            }
                        IndexTab.Library -> LibraryPage(state.libraryScroll)
                        IndexTab.Me -> MePage(index, state.meScroll, vm::refreshAccountCounts)
                    }
                }
            }
        }
    }
}

/** 发现、订阅右上角的按钮：搜索、私信、通知。没登录时只有搜索。 */
@Composable
private fun IndexTopActions(userId: String?, counts: NotificationCounts) {
    val router = LocalRouterProvider.current
    val icons = Awara.icons
    if (BuildConfig.LAB_ENABLED) {
        AwaraIconButton(icons.lab, "App Lab", onClick = { router.navigate("lab") })
    }
    AwaraIconButton(
        icons.search,
        stringResource(R.string.search),
        onClick = { router.navigate("search") },
    )
    if (userId == null) return
    BadgedIconButton(icons.message, stringResource(R.string.me_messages), counts.messages) {
        router.navigate("conversations/$userId")
    }
    BadgedIconButton(
        icons.notifications,
        stringResource(R.string.notifications),
        counts.notifications,
    ) {
        router.navigate("notifications/$userId")
    }
}

@Composable
private fun BadgedIconButton(
    icon: ImageVector,
    contentDescription: String,
    count: Int,
    onClick: () -> Unit,
) {
    Box {
        AwaraIconButton(icon, contentDescription, onClick)
        AwaraCountBadge(count, Modifier.align(Alignment.TopEnd).padding(4.dp), compact = true)
    }
}
