package me.rerere.awara.ui.page.image

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image as ImageWork
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAvatar
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatCompactCount
import me.rerere.awara.util.formatPublishedAgo

/** 收起时头像多大，这一行就看起来多高 */
internal val AUTHOR_ROW_COLLAPSED_HEIGHT = 20.dp
private val ROW_HEIGHT = 44.dp

/** 拉开时比收起时高多少 */
internal val AUTHOR_ROW_GROWTH = ROW_HEIGHT - AUTHOR_ROW_COLLAPSED_HEIGHT

private val AVATAR_GAP_COLLAPSED = 5.dp
private val AVATAR_GAP = 12.dp

/** 收起时名字再长，也给后面的数据留地方；数据再长，名字也至少有这么宽 */
private val NAME_MIN_WIDTH = 80.dp

/** 名字旁边的数据，拉开到三分之一就淡没了；名字下面的那份过了这么多才开始出现，两份不会叠在一起 */
private const val FACTS_BELOW_START = 0.35f

/**
 * 作者和数据，整行点进主页。抽屉收起时是一小行，拉开时头像和名字跟着变大，数据挪到名字下面。
 *
 * 占的高度一直是拉开时的，收起时下面空着 [AUTHOR_ROW_GROWTH]。账号注销了的点不了。
 *
 * @param openness 抽屉拉开了多少，1 是全部
 */
@Composable
internal fun ImageAuthorRow(
    image: ImageWork,
    openness: () -> Float,
    modifier: Modifier = Modifier,
) {
    val author = image.user
    val router = LocalRouterProvider.current
    val profile = author.profileIdentifier?.takeIf { author.deletedAt == null }
    val nameStyle = Awara.typography.headline
    val collapsedNameScale = Awara.typography.footnote.fontSize.value / nameStyle.fontSize.value
    Layout(
        contents =
            listOf(
                { AwaraAvatar(author.avatar?.toAvatarUrl(), ROW_HEIGHT) },
                {
                    AwaraText(
                        text =
                            resolveUserDisplayName(author)
                                ?: stringResource(R.string.download_unknown_author),
                        style = nameStyle,
                        maxLines = 1,
                    )
                },
                { Facts(image, "· ") },
                // 同样的内容，读屏只读一遍
                { Facts(image, "", Modifier.clearAndSetSemantics {}) },
                {
                    if (profile != null) {
                        Image(
                            imageVector = Awara.icons.chevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            colorFilter = ColorFilter.tint(Awara.colors.labelSecondary),
                        )
                    }
                },
            ),
        modifier =
            modifier
                .clip(RoundedCornerShape(Awara.shapes.small))
                .clickable(enabled = profile != null, role = Role.Button) {
                    router.navigate("user/$profile")
                },
    ) { (avatars, names, factsBeside, factsBelow, chevrons), constraints ->
        val open = openness().coerceIn(0f, 1f)
        val width = constraints.maxWidth
        val small = AUTHOR_ROW_COLLAPSED_HEIGHT.toPx()
        val large = ROW_HEIGHT.toPx()
        val nameXCollapsed = small + AVATAR_GAP_COLLAPSED.toPx()
        val nameXOpen = large + AVATAR_GAP.toPx()
        val textGap = 4.dp.toPx()

        val avatar = avatars.single().measure(Constraints())
        val chevron = chevrons.firstOrNull()?.measure(Constraints())
        val beside = factsBeside.fit(width - nameXCollapsed - NAME_MIN_WIDTH.toPx() - textGap)
        val below = factsBelow.fit(width - nameXOpen)
        val nameScale = lerp(collapsedNameScale, 1f, open)
        val nameWidth =
            lerp(
                width - nameXCollapsed - beside.width - textGap,
                width - nameXOpen - (chevron?.width ?: 0),
                open,
            )
        val name = names.fit(nameWidth / nameScale)

        layout(width, large.roundToInt()) {
            val nameX = lerp(nameXCollapsed, nameXOpen, open)
            place(avatar, x = 0f, y = 0f, scale = lerp(small / large, 1f, open))
            place(
                name,
                x = nameX,
                y = lerp((small - name.height * nameScale) / 2, 0f, open),
                scale = nameScale,
            )
            place(
                beside,
                x = nameX + name.width * nameScale + textGap,
                y = (small - beside.height) / 2,
                alpha = 1f - open / FACTS_BELOW_START,
            )
            place(
                below,
                x = nameX,
                y = lerp(small, large - below.height, open),
                alpha = (open - FACTS_BELOW_START) / (1f - FACTS_BELOW_START),
            )
            if (chevron != null) {
                place(
                    chevron,
                    x = (width - chevron.width).toFloat(),
                    y = (large - chevron.height) / 2,
                    alpha = open,
                )
            }
        }
    }
}

private fun List<Measurable>.fit(maxWidth: Float): Placeable =
    single().measure(Constraints(maxWidth = maxWidth.roundToInt().coerceAtLeast(0)))

private fun Placeable.PlacementScope.place(
    item: Placeable,
    x: Float,
    y: Float,
    scale: Float = 1f,
    alpha: Float = 1f,
) =
    item.placeWithLayer(0, 0) {
        transformOrigin = TransformOrigin(0f, 0f)
        translationX = x
        translationY = y
        scaleX = scale
        scaleY = scale
        this.alpha = alpha.coerceIn(0f, 1f)
    }

/** 「3 天前 · ♥ 1.2K · 浏览 56.8K」 */
@Composable
private fun Facts(image: ImageWork, prefix: String, modifier: Modifier = Modifier) {
    val style = Awara.typography.footnote
    val muted = Awara.colors.labelSecondary
    val views = stringResource(R.string.image_views, formatCompactCount(image.numViews))
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText("$prefix${formatPublishedAgo(image.createdAt)} ·", style = style, color = muted, maxLines = 1)
        Image(
            imageVector = Awara.icons.likeFilled,
            contentDescription = stringResource(R.string.like),
            modifier = Modifier.size(14.dp),
            colorFilter = ColorFilter.tint(Awara.colors.like),
        )
        AwaraText(formatCompactCount(image.numLikes), style = style, color = muted, maxLines = 1)
        AwaraText("· $views", style = style, color = muted, maxLines = 1)
    }
}
