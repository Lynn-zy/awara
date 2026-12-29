package me.rerere.awara.ui.component.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.util.Locale
import me.rerere.awara.R
import me.rerere.awara.data.entity.SOURCE_QUALITY
import me.rerere.awara.data.entity.videoQualityRank

@Composable
fun videoQualityDisplayName(quality: String): String {
    val key = quality.trim().lowercase(Locale.ROOT)
    return when {
        key.isEmpty() -> stringResource(R.string.video_quality_unavailable)
        key == SOURCE_QUALITY -> stringResource(R.string.video_quality_original)
        key.removeSuffix("p").toIntOrNull() != null -> "${key.removeSuffix("p")}p"
        else -> quality.trim()
    }
}

fun matchVideoQuality(qualityA: String, qualityB: String): Boolean {
    val keyA = qualityA.trim().lowercase(Locale.ROOT)
    val keyB = qualityB.trim().lowercase(Locale.ROOT)
    if (keyA.isEmpty() || keyB.isEmpty()) return false
    return keyA == keyB
}

fun selectTargetPlayerItem(
    items: List<PlayerState.PlayerItem>,
    preferredQuality: String,
): PlayerState.PlayerItem? {
    if (items.isEmpty()) return null
    val matched = items.firstOrNull { matchVideoQuality(it.quality, preferredQuality) }
    return matched ?: items.maxByOrNull { videoQualityRank(it.quality) } ?: items.firstOrNull()
}
