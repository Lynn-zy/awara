package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.icon.AwaraIconSet

/**
 * 底部导航的一项。
 *
 * @property label 显示的文字
 * @property icon 没选中时的图标，从当前风格的图标里取
 * @property selectedIcon 选中时的图标
 */
@Immutable
data class AwaraBottomBarItem(
    val label: String,
    val icon: (AwaraIconSet) -> ImageVector,
    val selectedIcon: (AwaraIconSet) -> ImageVector,
)

/**
 * 底部导航。
 *
 * @param selectedIndex 当前选中项，由页面持有
 * @param onSelect 点击某一项时调用；点已选中的项也会调用，回到顶部由页面处理
 */
@Composable
fun AwaraBottomBar(
    items: List<AwaraBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialBottomBar(items, selectedIndex, onSelect, modifier)
        AwaraStyle.Apple -> AppleBottomBar(items, selectedIndex, onSelect, modifier)
    }
}

@Composable
private fun MaterialBottomBar(
    items: List<AwaraBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    NavigationBar(modifier = modifier, containerColor = colors.bar) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(index) },
                icon = {
                    Icon((if (selected) item.selectedIcon else item.icon)(Awara.icons), null)
                },
                label = {
                    AwaraText(
                        text = item.label,
                        style = Awara.typography.caption,
                        color = if (selected) colors.label else colors.labelSecondary,
                        maxLines = 1,
                    )
                },
                colors =
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onAccentSoft,
                        unselectedIconColor = colors.labelSecondary,
                        indicatorColor = colors.accentSoft,
                    ),
            )
        }
    }
}

@Composable
private fun AppleBottomBar(
    items: List<AwaraBottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val position by
        animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = Awara.motion.control.spec(0.001f),
            label = "bottom_bar_position",
        )
    Row(
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 22.dp)
                .padding(bottom = 8.dp)
                .fillMaxWidth()
                .height(60.dp)
                .shadow(12.dp, CircleShape)
                .background(colors.bar, CircleShape)
                .padding(4.dp)
                .slidingThumb(
                    color = colors.fillTertiary,
                    count = items.size,
                    cornerRadius = 26.dp,
                    position = { position },
                )
                .selectableGroup()
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val tint = if (selected) colors.accent else colors.label
            Column(
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(index) },
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(
                    imageVector = (if (selected) item.selectedIcon else item.icon)(Awara.icons),
                    contentDescription = null,
                    modifier = Modifier.size(23.dp),
                    colorFilter = ColorFilter.tint(tint),
                )
                AwaraText(
                    text = item.label,
                    style = Awara.typography.caption2,
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}
