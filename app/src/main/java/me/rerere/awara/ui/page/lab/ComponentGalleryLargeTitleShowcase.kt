package me.rerere.awara.ui.page.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraCountBadge
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraLargeTitle
import me.rerere.awara.ui.component.awara.AwaraLargeTitleTopBar
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraProfileRow
import me.rerere.awara.ui.component.awara.AwaraProfileSubtitleTone
import me.rerere.awara.ui.component.awara.AwaraStatTileItem
import me.rerere.awara.ui.component.awara.AwaraStatTiles
import me.rerere.awara.ui.component.awara.LARGE_TITLE_HANDOVER_RATIO
import me.rerere.awara.ui.component.awara.rememberAwaraLargeTitleState
import me.rerere.awara.ui.style.Awara

private enum class DemoAccountMode(val label: String) {
    LoggedIn("已登录"),
    Recovering("恢复中"),
    Failed("失败"),
    Expired("已过期"),
    LoggedOut("未登录"),
}

/**
 * 实验室大标题顶栏、资料行、数字统计块与未读徽标展示区块。
 *
 * 内嵌真实可滚动预览视口，可直接手势拖动或点击快捷进度按钮核对大标题 1:1 跟手收拢为顶栏小标题的效果。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LargeTitleAndAccountShowcase() {
    val colors = Awara.colors
    val spacing = Awara.spacing
    val icons = Awara.icons
    val scope = rememberCoroutineScope()
    val previewScroll = rememberScrollState()
    val titleState = rememberAwaraLargeTitleState()
    var accountMode by remember { mutableStateOf(DemoAccountMode.LoggedIn) }
    var countsLoaded by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.content)) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(Awara.shapes.large))
                    .border(
                        spacing.hairline,
                        colors.separator,
                        RoundedCornerShape(Awara.shapes.large),
                    )
                    .background(colors.background)
        ) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(previewScroll)
                        .padding(bottom = spacing.group),
            ) {
                AwaraLargeTitle(
                    title = "库",
                    scrollOffsetPx = { previewScroll.value.toFloat() },
                    state = titleState,
                )
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.pageEdge),
                    verticalArrangement = Arrangement.spacedBy(spacing.group),
                ) {
                    AwaraListGroup(title = "离线") {
                        item("下载", leadingIcon = icons.download, leadingTone = AwaraItemTone.Accent) {}
                        item("已下载", leadingIcon = icons.checkCircle, leadingTone = AwaraItemTone.Success) {}
                        item("导入本地视频", leadingIcon = icons.folderImport, leadingTone = AwaraItemTone.Highlight) {}
                    }
                    AwaraListGroup(title = "记录") {
                        item("历史", leadingIcon = icons.history, leadingTone = AwaraItemTone.Warning) {}
                    }
                    AwaraListGroup(title = "收藏") {
                        item("播单", leadingIcon = icons.playlist, leadingTone = AwaraItemTone.Highlight) {}
                        item("最爱", leadingIcon = icons.like, leadingTone = AwaraItemTone.Like) {}
                    }
                }
            }

            AwaraLargeTitleTopBar(
                title = "库",
                scrollOffsetPx = { previewScroll.value.toFloat() },
                state = titleState,
                scrollState = previewScroll,
                windowInsets = WindowInsets(0),
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AwaraButton(
                text = "大标题展开",
                onClick = { scope.launch { previewScroll.animateScrollTo(0) } },
                variant = AwaraButtonVariant.Subtle,
                size = AwaraButtonSize.Small,
            )
            AwaraButton(
                text = "收拢一半",
                onClick = {
                    val mid = (titleState.effectiveHeightPx * LARGE_TITLE_HANDOVER_RATIO).toInt()
                    scope.launch { previewScroll.animateScrollTo(mid) }
                },
                variant = AwaraButtonVariant.Secondary,
                size = AwaraButtonSize.Small,
            )
            AwaraButton(
                text = "收成小标题",
                onClick = {
                    val collapsed = (titleState.effectiveHeightPx * 1.4f).toInt()
                    scope.launch { previewScroll.animateScrollTo(collapsed) }
                },
                variant = AwaraButtonVariant.Subtle,
                size = AwaraButtonSize.Small,
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DemoAccountMode.entries.forEach { mode ->
                AwaraFilterChip(
                    label = mode.label,
                    selected = accountMode == mode,
                    onClick = { accountMode = mode },
                )
            }
        }

        when (accountMode) {
            DemoAccountMode.LoggedIn ->
                AwaraProfileRow(
                    title = "KuroStudio_Official",
                    avatarModel = null,
                    avatarDisplayName = "KuroStudio_Official",
                    subtitle = "@kurostudio · 查看我的主页",
                    onClick = {},
                )
            DemoAccountMode.Recovering ->
                AwaraProfileRow(
                    title = "正在恢复登录…",
                    avatarModel = null,
                    avatarDisplayName = null,
                    loading = true,
                    onClick = null,
                )
            DemoAccountMode.Failed ->
                AwaraProfileRow(
                    title = "登录状态暂未恢复",
                    avatarModel = null,
                    avatarDisplayName = null,
                    subtitle = "点击重试",
                    subtitleTone = AwaraProfileSubtitleTone.Warning,
                    onClick = {},
                )
            DemoAccountMode.Expired ->
                AwaraProfileRow(
                    title = "登录已过期",
                    avatarModel = null,
                    avatarDisplayName = null,
                    subtitle = "点击重新登录",
                    subtitleTone = AwaraProfileSubtitleTone.Danger,
                    onClick = {},
                )
            DemoAccountMode.LoggedOut ->
                AwaraProfileRow(
                    title = "未登录",
                    avatarModel = null,
                    avatarDisplayName = null,
                    subtitle = "点击登录",
                    onClick = {},
                )
        }

        AwaraStatTiles(
            items =
                listOf(
                    AwaraStatTileItem(
                        label = "关注",
                        count = if (countsLoaded) 128 else null,
                        onClick = {},
                    ),
                    AwaraStatTileItem(
                        label = "粉丝",
                        count = if (countsLoaded) 12 else null,
                        onClick = {},
                    ),
                    AwaraStatTileItem(
                        label = "好友",
                        count = if (countsLoaded) 6 else null,
                        badgeCount = if (countsLoaded) 3 else 0,
                        onClick = {},
                    ),
                )
        )

        AwaraListGroup {
            switchItem(
                title = "模拟计数已加载",
                subtitle = "关闭时三项数字显示占位横线而不显示成 0",
                checked = countsLoaded,
                onCheckedChange = { countsLoaded = it },
            )
            item(
                title = "私信",
                leadingIcon = icons.message,
                leadingTone = AwaraItemTone.Accent,
                trailing = { AwaraCountBadge(count = 4) },
            ) {}
            item(
                title = "通知",
                leadingIcon = icons.notifications,
                leadingTone = AwaraItemTone.Highlight,
                trailing = { AwaraCountBadge(count = 128) },
            ) {}
        }
    }
}
