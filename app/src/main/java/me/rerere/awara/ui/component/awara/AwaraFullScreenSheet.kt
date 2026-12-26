package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val FULL_SHEET_MATERIAL_HEAD_HEIGHT = 50.dp
private val FULL_SHEET_APPLE_HEAD_HEIGHT = 52.dp
private val FULL_SHEET_APPLE_TOP_OFFSET = 10.dp
private val FULL_SHEET_LIFT_DISTANCE = 56.dp

/**
 * 全屏表单浮层：多字段输入场景（命名格式、发起私信、扫描规则等）共用。
 *
 * 支持从标题栏或滚到顶的表单主体向下 1:1 跟手拖动关闭；Material 3 风格下拉离开屏幕顶边时，
 * 上沿两角从直角平滑过渡至 28dp 圆角、底色同步过渡到容器色，和底下的页面分得开。
 * 软键盘弹出时自动收缩表单可视区并将底部操作区固定在键盘上方。
 *
 * @param visible 是否显示全屏表单，由调用方持有
 * @param onDismissRequest 点击关闭按钮、下拉关闭或按系统返回时调用
 * @param title 表单标题
 * @param confirmLabel 可选右上角确认操作文案（如「保存」「发送」）；为空时不显示确认按钮
 * @param onConfirm 右上角确认按钮点击回调；需同时传入 [confirmLabel] 才显示
 * @param confirmEnabled 右上角确认按钮是否可点
 * @param footer 可选固定在底部的操作按钮行，软键盘弹出时自动停在键盘上方
 * @param scrollable 主体是否自带纵向滚动；内部自带 `LazyColumn` 时传 `false`
 * @param dismissOnBackPress 是否允许按系统返回关闭
 * @param snackbarHost 可选叠加在全屏表单窗口顶层的提示条槽位（用于表单内操作反馈，不被表单窗口遮挡）
 * @param content 表单主体内容
 */
@Composable
fun AwaraFullScreenSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    confirmLabel: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    footer: (@Composable RowScope.() -> Unit)? = null,
    scrollable: Boolean = true,
    dismissOnBackPress: Boolean = true,
    snackbarHost: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Awara.colors
    val shapes = Awara.shapes
    val isMaterial = Awara.style == AwaraStyle.Material3
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    AwaraSheetWindowHost(
        visible = visible,
        onDismissRequest = onDismissRequest,
        config =
            SheetWindowConfig(
                allowUpwardRubberBand = false,
                dismissOnScrimTap = !isMaterial,
                dismissOnBackPress = dismissOnBackPress,
                clampTopOvershoot = true,
                containerColor = colors.background,
                liftedContainerColor = if (isMaterial) colors.bar else colors.background,
                topCornerRadius = if (isMaterial) 0.dp else shapes.sheet,
                liftedTopCornerRadius = shapes.sheet,
                liftRange = FULL_SHEET_LIFT_DISTANCE,
                drawBottomSkirt = false,
            ),
        viewportInsetsModifier =
            if (isMaterial) Modifier.imePadding()
            else
                Modifier.statusBarsPadding()
                    .compactAdaptiveVerticalPadding(
                        normal = FULL_SHEET_APPLE_TOP_OFFSET,
                        compact = 4.dp,
                        topOnly = true,
                    )
                    .imePadding(),
        sheetModifier = modifier.fillMaxSize().semantics { paneTitle = title },
        snackbarHost = snackbarHost,
    ) { controller, close ->
        AwaraSheetScaffoldContent(
            controller = controller,
            scrollable = scrollable,
            fillBodyHeight = true,
            noFooterBottomPadding = 24.dp,
            topPaddingWhenHeaderHidden = if (isMaterial) statusTop + 4.dp else 4.dp,
            footerDownwardOnlyDrag = true,
            header = {
                FullScreenSheetHeader(
                    title = title,
                    onClose = close,
                    confirmLabel = confirmLabel,
                    onConfirm = onConfirm,
                    confirmEnabled = confirmEnabled,
                    isMaterial = isMaterial,
                    modifier =
                        Modifier.fillMaxWidth()
                            .then(if (isMaterial) Modifier.statusBarsPadding() else Modifier)
                            .sheetVerticalDragHandle(controller, acceptsDownwardOnly = true),
                )
            },
            footer = footer,
            content = content,
        )
    }
}

@Composable
private fun FullScreenSheetHeader(
    title: String,
    onClose: () -> Unit,
    confirmLabel: String?,
    onConfirm: (() -> Unit)?,
    confirmEnabled: Boolean,
    isMaterial: Boolean,
    modifier: Modifier,
) {
    if (isMaterial) {
        Row(
            modifier =
                modifier
                    .height(FULL_SHEET_MATERIAL_HEAD_HEIGHT)
                    .padding(start = 4.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AwaraIconButton(
                icon = Awara.icons.close,
                contentDescription = stringResource(R.string.close),
                onClick = onClose,
            )
            AwaraText(
                text = title,
                style = Awara.typography.barTitle,
                color = Awara.colors.label,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (!confirmLabel.isNullOrBlank() && onConfirm != null) {
                AwaraButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    variant = AwaraButtonVariant.Text,
                    enabled = confirmEnabled,
                )
            }
        }
    } else {
        Box(
            modifier =
                modifier
                    .height(FULL_SHEET_APPLE_HEAD_HEIGHT)
                    .padding(horizontal = 6.dp),
        ) {
            AwaraButton(
                text = stringResource(R.string.cancel),
                onClick = onClose,
                variant = AwaraButtonVariant.Text,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            AwaraText(
                text = title,
                style = Awara.typography.barTitle,
                color = Awara.colors.label,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 90.dp),
            )
            if (!confirmLabel.isNullOrBlank() && onConfirm != null) {
                AwaraButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    variant = AwaraButtonVariant.Text,
                    enabled = confirmEnabled,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}
