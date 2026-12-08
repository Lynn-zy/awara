package me.rerere.awara.ui.page.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import me.rerere.awara.R
import me.rerere.awara.data.download.CustomScanRule
import me.rerere.awara.data.download.ScanRuleError
import me.rerere.awara.data.download.ScanRuleMode
import me.rerere.awara.data.download.ScanRuleValidationResult
import me.rerere.awara.data.download.extractSupportedVideoStem
import me.rerere.awara.data.download.validateAndCompileScanRule
import me.rerere.awara.ui.component.iwara.CompactSegmentedSwitch
import me.rerere.awara.ui.component.iwara.CompactTokenChip
import me.rerere.awara.ui.component.iwara.insertTokenAtSelection

private val TEMPLATE_MODE_TOKENS =
    listOf("{title}", "{id}", "{quality}", "{author}", "{author_id}", "{date}", "{*}")
private val REGEX_MODE_TOKENS = listOf("{title}", "{id}", "{quality}")

/**
 * 新增或编辑单条自定义扫描规则的弹窗，支持模板/进阶正则双模式切换、去重校验、令牌快捷插入与即时文件名试跑。
 *
 * @param editingRule 待编辑的已有规则；为 null 时表示新建规则
 * @param existingRules 当前已配置的规则列表，用于实时判重
 * @param onConfirm 保存合法且不重复规则后的回调
 * @param onDismiss 关闭弹窗回调
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScanRuleEditorDialog(
    editingRule: CustomScanRule?,
    existingRules: List<CustomScanRule>,
    onConfirm: (CustomScanRule) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by remember(editingRule) { mutableStateOf(editingRule?.mode ?: ScanRuleMode.TEMPLATE) }
    var patternValue by
        remember(editingRule) {
            val initial = editingRule?.pattern.orEmpty()
            mutableStateOf(TextFieldValue(text = initial, selection = TextRange(initial.length)))
        }
    // 新建规则首次打开为空串，等用户编辑或点选令牌后再提示空值错误，避免一打开即标红
    var hasEditedPattern by remember(editingRule) { mutableStateOf(editingRule != null) }
    var sampleFileName by
        remember(editingRule) {
            mutableStateOf("CreatorName - Sample MMD [ox1pVQB5CC2Vxw].mp4")
        }

    val validation =
        remember(patternValue.text, mode) { validateAndCompileScanRule(patternValue.text, mode) }
    val validResult = validation as? ScanRuleValidationResult.Valid
    val isDuplicate =
        remember(existingRules, patternValue.text, mode, editingRule) {
            hasDuplicateCustomScanRule(
                rules = existingRules,
                pattern = patternValue.text,
                mode = mode,
                excludeRuleId = editingRule?.id,
            )
        }
    val errorText =
        when {
            validation is ScanRuleValidationResult.Invalid -> {
                if (!hasEditedPattern && validation.error == ScanRuleError.BLANK) {
                    null
                } else {
                    resolveScanRuleErrorMessage(validation)
                }
            }
            isDuplicate -> stringResource(R.string.download_import_rule_error_duplicate)
            else -> null
        }
    val canConfirm = validResult != null && !isDuplicate
    val sampleMatch =
        remember(validResult, sampleFileName) {
            val compiled = validResult?.compiled ?: return@remember null
            val stem = extractSupportedVideoStem(sampleFileName) ?: return@remember null
            compiled.matchStem(stem)
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(
                text =
                    stringResource(
                        if (editingRule == null) R.string.download_import_rule_add_title
                        else R.string.download_import_rule_edit_title
                    ),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CompactSegmentedSwitch(
                    options = listOf(ScanRuleMode.TEMPLATE, ScanRuleMode.REGEX),
                    selected = mode,
                    labelOf = { option ->
                        stringResource(
                            when (option) {
                                ScanRuleMode.TEMPLATE -> R.string.download_import_mode_template
                                ScanRuleMode.REGEX -> R.string.download_import_mode_regex
                            }
                        )
                    },
                    onSelect = { mode = it },
                )

                Text(
                    text =
                        stringResource(
                            when (mode) {
                                ScanRuleMode.TEMPLATE -> R.string.download_import_mode_template_hint
                                ScanRuleMode.REGEX -> R.string.download_import_mode_regex_hint
                            }
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = patternValue,
                        onValueChange = {
                            hasEditedPattern = true
                            patternValue = it
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        textStyle =
                            MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                        label = {
                            Text(
                                text =
                                    stringResource(
                                        when (mode) {
                                            ScanRuleMode.TEMPLATE ->
                                                R.string.download_import_rule_template_label
                                            ScanRuleMode.REGEX ->
                                                R.string.download_import_rule_regex_label
                                        }
                                    )
                            )
                        },
                        isError = errorText != null,
                        supportingText = errorText?.let { msg -> { Text(text = msg) } },
                        singleLine = false,
                        maxLines = 3,
                    )

                    val tokens =
                        when (mode) {
                            ScanRuleMode.TEMPLATE -> TEMPLATE_MODE_TOKENS
                            ScanRuleMode.REGEX -> REGEX_MODE_TOKENS
                        }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (token in tokens) {
                            CompactTokenChip(
                                text = token,
                                onClick = {
                                    hasEditedPattern = true
                                    patternValue = insertTokenAtSelection(patternValue, token)
                                },
                                monospace = true,
                            )
                        }
                    }
                }

                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.download_import_tester_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = sampleFileName,
                        onValueChange = { sampleFileName = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        textStyle =
                            MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                        placeholder = {
                            Text(text = stringResource(R.string.download_import_rule_test_input_label))
                        },
                        singleLine = true,
                    )

                    if (validResult != null && sampleFileName.isNotBlank()) {
                        ScanMatchResultCard(
                            sourceLabel =
                                if (sampleMatch != null) {
                                    stringResource(R.string.download_import_test_matched_title)
                                } else {
                                    null
                                },
                            parsed = sampleMatch,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!canConfirm) return@TextButton
                    val saved =
                        editingRule?.copy(
                            pattern = patternValue.text.trim(),
                            mode = mode,
                        )
                            ?: createCustomScanRule(
                                pattern = patternValue.text,
                                mode = mode,
                            )
                    onConfirm(saved)
                },
                enabled = canConfirm,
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

@Composable
private fun resolveScanRuleErrorMessage(invalid: ScanRuleValidationResult.Invalid): String =
    when (invalid.error) {
        ScanRuleError.BLANK -> stringResource(R.string.download_import_rule_error_blank)
        ScanRuleError.UNMATCHED_BRACE ->
            stringResource(R.string.download_naming_error_unmatched_brace)
        ScanRuleError.UNKNOWN_PLACEHOLDER ->
            stringResource(R.string.download_naming_error_unknown_placeholder, invalid.detail)
        ScanRuleError.ADJACENT_PLACEHOLDERS ->
            stringResource(R.string.download_naming_error_adjacent_placeholders)
        ScanRuleError.MISSING_TITLE_GROUP ->
            stringResource(R.string.download_import_rule_error_missing_title)
        ScanRuleError.MISSING_ID_GROUP ->
            stringResource(R.string.download_import_rule_error_missing_id)
        ScanRuleError.INVALID_REGEX ->
            stringResource(R.string.download_import_rule_error_invalid_regex, invalid.detail)
    }
