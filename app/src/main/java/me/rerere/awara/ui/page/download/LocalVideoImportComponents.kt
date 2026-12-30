package me.rerere.awara.ui.page.download

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.download.CustomScanRule
import me.rerere.awara.data.download.DEFAULT_DOWNLOAD_NAME_TEMPLATE
import me.rerere.awara.data.download.MatchedScanRuleSource
import me.rerere.awara.data.download.ParsedIwaraFileName
import me.rerere.awara.data.download.ScanFileMatchResult
import me.rerere.awara.data.download.ScanFolderSummary
import me.rerere.awara.data.download.ScanRuleMode
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.iwara.CompactTokenChip

private val CARD_CORNER_SHAPE = RoundedCornerShape(16.dp)
private val INNER_BOX_SHAPE = RoundedCornerShape(12.dp)

/**
 * 本地视频导入页主配置卡片：依次承载扫描目录与选目录操作、包含子文件夹开关以及当前生效的下载命名规则。
 */
@Composable
internal fun ImportPrimaryConfigCard(
    folderLabel: String,
    isUsingCurrentDownloadDir: Boolean,
    includeSubfolders: Boolean,
    downloadTemplate: String,
    hasAutoDownloadTemplateRule: Boolean,
    scanning: Boolean,
    onPickFolder: () -> Unit,
    onUseDownloadDir: () -> Unit,
    onIncludeSubfoldersChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_CORNER_SHAPE,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 选择文件夹按钮保留在路径下方，避免超长 SAF 目录路径被挤压截断
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.download_import_target_folder_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = folderLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.download_import_folder_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = onPickFolder,
                        enabled = !scanning,
                        shape = INNER_BOX_SHAPE,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(R.string.download_import_pick_folder))
                    }
                    if (!isUsingCurrentDownloadDir) {
                        TextButton(
                            onClick = onUseDownloadDir,
                            enabled = !scanning,
                        ) {
                            Text(text = stringResource(R.string.download_import_use_download_dir))
                        }
                    }
                }
            }

            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .toggleable(
                            value = includeSubfolders,
                            enabled = !scanning,
                            role = Role.Switch,
                            onValueChange = onIncludeSubfoldersChange,
                        )
                        .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.download_import_include_subfolders_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(R.string.download_import_include_subfolders_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = includeSubfolders,
                    onCheckedChange = null,
                    enabled = !scanning,
                    modifier = Modifier.scale(0.85f),
                )
            }

            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.download_import_current_naming_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = stringResource(R.string.download_import_current_naming_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = INNER_BOX_SHAPE,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = downloadTemplate,
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text =
                                if (hasAutoDownloadTemplateRule) {
                                    stringResource(
                                        R.string.download_import_builtin_official_default,
                                        DEFAULT_DOWNLOAD_NAME_TEMPLATE,
                                    )
                                } else {
                                    stringResource(
                                        R.string.download_import_current_naming_official_note
                                    )
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 可折叠的自定义扫描规则卡片，展开后依次提供已配置规则、常见格式快捷添加与实时文件名匹配测试。
 */
@Composable
internal fun CollapsibleCustomRulesCard(
    expanded: Boolean,
    customRules: List<CustomScanRule>,
    testFileName: String,
    testMatchResult: ScanFileMatchResult?,
    imeBottomPx: Int,
    scrollMaxValue: Int,
    onToggleExpanded: () -> Unit,
    onAddRuleClick: () -> Unit,
    onAddPresetClick: (ScanRulePreset) -> Unit,
    onMoveRuleUp: (String) -> Unit,
    onMoveRuleDown: (String) -> Unit,
    onEditRule: (CustomScanRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onTestFileNameChange: (String) -> Unit,
) {
    val arrowRotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "expand")

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CARD_CORNER_SHAPE,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clickable(onClick = onToggleExpanded)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.download_import_rules_section_title),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        if (customRules.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = customRules.size.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text =
                            if (customRules.isEmpty()) {
                                stringResource(R.string.download_import_custom_rules_subtitle_empty)
                            } else {
                                stringResource(
                                    R.string.download_import_custom_rules_subtitle_count,
                                    customRules.size,
                                )
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(arrowRotation),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    ConfiguredRulesSection(
                        customRules = customRules,
                        onAddRuleClick = onAddRuleClick,
                        onMoveRuleUp = onMoveRuleUp,
                        onMoveRuleDown = onMoveRuleDown,
                        onEditRule = onEditRule,
                        onDeleteRule = onDeleteRule,
                    )

                    QuickPresetsSection(
                        customRules = customRules,
                        onAddPresetClick = onAddPresetClick,
                    )

                    Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    FilenameMatcherSection(
                        testFileName = testFileName,
                        testMatchResult = testMatchResult,
                        imeBottomPx = imeBottomPx,
                        scrollMaxValue = scrollMaxValue,
                        onTestFileNameChange = onTestFileNameChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfiguredRulesSection(
    customRules: List<CustomScanRule>,
    onAddRuleClick: () -> Unit,
    onMoveRuleUp: (String) -> Unit,
    onMoveRuleDown: (String) -> Unit,
    onEditRule: (CustomScanRule) -> Unit,
    onDeleteRule: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.download_import_configured_rules_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = onAddRuleClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = stringResource(R.string.download_import_rule_add_button))
            }
        }

        if (customRules.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = INNER_BOX_SHAPE,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.download_import_rules_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
            }
        } else {
            Column {
                customRules.forEachIndexed { index, rule ->
                    if (index > 0) {
                        Divider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                        )
                    }
                    CustomScanRuleRow(
                        rule = rule,
                        canMoveUp = index > 0,
                        canMoveDown = index < customRules.lastIndex,
                        onMoveUp = { onMoveRuleUp(rule.id) },
                        onMoveDown = { onMoveRuleDown(rule.id) },
                        onEdit = { onEditRule(rule) },
                        onDelete = { onDeleteRule(rule.id) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickPresetsSection(
    customRules: List<CustomScanRule>,
    onAddPresetClick: (ScanRulePreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.download_import_presets_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (preset in COMMON_SCAN_RULE_PRESETS) {
                val presetLabel = stringResource(preset.labelRes)
                val alreadyAdded =
                    hasDuplicateCustomScanRule(
                        rules = customRules,
                        pattern = preset.pattern,
                        mode = preset.mode,
                    )
                CompactTokenChip(
                    text = presetLabel,
                    onClick = { onAddPresetClick(preset) },
                    leadingIcon =
                        if (alreadyAdded) Icons.Outlined.Check else Icons.Outlined.Add,
                    monospace = false,
                    highlighted = alreadyAdded,
                    enabled = !alreadyAdded,
                )
            }
        }
    }
}

@Composable
private fun FilenameMatcherSection(
    testFileName: String,
    testMatchResult: ScanFileMatchResult?,
    imeBottomPx: Int,
    scrollMaxValue: Int,
    onTestFileNameChange: (String) -> Unit,
) {
    val density = LocalDensity.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }
    var sectionSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isFocused, imeBottomPx, scrollMaxValue, sectionSize) {
        if (isFocused && imeBottomPx > 0 && sectionSize.width > 0 && sectionSize.height > 0) {
            // 将卡片底部内边距(16dp)与页面底部呼吸留白(20dp)一并带入视口，避免卡片紧贴输入法
            val extraBottomPx = with(density) { 36.dp.toPx() }
            bringIntoViewRequester.bringIntoView(
                Rect(
                    left = 0f,
                    top = 0f,
                    right = sectionSize.width.toFloat(),
                    bottom = sectionSize.height.toFloat() + extraBottomPx,
                )
            )
        }
    }

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .onSizeChanged { sectionSize = it }
                .bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.download_import_tester_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = testFileName,
            onValueChange = onTestFileNameChange,
            modifier =
                Modifier.fillMaxWidth().onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                },
            shape = INNER_BOX_SHAPE,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            placeholder = {
                Text(
                    text = "Iwara - Sample Video [ox1pVQB5CC2Vxw] [Source].mp4",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon =
                if (testFileName.isNotEmpty()) {
                    {
                        IconButton(onClick = { onTestFileNameChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    null
                },
            singleLine = true,
        )
        if (testFileName.isNotBlank()) {
            val sourceLabel =
                testMatchResult?.let { matched ->
                    when (val src = matched.source) {
                        is MatchedScanRuleSource.Custom ->
                            stringResource(
                                R.string.download_import_test_source_custom,
                                src.rule.pattern,
                            )
                        MatchedScanRuleSource.DownloadTemplate ->
                            stringResource(R.string.download_import_test_source_template)
                        MatchedScanRuleSource.OfficialDefault ->
                            stringResource(R.string.download_import_test_source_official)
                    }
                }
            ScanMatchResultCard(
                sourceLabel = sourceLabel,
                parsed = testMatchResult?.parsed,
            )
        }
    }
}

@Composable
private fun CustomScanRuleRow(
    rule: CustomScanRule,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = RoundedCornerShape(6.dp),
        ) {
            Text(
                text =
                    stringResource(
                        when (rule.mode) {
                            ScanRuleMode.TEMPLATE -> R.string.download_import_mode_template_short
                            ScanRuleMode.REGEX -> R.string.download_import_mode_regex_short
                        }
                    ),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        Text(
            text = rule.pattern,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ArrowUpward,
                    contentDescription = stringResource(R.string.download_import_rule_move_up),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ArrowDownward,
                    contentDescription = stringResource(R.string.download_import_rule_move_down),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.download_import_rule_edit_title),
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.download_import_rule_delete),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 固定在页面底部的扫描导入主操作栏，含扫描进度指示与最近一次导入统计摘要。
 */
@Composable
internal fun ImportBottomActionBar(
    scanning: Boolean,
    lastSummary: ScanFolderSummary?,
    onStartScan: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (scanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (lastSummary != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = INNER_BOX_SHAPE,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text =
                                joinFacts(
                                    stringResource(
                                        R.string.download_import_summary_imported,
                                        lastSummary.newlyImportedCount,
                                    ),
                                    stringResource(
                                        R.string.download_import_summary_repaired,
                                        lastSummary.repairedCount,
                                    ),
                                    stringResource(
                                        R.string.download_import_summary_existing,
                                        lastSummary.skippedExistingCount,
                                    ),
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                Button(
                    onClick = onStartScan,
                    enabled = !scanning,
                    shape = INNER_BOX_SHAPE,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DriveFolderUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text =
                            stringResource(
                                if (scanning) R.string.download_import_scanning_button
                                else R.string.download_import_start_button
                            )
                    )
                }
            }
        }
    }
}

/**
 * 展示单次文件名试跑结果的柔和卡片，同时服务于本地导入页与扫描规则编辑弹窗。
 *
 * @param sourceLabel 命中时的标题/来源说明；为 null 或 [parsed] 为 null 时展示未命中提示
 * @param parsed 解析得到的标题、视频 ID 与画质
 */
@Composable
internal fun ScanMatchResultCard(
    sourceLabel: String?,
    parsed: ParsedIwaraFileName?,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = INNER_BOX_SHAPE,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (parsed != null && sourceLabel != null) {
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                MatchFieldRow(
                    label = stringResource(R.string.download_import_test_label_title),
                    value = parsed.title,
                )
                MatchFieldRow(
                    label = stringResource(R.string.download_import_test_label_id),
                    value = parsed.resourceId,
                    monospace = true,
                )
                MatchFieldRow(
                    label = stringResource(R.string.download_import_test_label_quality),
                    value =
                        parsed.quality.ifBlank {
                            stringResource(R.string.download_import_test_quality_inferred)
                        },
                )
            } else {
                Text(
                    text = stringResource(R.string.download_import_test_not_matched),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MatchFieldRow(
    label: String,
    value: String,
    monospace: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp),
        )
        Text(
            text = value,
            style =
                MaterialTheme.typography.bodySmall.copy(
                    fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
                ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
