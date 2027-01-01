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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val MATERIAL_TOP_BAR_HEIGHT = 50.dp
private const val TITLE_SEMANTICS_THRESHOLD = 0.5f

/**
 * 页面顶栏。
 *
 * @param title 页面标题
 * @param onBack 点返回时调用；传 null 时不显示返回按钮
 * @param elevated 内容滚到顶栏下方时设为 true，Material 3 会以容器色区分层次
 * @param titleAlpha 标题不透明度（`0f..1f`），在绘制阶段读取，供头部滚走后淡入顶栏标题的页面使用
 * @param actions 右侧按钮，一般放 [AwaraIconButton]
 */
@Composable
fun AwaraTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    elevated: Boolean = false,
    titleAlpha: () -> Float = { 1f },
    actions: @Composable RowScope.() -> Unit = {},
) {
    val navigationIcon: @Composable () -> Unit = {
        if (onBack != null) {
            AwaraIconButton(Awara.icons.back, stringResource(R.string.navigate_back), onBack)
        }
    }
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialTopBar(title, modifier, navigationIcon, elevated, titleAlpha, actions)
        AwaraStyle.Apple ->
            AppleTopBar(title, modifier, navigationIcon, elevated, titleAlpha, actions)
    }
}

@Composable
private fun TopBarTitle(
    title: String,
    titleAlpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val currentAlpha by rememberUpdatedState(titleAlpha)
    val exposesSemantics by remember {
        derivedStateOf { currentAlpha() >= TITLE_SEMANTICS_THRESHOLD }
    }
    AwaraText(
        text = title,
        style = Awara.typography.barTitle,
        maxLines = 1,
        modifier =
            modifier
                .graphicsLayer { alpha = currentAlpha().coerceIn(0f, 1f) }
                .then(if (exposesSemantics) Modifier else Modifier.clearAndSetSemantics {}),
    )
}

@Composable
private fun MaterialTopBar(
    title: String,
    modifier: Modifier,
    navigationIcon: @Composable () -> Unit,
    elevated: Boolean,
    titleAlpha: () -> Float,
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
        title = { TopBarTitle(title = title, titleAlpha = titleAlpha) },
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
    titleAlpha: () -> Float,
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
        TopBarTitle(
            title = title,
            titleAlpha = titleAlpha,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp),
        )
        Row(Modifier.align(Alignment.CenterEnd), content = actions)
    }
}
