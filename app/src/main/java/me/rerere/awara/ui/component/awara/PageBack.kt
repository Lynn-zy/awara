package me.rerere.awara.ui.component.awara

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/** 这一页是不是当前页。被别的页面盖着的、正在离开的都不是。由页面容器提供 */
internal val LocalIsCurrentPage = compositionLocalOf { true }

/**
 * 页面自己先处理系统返回。页面里都用它，不直接用 activity 的 `BackHandler`。
 *
 * 推入页面、拖动返回和取消返回时，下面那一页也露在屏幕上，用 `BackHandler` 会让它抢走当前页的返回。
 *
 * @param enabled 现在有没有要自己处理的事
 * @param onBack 收到返回时做什么
 */
@Composable
fun HandlePageBack(enabled: Boolean, onBack: () -> Unit) =
    BackHandler(enabled = enabled && LocalIsCurrentPage.current, onBack)

/**
 * 一个页面的返回。系统返回和左上角的返回按钮走同一套顺序，每次只做一步：
 * 收键盘、关浮层、退出全屏、退出多选、关行内搜索，都没有时才离开页面。
 *
 * 每一步在需要处理时传要做的事，不需要时传 `null`。只有下一步就是离开页面时，
 * 拖动返回才会播放预览动画。弹窗、菜单和底部抽屉有自己的窗口，会先收到返回，不用传进来。
 *
 * @param leave 离开页面
 * @param closeOverlay 关掉画在页面里面的浮层，例如大图预览
 * @param exitFullscreen 退出视频全屏
 * @param exitSelection 退出多选
 * @param closeSearch 关掉行内搜索
 * @return 交给顶栏返回按钮的回调
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberPageBack(
    leave: () -> Unit,
    closeOverlay: (() -> Unit)? = null,
    exitFullscreen: (() -> Unit)? = null,
    exitSelection: (() -> Unit)? = null,
    closeSearch: (() -> Unit)? = null,
): () -> Unit {
    val keyboard = LocalSoftwareKeyboardController.current
    val hideKeyboard: (() -> Unit)? =
        if (WindowInsets.isImeVisible) ({ keyboard?.hide() }) else null
    val ownStep = hideKeyboard ?: closeOverlay ?: exitFullscreen ?: exitSelection ?: closeSearch
    HandlePageBack(enabled = ownStep != null) { ownStep?.invoke() }
    val nextStep by rememberUpdatedState(ownStep ?: leave)
    return remember { { nextStep() } }
}
