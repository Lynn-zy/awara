package me.rerere.awara.ui.component.iwara

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraSheetRows
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.util.writeToClipboard

/** 复制以后，对勾留多久再变回复制图标 */
private const val COPIED_MILLIS = 1500L

/**
 * 一个标签的译名、英文和原始标签，点一行就复制。
 *
 * @param name 译名，和 [english] 一样时只写英文
 * @param onSearch 点「搜索此标签」
 */
@Composable
internal fun TagInfoSheet(
    visible: Boolean,
    id: String,
    name: String,
    english: String,
    onSearch: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val rows =
        listOfNotNull(
            if (name == english) null else R.string.tag_detail_translation to name,
            R.string.tag_detail_english to english,
            R.string.tag_detail_original_id to id,
        )
    var copied by remember(id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(copied) {
        if (copied != null) {
            delay(COPIED_MILLIS)
            copied = null
        }
    }
    AwaraBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.tag_detail_title),
        footer = {
            AwaraButton(
                text = stringResource(R.string.tag_search_videos),
                onClick = onSearch,
                modifier = Modifier.weight(1f),
                size = AwaraButtonSize.Large,
                icon = Awara.icons.search,
            )
        },
    ) {
        AwaraSheetRows(rows.size) { index ->
            val (label, value) = rows[index]
            CopyRow(
                label = stringResource(label),
                value = value,
                isCopied = copied == label,
                onCopy = {
                    context.writeToClipboard("tag", value)
                    copied = label
                },
            )
        }
    }
}

@Composable
private fun CopyRow(label: String, value: String, isCopied: Boolean, onCopy: () -> Unit) {
    val isMaterial = Awara.style == AwaraStyle.Material3
    val copiedState = stringResource(R.string.copied_to_clipboard)
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(if (isMaterial) Awara.shapes.large else 0.dp))
                .clickable(
                    onClickLabel = stringResource(R.string.copy),
                    role = Role.Button,
                    onClick = onCopy,
                )
                .semantics {
                    if (isCopied) {
                        stateDescription = copiedState
                        liveRegion = LiveRegionMode.Polite
                    }
                }
                .heightIn(min = 56.dp)
                .padding(horizontal = if (isMaterial) 14.dp else 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AwaraText(text = value, style = Awara.typography.body)
            AwaraText(
                text = label,
                style = Awara.typography.caption,
                color = Awara.colors.labelSecondary,
            )
        }
        Crossfade(isCopied, animationSpec = Awara.motion.fade.spec(), label = "copied") { done ->
            Icon(
                imageVector = if (done) Awara.icons.check else Awara.icons.copy,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (done) Awara.colors.accent else Awara.colors.labelSecondary,
            )
        }
    }
}
