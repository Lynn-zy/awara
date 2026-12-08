package me.rerere.awara.ui.page.download

import android.os.Build
import androidx.annotation.StringRes
import java.util.UUID
import me.rerere.awara.R
import me.rerere.awara.data.download.CustomScanRule
import me.rerere.awara.data.download.ScanFolderSummary
import me.rerere.awara.data.download.ScanRuleMode
import me.rerere.awara.data.download.canonicalCustomScanRuleKey

/** 扫描确认后的权限与目录分派策略。 */
internal sealed interface DirectoryScanDispatchPlan {
    data class ScanSavedTree(val treeUri: String) : DirectoryScanDispatchPlan

    data object ScanDefaultDirect : DirectoryScanDispatchPlan

    data object RequestLegacyStoragePermission : DirectoryScanDispatchPlan

    data object RequestDefaultTreeAuthorization : DirectoryScanDispatchPlan
}

/** 扫描入库完成后的用户提示内容与级别。 */
internal data class ScanSummaryNotice(
    @param:StringRes val messageResId: Int,
    val countArg: Int? = null,
    val isSuccess: Boolean = false,
)

/** 常用第三方/历史命名格式的快速扫描预设。 */
internal data class ScanRulePreset(
    @param:StringRes val labelRes: Int,
    val pattern: String,
    val mode: ScanRuleMode,
    val sampleFileName: String,
)

internal val COMMON_SCAN_RULE_PRESETS =
    listOf(
        ScanRulePreset(
            labelRes = R.string.download_import_preset_author_title_id,
            pattern = "{author} - {title} [{id}]",
            mode = ScanRuleMode.TEMPLATE,
            sampleFileName = "CreatorName - Sample MMD [ox1pVQB5CC2Vxw].mp4",
        ),
        ScanRulePreset(
            labelRes = R.string.download_import_preset_title_underscore_id,
            pattern = "{title}_{id}",
            mode = ScanRuleMode.TEMPLATE,
            sampleFileName = "Sample MMD_ox1pVQB5CC2Vxw.mp4",
        ),
        ScanRulePreset(
            labelRes = R.string.download_import_preset_title_bracket_id,
            pattern = "{title} [{id}]",
            mode = ScanRuleMode.TEMPLATE,
            sampleFileName = "Sample MMD [ox1pVQB5CC2Vxw].mp4",
        ),
        ScanRulePreset(
            labelRes = R.string.download_import_preset_wildcard_regex,
            pattern = """^.+?\s+-\s+{title}\s*\[{id}\](?:\s*\[{quality}\])?$""",
            mode = ScanRuleMode.REGEX,
            sampleFileName = "Prefix - Sample MMD [ox1pVQB5CC2Vxw] [Source].mp4",
        ),
    )

/** 根据目标目录、默认目录直接扫描能力与系统版本解析扫描执行计划。 */
internal fun resolveDirectoryScanDispatchPlan(
    targetDirectoryUri: String,
    canScanDefaultDirectly: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): DirectoryScanDispatchPlan {
    if (targetDirectoryUri.isNotBlank()) {
        return DirectoryScanDispatchPlan.ScanSavedTree(targetDirectoryUri)
    }
    if (canScanDefaultDirectly) {
        return DirectoryScanDispatchPlan.ScanDefaultDirect
    }
    return if (sdkInt < Build.VERSION_CODES.Q) {
        DirectoryScanDispatchPlan.RequestLegacyStoragePermission
    } else {
        DirectoryScanDispatchPlan.RequestDefaultTreeAuthorization
    }
}

/** 判断扫描前是否需要先尝试请求通知权限，仅在 Android 13+ 且本轮未询问过时返回 true。 */
internal fun shouldRequestNotificationPermissionForScan(
    sdkInt: Int,
    hasRequestedInSession: Boolean,
    isPermissionGranted: Boolean,
): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU && !hasRequestedInSession && !isPermissionGranted

/** 将文件夹扫描结果映射为提示文案资源与展示级别。 */
internal fun resolveScanSummaryNotice(summary: ScanFolderSummary): ScanSummaryNotice =
    when {
        summary.metadataTargetCount > 0 ->
            ScanSummaryNotice(
                messageResId = R.string.download_scan_started_message,
                countArg = summary.metadataTargetCount,
            )
        summary.repairedCount > 0 ->
            ScanSummaryNotice(
                messageResId = R.string.download_scan_repaired_message,
                countArg = summary.repairedCount,
                isSuccess = true,
            )
        summary.skippedExistingCount > 0 ->
            ScanSummaryNotice(
                messageResId = R.string.download_scan_all_existing_message,
                countArg = summary.skippedExistingCount,
            )
        else -> ScanSummaryNotice(messageResId = R.string.download_scan_empty_message)
    }

/** 创建一条新的自定义扫描规则实例。 */
internal fun createCustomScanRule(
    pattern: String,
    mode: ScanRuleMode,
    id: String = UUID.randomUUID().toString(),
): CustomScanRule =
    CustomScanRule(
        id = id,
        pattern = pattern.trim(),
        mode = mode,
    )

/**
 * 判断列表中是否已存在相同模式与语义等价表达式的规则（编辑场景下可通过 [excludeRuleId] 排除自身）。
 *
 * @param rules 当前规则列表
 * @param pattern 待检查的规则文本
 * @param mode 待检查的规则模式
 * @param excludeRuleId 可选排除的规则 ID
 * @return 若存在重复规则则返回 true
 */
internal fun hasDuplicateCustomScanRule(
    rules: List<CustomScanRule>,
    pattern: String,
    mode: ScanRuleMode,
    excludeRuleId: String? = null,
): Boolean {
    if (pattern.isBlank()) return false
    val targetKey = canonicalCustomScanRuleKey(pattern, mode)
    return rules.any { existing ->
        existing.id != excludeRuleId &&
            canonicalCustomScanRuleKey(existing.pattern, existing.mode) == targetKey
    }
}

/** 新增或按 `id` 原地更新自定义扫描规则列表；若与其他规则重复则忽略并返回原列表。 */
internal fun upsertCustomScanRule(
    rules: List<CustomScanRule>,
    rule: CustomScanRule,
): List<CustomScanRule> {
    val normalizedRule = rule.copy(pattern = rule.pattern.trim())
    if (normalizedRule.pattern.isEmpty()) return rules
    if (
        hasDuplicateCustomScanRule(
            rules = rules,
            pattern = normalizedRule.pattern,
            mode = normalizedRule.mode,
            excludeRuleId = normalizedRule.id,
        )
    ) {
        return rules
    }
    val idx = rules.indexOfFirst { it.id == normalizedRule.id }
    if (idx < 0) return rules + normalizedRule
    return rules.toMutableList().apply { this[idx] = normalizedRule }
}

/** 按 `id` 删除一条自定义扫描规则。 */
internal fun removeCustomScanRule(
    rules: List<CustomScanRule>,
    ruleId: String,
): List<CustomScanRule> = rules.filterNot { it.id == ruleId }

/** 将指定规则在列表中上移或下移一位，越界时保持原列表不变。 */
internal fun moveCustomScanRule(
    rules: List<CustomScanRule>,
    ruleId: String,
    direction: Int,
): List<CustomScanRule> {
    if (direction == 0) return rules
    val idx = rules.indexOfFirst { it.id == ruleId }
    if (idx < 0) return rules
    val targetIdx = idx + direction
    if (targetIdx !in rules.indices) return rules
    return rules.toMutableList().apply {
        val item = removeAt(idx)
        add(targetIdx, item)
    }
}
