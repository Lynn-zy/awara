package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import me.rerere.awara.ui.style.Awara

/**
 * 页面骨架：顶栏、底栏和内容。
 *
 * 内容会画到顶栏和底栏后面，列表要把传入的 [PaddingValues] 用作内容边距。
 * 骨架本身不分风格，切换风格时 [content] 不会重建。
 *
 * @param topBar 一般是 [AwaraTopBar]
 * @param bottomBar 一般是 [AwaraBottomBar]
 */
@Composable
fun AwaraPage(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        containerColor = Awara.colors.background,
        contentColor = Awara.colors.label,
        content = content,
    )
}
