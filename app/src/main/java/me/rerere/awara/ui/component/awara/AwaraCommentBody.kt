package me.rerere.awara.ui.component.awara

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.memory.MemoryCache
import coil.request.ImageRequest
import me.rerere.awara.R
import me.rerere.awara.ui.component.image.LocalImagePreview
import me.rerere.awara.ui.component.image.PreviewImage
import me.rerere.awara.ui.component.image.imagePreviewSource
import me.rerere.awara.ui.component.image.rememberImagePreviewSource
import me.rerere.awara.ui.component.iwara.RichText
import me.rerere.awara.ui.component.iwara.comment.CommentBodySegment
import me.rerere.awara.ui.component.iwara.comment.splitCommentBody
import me.rerere.awara.ui.style.Awara

private val COMMENT_BODY_SEGMENT_GAP = 8.dp
private val COMMENT_IMAGE_ERROR_ICON_SIZE = 24.dp
private val COMMENT_LOAD_IMAGE_VISUAL_HEIGHT = 32.dp

/**
 * 评论正文与内嵌图片组合渲染：
 * - 复用 [splitCommentBody] 保持文本与图片的原始顺序；
 * - 文本段沿用 [RichText] 的 Markdown 解析、链接点击与长按选字能力，配色与字阶接入 [Awara] 令牌；
 * - 图片段支持关闭自动加载时展示「加载图片」按钮、加载中按 5:3 比例占位、失败点击重试及大图预览。
 *
 * @param body 原始 Markdown 评论正文
 * @param onLinkClick 点击正文中安全链接时的回调，传入完整原始 URL
 * @param autoLoadImages 是否自动加载内嵌图片；为 `false` 时需先点击「加载图片」按钮
 */
@Composable
fun AwaraCommentBody(
    body: String,
    onLinkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    autoLoadImages: Boolean = false,
) {
    val segments = remember(body) { normalizeCommentBodySegments(splitCommentBody(body)) }
    if (segments.isEmpty()) return

    val colors = Awara.colors
    val textStyle = AwaraCommentDefaults.BodyStyle.copy(color = colors.label)
    val richTextTheme = rememberAwaraRichTextTheme()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(COMMENT_BODY_SEGMENT_GAP),
    ) {
        segments.forEach { segment ->
            when (segment) {
                is CommentBodySegment.Text -> {
                    SelectionContainer {
                        RichText(
                            text = segment.value,
                            onLinkClick = onLinkClick,
                            style = textStyle,
                            richTextTheme = richTextTheme,
                            fallbackLinkIcon = Awara.icons.link,
                        )
                    }
                }
                is CommentBodySegment.Image -> {
                    DisableSelection {
                        AwaraCommentImage(
                            url = segment.url,
                            alt = segment.alt,
                            autoLoad = autoLoadImages,
                        )
                    }
                }
            }
        }
    }
}

private fun normalizeCommentBodySegments(
    raw: List<CommentBodySegment>,
): List<CommentBodySegment> {
    if (raw.isEmpty()) return emptyList()
    return buildList(raw.size) {
        raw.forEachIndexed { index, segment ->
            when (segment) {
                is CommentBodySegment.Image -> add(segment)
                is CommentBodySegment.Text -> {
                    val afterImage = index > 0 && raw[index - 1] is CommentBodySegment.Image
                    val beforeImage =
                        index < raw.lastIndex && raw[index + 1] is CommentBodySegment.Image
                    var text = segment.value
                    if (afterImage) text = text.trimStart('\r', '\n')
                    if (beforeImage || index == raw.lastIndex) text = text.trimEnd('\r', '\n')
                    if (text.isNotBlank()) {
                        add(CommentBodySegment.Text(text))
                    }
                }
            }
        }
    }
}

/**
 * 评论内嵌图片控件：
 * - [autoLoad] 为 `false` 且尚未手动触发时显示小号「加载图片」按钮；
 * - 加载中与失败态均按 5:3 比例占位（最大 200×120dp），加载完成后高度不跳；
 * - 加载失败时可点击原地重试；
 * - 加载成功后 [imagePreviewSource] 直接标在图片本身上，点开无缝飞入全屏大图预览。
 *
 * @param url 图片地址（已通过安全协议校验）
 * @param alt 可选替代说明，供读屏与大图预览标题使用
 * @param autoLoad 是否自动开始加载
 */
@Composable
fun AwaraCommentImage(
    url: String,
    alt: String,
    autoLoad: Boolean,
    modifier: Modifier = Modifier,
) {
    // 仅持久化用户针对该 URL 的手动授权，关闭自动加载设置后不会把之前自动加载过的图错记为手动授权
    var manuallyRequested by rememberSaveable(url) { mutableStateOf(false) }
    if (!autoLoad && !manuallyRequested) {
        // 保留 AwaraButton 内部 48dp 触控热区，对外仅上报 32dp 视觉高度，使上下视觉间距对齐原型的 8dp / 4dp
        ExpandedTouchContainer(
            visualHeight = COMMENT_LOAD_IMAGE_VISUAL_HEIGHT,
            modifier = modifier,
        ) {
            AwaraButton(
                text = stringResource(R.string.comment_image_load),
                onClick = { manuallyRequested = true },
                variant = AwaraButtonVariant.Subtle,
                size = AwaraButtonSize.Small,
                icon = Awara.icons.image,
            )
        }
        return
    }

    var retryKey by remember(url) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val request =
        remember(context, url, retryKey) {
            // 覆盖全局 Coil 默认占位图与红叉错误图，避免加载中或失败态透出旧资源盖住自定义提示
            val transparent = ColorDrawable(AndroidColor.TRANSPARENT)
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(true)
                .placeholder(transparent)
                .error(transparent)
                .fallback(transparent)
                .build()
        }
    // 淡入时按这里的方式缩放，不写会把图缩成中间一条
    val painter =
        key(url, retryKey) { rememberAsyncImagePainter(request, contentScale = ContentScale.Crop) }
    val state = painter.state
    val loaded = state as? AsyncImagePainter.State.Success
    val description = alt.ifBlank { stringResource(R.string.image_preview) }
    val preview = LocalImagePreview.current
    val previewSource = rememberImagePreviewSource()
    val cornerRadius = Awara.shapes.medium
    val shape = RoundedCornerShape(cornerRadius)
    val colors = Awara.colors

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val errorInteractionSource = remember { MutableInteractionSource() }
    val errorPressed by errorInteractionSource.collectIsPressedAsState()
    val isError = state is AsyncImagePainter.State.Error

    Box(
        modifier =
            modifier
                .widthIn(max = AwaraCommentDefaults.ImageMaxWidth)
                .fillMaxWidth()
                .aspectRatio(AwaraCommentDefaults.ImageAspectRatio)
                .awaraPressScale(
                    pressed = (pressed && loaded != null) || (errorPressed && isError),
                    targetScale = Awara.press.cardScale,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (loaded == null) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .clip(shape)
                        .background(colors.fillSecondary)
                        // 图还没出来时点它不算点评论
                        .pointerInput(Unit) { detectTapGestures {} }
            )
        }

        // imagePreviewSource 直接挂在无边框图片本身上；未加载成功时不暴露冗余图片语义且隐藏 painter 输出
        Image(
            painter = painter,
            contentDescription = if (loaded != null) description else null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier.fillMaxSize()
                    .alpha(if (loaded != null) 1f else 0f)
                    .then(
                        if (loaded != null) {
                            Modifier.imagePreviewSource(previewSource, cornerRadius)
                                .clip(shape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Image,
                                    onClick = {
                                        preview.open(
                                            PreviewImage(
                                                url = url,
                                                description = description,
                                                thumbnail =
                                                    loaded.result.memoryCacheKey
                                                        ?: MemoryCache.Key(url),
                                            ),
                                            previewSource,
                                        )
                                    },
                                )
                        } else {
                            Modifier
                        }
                    ),
        )

        when (state) {
            is AsyncImagePainter.State.Empty,
            is AsyncImagePainter.State.Loading -> {
                AwaraLoadingIndicator(prominent = false)
            }
            is AsyncImagePainter.State.Error -> {
                CommentImageErrorOverlay(
                    shape = shape,
                    interactionSource = errorInteractionSource,
                    onRetry = { retryKey++ },
                )
            }
            is AsyncImagePainter.State.Success -> Unit
        }
    }
}

@Composable
private fun CommentImageErrorOverlay(
    shape: RoundedCornerShape,
    interactionSource: MutableInteractionSource,
    onRetry: () -> Unit,
) {
    val colors = Awara.colors
    val failLabel = stringResource(R.string.comment_image_load_failed)

    Column(
        modifier =
            Modifier.fillMaxSize()
                .clip(shape)
                .semantics(mergeDescendants = true) { contentDescription = failLabel }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onRetry,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = Awara.icons.imageBroken,
            contentDescription = null,
            tint = colors.labelSecondary,
            modifier = Modifier.size(COMMENT_IMAGE_ERROR_ICON_SIZE),
        )
        AwaraText(
            text = failLabel,
            style = Awara.typography.caption.copy(textAlign = TextAlign.Center),
            color = colors.labelSecondary,
            maxLines = 2,
        )
    }
}
