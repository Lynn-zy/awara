package me.rerere.awara.ui.component.awara

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val MATERIAL_DIALOG_MIN_WIDTH = 280.dp
private val MATERIAL_DIALOG_MAX_WIDTH = 312.dp
private val APPLE_DIALOG_WIDTH = 286.dp
/**
 * 确认弹窗向内部 [AwaraTextField] 暴露的首选确认动作；
 * 单行输入框按软键盘「完成」键时可直接触发，确保横屏按钮让位时仍可确认提交。
 */
internal val LocalAwaraDialogConfirmAction = compositionLocalOf<(() -> Unit)?> { null }

private val DIALOG_MIN_VISIBLE_BODY_HEIGHT = 88.dp
private val DIALOG_MEDIA_THUMB_WIDTH = 64.dp
private val DIALOG_MEDIA_THUMB_HEIGHT = 44.dp
private val DIALOG_BUTTON_MIN_TOUCH = 48.dp
private val MATERIAL_DIALOG_BUTTON_VISUAL_HEIGHT = 40.dp
private const val DIALOG_ENTER_SCALE_START = 0.90f

/** 弹窗按钮的语义角色。 */
enum class AwaraDialogActionRole {
    /** 常规确认或普通操作。 */
    Default,

    /** 取消或关闭操作。 */
    Cancel,

    /** 危险操作，两种风格均只使用红色文字，不填充红底。 */
    Destructive,
}

/**
 * 确认弹窗中的一个操作按钮。
 *
 * @property label 按钮文案
 * @property onClick 点击回调；点击后不会自动改写外部 `visible`，由调用方决定是否关闭
 * @property role 按钮语义角色
 * @property enabled 是否可点击
 * @property preferred 是否为首选强调操作（Apple 风格下加粗）
 */
@Immutable
data class AwaraDialogAction(
    val label: String,
    val onClick: () -> Unit,
    val role: AwaraDialogActionRole = AwaraDialogActionRole.Default,
    val enabled: Boolean = true,
    val preferred: Boolean = false,
)

/**
 * 确认弹窗中展示的作品小封面摘要块。
 *
 * @property title 作品标题，最多展示两行
 * @property subtitle 可选辅助说明（如画质、体积或作者名）
 * @property coverModel 封面数据源（URL、Bitmap、Drawable 等）
 * @property isImageMedia 是否为图片作品（缺图时切换对应占位图标）
 */
@Immutable
data class AwaraDialogMediaPreview(
    val title: String,
    val subtitle: String? = null,
    val coverModel: Any? = null,
    val isImageMedia: Boolean = false,
)

/**
 * 确认弹窗：支持问句标题、说明正文、作品小封面摘要与自定义内容（如输入框、复选框）。
 *
 * 标题固定在顶部、按钮固定在底部、中间内容超出一屏时在弹窗内部滚动；软键盘弹出时在剩余空间内居中，
 * 保证输入框与底部按钮不被键盘遮挡。危险操作只用红色文字。
 *
 * @param visible 是否显示弹窗，由调用方持有
 * @param onDismissRequest 按系统返回或点遮罩请求关闭时调用
 * @param title 问句式或简洁明确的标题
 * @param actions 操作按钮列表；横向排列时取消按钮在前、确认按钮在后，超过两项或 [stackedActions] 为 true 时纵向排布
 * @param message 可选说明正文，写明具体后果
 * @param mediaPreview 可选作品小封面预览块
 * @param stackedActions 是否强制纵向堆叠操作按钮
 * @param dismissOnBackPress 是否允许按系统返回关闭
 * @param dismissOnClickOutside 是否允许点击遮罩关闭
 * @param content 可选扩展内容区（如 [AwaraTextField]、复选框或长文本）
 */
@Composable
fun AwaraAlertDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    actions: List<AwaraDialogAction>,
    modifier: Modifier = Modifier,
    message: String? = null,
    mediaPreview: AwaraDialogMediaPreview? = null,
    stackedActions: Boolean = false,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var isRendered by remember { mutableStateOf(visible) }
    if (visible) isRendered = true
    if (!isRendered) return

    val currentKeyboardController by rememberUpdatedState(LocalSoftwareKeyboardController.current)
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentVisible by rememberUpdatedState(visible)
    val closeWithKeyboardHide = remember {
        {
            if (currentVisible) {
                currentKeyboardController?.hide()
                currentOnDismiss()
            }
        }
    }
    val primaryAction =
        actions.firstOrNull { it.preferred }
            ?: actions.lastOrNull { it.role != AwaraDialogActionRole.Cancel }
    val currentPrimaryAction by rememberUpdatedState(primaryAction)
    // 只要弹窗存在确认按钮就稳定保持 Done 键位，按钮禁用时不响应，避免启用态切换引起输入法重连
    val preferredConfirmAction =
        remember(primaryAction != null) {
            if (primaryAction != null) {
                {
                    val action = currentPrimaryAction
                    if (action != null && action.enabled) action.onClick()
                }
            } else {
                null
            }
        }

    val progress = remember { Animatable(0f, OVERLAY_PROGRESS_THRESHOLD) }
    val motion = Awara.motion
    val reduced = motion.reduced
    val openSpec =
        remember(motion.popup, motion.fade, reduced) {
            if (reduced) motion.fade.spec(OVERLAY_PROGRESS_THRESHOLD)
            else motion.popup.spec(OVERLAY_PROGRESS_THRESHOLD)
        }
    val closeSpec =
        remember(motion.popupOut, motion.fade, reduced) {
            if (reduced) motion.fade.spec(OVERLAY_PROGRESS_THRESHOLD)
            else motion.popupOut.spec(OVERLAY_PROGRESS_THRESHOLD)
        }

    LaunchedEffect(visible, openSpec, closeSpec) {
        if (!visible) currentKeyboardController?.hide()
        progress.animateTo(
            targetValue = if (visible) 1f else 0f,
            animationSpec = if (visible) openSpec else closeSpec,
        )
        if (!visible) isRendered = false
    }

    val bodyScrollState = rememberScrollState()

    AwaraOverlayDialog(
        interactive = visible,
        onDismissRequest = {
            if (dismissOnBackPress) closeWithKeyboardHide()
        },
        dismissOnBackPress = dismissOnBackPress,
    ) {
        Box(
            modifier = Modifier.fillMaxSize().ignoreOverlayTouches(!visible),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                        .background(Awara.colors.scrim)
                        .then(
                            if (dismissOnClickOutside) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures { closeWithKeyboardHide() }
                                }
                            } else {
                                Modifier
                            }
                        )
            )
            // 居中于软键盘与系统栏之间的可用区域，紧凑高度下自动收紧竖向外边距腾给输入行
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .systemBarsPadding()
                        .imePadding()
                        .compactAdaptiveVerticalPadding(normal = 16.dp, compact = 6.dp)
                        .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val animatedModifier =
                    modifier
                        .semantics { paneTitle = title }
                        .overlayCard(
                            shape = RoundedCornerShape(Awara.shapes.popup),
                            elevation =
                                if (Awara.style == AwaraStyle.Material3) 6.dp else 10.dp,
                            opacity = { progress.value.coerceIn(0f, 1f) },
                        ) {
                            val scale =
                                if (reduced) 1f
                                else DIALOG_ENTER_SCALE_START + (1f - DIALOG_ENTER_SCALE_START) * progress.value
                            scaleX = scale
                            scaleY = scale
                        }

                CompositionLocalProvider(
                    LocalAwaraDialogConfirmAction provides preferredConfirmAction
                ) {
                    when (Awara.style) {
                        AwaraStyle.Material3 ->
                            MaterialAlertDialogCard(
                                title = title,
                                message = message,
                                mediaPreview = mediaPreview,
                                actions = actions,
                                stackedActions = stackedActions || actions.size > 2,
                                scrollState = bodyScrollState,
                                content = content,
                                modifier = animatedModifier,
                            )
                        AwaraStyle.Apple ->
                            AppleAlertDialogCard(
                                title = title,
                                message = message,
                                mediaPreview = mediaPreview,
                                actions = actions,
                                stackedActions = stackedActions || actions.size > 2,
                                scrollState = bodyScrollState,
                                content = content,
                                modifier = animatedModifier,
                            )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialAlertDialogCard(
    title: String,
    message: String?,
    mediaPreview: AwaraDialogMediaPreview?,
    actions: List<AwaraDialogAction>,
    stackedActions: Boolean,
    scrollState: ScrollState,
    content: (@Composable ColumnScope.() -> Unit)?,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val hasScrollableBody = !message.isNullOrBlank() || mediaPreview != null || content != null

    OverlayHeaderBodyFooterLayout(
        minBodyHeight = DIALOG_MIN_VISIBLE_BODY_HEIGHT,
        fillBodyHeight = false,
        topPaddingWhenHeaderHidden = 16.dp,
        bottomPaddingWhenFooterHidden = 0.dp,
        modifier =
            modifier
                .widthIn(min = MATERIAL_DIALOG_MIN_WIDTH, max = MATERIAL_DIALOG_MAX_WIDTH)
                .fillMaxWidth()
                .background(colors.elevated)
                .blockBackgroundTap(),
        header = {
            AwaraText(
                text = title,
                style = Awara.typography.barTitle,
                color = colors.label,
                maxLines = 4,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(
                            start = 24.dp,
                            top = 24.dp,
                            end = 24.dp,
                            bottom = if (hasScrollableBody) 14.dp else 16.dp,
                        ),
            )
        },
        body =
            if (hasScrollableBody) {
                {
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (!message.isNullOrBlank()) {
                            AwaraText(
                                text = message,
                                style = Awara.typography.subhead,
                                color = colors.labelSecondary,
                            )
                        }
                        if (mediaPreview != null) {
                            DialogMediaPreviewCard(
                                preview = mediaPreview,
                                containerColor = colors.bar,
                            )
                        }
                        content?.invoke(this)
                    }
                }
            } else {
                null
            },
        footer =
            if (actions.isNotEmpty()) {
                {
                    if (stackedActions) {
                        Column(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            actions.forEach { action -> MaterialDialogActionButton(action) }
                        }
                    } else {
                        FlowRow(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            actions.forEach { action -> MaterialDialogActionButton(action) }
                        }
                    }
                }
            } else {
                null
            },
    )
}

@Composable
private fun MaterialDialogActionButton(action: AwaraDialogAction) {
    val colors = Awara.colors
    val interactionSource = remember { MutableInteractionSource() }
    val textColor =
        when {
            !action.enabled -> colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
            action.role == AwaraDialogActionRole.Destructive -> colors.danger
            else -> colors.accent
        }

    Box(
        modifier =
            Modifier.defaultMinSize(minWidth = DIALOG_BUTTON_MIN_TOUCH, minHeight = DIALOG_BUTTON_MIN_TOUCH)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = action.enabled,
                    role = Role.Button,
                    onClick = action.onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.height(MATERIAL_DIALOG_BUTTON_VISUAL_HEIGHT)
                    .clip(CircleShape)
                    .indication(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = textColor),
                    )
                    .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            AwaraText(
                text = action.label,
                style = Awara.typography.subhead.copy(fontWeight = FontWeight.Bold),
                color = textColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AppleAlertDialogCard(
    title: String,
    message: String?,
    mediaPreview: AwaraDialogMediaPreview?,
    actions: List<AwaraDialogAction>,
    stackedActions: Boolean,
    scrollState: ScrollState,
    content: (@Composable ColumnScope.() -> Unit)?,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val hasScrollableBody = !message.isNullOrBlank() || mediaPreview != null || content != null

    OverlayHeaderBodyFooterLayout(
        minBodyHeight = DIALOG_MIN_VISIBLE_BODY_HEIGHT,
        fillBodyHeight = false,
        topPaddingWhenHeaderHidden = 16.dp,
        bottomPaddingWhenFooterHidden = 0.dp,
        modifier =
            modifier
                .widthIn(max = APPLE_DIALOG_WIDTH)
                .fillMaxWidth()
                .background(colors.elevated)
                .blockBackgroundTap(),
        header = {
            AwaraText(
                text = title,
                style = Awara.typography.barTitle.copy(textAlign = TextAlign.Center),
                color = colors.label,
                maxLines = 4,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(
                            start = 18.dp,
                            top = 20.dp,
                            end = 18.dp,
                            bottom = if (hasScrollableBody) 8.dp else 16.dp,
                        ),
            )
        },
        body =
            if (hasScrollableBody) {
                {
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!message.isNullOrBlank()) {
                            AwaraText(
                                text = message,
                                style = Awara.typography.footnote.copy(textAlign = TextAlign.Center),
                                color = colors.labelSecondary,
                            )
                        }
                        if (mediaPreview != null) {
                            DialogMediaPreviewCard(
                                preview = mediaPreview,
                                containerColor = colors.fillQuaternary,
                            )
                        }
                        content?.invoke(this)
                    }
                }
            } else {
                null
            },
        footer =
            if (actions.isNotEmpty()) {
                {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = Awara.spacing.hairline,
                            color = colors.separator,
                        )
                        if (stackedActions) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                actions.forEachIndexed { index, action ->
                                    if (index > 0) {
                                        HorizontalDivider(
                                            thickness = Awara.spacing.hairline,
                                            color = colors.separator,
                                        )
                                    }
                                    AppleDialogActionButton(
                                        action = action,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        } else {
                            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                actions.forEachIndexed { index, action ->
                                    if (index > 0) {
                                        VerticalDivider(
                                            modifier = Modifier.fillMaxHeight(),
                                            thickness = Awara.spacing.hairline,
                                            color = colors.separator,
                                        )
                                    }
                                    AppleDialogActionButton(
                                        action = action,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                null
            },
    )
}

@Composable
private fun AppleDialogActionButton(
    action: AwaraDialogAction,
    modifier: Modifier,
) {
    val colors = Awara.colors
    val textColor =
        when {
            !action.enabled -> colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
            action.role == AwaraDialogActionRole.Destructive -> colors.danger
            else -> colors.accent
        }

    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .heightIn(min = DIALOG_BUTTON_MIN_TOUCH)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = action.enabled,
                    role = Role.Button,
                    onClick = action.onClick,
                )
                .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        AwaraText(
            text = action.label,
            style =
                Awara.typography.body.copy(
                    fontWeight = if (action.preferred) FontWeight.SemiBold else FontWeight.Normal
                ),
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun DialogMediaPreviewCard(
    preview: AwaraDialogMediaPreview,
    containerColor: Color,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(Awara.shapes.medium))
                .background(containerColor)
                .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraMediaCover(
            coverModel = preview.coverModel,
            shape = RoundedCornerShape(Awara.shapes.small),
            isImageMedia = preview.isImageMedia,
            modifier = Modifier.width(DIALOG_MEDIA_THUMB_WIDTH).height(DIALOG_MEDIA_THUMB_HEIGHT),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AwaraText(
                text = preview.title,
                style = Awara.typography.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = Awara.colors.label,
                maxLines = 2,
            )
            if (!preview.subtitle.isNullOrBlank()) {
                AwaraText(
                    text = preview.subtitle,
                    style = Awara.typography.caption,
                    color = Awara.colors.labelSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
