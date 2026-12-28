package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import me.rerere.awara.R
import me.rerere.awara.data.download.DEFAULT_DOWNLOAD_NAME_TEMPLATE
import me.rerere.awara.data.download.DownloadFileNameInput
import me.rerere.awara.data.download.DownloadNamePlaceholder
import me.rerere.awara.data.download.DownloadTemplateError
import me.rerere.awara.data.download.DownloadTemplateValidationResult
import me.rerere.awara.data.download.buildDownloadFileName
import me.rerere.awara.data.download.validateDownloadNameTemplate

private data class NamingTemplatePreset(
    val labelRes: Int,
    val template: String,
)

private val DOWNLOAD_NAMING_PRESETS =
    listOf(
        NamingTemplatePreset(
            labelRes = R.string.download_naming_preset_official,
            template = DEFAULT_DOWNLOAD_NAME_TEMPLATE,
        ),
        NamingTemplatePreset(
            labelRes = R.string.download_naming_preset_author_title,
            template = "{author} - {title} [{id}] [{quality}]",
        ),
        NamingTemplatePreset(
            labelRes = R.string.download_naming_preset_compact,
            template = "{title} [{id}] [{quality}]",
        ),
        NamingTemplatePreset(
            labelRes = R.string.download_naming_preset_date_author,
            template = "{date} - {author} - {title} [{id}]",
        ),
    )

private val PREVIEW_SAMPLE_INPUT =
    DownloadFileNameInput(
        title = "Sample MMD Dance",
        resourceId = "ox1pVQB5CC2Vxw",
        quality = "source",
        authorName = "CreatorName",
        authorId = "creator_id",
        publishedAtEpochSeconds = 1_741_305_600L, // 2025-03-07
        fallbackDate = LocalDate.of(2025, 3, 7),
    )

/**
 * 下载视频命名模板编辑弹窗，提供 2×2 常用预设网格、紧凑等宽占位符插入、实时校验与示例文件名预览。
 *
 * @param initialTemplate 当前已保存的命名模板
 * @param onConfirm 用户确认保存合法模板后的回调
 * @param onDismiss 弹窗关闭回调
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadNameTemplateDialog(
    initialTemplate: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var fieldValue by
        remember(initialTemplate) {
            mutableStateOf(
                TextFieldValue(
                    text = initialTemplate,
                    selection = TextRange(initialTemplate.length),
                )
            )
        }
    val validation = remember(fieldValue.text) { validateDownloadNameTemplate(fieldValue.text) }
    val validResult = validation as? DownloadTemplateValidationResult.Valid
    val errorText =
        (validation as? DownloadTemplateValidationResult.Invalid)?.let {
            resolveTemplateErrorMessage(it)
        }
    val previewFileName =
        remember(validResult) {
            validResult?.let { buildDownloadFileName(PREVIEW_SAMPLE_INPUT, it.normalizedTemplate) }
        }
    val isDefaultTemplate = fieldValue.text.trim() == DEFAULT_DOWNLOAD_NAME_TEMPLATE

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(
                text = stringResource(R.string.download_naming_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.download_naming_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.download_naming_presets_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isDefaultTemplate) {
                            Text(
                                text = stringResource(R.string.download_naming_reset_default),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier =
                                    Modifier.clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            fieldValue =
                                                TextFieldValue(
                                                    text = DEFAULT_DOWNLOAD_NAME_TEMPLATE,
                                                    selection =
                                                        TextRange(
                                                            DEFAULT_DOWNLOAD_NAME_TEMPLATE.length
                                                        ),
                                                )
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (rowPresets in DOWNLOAD_NAMING_PRESETS.chunked(2)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (preset in rowPresets) {
                                    CompactSelectableTile(
                                        text = stringResource(preset.labelRes),
                                        selected = fieldValue.text.trim() == preset.template,
                                        onClick = {
                                            fieldValue =
                                                TextFieldValue(
                                                    text = preset.template,
                                                    selection = TextRange(preset.template.length),
                                                )
                                        },
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                                if (rowPresets.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fieldValue,
                        onValueChange = { fieldValue = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        textStyle =
                            MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                        label = {
                            Text(text = stringResource(R.string.download_naming_template_label))
                        },
                        isError = errorText != null,
                        supportingText = errorText?.let { msg -> { Text(text = msg) } },
                        singleLine = false,
                        maxLines = 3,
                    )

                    Text(
                        text = stringResource(R.string.download_naming_placeholders_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (placeholder in DownloadNamePlaceholder.entries) {
                            CompactTokenChip(
                                text = placeholder.token,
                                onClick = {
                                    fieldValue =
                                        insertTokenAtSelection(fieldValue, placeholder.token)
                                },
                                monospace = true,
                            )
                        }
                    }
                }

                if (previewFileName != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.download_naming_preview_title),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = previewFileName,
                                style =
                                    MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { validResult?.let { onConfirm(it.normalizedTemplate) } },
                enabled = validResult != null,
            ) {
                Text(text = stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

/**
 * 在文本框当前选区或光标位置插入指定占位符令牌，并将光标移动到插入内容末尾。
 *
 * @param current 当前文本框值与选区状态
 * @param token 待插入的占位符字符串
 * @return 更新后的 [TextFieldValue]（无副作用）
 */
internal fun insertTokenAtSelection(current: TextFieldValue, token: String): TextFieldValue {
    val start = current.selection.min.coerceIn(0, current.text.length)
    val end = current.selection.max.coerceIn(0, current.text.length)
    val updated = buildString(current.text.length + token.length) {
        append(current.text, 0, start)
        append(token)
        append(current.text, end, current.text.length)
    }
    val cursor = start + token.length
    return TextFieldValue(text = updated, selection = TextRange(cursor))
}

@Composable
private fun resolveTemplateErrorMessage(
    invalid: DownloadTemplateValidationResult.Invalid
): String =
    when (invalid.error) {
        DownloadTemplateError.BLANK -> stringResource(R.string.download_naming_error_blank)
        DownloadTemplateError.FORBIDDEN_PATH_SEPARATOR ->
            stringResource(R.string.download_naming_error_path_separator)
        DownloadTemplateError.CONTROL_CHARACTER ->
            stringResource(R.string.download_naming_error_control_char)
        DownloadTemplateError.UNMATCHED_BRACE ->
            stringResource(R.string.download_naming_error_unmatched_brace)
        DownloadTemplateError.UNKNOWN_PLACEHOLDER ->
            stringResource(R.string.download_naming_error_unknown_placeholder, invalid.detail)
        DownloadTemplateError.MISSING_TITLE ->
            stringResource(R.string.download_naming_error_missing_title)
        DownloadTemplateError.MISSING_ID ->
            stringResource(R.string.download_naming_error_missing_id)
        DownloadTemplateError.ADJACENT_PLACEHOLDERS ->
            stringResource(R.string.download_naming_error_adjacent_placeholders)
    }
