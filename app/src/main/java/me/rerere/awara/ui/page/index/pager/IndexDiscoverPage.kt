package me.rerere.awara.ui.page.index.pager

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.page.index.IndexTabsState
import me.rerere.awara.ui.page.index.IndexVM

/** 发现页：视频和图片两个列表，点标签或左右滑动切换。 */
@Composable
internal fun IndexDiscoverPage(
    vm: IndexVM,
    state: IndexTabsState,
    actions: @Composable RowScope.() -> Unit,
) {
    AwaraPage(
        topBar = {
            Column {
                AwaraTopBar(stringResource(R.string.index_nav_discover), actions = actions)
                AwaraTabRow(
                    tabs =
                        listOf(
                            stringResource(R.string.index_nav_video),
                            stringResource(R.string.index_nav_image),
                        ),
                    pager = state.mediaPager,
                )
            }
        }
    ) { innerPadding ->
        HorizontalPager(state.mediaPager, Modifier.padding(innerPadding)) { page ->
            when (val kind = IndexMediaKind.entries[page]) {
                IndexMediaKind.VIDEO -> IndexMediaPage(vm, kind, state.videoGrid)
                IndexMediaKind.IMAGE -> IndexMediaPage(vm, kind, state.imageGrid)
            }
        }
    }
}
