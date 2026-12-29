package me.rerere.awara.ui.component.iwara.comment

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.style.Awara

private val EDIT_FIELD_MAX_HEIGHT = 200.dp

/** 提交途中和没办成的样子，两个弹窗一样。 */
private class Submission {
    var isRunning by mutableStateOf(false)
    var failure by mutableStateOf<UiText?>(null)
}

/** 执行 [request]，办成了调用 [onDone]，没办成留在弹窗里说明原因。 */
@Composable
private fun rememberSubmit(state: Submission, onDone: () -> Unit): (suspend () -> UiText?) -> Unit {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    return { request ->
        if (!state.isRunning) {
            state.isRunning = true
            state.failure = null
            scope.launch {
                try {
                    state.failure = request()
                } finally {
                    state.isRunning = false
                }
                if (state.failure == null) onDone()
                else haptics.performHapticFeedback(HapticFeedbackType.Reject)
            }
        }
    }
}

/**
 * 编辑自己的评论。
 *
 * @param edit 为空时关上
 * @param onSave 提交，返回没改成的原因
 */
@Composable
internal fun CommentEditDialog(
    edit: CommentEdit?,
    onChange: (CommentEdit) -> Unit,
    onDismiss: () -> Unit,
    onSave: suspend (CommentEdit) -> UiText?,
) {
    // 关上的动画里还要显示原来的内容
    var shown by remember { mutableStateOf(edit) }
    if (edit != null) shown = edit
    val current = shown ?: return
    val state = remember(current.id, edit != null) { Submission() }
    val submit = rememberSubmit(state, onDismiss)
    AwaraAlertDialog(
        visible = edit != null,
        onDismissRequest = { if (!state.isRunning) onDismiss() },
        title = stringResource(R.string.comment_action_edit),
        actions =
            listOf(
                AwaraDialogAction(
                    stringResource(R.string.cancel),
                    onClick = onDismiss,
                    role = AwaraDialogActionRole.Cancel,
                    enabled = !state.isRunning,
                ),
                AwaraDialogAction(
                    stringResource(R.string.comment_save),
                    onClick = { submit { onSave(current.copy(text = current.text.trim())) } },
                    enabled = !state.isRunning && current.text.isNotBlank(),
                    preferred = true,
                ),
            ),
    ) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(edit != null) {
            if (edit == null) return@LaunchedEffect
            withFrameNanos {}
            focus.requestFocus()
        }
        AwaraTextField(
            value = current.text,
            onValueChange = { onChange(current.copy(text = it)) },
            modifier = Modifier.heightIn(max = EDIT_FIELD_MAX_HEIGHT).focusRequester(focus),
            placeholder = stringResource(R.string.comment_body_hint),
            supportingText = state.failure?.asString(),
            isError = state.failure != null,
            readOnly = state.isRunning,
            singleLine = false,
        )
    }
}

/**
 * 确认删除自己的评论。
 *
 * @param id 为空时关上
 * @param onDelete 提交，返回没删成的原因
 */
@Composable
internal fun CommentDeleteDialog(
    id: String?,
    onDismiss: () -> Unit,
    onDelete: suspend (id: String) -> UiText?,
) {
    val state = remember(id) { Submission() }
    val submit = rememberSubmit(state, onDismiss)
    AwaraAlertDialog(
        visible = id != null,
        onDismissRequest = { if (!state.isRunning) onDismiss() },
        title = stringResource(R.string.comment_delete_title),
        message = stringResource(R.string.comment_delete_message),
        actions =
            listOf(
                AwaraDialogAction(
                    stringResource(R.string.cancel),
                    onClick = onDismiss,
                    role = AwaraDialogActionRole.Cancel,
                    enabled = !state.isRunning,
                    preferred = true,
                ),
                AwaraDialogAction(
                    stringResource(R.string.comment_delete_confirm),
                    onClick = { id?.let { submit { onDelete(it) } } },
                    role = AwaraDialogActionRole.Destructive,
                    enabled = !state.isRunning,
                ),
            ),
    ) {
        state.failure?.let {
            AwaraText(it.asString(), style = Awara.typography.footnote, color = Awara.colors.danger)
        }
    }
}
