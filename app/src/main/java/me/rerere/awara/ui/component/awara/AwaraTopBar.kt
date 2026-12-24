package me.rerere.awara.ui.component.awara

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/**
 * 页面顶栏。
 *
 * @param title 页面标题
 * @param onBack 点返回时调用；传 null 时不显示返回按钮
 * @param actions 右侧按钮，一般放 [AwaraIconButton]
 */
@Composable
fun AwaraTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val navigationIcon: @Composable () -> Unit = {
        if (onBack != null) {
            AwaraIconButton(Awara.icons.back, stringResource(R.string.navigate_back), onBack)
        }
    }
    when (Awara.style) {
        AwaraStyle.Material3 -> MaterialTopBar(title, modifier, navigationIcon, actions)
        AwaraStyle.Apple -> AppleTopBar(title, modifier, navigationIcon, actions)
    }
}

@Composable
private fun MaterialTopBar(
    title: String,
    modifier: Modifier,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    TopAppBar(
        title = { AwaraText(title, style = Awara.typography.title2, maxLines = 1) },
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = actions,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Awara.colors.background,
                titleContentColor = Awara.colors.label,
            ),
    )
}

@Composable
private fun AppleTopBar(
    title: String,
    modifier: Modifier,
    navigationIcon: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val separator = Awara.colors.separator
    val hairline = Awara.spacing.hairline
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Awara.colors.bar)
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
            style = Awara.typography.headline,
            maxLines = 1,
        )
        Row(Modifier.align(Alignment.CenterEnd), content = actions)
    }
}
