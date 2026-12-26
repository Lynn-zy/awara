package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp

/** 菜单里手指现在按着哪一项。各项用序号表示。 */
@Stable
internal class MenuSlideState {
    private val bounds = mutableMapOf<Int, Rect>()

    /** 手指下面的那一项，松手后为空 */
    var pressedIndex by mutableStateOf<Int?>(null)
        internal set

    internal fun place(index: Int, rect: Rect?) {
        if (rect == null) bounds.remove(index) else bounds[index] = rect
    }

    internal fun indexAt(position: Offset, reach: Float): Int? =
        bounds.entries.firstOrNull { it.value.inflate(reach).contains(position) }?.key
}

/** 登记菜单里的一项，[enabled] 为假时滑不到它。 */
internal fun Modifier.menuSlideItem(state: MenuSlideState, index: Int, enabled: Boolean): Modifier =
    onPlaced { state.place(index, if (enabled) it.boundsInParent() else null) }

/**
 * 按住菜单里的一项滑到另一项，松手选中手指下面的那一项；滑到菜单外面松手就不选。
 *
 * 手指几乎没动时是普通的点按，由那一项自己处理。挂在各项的父级上，放在内边距后面。
 *
 * @param onStep 滑到另一项上时调用
 * @param isScrollable 菜单长得要滚动时传真，这时滑动用来滚动，不能滑选
 */
@Composable
internal fun Modifier.slidesToSelect(
    state: MenuSlideState,
    isScrollable: () -> Boolean,
    onStep: () -> Unit,
    onSelect: (Int) -> Unit,
): Modifier {
    val currentOnStep by rememberUpdatedState(onStep)
    val currentOnSelect by rememberUpdatedState(onSelect)
    return pointerInput(state) {
        // 两项之间有细缝，手指停在缝里也要算
        val reach = 1.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val start = state.indexAt(down.position, reach)
            state.pressedIndex = start
            var isSliding = false
            try {
                while (true) {
                    val finger =
                        awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull {
                            it.id == down.id
                        } ?: break
                    val hasMoved =
                        (finger.position - down.position).getDistance() >
                            viewConfiguration.touchSlop
                    if (isScrollable()) {
                        if (!finger.pressed || hasMoved) break
                        continue
                    }
                    val under = state.indexAt(finger.position, reach)
                    // 在同一项里挪远了，那一项的点按也会取消，要由这里选中
                    if (under != start || hasMoved) isSliding = true
                    if (isSliding) finger.consume()
                    if (under != null && under != state.pressedIndex) currentOnStep()
                    state.pressedIndex = under
                    if (!finger.pressed) {
                        if (isSliding && under != null) currentOnSelect(under)
                        break
                    }
                }
            } finally {
                state.pressedIndex = null
            }
        }
    }
}
