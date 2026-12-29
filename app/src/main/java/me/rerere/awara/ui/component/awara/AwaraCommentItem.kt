package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val HEADER_META_HORIZONTAL_GAP = 6.dp
private val HEADER_META_BADGE_GAP = 4.dp
private val HEADER_META_WRAP_GAP = 4.dp
private val HEADER_MIN_NAME_WIDTH = 44.dp
private val MORE_BUTTON_VISUAL_WIDTH = 32.dp
private val MORE_BUTTON_VISUAL_HEIGHT = AwaraCommentDefaults.HeaderMinHeight
private val MORE_PRESS_PILL_HEIGHT = 28.dp
private val MORE_ICON_SIZE = 20.dp
private val ACTION_ICON_SIZE = 16.dp
private val ACTION_HORIZONTAL_PADDING = 8.dp
// 两条回复之间空 10dp；头像和名字热区向上最多伸 8dp，保留 2dp 缓冲不压住上一条「回复」看得见的下边缘
private val AUTHOR_TOUCH_MAX_TOP_OVERHANG = 8.dp
// 操作行距正文与「加载图片」按钮 4dp，按钮热区向上最多伸 4dp，避免反压上方可见下边缘
private val ACTION_BUTTON_MAX_TOP_OVERHANG = 4.dp

/**
 * 评论组之间的细分隔线：Material 3 两端各缩进 16dp，Apple 左侧缩进 16dp、右侧贴边。
 */
@Composable
fun AwaraCommentDivider(modifier: Modifier = Modifier) {
    val startPadding = AwaraCommentDefaults.ThreadHorizontalPadding
    val endPadding =
        if (Awara.style == AwaraStyle.Material3) AwaraCommentDefaults.ThreadHorizontalPadding
        else 0.dp
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = startPadding, end = endPadding)
                .height(Awara.spacing.hairline)
                .background(Awara.colors.separator)
    )
}

/**
 * 单条评论（支持一级评论与缩进回复）：
 * - 头部含头像、昵称、身份徽标、「作者」或「我」标记、相对时间与右侧「更多」按钮；
 * - 中部复用 [AwaraCommentBody] 渲染 Markdown 正文与内嵌图片；
 * - 底部左侧为「回复」，右侧（仅一级评论有回复时）为「展开 N 条回复」/「收起回复」；
 * - 全部可点按钮及头像/昵称热区均不小于 48dp，且在 360dp 窄屏、超长名字与已注销账号下不错位。
 *
 * @param item 单条评论展示数据
 * @param onLinkClick 点击正文中网址回调
 * @param isReply 是否作为二级回复渲染（使用 24dp 头像且不展示右侧展开回复按钮）
 * @param autoLoadImages 是否自动加载正文内嵌图片
 * @param onAuthorClick 点击头像或昵称进入主页回调；作者已注销或无主页标识时自动禁用
 * @param onReplyClick 点击「回复」回调；为 `null` 时隐藏「回复」按钮
 * @param onMoreClick 点击右侧「更多」按钮回调；为 `null` 时隐藏「更多」按钮
 * @param moreMenu 锚定在「更多」按钮同一容器内的下拉菜单插槽（如 `AwaraDropdownMenu`）
 * @param replyCount 该评论下的回复总数（大于 0 且非回复项时展示展开/收起按钮）
 * @param repliesExpanded 回复区当前是否已展开
 * @param onToggleReplies 点击「展开 N 条回复 / 收起回复」回调
 * @param onUnfold 收成一行时点开
 * @param onClick 点这条评论的文字和空白处，效果和「回复」一样；点头像、网址、图片和按钮不算。为空时不可点
 */
@Composable
fun AwaraCommentItem(
    item: AwaraCommentItemData,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    isReply: Boolean = false,
    autoLoadImages: Boolean = false,
    onAuthorClick: (() -> Unit)? = null,
    onReplyClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    moreMenu: (@Composable () -> Unit)? = null,
    replyCount: Int = 0,
    repliesExpanded: Boolean = false,
    onToggleReplies: (() -> Unit)? = null,
    onUnfold: () -> Unit = {},
    onClick: (() -> Unit)? = null,
) {
    val colors = Awara.colors
    val avatarSize =
        if (isReply) AwaraCommentDefaults.ReplyAvatarSize
        else AwaraCommentDefaults.TopLevelAvatarSize

    val displayName =
        when {
            item.authorDeleted -> stringResource(R.string.comment_user_deleted)
            !item.authorName.isNullOrBlank() -> item.authorName
            else -> stringResource(R.string.user_unknown)
        }
    val canClickAuthor = !item.authorDeleted && item.canOpenAuthorProfile && onAuthorClick != null
    val authorProfileA11y = stringResource(R.string.comment_open_author_profile_a11y, displayName)

    val markerBadge =
        when (item.authorRole) {
            AwaraCommentAuthorRole.Author ->
                AwaraLabelBadge(
                    label = stringResource(R.string.comment_tag_author),
                    tone = AwaraLabelTagTone.Accent,
                )
            AwaraCommentAuthorRole.Self ->
                AwaraLabelBadge(
                    label = stringResource(R.string.comment_me_badge),
                    tone = AwaraLabelTagTone.Neutral,
                )
            AwaraCommentAuthorRole.None -> null
        }
    val allBadges =
        remember(item.roleBadges, markerBadge) {
            if (markerBadge != null) item.roleBadges + markerBadge else item.roleBadges
        }

    val showToggleReplies = !isReply && replyCount > 0 && onToggleReplies != null
    val showActionRow = onReplyClick != null || showToggleReplies

    if (item.foldedText != null) {
        FoldedComment(item.foldedText, avatarSize, onUnfold, modifier) {
            if (showToggleReplies) {
                CommentActionRow(null, true, replyCount, repliesExpanded, onToggleReplies)
            }
        }
        return
    }

    CommentPressArea(onClick, modifier.fillMaxWidth()) { pressModifier ->
        Row(
            modifier = pressModifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AwaraCommentDefaults.AvatarToBodyGap),
            verticalAlignment = Alignment.Top,
        ) {
            CommentAuthorAvatar(
                model = if (item.authorDeleted) null else item.avatarModel,
                size = avatarSize,
                contentDescription = authorProfileA11y,
                onClick = if (canClickAuthor) onAuthorClick else null,
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CommentHeaderMeta(
                        displayName = displayName,
                        nameColor = if (item.authorDeleted) colors.labelSecondary else colors.label,
                        badges = allBadges,
                        relativeTimeText = item.relativeTimeText,
                        authorProfileA11y = authorProfileA11y,
                        onAuthorClick = if (canClickAuthor) onAuthorClick else null,
                        modifier = Modifier.weight(1f),
                    )

                    if (onMoreClick != null) {
                        Box {
                            CommentMoreButton(onClick = onMoreClick)
                            moreMenu?.invoke()
                        }
                    }
                }

                if (item.body.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(AwaraCommentDefaults.BodyTopSpacing))
                    AwaraCommentBody(
                        body = item.body,
                        onLinkClick = onLinkClick,
                        autoLoadImages = autoLoadImages,
                    )
                }

                if (showActionRow) {
                    Spacer(modifier = Modifier.height(AwaraCommentDefaults.ActionRowTopSpacing))
                    CommentActionRow(
                        onReplyClick = onReplyClick,
                        showToggleReplies = showToggleReplies,
                        replyCount = replyCount,
                        repliesExpanded = repliesExpanded,
                        onToggleReplies = onToggleReplies,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentAuthorAvatar(
    model: Any?,
    size: Dp,
    contentDescription: String,
    onClick: (() -> Unit)?,
) {
    if (onClick == null) {
        AwaraAvatar(model = model, size = size)
        return
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    ExpandedTouchContainer(
        visualWidth = size,
        visualHeight = size,
        maxTopOverhang = AUTHOR_TOUCH_MAX_TOP_OVERHANG,
    ) { visualTopPadding ->
        Box(
            modifier =
                Modifier.defaultMinSize(
                        minWidth = AwaraCommentDefaults.MinTouchTarget,
                        minHeight = AwaraCommentDefaults.MinTouchTarget,
                    )
                    .semantics(mergeDescendants = true) {
                        this.contentDescription = contentDescription
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.TopCenter,
        ) {
            AwaraAvatar(
                model = model,
                size = size,
                modifier =
                    Modifier.padding(top = visualTopPadding)
                        .awaraPressScale(
                            pressed = pressed,
                            targetScale = Awara.press.iconScale,
                        ),
            )
        }
    }
}

/**
 * 评论头部元信息排布：
 * - 常规宽度下「名字 + 徽标 + · 相对时间」单行垂直居中对齐；
 * - 360dp 窄屏或二级回复叠加长徽标与长相对时间放不下时，名字独占第一行省略，徽标与时间在下方流式折行，
 *   避免名字被挤没或时间被裁断。
 */
@Composable
private fun CommentHeaderMeta(
    displayName: String,
    nameColor: Color,
    badges: List<AwaraLabelBadge>,
    relativeTimeText: String,
    authorProfileA11y: String,
    onAuthorClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val nameStyle = AwaraCommentDefaults.AuthorNameStyle
    val metaStyle = AwaraCommentDefaults.MetaStyle
    val visibleBadges = remember(badges) { badges.filter { it.label.isNotEmpty() } }
    val hasTime = relativeTimeText.isNotBlank()
    val formattedTime = if (hasTime) "· $relativeTimeText" else ""

    Layout(
        modifier = modifier,
        content = {
            CommentAuthorNameButton(
                displayName = displayName,
                nameColor = nameColor,
                style = nameStyle,
                contentDescription = authorProfileA11y,
                onClick = onAuthorClick,
            )
            visibleBadges.forEach { badge ->
                AwaraLabelTag(text = badge.label, tone = badge.tone)
            }
            if (hasTime) {
                AwaraText(
                    text = formattedTime,
                    style = metaStyle,
                    color = colors.labelSecondary,
                    maxLines = 1,
                )
            }
        },
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val gapPx = HEADER_META_HORIZONTAL_GAP.roundToPx()
        val badgeGapPx = HEADER_META_BADGE_GAP.roundToPx()
        val wrapGapPx = HEADER_META_WRAP_GAP.roundToPx()
        val minNamePx = HEADER_MIN_NAME_WIDTH.roundToPx()
        val minRowHeightPx = AwaraCommentDefaults.HeaderMinHeight.roundToPx()

        val nameMeasurable = measurables.first()
        val tailMeasurables = measurables.drop(1)
        val tailPlaceables =
            tailMeasurables.map { it.measure(Constraints(maxWidth = maxWidth)) }

        val tailGapsPx =
            tailPlaceables.indices.sumOf { index ->
                when {
                    index == 0 -> 0
                    hasTime && index == tailPlaceables.lastIndex -> gapPx
                    else -> badgeGapPx
                }
            }
        val tailTotalWidth = tailPlaceables.sumOf { it.width } + tailGapsPx
        val remainingForName =
            maxWidth - tailTotalWidth - if (tailPlaceables.isNotEmpty()) gapPx else 0
        val fitsInline =
            tailPlaceables.isEmpty() ||
                maxWidth == Constraints.Infinity ||
                remainingForName >= minNamePx

        if (fitsInline) {
            val nameMaxWidth =
                if (maxWidth == Constraints.Infinity) Constraints.Infinity
                else remainingForName.coerceAtLeast(0)
            val namePlaceable = nameMeasurable.measure(Constraints(maxWidth = nameMaxWidth))
            val totalWidth =
                (namePlaceable.width +
                        (if (tailPlaceables.isNotEmpty()) gapPx + tailTotalWidth else 0))
                    .coerceIn(constraints.minWidth, maxWidth)
            val totalHeight =
                maxOf(
                        minRowHeightPx,
                        namePlaceable.height,
                        tailPlaceables.maxOfOrNull { it.height } ?: 0,
                    )
                    .coerceIn(constraints.minHeight, constraints.maxHeight)

            layout(totalWidth, totalHeight) {
                namePlaceable.placeRelative(0, (totalHeight - namePlaceable.height) / 2)
                var x = namePlaceable.width + gapPx
                tailPlaceables.forEachIndexed { index, item ->
                    item.placeRelative(x, (totalHeight - item.height) / 2)
                    val nextGap =
                        if (hasTime && index == tailPlaceables.lastIndex - 1) gapPx else badgeGapPx
                    x += item.width + nextGap
                }
            }
        } else {
            val namePlaceable = nameMeasurable.measure(Constraints(maxWidth = maxWidth))
            val rows = packWrappedRows(tailPlaceables, maxWidth, badgeGapPx)
            val firstRowHeight = maxOf(minRowHeightPx, namePlaceable.height)
            val rowHeights = rows.map { row -> row.maxOf { it.height } }
            val tailBlockHeight =
                rowHeights.sum() + (rowHeights.size - 1).coerceAtLeast(0) * wrapGapPx
            val maxTailRowWidth =
                rows.maxOfOrNull { row ->
                    row.sumOf { it.width } + (row.size - 1).coerceAtLeast(0) * badgeGapPx
                } ?: 0
            val totalWidth =
                maxOf(namePlaceable.width, maxTailRowWidth).coerceIn(constraints.minWidth, maxWidth)
            val totalHeight =
                (firstRowHeight + wrapGapPx + tailBlockHeight)
                    .coerceIn(constraints.minHeight, constraints.maxHeight)

            layout(totalWidth, totalHeight) {
                namePlaceable.placeRelative(0, (firstRowHeight - namePlaceable.height) / 2)
                var y = firstRowHeight + wrapGapPx
                rows.forEachIndexed { rowIndex, row ->
                    val rowHeight = rowHeights[rowIndex]
                    var x = 0
                    row.forEach { item ->
                        item.placeRelative(x, y + (rowHeight - item.height) / 2)
                        x += item.width + badgeGapPx
                    }
                    y += rowHeight + wrapGapPx
                }
            }
        }
    }
}

private enum class NameButtonSlot {
    Measure,
    Touch,
}

@Composable
private fun CommentAuthorNameButton(
    displayName: String,
    nameColor: Color,
    style: TextStyle,
    contentDescription: String,
    onClick: (() -> Unit)?,
) {
    if (onClick == null) {
        AwaraText(
            text = displayName,
            style = style,
            color = nameColor,
            maxLines = 1,
        )
        return
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    // 视觉宽度严格按文字实宽上报且文字自身宽度绝不超过该宽度，避免 44..47dp 剩余宽度时多画出侵占徽标间隙
    SubcomposeLayout { constraints ->
        val measuredText =
            subcompose(NameButtonSlot.Measure) {
                    AwaraText(
                        text = displayName,
                        style = style,
                        color = Color.Transparent,
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                .first()
                .measure(constraints)

        val textWidthDp = measuredText.width.toDp()
        val minTouchPx = AwaraCommentDefaults.MinTouchTarget.roundToPx()
        val touchWidth = maxOf(measuredText.width, minTouchPx)
        val touchHeight = maxOf(measuredText.height, minTouchPx)
        val topOverhangPx =
            computeTouchTopOverhangPx(
                visualHeightPx = measuredText.height,
                touchHeightPx = touchHeight,
                maxTopOverhangPx = AUTHOR_TOUCH_MAX_TOP_OVERHANG.roundToPx(),
            )
        val visualTopPaddingDp = topOverhangPx.toDp()

        val touchPlaceable =
            subcompose(NameButtonSlot.Touch) {
                    Box(
                        modifier =
                            Modifier.defaultMinSize(
                                    minWidth = AwaraCommentDefaults.MinTouchTarget,
                                    minHeight = AwaraCommentDefaults.MinTouchTarget,
                                )
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClickLabel = contentDescription,
                                    role = Role.Button,
                                    onClick = onClick,
                                ),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        AwaraText(
                            text = displayName,
                            style = style,
                            color = nameColor,
                            maxLines = 1,
                            modifier =
                                Modifier.padding(top = visualTopPaddingDp)
                                    .widthIn(max = textWidthDp)
                                    .alpha(if (pressed) Awara.press.dimAlpha else 1f),
                        )
                    }
                }
                .first()
                .measure(Constraints.fixed(touchWidth, touchHeight))

        layout(measuredText.width, measuredText.height) {
            touchPlaceable.placeRelative(0, -topOverhangPx)
        }
    }
}

@Composable
private fun CommentMoreButton(onClick: () -> Unit) {
    val colors = Awara.colors
    val moreDesc = stringResource(R.string.comment_action_more)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    ExpandedTouchContainer(
        visualWidth = MORE_BUTTON_VISUAL_WIDTH,
        visualHeight = MORE_BUTTON_VISUAL_HEIGHT,
    ) {
        Box(
            modifier =
                Modifier.defaultMinSize(
                        minWidth = AwaraCommentDefaults.MinTouchTarget,
                        minHeight = AwaraCommentDefaults.MinTouchTarget,
                    )
                    .semantics(mergeDescendants = true) { contentDescription = moreDesc }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier.size(MORE_BUTTON_VISUAL_WIDTH, MORE_PRESS_PILL_HEIGHT)
                        .awaraPressScale(
                            pressed = pressed,
                            targetScale = Awara.press.iconScale,
                        )
                        .clip(CircleShape)
                        .then(
                            if (pressed) Modifier.background(colors.pressed) else Modifier
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Awara.icons.more,
                    contentDescription = null,
                    tint = colors.labelSecondary,
                    modifier = Modifier.size(MORE_ICON_SIZE),
                )
            }
        }
    }
}

@Composable
private fun CommentActionRow(
    onReplyClick: (() -> Unit)?,
    showToggleReplies: Boolean,
    replyCount: Int,
    repliesExpanded: Boolean,
    onToggleReplies: (() -> Unit)?,
) {
    val colors = Awara.colors
    Row(
        modifier =
            Modifier.fillMaxWidth().height(AwaraCommentDefaults.ActionRowVisualHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onReplyClick != null) {
            CommentInlineActionButton(
                label = stringResource(R.string.comment_reply),
                leadingIcon = Awara.icons.reply,
                trailingIcon = null,
                contentColor = colors.labelSecondary,
                alignVisualStartToEdge = true,
                onClick = onReplyClick,
            )
        }
        // 右侧占据全部剩余空间并右对齐，避免双 weight 对半砍宽导致英/日文「展开回复」被提前截断
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (showToggleReplies && onToggleReplies != null) {
                val label =
                    if (repliesExpanded) {
                        stringResource(R.string.comment_collapse_replies)
                    } else {
                        pluralStringResource(R.plurals.comment_expand_replies, replyCount, replyCount)
                    }
                CommentInlineActionButton(
                    label = label,
                    leadingIcon = null,
                    trailingIcon =
                        if (repliesExpanded) Awara.icons.chevronUp else Awara.icons.chevronDown,
                    contentColor = colors.accent,
                    alignVisualStartToEdge = false,
                    onClick = onToggleReplies,
                )
            }
        }
    }
}

@Composable
internal fun CommentInlineActionButton(
    label: String,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
    contentColor: Color,
    alignVisualStartToEdge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val shape = RoundedCornerShape(Awara.shapes.small)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val topOverhang =
        computeTouchTopOverhang(
            visualHeight = AwaraCommentDefaults.ActionRowVisualHeight,
            maxTopOverhang = ACTION_BUTTON_MAX_TOP_OVERHANG,
        )

    Layout(
        modifier = modifier,
        content = {
            Box(
                modifier =
                    Modifier.defaultMinSize(
                            minWidth = AwaraCommentDefaults.MinTouchTarget,
                            minHeight = AwaraCommentDefaults.MinTouchTarget,
                        )
                        .semantics(mergeDescendants = true) { contentDescription = label }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onClick,
                        ),
                contentAlignment = Alignment.TopCenter,
            ) {
                Row(
                    modifier =
                        Modifier.padding(top = topOverhang)
                            .height(AwaraCommentDefaults.ActionRowVisualHeight)
                            .clip(shape)
                            .then(if (pressed) Modifier.background(colors.pressed) else Modifier)
                            .padding(horizontal = ACTION_HORIZONTAL_PADDING),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (leadingIcon != null) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(ACTION_ICON_SIZE),
                        )
                    }
                    AwaraText(
                        text = label,
                        style = AwaraCommentDefaults.ActionStyle,
                        color = contentColor,
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                    if (trailingIcon != null) {
                        Icon(
                            imageVector = trailingIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(ACTION_ICON_SIZE),
                        )
                    }
                }
            }
        },
    ) { measurables, constraints ->
        // 放开高度上限，确保 48dp 触控区不被外层 32dp 视觉行高压扁
        val touchPlaceable =
            measurables[0].measure(Constraints(maxWidth = constraints.maxWidth))
        val visualHeight = AwaraCommentDefaults.ActionRowVisualHeight.roundToPx()
        val insetPx = if (alignVisualStartToEdge) ACTION_HORIZONTAL_PADDING.roundToPx() else 0
        val reportedWidth = (touchPlaceable.width - insetPx).coerceAtLeast(0)
        layout(reportedWidth, visualHeight) {
            val x = if (alignVisualStartToEdge) -insetPx else 0
            touchPlaceable.placeRelative(x, -topOverhang.roundToPx())
        }
    }
}
