package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara

private val BLOCK_ICON_SIZE = 28.dp

/**
 * 双列列表和瀑布流里，黑名单作者的作品换成的占位卡片。封面、标题和作者都不露出来。
 *
 * @param text 说明是谁的内容，例如「已拉黑用户的视频」
 * @param onClick 点了还能进去看
 * @param coverAspectRatio 和它换掉的那张封面一样，旁边的卡片不用挪
 */
@Composable
fun AwaraBlockedWorkCard(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverAspectRatio: Float = AwaraMediaCardDefaults.GridCoverAspectRatio,
) {
    val cardStyle = currentMediaCardStyle()
    Column(modifier.mediaCardPress(onClick)) {
        BlockedCover(
            Awara.shapes.large,
            Modifier.fillMaxWidth().aspectRatio(imageCardRatio(coverAspectRatio)),
        )
        Spacer(Modifier.height(cardStyle.gridTitleTopSpacing))
        AwaraText(
            text = text,
            style = AwaraMediaCardDefaults.GridTitleStyle,
            color = Awara.colors.labelSecondary,
            maxLines = 2,
            modifier =
                Modifier.padding(horizontal = cardStyle.gridTitleHorizontalPadding)
                    .padding(bottom = cardStyle.gridAuthorPadding.calculateBottomPadding()),
        )
    }
}

/** 单列列表里的占位行，其余和 [AwaraBlockedWorkCard] 相同。 */
@Composable
fun AwaraBlockedWorkRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.mediaRowPress(onClick),
        horizontalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.RowContentGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BlockedCover(
            Awara.shapes.medium,
            Modifier.width(AwaraMediaCardDefaults.RowCoverWidth)
                .height(AwaraMediaCardDefaults.RowCoverHeight),
        )
        AwaraText(
            text = text,
            style = AwaraMediaCardDefaults.RowTitleStyle,
            color = Awara.colors.labelSecondary,
            maxLines = 2,
        )
    }
}

@Composable
private fun BlockedCover(corner: Dp, modifier: Modifier) =
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(Awara.colors.fillSecondary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Awara.icons.block,
            contentDescription = null,
            tint = Awara.colors.labelTertiary,
            modifier = Modifier.size(BLOCK_ICON_SIZE),
        )
    }
