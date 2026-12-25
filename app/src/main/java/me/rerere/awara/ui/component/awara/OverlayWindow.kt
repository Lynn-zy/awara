package me.rerere.awara.ui.component.awara

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara

/** 进度类动画收敛阈值。 */
internal const val OVERLAY_PROGRESS_THRESHOLD = 0.002f

/**
 * 拦截容器空白区域的命中测试，避免点按弹窗卡片或抽屉内容空白处时穿透到背后遮罩误关浮层。
 * 不消费子节点的点击、滚动或拖拽事件。
 */
internal fun Modifier.blockBackgroundTap(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent()
            }
        }
    }

/**
 * 在浮层退场动画期间拦截本层指针事件，防止重复点击退场中的控件。
 */
internal fun Modifier.ignoreOverlayTouches(active: Boolean): Modifier =
    if (!active) this
    else
        pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }

/**
 * 统一的 edge-to-edge 独立窗口浮层载体。
 *
 * 禁用系统默认窗口暗幕和切换动画，全部交由组件自身可打断弹簧控制；启用 `ADJUST_RESIZE`
 * 让软键盘 Insets 在浮层窗口内实时更新；不覆盖 `LocalNavigationEventDispatcherOwner`，
 * 退场期间将窗口标记为不可聚焦且不拦截触摸，确保连按返回或操作下层界面不被退场窗口吞掉。
 *
 * @param interactive 浮层是否处于可见可交互状态；为 false（退场动画期间）时窗口释放焦点与触摸
 * @param onDismissRequest 系统返回请求关闭回调
 * @param dismissOnBackPress 是否允许系统返回触发关闭
 * @param content 窗口内浮层内容
 */
@Composable
internal fun AwaraOverlayDialog(
    interactive: Boolean,
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                dismissOnBackPress = dismissOnBackPress && interactive,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        ConfigureOverlayDialogWindow(interactive = interactive)
        content()
    }
}

@Composable
private fun ConfigureOverlayDialogWindow(interactive: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val lightBars = Awara.colors.background.luminance() > 0.5f

    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            window.setDimAmount(0f)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            window.setWindowAnimations(0)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            @Suppress("DEPRECATION")
            window.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attrs = window.attributes
                attrs.layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                window.attributes = attrs
            }
            @Suppress("DEPRECATION")
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            )
        }
        onDispose {}
    }

    DisposableEffect(view, lightBars) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
        onDispose {}
    }

    DisposableEffect(view, interactive) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            val passthroughFlags =
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (interactive) {
                window.clearFlags(passthroughFlags)
            } else {
                window.addFlags(passthroughFlags)
            }
        }
        onDispose {}
    }
}
