package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val FIELD_MIN_HEIGHT = 48.dp
private val FIELD_LEADING_ICON_SIZE = 20.dp

/**
 * 文本输入框，支持标签、占位提示、错误说明、清除按钮与禁用态。
 *
 * @param value 当前文本，由调用方持有
 * @param onValueChange 文本变更回调
 * @param label 可选字段标题
 * @param placeholder 可选占位提示文字
 * @param supportingText 可选底部辅助或错误说明
 * @param isError 是否处于错误状态
 * @param enabled 是否可编辑
 * @param readOnly 是否只读
 * @param singleLine 是否单行输入
 * @param maxLines 最大行数
 * @param leadingIcon 可选前置图标
 * @param trailingAction 可选自定义尾部操作（传入时覆盖 [showClearButton]）
 * @param showClearButton 非空且可编辑时是否在尾部显示清除按钮
 */
@Composable
fun AwaraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    leadingIcon: ImageVector? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    showClearButton: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val dialogConfirm = LocalAwaraDialogConfirmAction.current
    val currentDialogConfirm by rememberUpdatedState(dialogConfirm)
    val useDialogDoneAction =
        singleLine &&
            dialogConfirm != null &&
            keyboardOptions == KeyboardOptions.Default &&
            keyboardActions == KeyboardActions.Default
    val effectiveKeyboardOptions =
        if (useDialogDoneAction) KeyboardOptions(imeAction = ImeAction.Done) else keyboardOptions
    val effectiveKeyboardActions =
        if (useDialogDoneAction) {
            remember { KeyboardActions(onDone = { currentDialogConfirm?.invoke() }) }
        } else {
            keyboardActions
        }

    val fieldModifier = modifier.staysInViewWhileFocused()

    val resolvedTrailing: (@Composable () -> Unit)? =
        trailingAction
            ?: if (showClearButton && value.isNotEmpty() && enabled && !readOnly) {
                {
                    ClearInputButton { onValueChange("") }
                }
            } else {
                null
            }

    when (Awara.style) {
        AwaraStyle.Material3 ->
            MaterialTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = fieldModifier,
                label = label,
                placeholder = placeholder,
                supportingText = supportingText,
                isError = isError,
                enabled = enabled,
                readOnly = readOnly,
                singleLine = singleLine,
                maxLines = maxLines,
                leadingIcon = leadingIcon,
                trailingAction = resolvedTrailing,
                keyboardOptions = effectiveKeyboardOptions,
                keyboardActions = effectiveKeyboardActions,
            )
        AwaraStyle.Apple ->
            AppleTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = fieldModifier,
                label = label,
                placeholder = placeholder,
                supportingText = supportingText,
                isError = isError,
                enabled = enabled,
                readOnly = readOnly,
                singleLine = singleLine,
                maxLines = maxLines,
                leadingIcon = leadingIcon,
                trailingAction = resolvedTrailing,
                keyboardOptions = effectiveKeyboardOptions,
                keyboardActions = effectiveKeyboardActions,
            )
    }
}

/** 输入框里的文字连同光标，外面只存文字。 */
internal class FieldText(val shown: TextFieldValue, val onChange: (TextFieldValue) -> Unit)

/** 刚打开、或者外面换掉了文字（清空、替用户填好一段）时光标在末尾，接着就能写。 */
@Composable
internal fun rememberFieldText(value: String, onValueChange: (String) -> Unit): FieldText {
    val atEnd = TextFieldValue(value, TextRange(value.length))
    var field by remember { mutableStateOf(atEnd) }
    val shown = if (field.text == value) field else atEnd
    SideEffect { field = shown }
    return FieldText(shown) { next ->
        field = next
        if (next.text != value) onValueChange(next.text)
    }
}

/** 软键盘弹出、横竖屏切换让可视高度变小时，正在输入的框自动滚进可见区域。 */
@Composable
internal fun Modifier.staysInViewWhileFocused(): Modifier {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val containerHeightPx = LocalWindowInfo.current.containerSize.height
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    LaunchedEffect(hasFocus, imeBottomPx, containerHeightPx, screenHeightDp) {
        if (!hasFocus) return@LaunchedEffect
        withFrameNanos {}
        bringIntoViewRequester.bringIntoView()
    }
    return bringIntoViewRequester(bringIntoViewRequester).onFocusChanged { hasFocus = it.hasFocus }
}

/** 输入框尾部的清除按钮。 */
@Composable
internal fun ClearInputButton(onClick: () -> Unit) =
    AwaraIconButton(
        icon = Awara.icons.close,
        contentDescription = stringResource(R.string.clear_input),
        onClick = onClick,
        tint = Awara.colors.labelSecondary,
    )

@Composable
private fun MaterialTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    label: String?,
    placeholder: String?,
    supportingText: String?,
    isError: Boolean,
    enabled: Boolean,
    readOnly: Boolean,
    singleLine: Boolean,
    maxLines: Int,
    leadingIcon: ImageVector?,
    trailingAction: (@Composable () -> Unit)?,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
) {
    val colors = Awara.colors
    val disabledLabel = colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
    val disabledOutline = colors.outline.copy(alpha = DISABLED_CONTENT_ALPHA)
    val placeholderColor = colors.labelTertiary

    val field = rememberFieldText(value, onValueChange)
    OutlinedTextField(
        value = field.shown,
        onValueChange = field.onChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        readOnly = readOnly,
        textStyle = Awara.typography.body.copy(color = if (enabled) colors.label else disabledLabel),
        label =
            label?.let { text ->
                {
                    // 使用 OutlinedTextField 提供的 LocalTextStyle 以保留未聚焦 16sp 与上浮 12sp 缩放动画
                    AwaraText(
                        text = text,
                        style = LocalTextStyle.current,
                        maxLines = 1,
                    )
                }
            },
        placeholder =
            placeholder?.let { text ->
                {
                    AwaraText(
                        text = text,
                        style = Awara.typography.body,
                        color = if (enabled) placeholderColor else disabledLabel,
                        maxLines = if (singleLine) 1 else maxLines,
                    )
                }
            },
        leadingIcon =
            leadingIcon?.let { icon ->
                {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(FIELD_LEADING_ICON_SIZE),
                    )
                }
            },
        trailingIcon = trailingAction,
        supportingText =
            supportingText?.let { text ->
                {
                    AwaraText(
                        text = text,
                        style = Awara.typography.caption,
                    )
                }
            },
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        shape = RoundedCornerShape(Awara.shapes.medium),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.label,
                unfocusedTextColor = colors.label,
                disabledTextColor = disabledLabel,
                errorTextColor = colors.label,
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
                cursorColor = colors.accent,
                errorCursorColor = colors.danger,
                selectionColors =
                    TextSelectionColors(
                        handleColor = colors.accent,
                        backgroundColor = colors.accentSoft,
                    ),
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.outline,
                disabledBorderColor = disabledOutline,
                errorBorderColor = colors.danger,
                focusedLeadingIconColor = colors.labelSecondary,
                unfocusedLeadingIconColor = colors.labelSecondary,
                disabledLeadingIconColor = disabledLabel,
                errorLeadingIconColor = colors.danger,
                focusedTrailingIconColor = colors.labelSecondary,
                unfocusedTrailingIconColor = colors.labelSecondary,
                disabledTrailingIconColor = disabledLabel,
                errorTrailingIconColor = colors.danger,
                focusedLabelColor = colors.accent,
                unfocusedLabelColor = colors.labelSecondary,
                disabledLabelColor = disabledLabel,
                errorLabelColor = colors.danger,
                focusedPlaceholderColor = placeholderColor,
                unfocusedPlaceholderColor = placeholderColor,
                disabledPlaceholderColor = disabledLabel,
                errorPlaceholderColor = placeholderColor,
                focusedSupportingTextColor = colors.labelSecondary,
                unfocusedSupportingTextColor = colors.labelSecondary,
                disabledSupportingTextColor = disabledLabel,
                errorSupportingTextColor = colors.danger,
            ),
    )
}

@Composable
private fun AppleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    label: String?,
    placeholder: String?,
    supportingText: String?,
    isError: Boolean,
    enabled: Boolean,
    readOnly: Boolean,
    singleLine: Boolean,
    maxLines: Int,
    leadingIcon: ImageVector?,
    trailingAction: (@Composable () -> Unit)?,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
) {
    val colors = Awara.colors
    val shape = RoundedCornerShape(Awara.shapes.medium)
    val field = rememberFieldText(value, onValueChange)
    Column(
        modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (label != null) {
            AwaraText(
                text = label,
                style = Awara.typography.footnote.copy(fontWeight = FontWeight.Medium),
                color = if (isError) colors.danger else colors.labelSecondary,
                maxLines = 1,
            )
        }
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = FIELD_MIN_HEIGHT)
                    .background(colors.fillTertiary, shape)
                    .then(
                        if (isError) Modifier.border(1.dp, colors.danger, shape) else Modifier
                    )
                    .padding(start = 12.dp, end = if (trailingAction != null) 0.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colors.labelSecondary,
                )
            }
            BasicTextField(
                value = field.shown,
                onValueChange = field.onChange,
                modifier = Modifier.weight(1f).heightIn(min = FIELD_MIN_HEIGHT),
                enabled = enabled,
                readOnly = readOnly,
                textStyle = Awara.typography.body.copy(color = colors.label),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                singleLine = singleLine,
                maxLines = maxLines,
                cursorBrush = SolidColor(if (isError) colors.danger else colors.accent),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty() && placeholder != null) {
                            AwaraText(
                                text = placeholder,
                                style = Awara.typography.body,
                                color = colors.labelTertiary,
                                maxLines = if (singleLine) 1 else maxLines,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            trailingAction?.invoke()
        }
        if (supportingText != null) {
            AwaraText(
                text = supportingText,
                style = Awara.typography.caption,
                color = if (isError) colors.danger else colors.labelSecondary,
            )
        }
    }
}
