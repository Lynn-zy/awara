package me.rerere.awara.ui.component.iwara

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Media
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.formattedDuration
import me.rerere.awara.data.entity.thumbnailUrl
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraBlockedWorkCard
import me.rerere.awara.ui.component.awara.CoverLikedColor
import me.rerere.awara.ui.component.common.SkeletonBox
import me.rerere.awara.ui.component.common.WorkModeCoverBox
import me.rerere.awara.ui.detailRoute
import me.rerere.awara.ui.hooks.BlockedDisplay
import me.rerere.awara.ui.hooks.rememberBlockedDisplay
import me.rerere.awara.ui.hooks.shownLikesOf
import me.rerere.awara.util.formatRelativeTimeText

/**
 * 为瀑布流卡片文本生成中/日/英文等高行高样式。
 *
 * 关闭 Android 历史 `includeFontPadding` 并采用居中不裁剪的 [LineHeightStyle]，
 * 同时配合 >= 1.5x 字号的 [lineHeight]（覆盖 NotoSansCJK 约 1.45x 的自然行高），
 * 确保不同语种在相同行数下渲染高度完全一致，避免 `LazyVerticalStaggeredGrid` 出现列高微差导致卡片错序。
 *
 * @param lineHeight 目标固定行高，建议不小于当前字号的 1.5 倍
 * @return 统一行高后的 [TextStyle]
 */
@Suppress("DEPRECATION")
internal fun TextStyle.withUniformLineHeight(lineHeight: TextUnit): TextStyle =
    copy(
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle =
            LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
    )

internal val MEDIA_CARD_TITLE_LINE_HEIGHT = 21.sp
internal val MEDIA_CARD_AUTHOR_LINE_HEIGHT = 18.sp
internal val MEDIA_CARD_TIME_LINE_HEIGHT = 17.sp

/** 在线列表里的一张作品卡片。作者在黑名单里时换成占位，点了照样能看。 */
@Composable
internal fun ListedMediaCard(media: Media) {
    if (rememberBlockedDisplay()(media.user?.id) != BlockedDisplay.Folded) {
        MediaCard(media = media)
        return
    }
    val router = LocalRouterProvider.current
    val (text, route) =
        when (media) {
            is Video -> stringResource(R.string.blocked_video) to media.detailRoute()
            is Image -> stringResource(R.string.blocked_image) to "image/${media.id}"
        }
    AwaraBlockedWorkCard(text, onClick = { router.navigate(route) })
}

@Composable
fun MediaCard(modifier: Modifier = Modifier, media: Media) {
    val router = LocalRouterProvider.current
    val likes = shownLikesOf(media)
    val painter = rememberAsyncImagePainter(model = media.thumbnailUrl())
    Card(
        modifier = modifier,
        onClick = {
            when (media) {
                is Video -> router.navigate(media.detailRoute())
                is Image -> router.navigate("image/${media.id}")
            }
        },
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(220f / 160f)) {
                SkeletonBox(
                    show = painter.state is AsyncImagePainter.State.Loading,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    WorkModeCoverBox(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painter,
                            contentDescription = "Media Cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                if (media is Video && media.private) {
                    Badge(modifier = Modifier.padding(4.dp).align(Alignment.TopStart)) {
                        Text(
                            text = stringResource(R.string.private_badge),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                MediaBadge(
                    modifier = Modifier.padding(4.dp).align(Alignment.TopEnd),
                    icon = {
                        Icon(
                            imageVector =
                                if (likes.isLiked) Icons.Filled.Favorite
                                else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (likes.isLiked) CoverLikedColor else LocalContentColor.current,
                            modifier = Modifier.size(11.dp),
                        )
                    },
                    text = likes.count.toString(),
                )

                val durationText = (media as? Video)?.formattedDuration
                if (!durationText.isNullOrEmpty()) {
                    MediaBadge(
                        modifier = Modifier.padding(4.dp).align(Alignment.BottomEnd),
                        text = durationText,
                    )
                }
            }

            Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                Text(
                    text = media.title.trim(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style =
                        MaterialTheme.typography.labelLarge.withUniformLineHeight(
                            MEDIA_CARD_TITLE_LINE_HEIGHT
                        ),
                )

                Spacer(modifier = Modifier.height(4.dp))

                // 账号注销时禁用导航，非注销状态保留用户名回退用户ID
                val isDeleted = media.user?.deletedAt != null
                val authorIdentifier =
                    if (isDeleted) null
                    else
                        (media.user?.username?.takeIf { it.isNotBlank() }
                            ?: media.user?.id?.takeIf { it.isNotBlank() })
                val canNavigate = !authorIdentifier.isNullOrEmpty()
                val onAuthorClick: () -> Unit = {
                    if (canNavigate && authorIdentifier != null) {
                        router.navigate("user/${Uri.encode(authorIdentifier)}")
                    }
                }
                val authorDisplayName =
                    media.user?.name?.takeIf { it.isNotBlank() }
                        ?: media.user?.username?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.download_unknown_author)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(enabled = canNavigate) { onAuthorClick() }
                            .padding(vertical = 2.dp),
                ) {
                    // 头像采用纯展示无额外clickable包裹，避免吞掉整行ripple
                    val avatarPainter =
                        rememberAsyncImagePainter(model = media.user?.avatar.toAvatarUrl())
                    SkeletonBox(
                        show = avatarPainter.state is AsyncImagePainter.State.Loading,
                        modifier = Modifier.size(28.dp).clip(CircleShape),
                    ) {
                        Image(
                            painter = avatarPainter,
                            contentDescription = "avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement =
                            androidx.compose.foundation.layout.Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = authorDisplayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style =
                                MaterialTheme.typography.labelMedium.withUniformLineHeight(
                                    MEDIA_CARD_AUTHOR_LINE_HEIGHT
                                ),
                            color = LocalContentColor.current.copy(alpha = 0.85f),
                        )
                        Text(
                            text = formatRelativeTimeText(media.createdAt),
                            maxLines = 1,
                            style =
                                MaterialTheme.typography.labelSmall.withUniformLineHeight(
                                    MEDIA_CARD_TIME_LINE_HEIGHT
                                ),
                            color = LocalContentColor.current.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
    }
}
