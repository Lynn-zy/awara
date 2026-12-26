package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara

internal class FloatingBarClearanceState {
    private var transientCount by mutableIntStateOf(0)

    val clearsSnackbar: Boolean
        get() = transientCount == 0

    fun enterTransient() {
        transientCount++
    }

    fun exitTransient() {
        transientCount = (transientCount - 1).coerceAtLeast(0)
    }
}

/**
 * 仅由 [AwaraPage] 向 `floatingBar` 槽位提供；临时性悬浮按钮（如 [AwaraScrollToTopButton]）
 * 登记后不计入 Snackbar 避让高度，避免按钮随滚动出现或消失时提示条瞬间跳位。
 */
internal val LocalAwaraFloatingBarClearance =
    compositionLocalOf<FloatingBarClearanceState?> { null }

/**
 * 页面骨架：顶栏、底栏、悬浮底条（如页码条或回顶按钮）、Snackbar 宿主与内容区。
 *
 * 内容会画到顶栏和底栏后面，列表要把传入的 [PaddingValues] 用作内容边距；
 * [snackbarHost] 自动排在 [bottomBar] 与常驻悬浮底条（如页码条）之上，不随临时性回顶按钮显隐跳动，
 * 软键盘弹出时自动抬升到键盘上方。骨架本身不分风格，切换风格时 [content] 不会重建。
 *
 * @param topBar 一般是 [AwaraTopBar]
 * @param bottomBar 一般是 [AwaraBottomBar]
 * @param floatingBar 可选右下角悬浮控件（页码条或回顶按钮），放置于底栏之上
 * @param snackbarHost 一般是 [AwaraSnackbarHost]，自动避让底栏与常驻悬浮控件
 */
@Composable
fun AwaraPage(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    var floatingHeightPx by remember { mutableIntStateOf(0) }
    val floatingClearance = remember { FloatingBarClearanceState() }
    val density = LocalDensity.current

    Scaffold(
        modifier = modifier,
        topBar = topBar,
        bottomBar = bottomBar,
        containerColor = Awara.colors.background,
        contentColor = Awara.colors.label,
    ) { innerPadding ->
        val floatingClearanceDp =
            if (floatingClearance.clearsSnackbar) with(density) { floatingHeightPx.toDp() }
            else 0.dp
        val bottomBaseClearance = innerPadding.calculateBottomPadding() + floatingClearanceDp
        Box(modifier = Modifier.fillMaxSize()) {
            content(innerPadding)
            Box(
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(
                            end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                            bottom = innerPadding.calculateBottomPadding(),
                        )
                        .onSizeChanged { floatingHeightPx = it.height }
            ) {
                CompositionLocalProvider(
                    LocalAwaraFloatingBarClearance provides floatingClearance
                ) {
                    floatingBar()
                }
            }
            CompositionLocalProvider(LocalAwaraSnackbarBaseClearance provides bottomBaseClearance) {
                Box(modifier = Modifier.align(Alignment.BottomCenter)) { snackbarHost() }
            }
        }
    }
}
