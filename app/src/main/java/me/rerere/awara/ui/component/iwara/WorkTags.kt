package me.rerere.awara.ui.component.iwara

import android.net.Uri
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraTagFlow
import me.rerere.awara.ui.component.awara.AwaraTagItem
import org.koin.compose.koinInject

private val ENGLISH = LocaleList.forLanguageTags("en")

/** 视频或图片的标签：点一下搜索，长按看译名、英文和原始标签，末尾切换显示哪一种。 */
@Composable
fun WorkTags(tags: List<Tag>, modifier: Modifier = Modifier) {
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
        TagInfoSheet(
            visible = isInspecting,
            id = id,
            name = names[id] ?: id,
            english = remember(id, dictionary) { resolver.displayName(id, ENGLISH) },
            onSearch = {
                isInspecting = false
                search(id)
            },
            onDismissRequest = { isInspecting = false },
        )
    }
}
