package me.rerere.awara.ui.page.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import me.rerere.awara.ui.component.awara.AwaraBottomBar
import me.rerere.awara.ui.component.awara.AwaraBottomBarItem
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSwipeRow
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.SelectionState
import me.rerere.awara.ui.component.awara.SwipeRowsState
import me.rerere.awara.ui.component.awara.closesSwipeOnTouchOutside
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.component.awara.rememberReorderState
import me.rerere.awara.ui.component.awara.reorderableItem
import me.rerere.awara.ui.component.awara.reordersOnLongPress
import me.rerere.awara.ui.component.awara.selectsOnLongPress
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.style.Awara

private val BottomBarItems =
    listOf(
        AwaraBottomBarItem("发现", { it.discover }, { it.discoverFilled }),
        AwaraBottomBarItem("订阅", { it.subscriptions }, { it.subscriptionsFilled }),
        AwaraBottomBarItem("库", { it.library }, { it.libraryFilled }),
        AwaraBottomBarItem("我的", { it.profile }, { it.profileFilled }),
    )

/**
 * 手势与返回实验页：左滑、长按多选、拖动排序、按住选中项拖动切换，以及返回的先后顺序。
 *
 * @param onLeave 离开这一页
 */
@Composable
fun GestureLabPage(onLeave: () -> Unit) {
    var bottomTab by rememberSaveable { mutableIntStateOf(0) }
    var browseMode by rememberSaveable { mutableIntStateOf(0) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var lastEvent by remember { mutableStateOf("还没有操作") }
    var videos by remember { mutableStateOf(List(20) { "视频 ${it + 1}" }) }
    var tasks by remember { mutableStateOf(List(30) { "任务 ${it + 1}" }) }
    val selection = remember { SelectionState<String>() }
    val swipeRows = remember { SwipeRowsState() }
    val pager = rememberPagerState { 2 }
    val videoList = rememberLazyListState()
    val taskList = rememberLazyListState()

    // 真机上拖动返回没有预览时，按住看这一行：进度不动就是系统没有报告
    val backGestures =
        checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
    LaunchedEffect(backGestures) {
        backGestures.transitionState.collect { gesture ->
            if (gesture is NavigationEventTransitionState.InProgress) {
                lastEvent = describeBackGesture(gesture.latestEvent)
            }
        }
    }

    fun closeDeleteDialog() {
        pendingDelete = null
        swipeRows.close()
    }

    val back =
        rememberPageBack(
            leave = onLeave,
            closeOverlay = if (pendingDelete != null) ::closeDeleteDialog else null,
            exitFullscreen = if (isFullscreen) ({ isFullscreen = false }) else null,
            exitSelection = if (selection.isActive) selection::stop else null,
            closeSearch = if (query != null) ({ query = null }) else null,
        )

    AwaraPage(
        topBar = {
            AwaraTopBar(
                title =
                    if (selection.isActive) "已选择 ${selection.selected.size} 项" else "手势与返回",
                onBack = back,
            ) {
                if (selection.isActive) {
                    AwaraIconButton(Awara.icons.doneAll, "全选", { selection.toggleAll(videos) })
                    AwaraIconButton(Awara.icons.check, "完成", selection::stop)
                } else {
                    AwaraIconButton(Awara.icons.search, "搜索", { query = query ?: "" })
                    AwaraIconButton(Awara.icons.checkCircle, "选择", { selection.start() })
                    AwaraIconButton(Awara.icons.fullscreen, "全屏", { isFullscreen = true })
                }
            }
        },
        bottomBar = {
            AwaraBottomBar(
                items = BottomBarItems,
                selectedIndex = bottomTab,
                onSelect = {
                    lastEvent =
                        if (it == bottomTab) "又点了一次「${BottomBarItems[it].label}」"
                        else "切到「${BottomBarItems[it].label}」"
                    bottomTab = it
                },
            )
        },
    ) { innerPadding ->
        AwaraPullToRefresh(
            onRefresh = {
                delay(800)
                lastEvent = "刷新了一次"
                RefreshResult.Success
            },
            listState = if (pager.currentPage == 0) videoList else taskList,
            modifier = Modifier.padding(innerPadding),
            header = {
                Header(
                    pager = pager,
                    browseMode = browseMode,
                    onBrowseModeChange = { browseMode = it },
                    query = query,
                    onQueryChange = { query = it },
                    lastEvent = lastEvent,
                )
            },
        ) {
            AwaraPager(
                state = pager,
                isListMoving = {
                    (if (pager.currentPage == 0) videoList else taskList).isScrollInProgress
                },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (page == 0) {
                    VideoList(
                        videos = videos.filter { query.isNullOrBlank() || query.orEmpty() in it },
                        listState = videoList,
                        selection = selection,
                        swipeRows = swipeRows,
                        onOpen = { lastEvent = "打开「$it」" },
                        onDelete = { pendingDelete = it },
                    )
                } else {
                    TaskList(
                        tasks = tasks,
                        listState = taskList,
                        onOpen = { lastEvent = "打开「$it」" },
                        onReorder = {
                            tasks = it
                            lastEvent = "新顺序：${it.take(3).joinToString("、")}…"
                        },
                    )
                }
            }
        }
    }
    if (isFullscreen) FullscreenCover()
    pendingDelete?.let { video ->
        DeleteDialog(
            video = video,
            onCancel = ::closeDeleteDialog,
            onConfirm = {
                videos = videos - video
                lastEvent = "删除了「$video」"
                closeDeleteDialog()
            },
        )
    }
}

private fun describeBackGesture(event: NavigationEvent): String {
    val edge = if (event.swipeEdge == NavigationEvent.EDGE_RIGHT) "右" else "左"
    return "系统报告：从${edge}侧返回，进度 ${(event.progress * 100).roundToInt()}%"
}

@Composable
private fun Header(
    pager: PagerState,
    browseMode: Int,
    onBrowseModeChange: (Int) -> Unit,
    query: String?,
    onQueryChange: (String) -> Unit,
    lastEvent: String,
) {
    Column {
        AwaraTabRow(listOf("已下载", "下载任务"), pager)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AwaraSegmentedControl(
                options = listOf("瀑布", "分页", "只看未看"),
                selectedIndex = browseMode,
                onSelect = onBrowseModeChange,
                compact = true,
            )
            AwaraText(
                text = lastEvent,
                modifier = Modifier.weight(1f),
                style = Awara.typography.footnote,
                color = Awara.colors.labelSecondary,
                maxLines = 2,
            )
        }
        if (query != null) {
            AwaraTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = Awara.spacing.pageEdge, vertical = 8.dp),
                placeholder = "搜索视频",
            )
        }
    }
}

@Composable
private fun VideoList(
    videos: List<String>,
    listState: LazyListState,
    selection: SelectionState<String>,
    swipeRows: SwipeRowsState,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().closesSwipeOnTouchOutside(swipeRows), listState) {
        item(key = "albums") { AlbumRow() }
        items(videos, key = { it }) { video ->
            AwaraSwipeRow(
                rows = swipeRows,
                key = video,
                actionLabel = "删除",
                actionIcon = Awara.icons.deleteFilled,
                onAction = { onDelete(video) },
                modifier = Modifier.animateItem(),
                enabled = !selection.isActive,
            ) { rowModifier ->
                val mark =
                    when {
                        !selection.isActive -> null
                        video in selection.selected -> "✓"
                        else -> "○"
                    }
                LabRow(
                    text = video,
                    note = mark ?: "左滑删除，长按多选",
                    modifier =
                        rowModifier.selectsOnLongPress(selection, video, onOpen = { onOpen(video) }),
                )
            }
        }
    }
}

/** 横向滚动的一排，用来确认它先于外层分页响应横滑。 */
@Composable
private fun AlbumRow() {
    LazyRow(
        contentPadding = PaddingValues(Awara.spacing.pageEdge),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(8) { index ->
            AwaraText(
                text = "专辑 ${index + 1}",
                modifier =
                    Modifier.background(Awara.colors.card, RoundedCornerShape(Awara.shapes.large))
                        .padding(horizontal = 32.dp, vertical = 24.dp),
            )
        }
    }
}

@Composable
private fun TaskList(
    tasks: List<String>,
    listState: LazyListState,
    onOpen: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val reorder = rememberReorderState(tasks, listState, key = { it }, onReorder)
    LazyColumn(Modifier.fillMaxSize().reordersOnLongPress(reorder), listState) {
        items(reorder.items, key = { it }) { task ->
            LabRow(
                text = task,
                note = "长按拖动排序",
                modifier = reorderableItem(reorder, task).clickable { onOpen(task) },
            )
        }
    }
}

@Composable
private fun LabRow(text: String, note: String, modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = Awara.spacing.pageEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraText(text, Modifier.weight(1f))
        AwaraText(note, style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
    }
}

@Composable
private fun FullscreenCover() {
    Box(
        Modifier.fillMaxSize().background(Color.Black).clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        AwaraText("全屏中，按返回退出", color = Color.White)
    }
}

@Composable
private fun DeleteDialog(video: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(Awara.colors.scrim)
                .clickable(interactionSource = null, indication = null, onClick = onCancel),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier.padding(40.dp)
                    .background(Awara.colors.elevated, RoundedCornerShape(Awara.shapes.popup))
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AwaraText("删除「$video」？")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AwaraButton("取消", onCancel, variant = AwaraButtonVariant.Secondary)
                AwaraButton("删除", onConfirm, variant = AwaraButtonVariant.Destructive)
            }
        }
    }
}
