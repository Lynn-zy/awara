package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import me.rerere.awara.R

private val SIGNED_INTEGER_PATTERN = Regex("^[+-]?\\d+$")

/** 跳页输入的本地校验结果。 */
sealed interface JumpPageValidationResult {
    /** 页码有效，可跳转到 [targetPage]。 */
    data class Valid(val targetPage: Int) : JumpPageValidationResult

    /** 输入为空。 */
    data object Empty : JumpPageValidationResult

    /** 输入不是合法整数。 */
    data object NotANumber : JumpPageValidationResult

    /** 页码小于 1。 */
    data object TooSmall : JumpPageValidationResult

    /** 页码超过当前允许上限 [maxPage]。 */
    data class TooLarge(val maxPage: Int) : JumpPageValidationResult
}

/**
 * 已知总页数是否只是估算值，后面可能还有更多页。
 *
 * @param currentPage 当前已加载的页码
 * @param totalPages 当前已知总页数
 * @param allowProbeBeyondMaxPage 是否允许跳到超过 [totalPages] 的页码
 * @return 总页数应显示成「至少 N 页」时为 true
 */
internal fun hasEstimatedMorePages(
    currentPage: Int,
    totalPages: Int,
    allowProbeBeyondMaxPage: Boolean,
): Boolean = allowProbeBeyondMaxPage && totalPages > currentPage

/**
 * 校验跳页弹窗输入的页码文本。
 *
 * @param input 用户输入的原始文本
 * @param currentPage 当前已加载或显示的页码（用于超页探测判定）
 * @param totalPages 当前已知总页数
 * @param allowProbeBeyondMaxPage 是否允许在确认还有下一页时探测超过 [totalPages] 的页码
 * @return 合法页码或具体无效原因
 */
fun validateJumpPageInput(
    input: String,
    currentPage: Int,
    totalPages: Int,
    allowProbeBeyondMaxPage: Boolean = false,
): JumpPageValidationResult {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return JumpPageValidationResult.Empty
    if (!SIGNED_INTEGER_PATTERN.matches(trimmed)) return JumpPageValidationResult.NotANumber
    val safeMax = totalPages.coerceAtLeast(1)
    if (trimmed.startsWith("-")) return JumpPageValidationResult.TooSmall
    val parsed = trimmed.toIntOrNull() ?: return JumpPageValidationResult.TooLarge(safeMax)
    if (parsed < 1) return JumpPageValidationResult.TooSmall
    if (parsed <= safeMax) return JumpPageValidationResult.Valid(parsed)
    if (hasEstimatedMorePages(currentPage, safeMax, allowProbeBeyondMaxPage)) {
        return JumpPageValidationResult.Valid(parsed)
    }
    return JumpPageValidationResult.TooLarge(safeMax)
}

/**
 * 跳页弹窗：数字键盘输入目标页码，回车等价确认，无效输入在内联位置说明具体原因而不关闭弹窗。
 *
 * @param visible 是否显示弹窗
 * @param currentPage 当前已加载页码（仅在 [allowProbeBeyondMaxPage] 为 true 时用于判断是否已有下一页）
 * @param totalPages 总页数
 * @param onDismissRequest 请求关闭弹窗
 * @param onJump 输入校验通过后回调目标页码
 * @param allowProbeBeyondMaxPage 是否允许在确认还有下一页时探测超出已知总页数的页码
 */
@Composable
fun AwaraJumpPageDialog(
    visible: Boolean,
    currentPage: Int,
    totalPages: Int,
    onDismissRequest: () -> Unit,
    onJump: (Int) -> Unit,
    allowProbeBeyondMaxPage: Boolean = false,
) {
    val safeTotal = totalPages.coerceAtLeast(1)
    var lastVisible by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<JumpPageValidationResult?>(null) }
    var enterPressedInField by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val haptics = LocalHapticFeedback.current
    val currentVisible by rememberUpdatedState(visible)

    // 在进入可见的首帧同步清空上次残留输入与报错，避免弹窗刚打开时闪烁旧状态
    if (visible && !lastVisible) {
        input = ""
        validationError = null
        enterPressedInField = false
    }
    lastVisible = visible

    fun submit() {
        if (!currentVisible) return
        when (
            val result =
                validateJumpPageInput(
                    input = input,
                    currentPage = currentPage,
                    totalPages = safeTotal,
                    allowProbeBeyondMaxPage = allowProbeBeyondMaxPage,
                )
        ) {
            is JumpPageValidationResult.Valid -> {
                validationError = null
                onDismissRequest()
                onJump(result.targetPage)
            }
            else -> {
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
                validationError = result
            }
        }
    }

    val errorMessage =
        when (val err = validationError) {
            null,
            is JumpPageValidationResult.Valid -> null
            JumpPageValidationResult.Empty -> stringResource(R.string.pagination_jump_error_empty)
            JumpPageValidationResult.NotANumber ->
                stringResource(R.string.pagination_jump_error_not_number)
            JumpPageValidationResult.TooSmall ->
                stringResource(R.string.pagination_jump_error_too_small)
            is JumpPageValidationResult.TooLarge ->
                stringResource(R.string.pagination_jump_error_too_large, err.maxPage)
        }
    val estimatedTotal = hasEstimatedMorePages(currentPage, safeTotal, allowProbeBeyondMaxPage)
    val placeholder = if (estimatedTotal) "1–$safeTotal+" else "1–$safeTotal"
    val totalPagesMessage =
        stringResource(
            if (estimatedTotal) R.string.pagination_at_least_pages
            else R.string.pagination_total_pages,
            safeTotal,
        )

    AwaraAlertDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.pagination_jump_to_page),
        message = totalPagesMessage,
        actions =
            listOf(
                AwaraDialogAction(
                    label = stringResource(R.string.cancel),
                    role = AwaraDialogActionRole.Cancel,
                    onClick = onDismissRequest,
                ),
                AwaraDialogAction(
                    label = stringResource(R.string.pagination_jump_confirm),
                    preferred = true,
                    onClick = ::submit,
                ),
            ),
    ) {
        LaunchedEffect(visible) {
            if (visible) {
                withFrameNanos {}
                if (currentVisible) focusRequester.requestFocus()
            }
        }
        AwaraTextField(
            value = input,
            onValueChange = { next ->
                input = next
                if (validationError != null) validationError = null
            },
            modifier =
                Modifier.focusRequester(focusRequester).onPreviewKeyEvent { event ->
                    val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                    if (!isEnter) return@onPreviewKeyEvent false
                    // 仅配对本输入框收到的 KeyDown -> KeyUp 才提交，防止外部回车打开弹窗的抬起事件误触发
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            enterPressedInField = true
                            true
                        }
                        KeyEventType.KeyUp -> {
                            if (enterPressedInField) {
                                enterPressedInField = false
                                submit()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                },
            label = stringResource(R.string.pagination_page_number_label),
            placeholder = placeholder,
            supportingText = errorMessage,
            isError = errorMessage != null,
            singleLine = true,
            showClearButton = true,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
    }
}
