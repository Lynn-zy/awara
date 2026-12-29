package me.rerere.awara.ui.page.video.pager

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraTagFlow
import me.rerere.awara.ui.component.awara.AwaraTagItem
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.writeToClipboard
import org.koin.compose.koinInject

/** 视频的标签：点一下搜索，长按看译名和原始标签，末尾切换显示哪一种。 */
@Composable
internal fun VideoTags(tags: List<Tag>, modifier: Modifier = Modifier) {
    val resolver = koinInject<TagI18NResolver>()
    val dictionary by resolver.dictionaryVersion.collectAsState()
    val locales = LocalConfiguration.current.locales
    val router = LocalRouterProvider.current
    var showsOriginal by rememberSaveable { mutableStateOf(false) }
    val names =
        remember(tags, locales, dictionary) {
            tags.associate { it.id to resolver.displayName(it, locales) }
        }
    val hasTranslation =
        remember(tags, locales, dictionary) {
            tags.any { resolver.hasMeaningfulTranslation(it.id, locales) }
        }
    val search = { id: String -> router.navigate("search?tag=${Uri.encode(id)}") }
    var inspected by remember { mutableStateOf<String?>(null) }
    var isInspecting by remember { mutableStateOf(false) }

    AwaraTagFlow(
        tags =
            tags.map { AwaraTagItem(it.id, if (showsOriginal) it.id else names.getValue(it.id)) },
        showOriginal = showsOriginal,
        showTranslationToggle = hasTranslation,
        onToggleOriginal = { showsOriginal = !showsOriginal },
        onTagClick = { search(it.id) },
        modifier = modifier,
        onTagLongClick = {
            inspected = it.id
            isInspecting = true
        },
    )
    inspected?.let { id ->
        TagDialog(
            isVisible = isInspecting,
            id = id,
            name = names[id] ?: id,
            onSearch = {
                isInspecting = false
                search(id)
            },
            onDismiss = { isInspecting = false },
        )
    }
}

@Composable
private fun TagDialog(
    isVisible: Boolean,
    id: String,
    name: String,
    onSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    AwaraAlertDialog(
        visible = isVisible,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.tag_detail_title),
        actions =
            listOf(
                AwaraDialogAction(
                    label = stringResource(R.string.cancel),
                    onClick = onDismiss,
                    role = AwaraDialogActionRole.Cancel,
                ),
                AwaraDialogAction(
                    label = stringResource(R.string.tag_search_videos),
                    onClick = onSearch,
                    preferred = true,
                ),
            ),
    ) {
        CopyRow(stringResource(R.string.tag_detail_translation), name)
        CopyRow(stringResource(R.string.tag_detail_original_id), id)
    }
}

@Composable
private fun CopyRow(label: String, value: String) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            AwaraText(
                text = label,
                style = Awara.typography.caption,
                color = Awara.colors.labelSecondary,
            )
            AwaraText(text = value, style = Awara.typography.callout)
        }
        AwaraIconButton(
            icon = Awara.icons.copy,
            contentDescription = stringResource(R.string.copy),
            onClick = {
                context.writeToClipboard("tag", value)
                Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
            },
        )
    }
}
