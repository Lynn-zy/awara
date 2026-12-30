package me.rerere.awara.ui.component.awara

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.theme.AwaraFonts

// 封面属于始终深色的媒体画面，按设计规范单独保留半透明胶囊底与白色前景
internal val MediaPillBackgroundMaterial = Color(0xC7101012) // rgba(16, 16, 18, 0.78)
internal val MediaPillBackgroundApple = Color(0x8C000000) // rgba(0, 0, 0, 0.55)
private val UncheckedMarkBackground = Color(0x52000000) // rgba(0, 0, 0, 0.32)
private val UncheckedMarkBorder = Color(0xE6FFFFFF) // rgba(255, 255, 255, 0.9)

internal const val TABULAR_NUMS_FEATURE = "tnum"

private data class CoverBadgeStyleSpec(
    val backgroundColor: Color,
    val useBrandFontForEmphasized: Boolean,
)

@Composable
private fun currentCoverBadgeStyle(): CoverBadgeStyleSpec =
    when (Awara.style) {
        AwaraStyle.Material3 ->
            CoverBadgeStyleSpec(
                backgroundColor = MediaPillBackgroundMaterial,
                useBrandFontForEmphasized = true,
            )
        AwaraStyle.Apple ->
            CoverBadgeStyleSpec(
                backgroundColor = MediaPillBackgroundApple,
                useBrandFontForEmphasized = false,
            )
    }

/**
 * 封面上的统一角标，用于私享标签、多图计数与单列封面时长。
 *
 * @param text 角标文案
 * @param icon 可选前置图标，从 [Awara.icons] 取
 * @param pill `true` 为全圆胶囊（私享、多图计数）；`false` 为小圆角矩形（单列封面时长）
 * @param emphasized `true` 时采用品牌粗体与等宽数字（时长、多图计数）
 * @param contentDescription 可选无障碍描述；不为空时覆盖整枚角标的读屏文案
 */
@Composable
fun AwaraCoverBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    pill: Boolean = true,
    emphasized: Boolean = false,
    contentDescription: String? = null,
) {
    val badgeStyle = currentCoverBadgeStyle()
    val shape = if (pill) CircleShape else RoundedCornerShape(Awara.shapes.extraSmall)
    val horizontalStart = if (icon == null && pill) 8.dp else 6.dp
    val horizontalEnd = if (pill) 8.dp else 6.dp
    val verticalPadding = if (pill) 2.dp else 1.dp
    val baseStyle = Awara.typography.caption2
    val textStyle =
        baseStyle.copy(
            fontFamily =
                if (emphasized && badgeStyle.useBrandFontForEmphasized) AwaraFonts.Brand
                else baseStyle.fontFamily,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
            fontFeatureSettings = TABULAR_NUMS_FEATURE,
        )

    Row(
        modifier =
            modifier
                .then(
                    if (contentDescription != null) {
                        Modifier.clearAndSetSemantics {
                            this.contentDescription = contentDescription
                        }
                    } else {
                        Modifier
                    }
                )
                .clip(shape)
                .background(badgeStyle.backgroundColor)
                .padding(
                    start = horizontalStart,
                    end = horizontalEnd,
                    top = verticalPadding,
                    bottom = verticalPadding,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
        AwaraText(
            text = text,
            style = textStyle,
            color = Color.White,
            maxLines = 1,
        )
    }
}

/**
 * 封面信息条的「♥ 点赞数」和单列元信息行的「♥ 点赞数　相对时间」，并为点赞数补足无障碍语义。
 * 自己喜欢过的，心形换成 [likedColor]，数字不变色。
 *
 * @param likesText 点赞数文案，为空时不显示心形图标与点赞数
 * @param isLiked 自己喜欢过
 * @param likedColor 喜欢过时心形的颜色，封面上和页面底色上要用不一样的
 * @param relativeTime 相对时间文案，为空时不显示
 * @param textStyle 文本样式
 * @param contentColor 图标与文字前景色
 */
@Composable
internal fun LikesAndTimeMetaRow(
    likesText: String,
    isLiked: Boolean,
    likedColor: Color,
    textStyle: TextStyle,
    contentColor: Color,
    modifier: Modifier = Modifier,
    relativeTime: String = "",
) {
    val hasLikes = likesText.isNotBlank()
    val hasTime = relativeTime.isNotBlank()
    if (!hasLikes && !hasTime) return

    val likesDescription =
        when {
            !hasLikes -> null
            isLiked -> stringResource(R.string.media_likes_including_mine_accessibility, likesText)
            else -> stringResource(R.string.media_likes_accessibility, likesText)
        }
    val accessibleDescription =
        when {
            likesDescription != null && hasTime ->
                stringResource(
                    R.string.media_likes_and_time_accessibility,
                    likesDescription,
                    relativeTime,
                )
            likesDescription != null -> likesDescription
            else -> relativeTime
        }

    Row(
        modifier =
            modifier.clearAndSetSemantics {
                contentDescription = accessibleDescription
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasLikes) {
            Icon(
                imageVector = Awara.icons.likeFilled,
                contentDescription = null,
                tint = if (isLiked) likedColor else contentColor,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
        }
        AwaraText(
            text = joinFacts(likesText, relativeTime),
            style = textStyle,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/**
 * 封面角上的勾选圈，挑选作品或图片时用。只管画，点按和读屏由放封面的那一层处理。
 *
 * 底下的图什么颜色都有，没选时用半透明的黑底加白边。
 */
@Composable
fun AwaraCoverCheckMark(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = Awara.colors
    val background by
        animateColorAsState(
            targetValue = if (checked) colors.accentFill else UncheckedMarkBackground,
            animationSpec = Awara.motion.fade.spec(),
            label = "cover_check_mark",
        )
    Box(
        modifier =
            modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(background)
                .then(
                    if (checked) Modifier
                    else Modifier.border(2.dp, UncheckedMarkBorder, CircleShape)
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Image(
                imageVector = Awara.icons.check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(colors.onAccent),
            )
        }
    }
}
