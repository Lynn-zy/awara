package me.rerere.awara.ui.style

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.pow

/**
 * 一档弹簧，参数与原型的写法一致。
 *
 * @property response 走完一次往返大约要多少秒，越小越快
 * @property damping 阻尼比，1 为不回弹
 * @property instant 是否直接到位，减少动态效果时使用
 */
@Immutable
data class AwaraSpring(
    val response: Float,
    val damping: Float,
    val instant: Boolean = false,
) {
    /**
     * 转成 Compose 的动画参数。
     *
     * @param visibilityThreshold 离目标多近算停下，不传时用该类型的默认值
     */
    fun <T> spec(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        if (instant) snap()
        else
            spring(
                dampingRatio = damping,
                stiffness = (2 * PI / response).pow(2).toFloat(),
                visibilityThreshold = visibilityThreshold,
            )
}

/**
 * 动效档位。同一种动效全应用共用一档，组件里只写档位名。
 *
 * @property page 页面推入返回、标签页左右滑、滚动到指定位置
 * @property sheet 底部抽屉、从屏幕边缘滑入的面板
 * @property popup 菜单、弹窗、提示条弹出
 * @property popupOut 菜单、弹窗、提示条收起
 * @property control 开关、分段按钮、底栏等控件自身的滑块
 * @property layout 行换位、展开收起
 * @property fade 只变颜色或透明度
 * @property lift 长按拿起
 * @property pop 点赞等强调
 * @property shake 输入有误时摇头
 * @property reduced 是否处于减少动态效果。要把位移换成淡入淡出的地方按它判断
 */
@Immutable
data class AwaraMotion(
    val page: AwaraSpring,
    val sheet: AwaraSpring,
    val popup: AwaraSpring,
    val popupOut: AwaraSpring,
    val control: AwaraSpring,
    val layout: AwaraSpring,
    val fade: AwaraSpring,
    val lift: AwaraSpring,
    val pop: AwaraSpring,
    val shake: AwaraSpring,
    val reduced: Boolean = false,
) {
    /** 减少动态效果：位移和形变直接到位，只保留 [fade]。 */
    fun reduce(): AwaraMotion =
        copy(
            page = page.copy(instant = true),
            sheet = sheet.copy(instant = true),
            popup = popup.copy(instant = true),
            popupOut = popupOut.copy(instant = true),
            control = control.copy(instant = true),
            layout = layout.copy(instant = true),
            lift = lift.copy(instant = true),
            pop = pop.copy(instant = true),
            shake = shake.copy(instant = true),
            reduced = true,
        )
}

/**
 * 将当前风格的 [AwaraMotion] 弹簧映射为 Material 3 内部控件使用的 [MotionScheme]。
 *
 * 与手写控件共享同一组按原型校准的收敛阻尼（例如 Material 3 页面 0.88、小控件 0.70）；
 * 当 [AwaraMotion.reduce] 生效时，空间弹簧自动退化为 `snap()`，透明度与色彩过渡保持平滑。
 */
internal fun AwaraMotion.toMotionScheme(): MotionScheme =
    object : MotionScheme {
        override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = page.spec()

        override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = control.spec()

        override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = page.spec()

        override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = fade.spec()

        override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = fade.spec()

        override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = fade.spec()
    }

private fun ContentResolver.areAnimationsRemoved(): Boolean =
    Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** 系统设置里是否打开了「移除动画」；应用开着时改动也会立即更新。 */
@Composable
internal fun rememberSystemAnimationsRemoved(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var removed by remember(resolver) { mutableStateOf(resolver.areAnimationsRemoved()) }
    DisposableEffect(resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    removed = resolver.areAnimationsRemoved()
                }
            }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return removed
}
