package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val MATERIAL_TOP_BAR_HEIGHT = 50.dp

/**
 * 页面顶栏。
 *
 * @param title 页面标题
 * @param onBack 点返回时调用；传 null 时不显示返回按钮
 * @param elevated 内容滚到顶栏下方时设为 true，Material 3 会以容器色区分层次
 * @param actions 右侧按钮，一般放 [AwaraIconButton]
 */
@Composable
fun AwaraTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    elevated: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val navigationIcon: @Composable () -> Unit = {
        if (onBack != null) {
            AwaraIconButton(Awara.icons.back, stringResource(R.string.navigate_back), onBack)
        }
    }
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialTopBar(title, modifier, navigationIcon, elevated, actions)
        AwaraStyle.Apple -> AppleTopBar(title, modifier, navigationIcon, elevated, actions)
    }
}

@Composable
private fun MaterialTopBar(
    title: String,
    modifier: Modifier,
    navigationIcon: @Composable () -> Unit,
    elevated: Boolean,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = Awara.colors
    val containerColor by
        animateColorAsState(
            targetValue = if (elevated) colors.bar else colors.background,
            animationSpec = Awara.motion.fade.spec(),
            label = "material_top_bar_container",
        )
    TopAppBar(
        title = {
            AwaraText(
                text = title,
                style = Awara.typography.barTitle,
                maxLines = 1,
            )
        },
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = actions,
        expandedHeight = MATERIAL_TOP_BAR_HEIGHT,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = containerColor,
                navigationIconContentColor = colors.label,
                titleContentColor = colors.label,
                actionIconContentColor = colors.label,
            ),
    )
}

@Composable
private fun AppleTopBar(
    title: String,
    modifier: Modifier,
    navigationIcon: @Composable () -> Unit,
    elevated: Boolean,
    actions: @Composable RowScope.() -> Unit,
) {
    val colors = Awara.colors
    val separator = colors.separator
    val hairline = Awara.spacing.hairline
    val backgroundColor by
        animateColorAsState(
            targetValue = if (elevated) colors.bar else colors.background,
            animationSpec = Awara.motion.fade.spec(),
            label = "apple_top_bar_container",
        )
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .background(backgroundColor)
                .drawBehind {
                    val y = size.height - hairline.toPx() / 2
                    drawLine(separator, Offset(0f, y), Offset(size.width, y), hairline.toPx())
                }
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(48.dp)
    ) {
        Box(Modifier.align(Alignment.CenterStart)) { navigationIcon() }
        AwaraText(
            text = title,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp),
            style = Awara.typography.barTitle,
            maxLines = 1,
        )
        Row(Modifier.align(Alignment.CenterEnd), content = actions)
    }
}
