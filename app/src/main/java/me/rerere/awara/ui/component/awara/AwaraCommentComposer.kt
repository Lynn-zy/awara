package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.image.staysAboveImagePreview
import me.rerere.awara.ui.style.Awara

private val COMPOSER_HORIZONTAL_PADDING = 6.dp
private val COMPOSER_VERTICAL_PADDING = 2.dp
private val COMPOSER_LOGGED_OUT_PADDING = 6.dp
private val COMPOSER_ELEVATION = 4.dp
private val COMPOSER_AVATAR_SIZE = 32.dp
private val COMPOSER_AVATAR_START_PADDING = 4.dp
private val COMPOSER_FIELD_VISUAL_MIN_HEIGHT = 40.dp
private val COMPOSER_FIELD_TOUCH_VERTICAL_INSET = 4.dp
private val COMPOSER_FIELD_HORIZONTAL_PADDING = 14.dp
private val COMPOSER_FIELD_VERTICAL_PADDING = 8.dp
private val COMPOSER_SEND_VISUAL_SIZE = 40.dp
private val COMPOSER_SEND_ICON_SIZE = 20.dp
private val COMPOSER_REPLY_BANNER_CANCEL_VISUAL_SIZE = 28.dp
private val COMPOSER_REPLY_CANCEL_ICON_SIZE = 18.dp
private const val COMPOSER_MAX_VISIBLE_LINES = 4
private const val REPLY_TARGET_PLACEHOLDER = "\u0000"

/**
 * 视频评论、作者主页留言与私信对话共用的底部输入栏：
 * - 登录态：可选左侧头像、1–4 行自动增高输入框（超过 4 行框内垂直滚动）、发送按钮（空内容禁用、发送中显示进度）；
 * - 回复某条评论时，在输入栏上方平滑展开「回复 某某」提示条与取消按钮；
 * - 未登录态：同外框内切换为全宽「登录后发表评论」按钮；
 * - 软键盘回车绑定为「发送」，发送后不主动收起键盘；默认参与大图预览遮挡层（图从输入栏下方飞出飞回）。
 *
 * @param value 当前输入草稿，由调用方持有
 * @param onValueChange 输入文本变更回调
 * @param onSend 点击发送或按下键盘「发送」键回调（仅在有非空白内容且未在发送中时触发）
 * @param loggedIn 当前是否已登录；为 `false` 时展示登录引导按钮
 * @param onLoginClick 未登录态点击登录引导按钮回调
 * @param loginPromptText 未登录态引导按钮文案，默认「登录后发表评论」
 * @param placeholder 输入框占位文案，默认「发表评论…」
 * @param avatar 可选左侧当前用户头像；私信对话传 `null` 不显示头像
 * @param replyTargetName 正在回复的对象名称；非空时在输入栏上方显示回复提示条
 * @param onCancelReply 点击回复提示条取消按钮回调
 * @param hasContent 有没有可以发的内容；[value] 里只有替用户填好的「@对方」时由调用方传 `false`
 * @param sending 是否正在发送中；为 `true` 时锁定输入与重复提交并在发送按钮内展示进度
 * @param enabled 是否允许输入与发送（如离线播放本地文件时传 `false`）
 * @param maxLength 最大可输入字符数，超过时截断到上限
 * @param focusRequester 可选焦点控制器，供外部在点击「回复」时聚焦输入框弹键盘
 * @param staysAboveImagePreview 是否登记为大图预览的上方遮挡层
 */
@Composable
fun AwaraCommentComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    loggedIn: Boolean = true,
    onLoginClick: (() -> Unit)? = null,
    loginPromptText: String = stringResource(R.string.comment_login_to_post),
    placeholder: String = stringResource(R.string.comment_composer_placeholder),
    avatar: AwaraComposerAvatar? = null,
    replyTargetName: String? = null,
    onCancelReply: (() -> Unit)? = null,
    hasContent: Boolean = value.isNotBlank(),
    sending: Boolean = false,
    enabled: Boolean = true,
    maxLength: Int = Int.MAX_VALUE,
    focusRequester: FocusRequester? = null,
    staysAboveImagePreview: Boolean = true,
) {
    val colors = Awara.colors
    val containerShape = RoundedCornerShape(Awara.shapes.extraLarge)

    val baseContainerModifier =
        modifier
            .fillMaxWidth()
            .then(if (staysAboveImagePreview) Modifier.staysAboveImagePreview() else Modifier)
            .shadow(elevation = COMPOSER_ELEVATION, shape = containerShape, clip = false)
            .background(colors.floating, containerShape)

    if (!loggedIn) {
        Box(modifier = baseContainerModifier.padding(COMPOSER_LOGGED_OUT_PADDING)) {
            AwaraButton(
                text = loginPromptText,
                onClick = { onLoginClick?.invoke() },
                variant = AwaraButtonVariant.Secondary,
                enabled = onLoginClick != null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }

    val canSend = enabled && !sending && hasContent
    val hasReplyTarget = !replyTargetName.isNullOrBlank()
    var lastTarget by remember { mutableStateOf("") }
    SideEffect {
        if (hasReplyTarget) {
            lastTarget = replyTargetName.orEmpty()
        }
    }
    val displayTarget = if (hasReplyTarget) replyTargetName.orEmpty() else lastTarget

    // 登录态输入行内部自带上下 4dp 触控留白（总触控 48dp、视觉胶囊 40dp），外框补 2dp 与原型 6dp 总边距一致
    Column(
        modifier =
            baseContainerModifier.padding(
                horizontal = COMPOSER_HORIZONTAL_PADDING,
                vertical = COMPOSER_VERTICAL_PADDING,
            )
    ) {
        SmoothExpandableBox(expanded = hasReplyTarget) {
            ComposerReplyBanner(
                targetName = displayTarget,
                cancelEnabled = !sending && onCancelReply != null,
                onCancel = { onCancelReply?.invoke() },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (avatar != null) {
                Box(
                    modifier =
                        Modifier.height(AwaraCommentDefaults.MinTouchTarget)
                            .padding(start = COMPOSER_AVATAR_START_PADDING),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraAvatar(
                        model = avatar.model,
                        displayName = avatar.displayName,
                        size = COMPOSER_AVATAR_SIZE,
                    )
                }
            }

            ComposerMultilineField(
                value = value,
                onValueChange = { next ->
                    if (sending) return@ComposerMultilineField
                    val clamped =
                        clampComposerInput(current = value, next = next, maxLength = maxLength)
                    if (clamped != value) {
                        onValueChange(clamped)
                    }
                },
                placeholder = placeholder,
                // 输入框可用状态仅随外部 enabled 切换，发送中保持可聚焦避免收起键盘
                enabled = enabled,
                canSend = canSend,
                onSend = onSend,
                focusRequester = focusRequester,
                modifier = Modifier.weight(1f),
            )

            ComposerSendButton(
                canSend = canSend,
                sending = sending,
                onClick = onSend,
            )
        }
    }
}

/**
 * 按 [maxLength] 裁剪输入变更：允许删除已超长内容，输入或粘贴超长时截断到上限且不劈开 UTF-16 代理对。
 */
internal fun clampComposerInput(current: String, next: String, maxLength: Int): String {
    if (maxLength <= 0) return ""
    if (next.length <= maxLength || next.length < current.length) return next
    val end =
        if (Character.isHighSurrogate(next[maxLength - 1])) maxLength - 1
        else maxLength
    return next.substring(0, end)
}

/** 按当前语言的 `comment_reply_to` 模板拼装回复目标提示，确保日文等前置语序同样高亮用户名。 */
internal fun buildReplyTargetBannerText(
    template: String,
    targetName: String,
    secondaryColor: Color,
    emphasisColor: Color,
): AnnotatedString = buildAnnotatedString {
    val parts = template.split(REPLY_TARGET_PLACEHOLDER, limit = 2)
    if (parts.size == 2) {
        if (parts[0].isNotEmpty()) {
            withStyle(SpanStyle(color = secondaryColor)) { append(parts[0]) }
        }
        withStyle(SpanStyle(color = emphasisColor, fontWeight = FontWeight.SemiBold)) {
            append(targetName)
        }
        if (parts[1].isNotEmpty()) {
            withStyle(SpanStyle(color = secondaryColor)) { append(parts[1]) }
        }
    } else {
        withStyle(SpanStyle(color = emphasisColor, fontWeight = FontWeight.SemiBold)) {
            append(targetName)
        }
    }
}

@Composable
private fun ComposerReplyBanner(
    targetName: String,
    cancelEnabled: Boolean,
    onCancel: () -> Unit,
) {
    val colors = Awara.colors
    val template = stringResource(R.string.comment_reply_to, REPLY_TARGET_PLACEHOLDER)
    val bannerText =
        remember(template, targetName, colors.labelSecondary, colors.label) {
            buildReplyTargetBannerText(
                template = template,
                targetName = targetName,
                secondaryColor = colors.labelSecondary,
                emphasisColor = colors.label,
            )
        }
    val cancelDesc = stringResource(R.string.comment_composer_cancel_reply)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = bannerText,
            style = Awara.typography.footnote.copy(color = colors.labelSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        ExpandedTouchContainer(
            visualWidth = COMPOSER_REPLY_BANNER_CANCEL_VISUAL_SIZE,
            visualHeight = COMPOSER_REPLY_BANNER_CANCEL_VISUAL_SIZE,
        ) {
            Box(
                modifier =
                    Modifier.defaultMinSize(
                            minWidth = AwaraCommentDefaults.MinTouchTarget,
                            minHeight = AwaraCommentDefaults.MinTouchTarget,
                        )
                        .semantics(mergeDescendants = true) { contentDescription = cancelDesc }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            enabled = cancelEnabled,
                            role = Role.Button,
                            onClick = onCancel,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Awara.icons.cancelFilled,
                    contentDescription = null,
                    tint =
                        if (cancelEnabled) colors.labelSecondary
                        else colors.labelSecondary.copy(alpha = DISABLED_CONTENT_ALPHA),
                    modifier =
                        Modifier.size(COMPOSER_REPLY_CANCEL_ICON_SIZE)
                            .awaraPressScale(
                                pressed = pressed && cancelEnabled,
                                targetScale = Awara.press.iconScale,
                            ),
                )
            }
        }
    }
}

@Composable
private fun ComposerMultilineField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    canSend: Boolean,
    onSend: () -> Unit,
    focusRequester: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val fieldShape = RoundedCornerShape(Awara.shapes.extraLarge)
    val textColor =
        if (enabled) colors.label else colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)

    val field = rememberFieldText(value, onValueChange)
    BasicTextField(
        value = field.shown,
        onValueChange = field.onChange,
        enabled = enabled,
        singleLine = false,
        minLines = 1,
        maxLines = COMPOSER_MAX_VISIBLE_LINES,
        textStyle = Awara.typography.body.copy(color = textColor),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
        modifier =
            modifier
                .heightIn(min = AwaraCommentDefaults.MinTouchTarget)
                .staysInViewWhileFocused()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        decorationBox = { innerTextField ->
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(vertical = COMPOSER_FIELD_TOUCH_VERTICAL_INSET),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = COMPOSER_FIELD_VISUAL_MIN_HEIGHT)
                            .clip(fieldShape)
                            .background(colors.fillQuaternary)
                            .padding(
                                horizontal = COMPOSER_FIELD_HORIZONTAL_PADDING,
                                vertical = COMPOSER_FIELD_VERTICAL_PADDING,
                            ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        AwaraText(
                            text = placeholder,
                            style = Awara.typography.body,
                            color = colors.labelTertiary,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            }
        },
    )
}

@Composable
private fun ComposerSendButton(
    canSend: Boolean,
    sending: Boolean,
    onClick: () -> Unit,
) {
    val colors = Awara.colors
    val sendDesc = stringResource(R.string.comment_send)
    val sendingStateDesc = stringResource(R.string.comment_composer_sending)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val containerColor =
        when {
            sending || canSend -> colors.accentFill
            else -> colors.fill
        }
    val contentColor =
        when {
            sending || canSend -> colors.onAccent
            else -> colors.label.copy(alpha = DISABLED_CONTENT_ALPHA)
        }

    Box(
        modifier =
            Modifier.size(AwaraCommentDefaults.MinTouchTarget)
                .semantics(mergeDescendants = true) {
                    contentDescription = sendDesc
                    if (sending) {
                        stateDescription = sendingStateDesc
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = canSend && !sending,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.size(COMPOSER_SEND_VISUAL_SIZE)
                    .awaraPressScale(
                        pressed = pressed && canSend && !sending,
                        targetScale = Awara.press.iconScale,
                    )
                    .clip(CircleShape)
                    .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            if (sending) {
                AwaraLoadingIndicator(
                    prominent = false,
                    color = contentColor,
                    modifier = Modifier.size(COMPOSER_SEND_ICON_SIZE),
                )
            } else {
                Icon(
                    imageVector = Awara.icons.arrowUp,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(COMPOSER_SEND_ICON_SIZE),
                )
            }
        }
    }
}
