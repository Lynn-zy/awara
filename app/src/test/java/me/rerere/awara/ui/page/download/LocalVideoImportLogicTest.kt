package me.rerere.awara.ui.page.download

import android.os.Build
import me.rerere.awara.R
import me.rerere.awara.data.download.CustomScanRule
import me.rerere.awara.data.download.ScanFolderSummary
import me.rerere.awara.data.download.ScanRuleMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 本地视频导入页扫描分派策略、通知权限门控、结果提示映射与规则列表操作单元测试。 */
class LocalVideoImportLogicTest {
    @Test
    fun resolveDirectoryScanDispatchPlanSelectsExpectedBranch() {
        val customUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
        assertEquals(
            DirectoryScanDispatchPlan.ScanSavedTree(customUri),
            resolveDirectoryScanDispatchPlan(
                targetDirectoryUri = customUri,
                canScanDefaultDirectly = false,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            ),
        )

        assertEquals(
            DirectoryScanDispatchPlan.ScanDefaultDirect,
            resolveDirectoryScanDispatchPlan(
                targetDirectoryUri = "",
                canScanDefaultDirectly = true,
                sdkInt = Build.VERSION_CODES.TIRAMISU,
            ),
        )

        assertEquals(
            DirectoryScanDispatchPlan.RequestLegacyStoragePermission,
            resolveDirectoryScanDispatchPlan(
                targetDirectoryUri = "   ",
                canScanDefaultDirectly = false,
                sdkInt = Build.VERSION_CODES.P,
            ),
        )

        assertEquals(
            DirectoryScanDispatchPlan.RequestDefaultTreeAuthorization,
            resolveDirectoryScanDispatchPlan(
                targetDirectoryUri = "",
                canScanDefaultDirectly = false,
                sdkInt = Build.VERSION_CODES.Q,
            ),
        )
    }

    @Test
    fun shouldRequestNotificationPermissionRespectsApiLevelAndSessionFlag() {
        assertFalse(
            shouldRequestNotificationPermissionForScan(
                sdkInt = Build.VERSION_CODES.S_V2,
                hasRequestedInSession = false,
                isPermissionGranted = false,
            )
        )
        assertTrue(
            shouldRequestNotificationPermissionForScan(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                hasRequestedInSession = false,
                isPermissionGranted = false,
            )
        )
        assertFalse(
            shouldRequestNotificationPermissionForScan(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                hasRequestedInSession = true,
                isPermissionGranted = false,
            )
        )
        assertFalse(
            shouldRequestNotificationPermissionForScan(
                sdkInt = Build.VERSION_CODES.TIRAMISU,
                hasRequestedInSession = false,
                isPermissionGranted = true,
            )
        )
    }

    @Test
    fun resolveScanSummaryNoticePrioritizesMetadataThenRepairThenExistingThenEmpty() {
        val withMetadata =
            resolveScanSummaryNotice(
                ScanFolderSummary(
                    newlyImportedCount = 3,
                    repairedCount = 2,
                    metadataTargetCount = 4,
                    skippedExistingCount = 5,
                )
            )
        assertEquals(R.string.download_scan_started_message, withMetadata.messageResId)
        assertEquals(4, withMetadata.countArg)
        assertFalse(withMetadata.isSuccess)

        val repaired =
            resolveScanSummaryNotice(
                ScanFolderSummary(
                    newlyImportedCount = 0,
                    repairedCount = 2,
                    metadataTargetCount = 0,
                    skippedExistingCount = 5,
                )
            )
        assertEquals(R.string.download_scan_repaired_message, repaired.messageResId)
        assertEquals(2, repaired.countArg)
        assertTrue(repaired.isSuccess)

        val skippedOnly =
            resolveScanSummaryNotice(
                ScanFolderSummary(
                    newlyImportedCount = 0,
                    repairedCount = 0,
                    metadataTargetCount = 0,
                    skippedExistingCount = 7,
                )
            )
        assertEquals(R.string.download_scan_all_existing_message, skippedOnly.messageResId)
        assertEquals(7, skippedOnly.countArg)
        assertFalse(skippedOnly.isSuccess)

        val empty =
            resolveScanSummaryNotice(
                ScanFolderSummary(
                    newlyImportedCount = 0,
                    repairedCount = 0,
                    metadataTargetCount = 0,
                    skippedExistingCount = 0,
                )
            )
        assertEquals(R.string.download_scan_empty_message, empty.messageResId)
        assertNull(empty.countArg)
        assertFalse(empty.isSuccess)
    }

    @Test
    fun customScanRuleListHelpersHandleCrudDeduplicationAndReorder() {
        val r1 = createCustomScanRule(pattern = " {title}_{id} ", mode = ScanRuleMode.TEMPLATE, id = "1")
        assertEquals("{title}_{id}", r1.pattern)
        val r2 = createCustomScanRule(pattern = "{author} - {title} [{id}]", mode = ScanRuleMode.TEMPLATE, id = "2")

        var list = upsertCustomScanRule(emptyList(), r1)
        list = upsertCustomScanRule(list, r2)
        assertEquals(listOf("1", "2"), list.map { it.id })

        // 重复规则检测与新增拦截（同模式同表达式及模板语义等价均拦截；不同模式放行；编辑自身不误判）
        assertTrue(hasDuplicateCustomScanRule(list, " {title}_{id} ", ScanRuleMode.TEMPLATE))
        assertTrue(hasDuplicateCustomScanRule(list, "{TITLE}_{ID}", ScanRuleMode.TEMPLATE))
        assertTrue(
            hasDuplicateCustomScanRule(
                list,
                "{author}   -  { TITLE } [{ ID }]",
                ScanRuleMode.TEMPLATE,
            )
        )
        assertFalse(hasDuplicateCustomScanRule(list, "{title}_{id}", ScanRuleMode.REGEX))
        assertFalse(hasDuplicateCustomScanRule(list, "{title}_{id}", ScanRuleMode.TEMPLATE, excludeRuleId = "1"))
        val dup = createCustomScanRule(pattern = "{TITLE}_{ID}", mode = ScanRuleMode.TEMPLATE, id = "dup")
        assertEquals(list, upsertCustomScanRule(list, dup))

        // 编辑时改成与其他规则重复也应拦截
        val conflictEdit = r1.copy(pattern = r2.pattern)
        assertEquals(list, upsertCustomScanRule(list, conflictEdit))

        // 原地更新
        val r1Edited = r1.copy(pattern = "{title} [{id}]")
        list = upsertCustomScanRule(list, r1Edited)
        assertEquals("{title} [{id}]", list[0].pattern)

        // 排序与越界保护
        list = moveCustomScanRule(list, "2", -1)
        assertEquals(listOf("2", "1"), list.map { it.id })
        assertEquals(list, moveCustomScanRule(list, "2", -1))

        // 删除
        list = removeCustomScanRule(list, "2")
        assertEquals(listOf("1"), list.map { it.id })
        assertEquals(CustomScanRule("1", "{title} [{id}]", ScanRuleMode.TEMPLATE), list.single())
    }
}
