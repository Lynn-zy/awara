package me.rerere.awara.ui.page.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import me.rerere.awara.data.SettingKeys
import me.rerere.awara.ui.component.awara.AwaraLastSeenDivider
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.FeedInsertion
import me.rerere.awara.ui.component.iwara.ImageFeed
import me.rerere.awara.ui.component.iwara.PaginationBar
import me.rerere.awara.ui.component.iwara.VideoFeed
import me.rerere.awara.ui.component.iwara.VideoListLayout
import me.rerere.awara.ui.component.iwara.rememberVideoListLayout
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatDayAndTime
import me.rerere.compose_setting.preference.rememberIntPreference
import org.koin.compose.koinInject

/**
 * 列表加载实验页：用模拟数据试布局、分页、瀑布和下拉刷新，以及断网、屏蔽作者、服务端插入新作品时的表现。
 *
 * 布局和浏览方式是全站共用的设置，在这里改了别处也会变。
 *
 * @param onBack 返回上一页
 */
@Composable
fun ListLabPage(onBack: () -> Unit) {
    val browseModeStore = koinInject<BrowseModeStore>()
    val vm = viewModel { ListLabVM(browseModeStore) }
    val feed = vm.feed
    val videoGrid = rememberLazyGridState()
    val imageGrid = rememberLazyStaggeredGridState()
    val covers = rememberSampleCoverBitmaps()
    val insertion =
        remember(vm, vm.showsLastSeen) {
            if (vm.showsLastSeen) FeedInsertion("$LAB_LAST_SEEN_WORK") { LabLastSeen(vm) } else null
        }
    AwaraPage(
        topBar = { AwaraTopBar(title = "列表加载", onBack = onBack) },
        bottomBar = {
            if (feed.mode == BrowseMode.Paged && feed.maxPage > 1) {
                PaginationBar(
                    page = feed.page,
                    limit = feed.limit,
                    total = feed.total,
                    onPageChange = { vm.jumpPage(it) },
                    contentPadding = WindowInsets.navigationBars.asPaddingValues(),
                )
            }
        },
    ) { innerPadding ->
        val shownGrid: ScrollableState = if (vm.showsImages) imageGrid else videoGrid
        AwaraPullToRefresh(
            onRefresh = { vm.refresh()?.await() ?: RefreshResult.Ignored },
            listState = shownGrid,
            modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
            enabled = !feed.waitsForFirstBatch,
            header = { ListLabTools(vm) },
        ) {
            if (vm.showsImages) {
                ImageFeed(
                    feed = feed,
                    imageOf = LabWork::image,
                    onRetry = { vm.retry() },
                    onLoadNext = { vm.loadNext() },
                    modifier = Modifier.fillMaxSize(),
                    gridState = imageGrid,
                    bottomPadding = innerPadding.calculateBottomPadding(),
                    insertion = insertion,
                    blocklist = vm.blocklist,
                    coverOf = { covers[it.id.toInt() % covers.size] },
                    onOpen = {},
                    onOpenAuthor = {},
                )
            } else {
                VideoFeed(
                    feed = feed,
                    videoOf = LabWork::video,
                    onRetry = { vm.retry() },
                    onLoadNext = { vm.loadNext() },
                    modifier = Modifier.fillMaxSize(),
                    gridState = videoGrid,
                    bottomPadding = innerPadding.calculateBottomPadding(),
                    insertion = insertion,
                    blocklist = vm.blocklist,
                    coverOf = { covers[it.id.toInt() % covers.size] },
                    onOpen = {},
                    onOpenAuthor = {},
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListLabTools(vm: ListLabVM) {
    val feed = vm.feed
    var layoutValue by
        rememberIntPreference(SettingKeys.VIDEO_LIST_LAYOUT, VideoListLayout.Cards.value)
    val blocked by vm.blocklist.entries.collectAsState()
    val hidesBlocked by vm.blocklist.hidesContent.collectAsState()
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 界面上瀑布在前、分页在后，和保存的数值顺序相反
            val modes = listOf(BrowseMode.Waterfall, BrowseMode.Paged)
            AwaraSegmentedControl(
                options = listOf("瀑布", "分页"),
                selectedIndex = modes.indexOf(feed.mode),
                onSelect = { vm.selectMode(modes[it]) },
                modifier = Modifier.weight(1f),
            )
            AwaraSegmentedControl(
                options = listOf("双列", "单列"),
                selectedIndex = VideoListLayout.fromValue(layoutValue).ordinal,
                onSelect = { layoutValue = VideoListLayout.entries[it].value },
                modifier = Modifier.weight(1f),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabSwitch("图片", vm.showsImages) { vm.showsImages = !vm.showsImages }
            LabSwitch("上次看到这里", vm.showsLastSeen) { vm.showsLastSeen = !vm.showsLastSeen }
            LabSwitch("断网", vm.offline) { vm.offline = !vm.offline }
            LabSwitch("屏蔽作者甲", blocked.isNotEmpty()) { vm.toggleBlock() }
            LabSwitch("屏蔽后完全隐藏", hidesBlocked) { vm.blocklist.setHidesContent(!hidesBlocked) }
            LabSwitch("旧的在前", vm.oldestFirst) { vm.toggleSort() }
            LabSwitch("发布 3 件新作品", checked = false) { vm.publishNewWorks() }
        }
        AwaraText(
            text =
                "第 ${feed.page} / ${feed.maxPage} 页 · 已加载 ${feed.items.size} 件 · " +
                    "请求 ${vm.requestCount} 次",
            modifier = Modifier.padding(bottom = 8.dp),
            style = Awara.typography.footnote,
            color = Awara.colors.labelSecondary,
        )
    }
}

@Composable
private fun LabLastSeen(vm: ListLabVM) {
    AwaraLastSeenDivider(
        time = formatDayAndTime(vm.lastSeenAt),
        inRows = !vm.showsImages && rememberVideoListLayout() == VideoListLayout.Rows,
    )
}

@Composable
private fun LabSwitch(text: String, checked: Boolean, onClick: () -> Unit) {
    val colors = Awara.colors
    AwaraText(
        text = text,
        modifier =
            Modifier.padding(vertical = 4.dp)
                .background(
                    color = if (checked) colors.accentSoft else colors.fillSecondary,
                    shape = RoundedCornerShape(Awara.shapes.small),
                )
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        style = Awara.typography.footnote,
        color = if (checked) colors.onAccentSoft else colors.label,
    )
}
