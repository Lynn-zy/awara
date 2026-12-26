package me.rerere.awara.ui.page.library

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraLargeTitlePage
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.Awara

/**
 * 「库」：离线、记录和收藏三组入口，播单和最爱仅登录后显示。
 *
 * @param scroll 页面外层持有的滚动状态，切换标签或界面风格时不丢位置
 */
@Composable
internal fun LibraryPage(scroll: ScrollState) {
    val router = LocalRouterProvider.current
    val userId = LocalUserStore.current.collectAsState().user?.id
    val icons = Awara.icons
    val title = stringResource(R.string.index_nav_library)

    AwaraLargeTitlePage(
        title = title,
        scroll = scroll,
        scrollOffsetPx = { scroll.value.toFloat() },
    ) { bottomInset, largeTitle ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(bottom = bottomInset + Awara.spacing.group),
        ) {
            largeTitle()

            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
                verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
            ) {
                val downloads = stringResource(R.string.library_downloads)
                val downloaded = stringResource(R.string.library_downloaded)
                val import = stringResource(R.string.library_import)
                AwaraListGroup(title = stringResource(R.string.library_group_offline)) {
                    item(
                        downloads,
                        leadingIcon = icons.downloadFilled,
                        leadingTone = AwaraItemTone.Accent,
                    ) {
                        router.navigate("download/manager")
                    }
                    item(
                        downloaded,
                        leadingIcon = icons.checkCircleFilled,
                        leadingTone = AwaraItemTone.Success,
                    ) {
                        router.navigate("download/videos")
                    }
                    item(
                        import,
                        leadingIcon = icons.folderOpenFilled,
                        leadingTone = AwaraItemTone.Highlight,
                    ) {
                        router.navigate("download/import")
                    }
                }

                val history = stringResource(R.string.history)
                AwaraListGroup(title = stringResource(R.string.library_group_record)) {
                    item(
                        history,
                        leadingIcon = icons.historyFilled,
                        leadingTone = AwaraItemTone.Warning,
                    ) {
                        router.navigate("history")
                    }
                }

                if (userId != null) {
                    val playlists = stringResource(R.string.library_playlists)
                    val favorites = stringResource(R.string.library_favorites)
                    AwaraListGroup(title = stringResource(R.string.library_group_collection)) {
                        item(
                            playlists,
                            leadingIcon = icons.playlistFilled,
                            leadingTone = AwaraItemTone.Highlight,
                        ) {
                            router.navigate("playlists/$userId")
                        }
                        item(
                            favorites,
                            leadingIcon = icons.likeFilled,
                            leadingTone = AwaraItemTone.Like,
                        ) {
                            router.navigate("favorites")
                        }
                    }
                }
            }
        }
    }
}
