package me.rerere.awara.ui.page.library

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.Awara

/** 「库」：下载、历史、播单和最爱的入口。播单和最爱属于账号，登录后才显示。 */
@Composable
internal fun LibraryPage(scroll: ScrollState) {
    val router = LocalRouterProvider.current
    val userId = LocalUserStore.current.collectAsState().user?.id
    val icons = Awara.icons
    AwaraPage(topBar = { AwaraTopBar(stringResource(R.string.index_nav_library)) }) { innerPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(innerPadding)
                    .padding(horizontal = Awara.spacing.pageEdge, vertical = Awara.spacing.content),
            verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
        ) {
            val downloads = stringResource(R.string.library_downloads)
            val downloaded = stringResource(R.string.library_downloaded)
            val import = stringResource(R.string.library_import)
            AwaraListGroup(title = stringResource(R.string.library_group_offline)) {
                item(downloads, leadingIcon = icons.download) { router.navigate("download/manager") }
                item(
                    downloaded,
                    leadingIcon = icons.checkCircle,
                    leadingTone = AwaraItemTone.Success,
                ) {
                    router.navigate("download/videos")
                }
                item(
                    import,
                    leadingIcon = icons.folderImport,
                    leadingTone = AwaraItemTone.Highlight,
                ) {
                    router.navigate("download/import")
                }
            }

            val history = stringResource(R.string.history)
            AwaraListGroup(title = stringResource(R.string.library_group_record)) {
                item(history, leadingIcon = icons.history, leadingTone = AwaraItemTone.Neutral) {
                    router.navigate("history")
                }
            }

            if (userId != null) {
                val playlists = stringResource(R.string.library_playlists)
                val favorites = stringResource(R.string.library_favorites)
                AwaraListGroup(title = stringResource(R.string.library_group_collection)) {
                    item(
                        playlists,
                        leadingIcon = icons.playlist,
                        leadingTone = AwaraItemTone.Highlight,
                    ) {
                        router.navigate("playlists/$userId")
                    }
                    item(favorites, leadingIcon = icons.like, leadingTone = AwaraItemTone.Like) {
                        router.navigate("favorites")
                    }
                }
            }
        }
    }
}
