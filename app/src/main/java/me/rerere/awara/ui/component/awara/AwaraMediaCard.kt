package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.rerere.awara.R
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val WATCH_PROGRESS_BAR_HEIGHT = 3.dp

private const val MIN_IMAGE_CARD_ASPECT_RATIO = 0.55f
private const val MAX_IMAGE_CARD_ASPECT_RATIO = 2.2f

internal data class MediaCardStyleSpec(
    val gridRowSpacing: Dp,
    val gridTitleTopSpacing: Dp,
    val gridTitleHorizontalPadding: Dp,
    val gridAuthorTopSpacing: Dp,
    val rowVerticalPadding: Dp,
    val rowAuthorTopSpacing: Dp,
    val rowMetaTopSpacing: Dp,
    val useRipple: Boolean,
)

@Composable
internal fun currentMediaCardStyle(): MediaCardStyleSpec =
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MediaCardStyleSpec(
                gridRowSpacing = 14.dp,
                gridTitleTopSpacing = 9.dp,
                gridTitleHorizontalPadding = 2.dp,
                gridAuthorTopSpacing = 5.dp,
                rowVerticalPadding = 9.dp,
                rowAuthorTopSpacing = 6.dp,
                rowMetaTopSpacing = 3.dp,
                useRipple = true,
            )
        AwaraStyle.Apple ->
            MediaCardStyleSpec(
                gridRowSpacing = 16.dp,
                gridTitleTopSpacing = 7.dp,
                gridTitleHorizontalPadding = 0.dp,
                gridAuthorTopSpacing = 4.dp,
                rowVerticalPadding = 8.dp,
                rowAuthorTopSpacing = 5.dp,
                rowMetaTopSpacing = 2.dp,
                useRipple = false,
            )
    }

/**
 * 作品卡片、单列作品行与对应骨架屏共享的排版尺寸单一真源。
 *
 * 骨架屏直接引用本对象中的尺寸与文字样式，保证加载完成后位置与高度不跳动。
 */
object AwaraMediaCardDefaults {
    /** 双列视频卡片封面标准比例（与 Iwara 官网 220:160 一致）。 */
    const val GridCoverAspectRatio: Float = 220f / 160f

    /** 双列卡片网格左右边距。 */
    val GridHorizontalPadding: Dp = 12.dp

    /** 双列卡片网格顶部微距。 */
    val GridTopPadding: Dp = 4.dp

    /** 双列卡片列间距。 */
    val GridColumnSpacing: Dp = 10.dp

    /** 双列卡片行间距（Material 3 为 14dp，Apple 为 16dp）。 */
    val GridRowSpacing: Dp
        @Composable get() = currentMediaCardStyle().gridRowSpacing

    /** 图片瀑布流垂直间距。 */
    val MasonryVerticalSpacing: Dp = 14.dp

    /** 单列作品行左侧封面尺寸（140×102dp，与 220:160 比例一致）。 */
    val RowCoverWidth: Dp = 140.dp
    val RowCoverHeight: Dp = 102.dp

    /** 单列作品行水平内边距。 */
    val RowHorizontalPadding: Dp = 16.dp

    /** 单列作品行垂直内边距。 */
    val RowVerticalPadding: Dp
        @Composable get() = currentMediaCardStyle().rowVerticalPadding

    /** 单列作品行封面与正文间距。 */
    val RowContentGap: Dp = 12.dp

    /**
     * 卡片网格标准内容边距。
     *
     * @param bottom 底部导航、页码条占的高度
     * @param top 盖在列表上面的顶栏的高度
     */
    fun gridContentPadding(bottom: Dp = 0.dp, top: Dp = 0.dp): PaddingValues =
        PaddingValues(
            start = GridHorizontalPadding,
            end = GridHorizontalPadding,
            top = top + GridTopPadding,
            bottom = bottom,
        )

    internal val GridTitleStyle: TextStyle
        @Composable get() = Awara.typography.subhead.copy(fontWeight = FontWeight.Medium)

    internal val GridAuthorStyle: TextStyle
        @Composable
        get() =
            when (Awara.style) {
                AwaraStyle.Material3 -> Awara.typography.caption
                AwaraStyle.Apple -> Awara.typography.footnote
            }

    internal val RowTitleStyle: TextStyle
        @Composable get() = Awara.typography.callout.copy(fontWeight = FontWeight.Medium)

    internal val RowAuthorStyle: TextStyle
        @Composable get() = Awara.typography.footnote

    internal val RowMetaStyle: TextStyle
        @Composable
        get() = Awara.typography.footnote.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE)
}

/**
 * 双列视频作品卡片。
 *
 * 封面保持 220:160 比例，左上显示私享角标、底部渐变条显示「♥ 点赞数 · 相对时间」与时长；
 * 下方为两行省略标题与独占一行的作者头像和昵称。
 *
 * @param title 作品标题，最多两行省略
 * @param coverModel 封面数据（URL、本地资源、Drawable 等）；为空时展示统一暗底占位
 * @param likesText 点赞数文案
 * @param relativeTime 相对时间文案
 * @param duration 可选视频时长文案
 * @param authorName 作者昵称；为空时自动回退为「未知作者」
 * @param authorAvatarModel 作者头像数据；为空时展示兜底头像
 * @param onClick 点击卡片回调
 * @param isPrivate 是否为私享作品
 * @param workMode 是否启用工作模式封面遮罩，默认读取 [LocalWorkMode]
 */
@Composable
fun AwaraVideoCard(
    title: String,
    coverModel: Any?,
    likesText: String,
    relativeTime: String,
    duration: String?,
    authorName: String?,
    authorAvatarModel: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
    workMode: Boolean = LocalWorkMode.current,
) {
    MediaGridCardFrame(
        data =
            GridCardContent(
                title = title,
                coverModel = coverModel,
                coverAspectRatio = AwaraMediaCardDefaults.GridCoverAspectRatio,
                bottomOverlay = CoverBottomOverlay.InfoStrip(likesText, relativeTime, duration),
                imageCount = 1,
                isPrivate = isPrivate,
                isImageMedia = false,
                authorName = authorName,
                authorAvatarModel = authorAvatarModel,
                workMode = workMode,
            ),
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 双列图片作品卡片，支持按图片自身宽高比排布于双列瀑布流中。
 *
 * 多图作品在封面右上角展示图集数量角标；底部渐变信息条展示「♥ 点赞数 · 相对时间」。
 *
 * @param title 作品标题，最多两行省略
 * @param coverModel 封面图片数据；为空时展示统一暗底占位
 * @param likesText 点赞数文案
 * @param relativeTime 相对时间文案
 * @param authorName 作者昵称；为空时回退为「未知作者」
 * @param authorAvatarModel 作者头像数据
 * @param onClick 点击卡片回调
 * @param coverAspectRatio 封面宽高比，内部限制在合理范围内防止极端比例破坏瀑布流布局
 * @param imageCount 图集总张数，大于 1 时右上角显示多图角标
 * @param isPrivate 是否为私享作品
 * @param workMode 是否启用工作模式封面遮罩，默认读取 [LocalWorkMode]
 */
@Composable
fun AwaraImageCard(
    title: String,
    coverModel: Any?,
    likesText: String,
    relativeTime: String,
    authorName: String?,
    authorAvatarModel: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverAspectRatio: Float = AwaraMediaCardDefaults.GridCoverAspectRatio,
    imageCount: Int = 1,
    isPrivate: Boolean = false,
    workMode: Boolean = LocalWorkMode.current,
) {
    val safeRatio =
        if (coverAspectRatio.isFinite() && coverAspectRatio > 0f) {
            coverAspectRatio.coerceIn(MIN_IMAGE_CARD_ASPECT_RATIO, MAX_IMAGE_CARD_ASPECT_RATIO)
        } else {
            AwaraMediaCardDefaults.GridCoverAspectRatio
        }
    MediaGridCardFrame(
        data =
            GridCardContent(
                title = title,
                coverModel = coverModel,
                coverAspectRatio = safeRatio,
                bottomOverlay = CoverBottomOverlay.InfoStrip(likesText, relativeTime),
                imageCount = imageCount,
                isPrivate = isPrivate,
                isImageMedia = true,
                authorName = authorName,
                authorAvatarModel = authorAvatarModel,
                workMode = workMode,
            ),
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * 单列作品列表行：左侧 140×102dp 封面（带私享与右下时长角标），右侧两行标题、独占一行的作者信息与元信息。
 *
 * @param title 作品标题，最多两行省略
 * @param coverModel 封面数据；为空时展示统一暗底占位
 * @param likesText 点赞数文案（未传 [metaOverride] 时展示）
 * @param relativeTime 相对时间文案（未传 [metaOverride] 时展示）
 * @param duration 可选视频时长文案，展示于封面右下角
 * @param authorName 作者昵称；为空时回退为「未知作者」
 * @param authorAvatarModel 作者头像数据
 * @param onClick 点击整行回调
 * @param isPrivate 是否为私享作品
 * @param watchProgress 观看进度（`0f..1f`），画在元信息下方、贴齐封面底边。只给历史页用，其他列表不传
 * @param metaOverride 可选替代元信息文案（如历史页的「看到 02:10」或已下载页的画质体积）
 * @param workMode 是否启用工作模式封面遮罩，默认读取 [LocalWorkMode]
 */
@Composable
fun AwaraVideoRow(
    title: String,
    coverModel: Any?,
    likesText: String,
    relativeTime: String,
    duration: String?,
    authorName: String?,
    authorAvatarModel: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
    watchProgress: Float? = null,
    metaOverride: String? = null,
    workMode: Boolean = LocalWorkMode.current,
) {
    val colors = Awara.colors
    val cardStyle = currentMediaCardStyle()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val durationOverlay =
        duration?.takeIf { it.isNotBlank() }?.let { CoverBottomOverlay.DurationBadge(it) }
            ?: CoverBottomOverlay.None

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    if (!cardStyle.useRipple && pressed) colors.pressed else Color.Transparent
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = if (cardStyle.useRipple) ripple(bounded = true) else null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(
                    horizontal = AwaraMediaCardDefaults.RowHorizontalPadding,
                    vertical = cardStyle.rowVerticalPadding,
                ),
        horizontalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.RowContentGap),
        verticalAlignment = Alignment.Top,
    ) {
        AwaraMediaCover(
            coverModel = coverModel,
            shape = RoundedCornerShape(Awara.shapes.medium),
            isPrivate = isPrivate,
            bottomOverlay = durationOverlay,
            workMode = workMode,
            modifier =
                Modifier.width(AwaraMediaCardDefaults.RowCoverWidth)
                    .height(AwaraMediaCardDefaults.RowCoverHeight),
        )

        Column(
            modifier =
                Modifier.weight(1f)
                    .heightIn(min = AwaraMediaCardDefaults.RowCoverHeight)
                    .padding(vertical = 1.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AwaraText(
                    text = title.trim(),
                    style = AwaraMediaCardDefaults.RowTitleStyle,
                    color = colors.label,
                    maxLines = 2,
                )

                Spacer(modifier = Modifier.height(cardStyle.rowAuthorTopSpacing))
                MediaAuthorLine(
                    authorName = authorName,
                    avatarModel = authorAvatarModel,
                    textStyle = AwaraMediaCardDefaults.RowAuthorStyle,
                )

                Spacer(modifier = Modifier.height(cardStyle.rowMetaTopSpacing))
                RowMetaLine(
                    likesText = likesText,
                    relativeTime = relativeTime,
                    metaOverride = metaOverride,
                )
            }

            if (watchProgress != null) {
                WatchProgressBar(watchProgress, Modifier.padding(top = 6.dp))
            }
        }
    }
}

private data class GridCardContent(
    val title: String,
    val coverModel: Any?,
    val coverAspectRatio: Float,
    val bottomOverlay: CoverBottomOverlay,
    val imageCount: Int,
    val isPrivate: Boolean,
    val isImageMedia: Boolean,
    val authorName: String?,
    val authorAvatarModel: Any?,
    val workMode: Boolean,
)

@Composable
private fun MediaGridCardFrame(
    data: GridCardContent,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val cardStyle = currentMediaCardStyle()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val coverShape = RoundedCornerShape(Awara.shapes.large)
    // 外层下沿用 small 圆角包容左下角 18dp 头像，避免 16dp 大圆角斜切头像边沿
    val cardClipShape =
        RoundedCornerShape(
            topStart = Awara.shapes.large,
            topEnd = Awara.shapes.large,
            bottomStart = Awara.shapes.small,
            bottomEnd = Awara.shapes.small,
        )

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .awaraPressScale(pressed, Awara.press.cardScale)
                .clip(cardClipShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .then(
                    if (cardStyle.useRipple) {
                        Modifier.indication(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true),
                        )
                    } else {
                        Modifier
                    }
                )
    ) {
        AwaraMediaCover(
            coverModel = data.coverModel,
            shape = coverShape,
            isPrivate = data.isPrivate,
            imageCount = data.imageCount,
            bottomOverlay = data.bottomOverlay,
            isImageMedia = data.isImageMedia,
            workMode = data.workMode,
            modifier = Modifier.fillMaxWidth().aspectRatio(data.coverAspectRatio),
        )

        Spacer(modifier = Modifier.height(cardStyle.gridTitleTopSpacing))
        AwaraText(
            text = data.title.trim(),
            style = AwaraMediaCardDefaults.GridTitleStyle,
            color = Awara.colors.label,
            maxLines = 2,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = cardStyle.gridTitleHorizontalPadding),
        )

        Spacer(modifier = Modifier.height(cardStyle.gridAuthorTopSpacing))
        MediaAuthorLine(
            authorName = data.authorName,
            avatarModel = data.authorAvatarModel,
            textStyle = AwaraMediaCardDefaults.GridAuthorStyle,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = cardStyle.gridTitleHorizontalPadding),
        )
    }
}

@Composable
private fun MediaAuthorLine(
    authorName: String?,
    avatarModel: Any?,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val trimmed = authorName?.trim()?.takeIf { it.isNotEmpty() }
    val displayName = trimmed ?: stringResource(R.string.download_unknown_author)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AwaraAvatar(
            model = avatarModel,
            displayName = trimmed,
            size = CARD_AUTHOR_AVATAR_SIZE,
        )
        AwaraText(
            text = displayName,
            style = textStyle,
            color = Awara.colors.labelSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RowMetaLine(
    likesText: String,
    relativeTime: String,
    metaOverride: String?,
) {
    val style = AwaraMediaCardDefaults.RowMetaStyle
    val secondaryColor = Awara.colors.labelSecondary
    if (!metaOverride.isNullOrBlank()) {
        AwaraText(
            text = metaOverride,
            style = style,
            color = secondaryColor,
            maxLines = 1,
        )
        return
    }
    LikesAndTimeMetaRow(
        likesText = likesText,
        relativeTime = relativeTime,
        textStyle = style,
        contentColor = secondaryColor,
    )
}

/** 历史行的观看进度条，读屏会念出看到了百分之几。 */
@Composable
private fun WatchProgressBar(progress: Float, modifier: Modifier) {
    val fraction = progress.coerceIn(0f, 1f)
    val description =
        stringResource(R.string.media_watch_progress_accessibility, (fraction * 100).roundToInt())
    Box(
        modifier
            .fillMaxWidth()
            .height(WATCH_PROGRESS_BAR_HEIGHT)
            .clip(CircleShape)
            .background(Awara.colors.fill)
            .semantics { contentDescription = description }
    ) {
        Box(
            Modifier.fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(Awara.colors.accent, CircleShape)
        )
    }
}
