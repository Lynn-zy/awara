package me.rerere.awara.ui.component.iwara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.di.TagI18NResolver
import org.koin.compose.koinInject

@Composable
fun TagChip(
    tag: Tag,
    onClick: (() -> Unit)? = null,
) {
    val tagI18NResolver = koinInject<TagI18NResolver>()
    val dictionaryVersion by tagI18NResolver.dictionaryVersion.collectAsState()
    val locales = LocalConfiguration.current.locales
    val displayText =
        remember(tag.id, locales, dictionaryVersion) {
            tagI18NResolver.displayName(tag, locales)
        }
    Surface(
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.small,
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelMedium) {
            Text(
                text = displayText,
                modifier =
                    Modifier
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                        .padding(vertical = 4.dp, horizontal = 8.dp),
            )
        }
    }
}
