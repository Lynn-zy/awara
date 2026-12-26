package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

/**
 * 宽屏上代替 [AwaraBottomBar] 的侧边导航，导航项相同。
 *
 * 旁边的内容要加上 [besideNavigationRail]。
 *
 * @param selectedIndex 当前选中项
 * @param onSelect 点击某一项时调用，包括已经选中的那一项
 */
@Composable
fun AwaraNavigationRail(
    items: List<AwaraBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val icons = Awara.icons
    val unreadDescription = stringResource(R.string.unread_indicator)
    NavigationRail(modifier) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selectedIndex
            NavigationRailItem(
                selected = isSelected,
                onClick = { onSelect(index) },
                enabled = item.enabled,
                icon = {
                    Box {
                        Icon(if (isSelected) item.selectedIcon(icons) else item.icon(icons), null)
                        if (item.hasBadge) {
                            Badge(
                                Modifier.align(Alignment.TopEnd).semantics {
                                    contentDescription = unreadDescription
                                }
                            )
                        }
                    }
                },
                label = { AwaraText(item.label, maxLines = 1) },
            )
        }
    }
}

/** 放在 [AwaraNavigationRail] 旁边的内容：刘海那一侧已经由导航避开，不能再空一次。 */
@Composable
fun Modifier.besideNavigationRail(): Modifier =
    consumeWindowInsets(NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start))
