package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

/** 一个列表的多选状态。全部取消勾选后仍在多选里，要点「完成」或者返回才退出。 */
@Stable
class SelectionState<K : Any> {
    /** 是否在多选 */
    var isActive by mutableStateOf(false)
        private set

    /** 选中的项 */
    var selected by mutableStateOf(emptySet<K>())
        private set

    /** 进入多选。长按某一行进入时把它的 [key] 一起选上，从「选择」按钮进入时不传。 */
    fun start(key: K? = null) {
        isActive = true
        selected = setOfNotNull(key)
    }

    fun toggle(key: K) {
        selected = if (key in selected) selected - key else selected + key
    }

    /** 全选；已经全部选中时改为全不选。 */
    fun toggleAll(keys: Collection<K>) {
        selected = if (selected.containsAll(keys)) emptySet() else keys.toSet()
    }

    /** 退出多选。 */
    fun stop() {
        isActive = false
        selected = emptySet()
    }
}

/**
 * 可以多选的一行：平时点按打开、长按进入多选并选中它；多选时点按和长按都是勾选。
 *
 * 读屏时长按显示为「多选」操作。页面另外要有「选择」按钮，不能只靠长按进入。
 *
 * @param onOpen 不在多选时点按
 */
@Composable
fun <K : Any> Modifier.selectsOnLongPress(
    selection: SelectionState<K>,
    key: K,
    onOpen: () -> Unit,
): Modifier {
    val isActive = selection.isActive
    val haptics = LocalHapticFeedback.current
    return semantics {
            if (isActive) {
                role = Role.Checkbox
                toggleableState = ToggleableState(key in selection.selected)
            }
        }
        .combinedClickable(
            interactionSource = null,
            indication = if (Awara.style == AwaraStyle.Material3) ripple() else null,
            onLongClickLabel = if (isActive) null else stringResource(R.string.start_selecting),
            onLongClick = { if (isActive) selection.toggle(key) else selection.start(key) },
            onClick = {
                if (isActive) {
                    haptics.performToggle(on = key !in selection.selected)
                    selection.toggle(key)
                } else {
                    onOpen()
                }
            },
        )
}
