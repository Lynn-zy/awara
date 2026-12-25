package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val BOTTOM_SHEET_MAX_WIDTH = 640.dp
private val BOTTOM_SHEET_TOP_MARGIN = 12.dp
private val BOTTOM_SHEET_COMPACT_TOP_MARGIN = 4.dp
private val MATERIAL_GRABBER_WIDTH = 32.dp
private val MATERIAL_GRABBER_HEIGHT = 4.dp
private val APPLE_GRABBER_WIDTH = 38.dp
private val APPLE_GRABBER_HEIGHT = 5.dp
private val GRABBER_ZONE_HEIGHT = 24.dp
private val SHEET_HEADER_MIN_HEIGHT = 40.dp
private const val GRABBER_ALPHA = 0.38f

/**
 * 底部抽屉：支持 1:1 跟手下拉关闭、位置与速度投射判关、顶部橡皮筋阻力、内部滚动与软键盘避让。
 *
 * 标题与底部按钮区固定不动；内容区默认可纵向滚动（内置 `LazyColumn` 等自带滚动容器时传
 * `scrollable = false`，同样通过嵌套滚动在列表到顶后无缝下拉关闭）。
 * 软键盘弹出时整张抽屉贴合键盘上沿，底部按钮紧贴键盘不被遮挡。
 *
 * @param visible 是否显示抽屉，由调用方持有
 * @param onDismissRequest 下拉关闭、点遮罩或按系统返回时调用
 * @param title 可选抽屉标题
 * @param headerAction 可选标题栏右侧操作（如关闭或快捷操作）
 * @param footer 可选固定在底部的操作按钮行（如「清空 / 确认」）
 * @param scrollable 内容区是否由抽屉自带纵向滚动；内部放置 `LazyColumn` 时传 `false`
 * @param dismissOnScrimTap 是否允许点击遮罩关闭
 * @param dismissOnBackPress 是否允许按系统返回关闭
 * @param snackbarHost 可选叠加在抽屉窗口顶层的提示条槽位（用于抽屉内操作反馈，不被抽屉窗口遮挡）
 * @param content 抽屉主体内容
 */
@Composable
fun AwaraBottomSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    headerAction: (@Composable () -> Unit)? = null,
    footer: (@Composable RowScope.() -> Unit)? = null,
    scrollable: Boolean = true,
    dismissOnScrimTap: Boolean = true,
    dismissOnBackPress: Boolean = true,
    snackbarHost: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val isDark = colors.background.luminance() < 0.5f
    // 深色下抽屉取 surface-container（colors.bar），确保内部 fillSecondary 控件胶囊清晰可见；浅色取 elevated（#FFFFFF）
    val sheetSurfaceColor =
        if (Awara.style == AwaraStyle.Material3 && isDark) colors.bar else colors.elevated

    AwaraSheetWindowHost(
        visible = visible,
        onDismissRequest = onDismissRequest,
        config =
            SheetWindowConfig(
                allowUpwardRubberBand = true,
                dismissOnScrimTap = dismissOnScrimTap,
                dismissOnBackPress = dismissOnBackPress,
                clampTopOvershoot = false,
                containerColor = sheetSurfaceColor,
                topCornerRadius = shapes.sheet,
                drawBottomSkirt = true,
            ),
        viewportInsetsModifier = Modifier.statusBarsPadding().imePadding(),
        sheetModifier =
            modifier
                .compactAdaptiveVerticalPadding(
                    normal = BOTTOM_SHEET_TOP_MARGIN,
                    compact = BOTTOM_SHEET_COMPACT_TOP_MARGIN,
                    topOnly = true,
                )
                .widthIn(max = BOTTOM_SHEET_MAX_WIDTH)
                .fillMaxWidth()
                .then(
                    if (!title.isNullOrBlank()) Modifier.semantics { paneTitle = title }
                    else Modifier
                ),
        snackbarHost = snackbarHost,
    ) { controller, _ ->
        AwaraSheetScaffoldContent(
            controller = controller,
            scrollable = scrollable,
            fillBodyHeight = false,
            noFooterBottomPadding = 16.dp,
            topPaddingWhenHeaderHidden = 8.dp,
            footerDownwardOnlyDrag = false,
            header = {
                SheetTopRegion(
                    title = title,
                    headerAction = headerAction,
                    controller = controller,
                )
            },
            footer = footer,
            content = content,
        )
    }
}

@Composable
private fun SheetTopRegion(
    title: String?,
    headerAction: (@Composable () -> Unit)?,
    controller: SheetDragController,
) {
    val hasHeader = !title.isNullOrBlank() || headerAction != null
    Column(modifier = Modifier.fillMaxWidth().sheetVerticalDragHandle(controller)) {
        SheetGrabber()
        if (hasHeader) {
            SheetHeader(
                title = title,
                headerAction = headerAction,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SheetGrabber() {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val handleWidth = if (isMaterial) MATERIAL_GRABBER_WIDTH else APPLE_GRABBER_WIDTH
    val handleHeight = if (isMaterial) MATERIAL_GRABBER_HEIGHT else APPLE_GRABBER_HEIGHT
    val handleColor =
        if (isMaterial) Awara.colors.labelSecondary.copy(alpha = GRABBER_ALPHA)
        else Awara.colors.labelTertiary

    Box(
        modifier = Modifier.fillMaxWidth().height(GRABBER_ZONE_HEIGHT),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.width(handleWidth)
                    .height(handleHeight)
                    .clip(CircleShape)
                    .background(handleColor)
        )
    }
}

@Composable
private fun SheetHeader(
    title: String?,
    headerAction: (@Composable () -> Unit)?,
    modifier: Modifier,
) {
    val titleStyle =
        when (Awara.style) {
            AwaraStyle.Material3 -> Awara.typography.title3
            AwaraStyle.Apple -> Awara.typography.headline
        }
    Row(
        modifier =
            modifier
                .heightIn(min = SHEET_HEADER_MIN_HEIGHT)
                .padding(start = 20.dp, end = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!title.isNullOrBlank()) {
            AwaraText(
                text = title,
                style = titleStyle,
                color = Awara.colors.label,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        } else {
            Box(modifier = Modifier.weight(1f))
        }
        headerAction?.invoke()
    }
}
