package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import me.rerere.awara.ui.component.awara.AwaraInlineLink
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraVideoIntroDefaults
import me.rerere.awara.ui.hooks.currentAccountGate
import me.rerere.awara.ui.style.Awara

/**
 * 视频和图片详情里标题下面的一行数据。喜欢数在最后，点它看是谁喜欢了，没登录时看不了。
 *
 * @param facts 喜欢数前面的几项，用 `joinFacts` 连好
 * @param likes 喜欢数，例如「942 人喜欢」
 * @param likersLabel 点喜欢数会看到什么，给读屏用
 */
@Composable
internal fun WorkFacts(
    facts: String,
    likes: String,
    likersLabel: String,
    onLikesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = AwaraVideoIntroDefaults.StatStyle
    val color = Awara.colors.labelSecondary
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Awara.spacing.content),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(text = facts, style = style, color = color)
        if (currentAccountGate().hasAccount) {
            AwaraInlineLink(likes, style, clickLabel = likersLabel, onClick = onLikesClick)
        } else {
            AwaraText(text = likes, style = style, color = color)
        }
    }
}
