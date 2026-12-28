package me.rerere.awara.ui.component.image

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * 让 [content] 里的小图能放大看。每个页面由页面容器包好了一层，页面里直接用 [LocalImagePreview]。
 *
 * 预览属于它所在的页面：缩回去的途中又返回一次，它跟着这个页面一起退走，不会留在下一页上。
 * 抽屉和弹窗有自己的窗口，会盖在页面上面，要在里面放大图片时得在里面再包一层。
 */
@Composable
fun ImagePreviewHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val preview = rememberImagePreviewState()
    Box(modifier.fillMaxSize().onPlaced { preview.host = it }) {
        // 大图盖住整页时，读屏不能再走到下面的内容上
        Box(
            Modifier.fillMaxSize()
                .then(if (preview.isOpen) Modifier.clearAndSetSemantics {} else Modifier)
        ) {
            CompositionLocalProvider(LocalImagePreview provides preview, content)
        }
        // 保存结果可能在大图关闭以后才出来，所以打开过就一直留着，没打开过的页面不用准备
        var wasOpened by remember { mutableStateOf(false) }
        if (preview.shown != null) wasOpened = true
        if (wasOpened) ImagePreviewOverlay(preview)
    }
}
