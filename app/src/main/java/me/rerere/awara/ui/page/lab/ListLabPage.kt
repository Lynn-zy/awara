package me.rerere.awara.ui.page.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import me.rerere.awara.ui.component.awara.AwaraFeedTail
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.LoadNextPageEffect
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.PaginationBar
import me.rerere.awara.ui.hooks.PageScrollEffect
import me.rerere.awara.ui.style.Awara
import org.koin.compose.koinInject

/**
 * 列表加载实验页：用模拟数据试分页、瀑布和下拉刷新，以及断网、屏蔽作者、服务端插入新作品时的表现。
 *
 * @param onBack 返回上一页
 */
@Composable
fun ListLabPage(onBack: () -> Unit) {
    val browseModeStore = koinInject<BrowseModeStore>()
    val vm = viewModel { ListLabVM(browseModeStore) }
    val feed = vm.feed
    // 刚换条件或重试时 items 还是旧内容，不能当成当前条件的结果显示
    val waitingForFirstBatch = feed.uiState == UiState.Loading && feed.loadedPage == null
    val gridState = rememberLazyGridState()
    PageScrollEffect(feed.batch.takeIf { it > 0 }) { gridState.requestScrollToItem(0) }
    LoadNextPageEffect(feed, gridState, onLoadNext = { vm.loadNext() })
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
        AwaraPullToRefresh(
            onRefresh = { vm.refresh()?.await() ?: RefreshResult.Ignored },
            listState = gridState,
            modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
            enabled = !waitingForFirstBatch,
            header = { ListLabTools(vm) },
        ) {
            when {
                feed.uiState is UiState.Error -> LoadFailed(onRetry = { vm.retry() })
                waitingForFirstBatch -> CenteredStatus { AwaraText("正在加载…") }
                feed.uiState == UiState.Empty -> CenteredStatus { AwaraText("还没有作品") }
                else -> WorkGrid(vm, gridState, innerPadding.calculateBottomPadding())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListLabTools(vm: ListLabVM) {
    val feed = vm.feed
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // 界面上瀑布在前、分页在后，和保存的数值顺序相反
        val modes = listOf(BrowseMode.Waterfall, BrowseMode.Paged)
        AwaraSegmentedControl(
            options = listOf("瀑布", "分页"),
            selectedIndex = modes.indexOf(feed.mode),
            onSelect = { vm.selectMode(modes[it]) },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabSwitch("断网", vm.offline) { vm.offline = !vm.offline }
            LabSwitch("屏蔽作者甲", vm.blocksAuthor) { vm.blocksAuthor = !vm.blocksAuthor }
            LabSwitch("旧的在前", vm.oldestFirst) { vm.toggleSort() }
            LabSwitch("发布 3 件新作品", checked = false) { vm.publishNewWorks() }
        }
        AwaraText(
            text =
                "第 ${feed.page} / ${feed.maxPage} 页 · 已加载 ${feed.items.size} 件，" +
                    "显示 ${vm.visibleWorks.size} 件 · 请求 ${vm.requestCount} 次",
            modifier = Modifier.padding(bottom = 8.dp),
            style = Awara.typography.footnote,
            color = Awara.colors.labelSecondary,
        )
    }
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

@Composable
private fun WorkGrid(vm: ListLabVM, gridState: LazyGridState, bottomPadding: Dp) {
    val feed = vm.feed
    val works = vm.visibleWorks
    val gap = Awara.spacing.content
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        state = gridState,
        contentPadding =
            PaddingValues(
                start = Awara.spacing.pageEdge,
                end = Awara.spacing.pageEdge,
                bottom = bottomPadding,
            ),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        items(works, key = { it.id }) { work ->
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Awara.colors.card, RoundedCornerShape(Awara.shapes.large)),
                contentAlignment = Alignment.Center,
            ) {
                AwaraText("${work.author} · ${work.id} 号")
            }
        }
        if (feed.mode == BrowseMode.Waterfall) {
            item(key = "tail", span = { GridItemSpan(maxLineSpan) }) {
                AwaraFeedTail(feed.tail, onLoadNext = { vm.loadNext() })
            }
        } else if (works.isEmpty()) {
            item(key = "filtered", span = { GridItemSpan(maxLineSpan) }) {
                AwaraText("本页没有可显示的作品")
            }
        }
    }
}

@Composable
private fun LoadFailed(onRetry: () -> Unit) {
    CenteredStatus {
        AwaraText(
            text = "加载失败，点这里重试，也可以下拉",
            modifier = Modifier.clickable(role = Role.Button, onClick = onRetry).padding(24.dp),
        )
    }
}

/** 居中的状态提示；可以滚动，下拉才能触发刷新。 */
@Composable
private fun CenteredStatus(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
