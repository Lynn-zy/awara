package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.component.common.WorkModeCoverBox
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

// 封面属于始终深色的媒体画面，按设计规范单独保留暗底、渐变遮罩与白色前景
private val MediaCanvasBackground = Color(0xFF18181B)
private val MediaStripGradientEnd = Color(0xA8000000) // rgba(0, 0, 0, 0.66)
private val MediaSeenDimOverlay = Color(0x73000000) // 约等价 brightness(0.55)
private val MediaProgressTrack = Color(0x47FFFFFF) // rgba(255, 255, 255, 0.28)
private val MediaFallbackIconTint = Color(0x8FFFFFFF)

/** 封面底部浮层形态，在类型层面隔离双列渐变信息条与单列右下时长角标。 */
internal sealed interface CoverBottomOverlay {
    data object None : CoverBottomOverlay

    data class InfoStrip(
        val likesText: String,
        val relativeTime: String,
        val duration: String? = null,
    ) : CoverBottomOverlay

    data class DurationBadge(val duration: String) : CoverBottomOverlay
}

private data class MediaCoverStyleSpec(
    val badgeInset: Dp,
    val stripHorizontalPadding: Dp,
    val stripBottomPadding: Dp,
    val useBrandDurationFont: Boolean,
    val durationWeight: FontWeight,
)

@Composable
private fun currentMediaCoverStyle(): MediaCoverStyleSpec =
    when (Awara.style) {
        AwaraStyle.Material3 ->
            MediaCoverStyleSpec(
                badgeInset = 8.dp,
                stripHorizontalPadding = 10.dp,
                stripBottomPadding = 7.dp,
                useBrandDurationFont = true,
                durationWeight = FontWeight.Bold,
            )
        AwaraStyle.Apple ->
            MediaCoverStyleSpec(
                badgeInset = 7.dp,
                stripHorizontalPadding = 8.dp,
                stripBottomPadding = 6.dp,
                useBrandDurationFont = false,
                durationWeight = FontWeight.SemiBold,
            )
    }

/**
 * 统一作品封面容器：内置图片加载骨架、缺图占位、工作模式遮罩、已看压暗，并在外层叠放角标、底部浮层与进度条。
 *
 * 角标与进度条位于 [WorkModeCoverBox] 外部，开启工作模式后画面被遮挡而元信息保持清晰可读。
 *
 * @param coverModel 封面数据（URL、Bitmap、Drawable 等）；为空或加载失败时展示暗底占位图标
 * @param shape 封面裁剪圆角
 * @param isPrivate 是否在左上角显示私享角标
 * @param imageCount 图集张数，大于 1 时在右上角显示多图角标
 * @param bottomOverlay 封面底部浮层（双列渐变信息条或单列右下角时长角标）
 * @param watchProgress 封面观看进度（`0f..1f`）；非空时视为已看，压暗画面并在底边绘制 3dp 观看进度条
 * @param isImageMedia 是否为图片类作品（用于缺封面时区分破图与视频占位图标）
 * @param workMode 是否启用工作模式封面遮罩，默认读取 [LocalWorkMode]
 */
@Composable
internal fun AwaraMediaCover(
    coverModel: Any?,
    shape: Shape,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
    imageCount: Int = 1,
    bottomOverlay: CoverBottomOverlay = CoverBottomOverlay.None,
    watchProgress: Float? = null,
    isImageMedia: Boolean = false,
    workMode: Boolean = LocalWorkMode.current,
) {
    val coverStyle = currentMediaCoverStyle()
    val clampedProgress = watchProgress?.coerceIn(0f, 1f)
    val isSeen = clampedProgress != null

    Box(modifier = modifier.clip(shape).background(MediaCanvasBackground)) {
        WorkModeCoverBox(modifier = Modifier.fillMaxSize(), enabled = workMode) {
            AwaraAsyncImage(
                model = coverModel,
                loadingShape = RoundedCornerShape(0.dp),
                fallback = { MissingCoverPlaceholder(isImageMedia = isImageMedia) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isSeen) {
            Box(modifier = Modifier.fillMaxSize().background(MediaSeenDimOverlay))
        }

        if (isPrivate) {
            AwaraCoverBadge(
                text = stringResource(R.string.private_badge),
                icon = Awara.icons.privateLockFilled,
                pill = true,
                modifier = Modifier.align(Alignment.TopStart).padding(coverStyle.badgeInset),
            )
        }

        if (imageCount > 1) {
            AwaraCoverBadge(
                text = imageCount.toString(),
                icon = Awara.icons.imagesFilled,
                pill = true,
                emphasized = true,
                contentDescription =
                    stringResource(R.string.media_image_count_accessibility, imageCount),
                modifier = Modifier.align(Alignment.TopEnd).padding(coverStyle.badgeInset),
            )
        }

        when (bottomOverlay) {
            CoverBottomOverlay.None -> Unit
            is CoverBottomOverlay.InfoStrip -> {
                CoverInfoStrip(
                    overlay = bottomOverlay,
                    coverStyle = coverStyle,
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = if (isSeen) WATCH_PROGRESS_BAR_HEIGHT else 0.dp),
                )
            }
            is CoverBottomOverlay.DurationBadge -> {
                if (bottomOverlay.duration.isNotBlank()) {
                    AwaraCoverBadge(
                        text = bottomOverlay.duration,
                        pill = false,
                        emphasized = true,
                        modifier =
                            Modifier.align(Alignment.BottomEnd)
                                .padding(
                                    end = 5.dp,
                                    bottom =
                                        if (isSeen) 5.dp + WATCH_PROGRESS_BAR_HEIGHT else 5.dp,
                                ),
                    )
                }
            }
        }

        if (clampedProgress != null) {
            AwaraWatchProgressBar(
                progress = clampedProgress,
                trackColor = MediaProgressTrack,
                fillColor = Awara.colors.mediaAccent,
                shape = RectangleShape,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun CoverInfoStrip(
    overlay: CoverBottomOverlay.InfoStrip,
    coverStyle: MediaCoverStyleSpec,
    modifier: Modifier = Modifier,
) {
    val hasLikes = overlay.likesText.isNotBlank()
    val hasTime = overlay.relativeTime.isNotBlank()
    val hasDuration = !overlay.duration.isNullOrBlank()
    if (!hasLikes && !hasTime && !hasDuration) return

    val stripStyle =
        Awara.typography.caption.copy(
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = TABULAR_NUMS_FEATURE,
        )
    val durationStyle =
        stripStyle.copy(
            fontFamily =
                if (coverStyle.useBrandDurationFont) AwaraFonts.Brand else stripStyle.fontFamily,
            fontWeight = coverStyle.durationWeight,
        )

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, MediaStripGradientEnd)
                    )
                )
                .padding(
                    start = coverStyle.stripHorizontalPadding,
                    end = coverStyle.stripHorizontalPadding,
                    top = 22.dp,
                    bottom = coverStyle.stripBottomPadding,
                ),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hasLikes || hasTime) {
            LikesAndTimeMetaRow(
                likesText = overlay.likesText,
                relativeTime = overlay.relativeTime,
                textStyle = stripStyle,
                contentColor = Color.White,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        if (hasDuration) {
            AwaraText(
                text = overlay.duration.orEmpty(),
                style = durationStyle,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MissingCoverPlaceholder(isImageMedia: Boolean) {
    Box(
        modifier = Modifier.fillMaxSize().background(MediaCanvasBackground),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isImageMedia) Awara.icons.imageBroken else Awara.icons.video,
            contentDescription = null,
            tint = MediaFallbackIconTint,
            modifier = Modifier.size(28.dp),
        )
    }
}
