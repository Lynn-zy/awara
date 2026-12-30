package me.rerere.awara.ui.page.lab

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.awara.ui.component.awara.AwaraBottomBar
import me.rerere.awara.ui.component.awara.AwaraBottomBarItem
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraIndeterminateProgressBar
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPaginationBar
import me.rerere.awara.ui.component.awara.AwaraProgressBar
import me.rerere.awara.ui.component.awara.AwaraScrollToTopButton
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTextField
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.awara.HandlePageBack
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.component.ext.plus
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.theme.LocalDarkMode

private val GalleryBottomBarItems =
    listOf(
        AwaraBottomBarItem("发现", { it.discover }, { it.discoverFilled }),
        AwaraBottomBarItem("订阅", { it.subscriptions }, { it.subscriptionsFilled }),
        AwaraBottomBarItem("库", { it.library }, { it.libraryFilled }),
        AwaraBottomBarItem("我的", { it.profile }, { it.profileFilled }, hasBadge = true),
    )

private enum class GalleryTab(val label: String) {
    Controls("基础控件"),
    Overlays("浮层"),
    Media("卡片与列表"),
    Discover("发现控件"),
    VideoIntro("视频简介"),
    Comments("评论"),
    Density("一屏密度"),
}

internal data class GalleryPreviewEnv(
    val darkTheme: Boolean,
    val onDarkThemeChange: (Boolean) -> Unit,
    val wallpaperColor: Boolean,
    val onWallpaperColorChange: (Boolean) -> Unit,
    val reducedMotion: Boolean,
    val onReducedMotionChange: (Boolean) -> Unit,
    val workMode: Boolean,
    val onWorkModeChange: (Boolean) -> Unit,
)

/**
 * 实验室组件展示页：在浅色/深色与默认/壁纸取色四套主题下集中展示全部基础控件与状态。
 *
 * 仅在 `BuildConfig.LAB_ENABLED` 打开的 Debug 构建中注册路由，不进入正式包。
 *
 * @param style 当前预览风格，由路由层注入
 * @param onBack 返回上一页
 * @param initialDarkTheme 初始明暗模式；默认跟随当前应用主题
 * @param initialWallpaperColor 初始是否启用壁纸取色预览
 * @param initialReducedMotion 初始是否启用减少动态效果预览
 */
@Composable
fun ComponentGalleryPage(
    style: AwaraStyle,
    onBack: () -> Unit,
    initialDarkTheme: Boolean = LocalDarkMode.current,
    initialWallpaperColor: Boolean = false,
    initialReducedMotion: Boolean = Awara.motion.reduced,
) {
    var darkTheme by remember { mutableStateOf(initialDarkTheme) }
    var wallpaperColor by remember { mutableStateOf(initialWallpaperColor) }
    var reducedMotion by remember { mutableStateOf(initialReducedMotion) }
    var workMode by remember { mutableStateOf(false) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(darkTheme, initialDarkTheme, view) {
            val activity = view.context.findActivity()
            val controller = activity?.let { WindowCompat.getInsetsController(it.window, view) }
            controller?.isAppearanceLightStatusBars = !darkTheme
            controller?.isAppearanceLightNavigationBars = !darkTheme
            onDispose {
                controller?.isAppearanceLightStatusBars = !initialDarkTheme
                controller?.isAppearanceLightNavigationBars = !initialDarkTheme
            }
        }
    }

    AwaraStyleProvider(
        style = style,
        darkTheme = darkTheme,
        reducedMotion = reducedMotion,
        wallpaperColor = wallpaperColor,
    ) {
        CompositionLocalProvider(LocalWorkMode provides workMode) {
            ComponentGalleryScaffold(
                env =
                    GalleryPreviewEnv(
                        darkTheme = darkTheme,
                        onDarkThemeChange = { darkTheme = it },
                        wallpaperColor = wallpaperColor,
                        onWallpaperColorChange = { wallpaperColor = it },
                        reducedMotion = reducedMotion,
                        onReducedMotionChange = { reducedMotion = it },
                        workMode = workMode,
                        onWorkModeChange = { workMode = it },
                    ),
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun ComponentGalleryScaffold(
    env: GalleryPreviewEnv,
    onBack: () -> Unit,
) {
    val controlsListState = rememberLazyListState()
    val overlaysListState = rememberLazyListState()
    val mediaListState = rememberLazyListState()
    val discoverListState = rememberLazyListState()
    val videoIntroListState = rememberLazyListState()
    val commentsListState = rememberLazyListState()
    val densityGridState = rememberLazyGridState()
    val snackbarState = rememberAwaraSnackbarState()
    val scope = rememberCoroutineScope()
    var showFloatingPaginationBar by remember { mutableStateOf(false) }
    var discoverFloatingPreview by remember { mutableStateOf(DiscoverFloatingPreview.PaginationBar) }
    var discoverFloatingPage by remember { mutableIntStateOf(2) }
    var discoverFloatingLoading by remember { mutableStateOf(false) }
    var discoverFloatingJob by remember { mutableStateOf<Job?>(null) }
    var discoverScrollTopVisible by remember { mutableStateOf(true) }
    val turnDiscoverFloatingPage: (Int) -> Unit = { target ->
        discoverFloatingPage = target.coerceIn(1, DISCOVER_GALLERY_TOTAL_PAGES)
        discoverFloatingJob?.cancel()
        discoverFloatingLoading = true
        discoverFloatingJob =
            scope.launch {
                delay(600L)
                discoverFloatingLoading = false
            }
    }
    val discoverFloatingState =
        DiscoverFloatingPreviewState(
            mode = discoverFloatingPreview,
            onModeChange = { discoverFloatingPreview = it },
            page = discoverFloatingPage,
            totalPages = DISCOVER_GALLERY_TOTAL_PAGES,
            loading = discoverFloatingLoading,
            onTurnPage = turnDiscoverFloatingPage,
            scrollTopVisible = discoverScrollTopVisible,
            onScrollTopVisibleChange = { discoverScrollTopVisible = it },
        )
    var galleryTab by remember { mutableStateOf(GalleryTab.Controls) }
    val elevatedTopBar by remember {
        derivedStateOf {
            when (galleryTab) {
                GalleryTab.Controls ->
                    controlsListState.firstVisibleItemIndex > 0 ||
                        controlsListState.firstVisibleItemScrollOffset > 0
                GalleryTab.Overlays ->
                    overlaysListState.firstVisibleItemIndex > 0 ||
                        overlaysListState.firstVisibleItemScrollOffset > 0
                GalleryTab.Media ->
                    mediaListState.firstVisibleItemIndex > 0 ||
                        mediaListState.firstVisibleItemScrollOffset > 0
                GalleryTab.Discover ->
                    discoverListState.firstVisibleItemIndex > 0 ||
                        discoverListState.firstVisibleItemScrollOffset > 0
                GalleryTab.VideoIntro ->
                    videoIntroListState.firstVisibleItemIndex > 0 ||
                        videoIntroListState.firstVisibleItemScrollOffset > 0
                GalleryTab.Comments ->
                    commentsListState.firstVisibleItemIndex > 0 ||
                        commentsListState.firstVisibleItemScrollOffset > 0
                GalleryTab.Density ->
                    densityGridState.firstVisibleItemIndex > 0 ||
                        densityGridState.firstVisibleItemScrollOffset > 0
            }
        }
    }
    var topBarBookmarkSelected by remember { mutableStateOf(false) }
    var bottomTab by remember { mutableIntStateOf(0) }
    var disableSubscriptionTab by remember { mutableStateOf(false) }
    val bottomItems =
        remember(disableSubscriptionTab) {
            GalleryBottomBarItems.mapIndexed { index, item ->
                if (index == 1) item.copy(enabled = !disableSubscriptionTab) else item
            }
        }
    val icons = Awara.icons

    HandlePageBack(enabled = galleryTab == GalleryTab.Density) { galleryTab = GalleryTab.Media }

    AwaraPage(
        topBar = {
            if (galleryTab == GalleryTab.Density) {
                // 一屏密度视图不叠展示页标签栏，严格还原发现页 50dp 顶栏高度以便同屏对比
                AwaraTopBar(
                    title = "发现 · 视频",
                    onBack = { galleryTab = GalleryTab.Media },
                    elevated = elevatedTopBar,
                    actions = {
                        AwaraIconButton(
                            icon = icons.search,
                            contentDescription = "搜索",
                            onClick = {},
                        )
                        AwaraIconButton(
                            icon = icons.brightness,
                            contentDescription = "切换深浅色",
                            selected = env.darkTheme,
                            onClick = { env.onDarkThemeChange(!env.darkTheme) },
                        )
                    },
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AwaraTopBar(
                        title = "基础控件展示",
                        onBack = onBack,
                        elevated = elevatedTopBar,
                        actions = {
                            AwaraIconButton(
                                icon = icons.search,
                                contentDescription = "搜索",
                                onClick = {},
                            )
                            AwaraIconButton(
                                icon =
                                    if (topBarBookmarkSelected) icons.playlistCheck
                                    else icons.playlistAdd,
                                contentDescription = "播单",
                                selected = topBarBookmarkSelected,
                                onClick = { topBarBookmarkSelected = !topBarBookmarkSelected },
                            )
                        },
                    )
                    AwaraTabRow(
                        tabs = GalleryTab.entries.map { it.label },
                        selectedIndex = galleryTab.ordinal,
                        onSelect = { galleryTab = GalleryTab.entries[it] },
                        scrollable = true,
                    )
                }
            }
        },
        bottomBar = {
            AwaraBottomBar(
                items = bottomItems,
                selectedIndex = bottomTab,
                onSelect = { bottomTab = it },
            )
        },
        floatingBar = {
            val showPaginationBar =
                (galleryTab == GalleryTab.Overlays && showFloatingPaginationBar) ||
                    (galleryTab == GalleryTab.Discover &&
                        discoverFloatingPreview == DiscoverFloatingPreview.PaginationBar)
            when {
                showPaginationBar ->
                    AwaraPaginationBar(
                        currentPage = discoverFloatingPage,
                        totalPages = DISCOVER_GALLERY_TOTAL_PAGES,
                        isLoading = discoverFloatingLoading,
                        onPageChange = turnDiscoverFloatingPage,
                        onScrollToTop = { snackbarState.show("已触发悬浮页码条回顶") },
                        modifier =
                            Modifier.padding(
                                end = Awara.spacing.pageEdge,
                                bottom = Awara.spacing.content,
                            ),
                    )
                galleryTab == GalleryTab.Discover &&
                    discoverFloatingPreview == DiscoverFloatingPreview.ScrollToTop ->
                    AwaraScrollToTopButton(
                        visible = discoverScrollTopVisible,
                        onClick = { snackbarState.show("已触发悬浮回顶按钮") },
                        modifier =
                            Modifier.padding(
                                end = Awara.spacing.pageEdge,
                                bottom = Awara.spacing.content,
                            ),
                    )
            }
        },
        snackbarHost = { AwaraSnackbarHost(snackbarState) },
    ) { innerPadding ->
        when (galleryTab) {
            GalleryTab.Controls ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = controlsListState,
                    contentPadding =
                        innerPadding +
                            PaddingValues(
                                horizontal = Awara.spacing.pageEdge,
                                vertical = Awara.spacing.content,
                            ),
                    verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
                ) {
                    item { ThemePreviewPanel(env = env) }
                    item { ColorRolePreviewSection() }
                    item {
                        GallerySection("顶栏与底部导航") {
                            AwaraListGroup(
                                footer =
                                    "上方顶栏在列表滚动后以容器色区分层次；底部导航当前位于「${GalleryBottomBarItems[bottomTab].label}」，「我的」带未读红点"
                            ) {
                                switchItem(
                                    title = "禁用底部导航「订阅」项",
                                    subtitle = "开启后可直接核对底部导航禁用态与不可点击行为",
                                    checked = disableSubscriptionTab,
                                    onCheckedChange = { disableSubscriptionTab = it },
                                )
                            }
                        }
                    }
                    item { GallerySection("大标题顶栏与账号控件") { LargeTitleAndAccountShowcase() } }
                    item { GallerySection("标签页") { TabRowShowcase() } }
                    item { GallerySection("分段按钮") { SegmentedControlShowcase() } }
                    item { GallerySection("开关") { SwitchShowcase() } }
                    item { GallerySection("按钮与图标按钮") { ButtonShowcase() } }
                    item { GallerySection("筛选条目") { FilterChipShowcase() } }
                    item { GallerySection("列表组") { ListGroupShowcase() } }
                    item { GallerySection("输入框") { TextFieldShowcase() } }
                    item { GallerySection("加载指示与进度条") { LoadingAndProgressShowcase() } }
                }
            GalleryTab.Overlays ->
                OverlaysShowcase(
                    env = env,
                    listState = overlaysListState,
                    contentPadding = innerPadding,
                    snackbarState = snackbarState,
                    showFloatingPaginationBar = showFloatingPaginationBar,
                    onShowFloatingPaginationBarChange = { showFloatingPaginationBar = it },
                )
            GalleryTab.Media ->
                MediaCardsAndListStatesShowcase(
                    env = env,
                    listState = mediaListState,
                    contentPadding = innerPadding,
                )
            GalleryTab.Discover ->
                DiscoverControlsShowcase(
                    env = env,
                    listState = discoverListState,
                    contentPadding = innerPadding,
                    snackbarState = snackbarState,
                    floating = discoverFloatingState,
                )
            GalleryTab.VideoIntro ->
                VideoIntroControlsShowcase(
                    env = env,
                    listState = videoIntroListState,
                    contentPadding = innerPadding,
                    snackbarState = snackbarState,
                )
            GalleryTab.Comments ->
                CommentControlsShowcase(
                    env = env,
                    listState = commentsListState,
                    contentPadding = innerPadding,
                    snackbarState = snackbarState,
                )
            GalleryTab.Density ->
                DensityBenchmarkShowcase(
                    workMode = env.workMode,
                    gridState = densityGridState,
                    contentPadding = innerPadding,
                )
        }
    }
}

@Composable
internal fun ThemePreviewPanel(env: GalleryPreviewEnv) {
    AwaraListGroup(title = "预览环境") {
        customItem {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AwaraText("明暗模式", style = Awara.typography.subhead, color = Awara.colors.labelSecondary)
                AwaraSegmentedControl(
                    options = listOf("浅色", "深色"),
                    selectedIndex = if (env.darkTheme) 1 else 0,
                    onSelect = { env.onDarkThemeChange(it == 1) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        customItem {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AwaraText("配色方案", style = Awara.typography.subhead, color = Awara.colors.labelSecondary)
                AwaraSegmentedControl(
                    options = listOf("默认配色", "壁纸取色"),
                    selectedIndex = if (env.wallpaperColor) 1 else 0,
                    onSelect = { env.onWallpaperColorChange(it == 1) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        switchItem(
            title = "减少动态效果",
            subtitle = "位移与形变改为淡入淡出或静止，波浪进度展平为直线",
            checked = env.reducedMotion,
            onCheckedChange = env.onReducedMotionChange,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorRolePreviewSection() {
    val colors = Awara.colors
    val pairs =
        listOf(
            Triple("主按钮", colors.accentFill, colors.onAccent),
            Triple("选中态", colors.accentSoft, colors.onAccentSoft),
            Triple("主容器", colors.accentContainer, colors.onAccentContainer),
            Triple("第二强调", colors.highlightSoft, colors.onHighlightSoft),
            Triple("喜欢", colors.likeSoft, colors.onLikeSoft),
            Triple("成功", colors.successSoft, colors.onSuccessSoft),
            Triple("警告", colors.warningSoft, colors.onWarningSoft),
            Triple("错误", colors.dangerSoft, colors.onDangerSoft),
            Triple("提示条", colors.snackbar, colors.onSnackbar),
            Triple("画面进度", Color.Black, colors.mediaAccent),
        )

    GallerySection("核心颜色角色") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            pairs.forEach { (name, bg, fg) ->
                Box(
                    modifier =
                        Modifier.clip(RoundedCornerShape(Awara.shapes.medium))
                            .background(bg)
                            .border(
                                width = Awara.spacing.hairline,
                                color = colors.separator,
                                shape = RoundedCornerShape(Awara.shapes.medium),
                            )
                            .padding(horizontal = Awara.spacing.content, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AwaraText(
                        text = name,
                        style = Awara.typography.caption.copy(fontWeight = FontWeight.Bold),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun TabRowShowcase() {
    var twoTabIndex by remember { mutableIntStateOf(0) }
    var fourTabIndex by remember { mutableIntStateOf(0) }
    var scrollableTabIndex by remember { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(Awara.spacing.content)) {
        AwaraTabRow(
            tabs = listOf("简介", "评论"),
            selectedIndex = twoTabIndex,
            onSelect = { twoTabIndex = it },
        )
        AwaraTabRow(
            tabs = listOf("视频", "图片", "播单", "留言"),
            selectedIndex = fourTabIndex,
            onSelect = { fourTabIndex = it },
        )
        AwaraTabRow(
            tabs = listOf("全部", "可导入", "已存在", "未匹配", "历史记录", "最近更新"),
            selectedIndex = scrollableTabIndex,
            onSelect = { scrollableTabIndex = it },
            scrollable = true,
        )
        AwaraTabRow(
            tabs = listOf("禁用态", "不可切换"),
            selectedIndex = 0,
            onSelect = {},
            enabled = false,
        )
    }
}

@Composable
private fun SegmentedControlShowcase() {
    var regularSegment by remember { mutableIntStateOf(0) }
    var compactSegment by remember { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AwaraSegmentedControl(
            options = listOf("跟随系统", "浅色", "深色"),
            selectedIndex = regularSegment,
            onSelect = { regularSegment = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AwaraText("工具行紧凑档", style = Awara.typography.subhead)
            AwaraSegmentedControl(
                options = listOf("瀑布", "分页"),
                selectedIndex = compactSegment,
                onSelect = { compactSegment = it },
                compact = true,
            )
        }
        AwaraSegmentedControl(
            options = listOf("禁用选中", "禁用未选"),
            selectedIndex = 0,
            onSelect = {},
            modifier = Modifier.fillMaxWidth(),
            enabled = false,
        )
    }
}

@Composable
private fun SwitchShowcase() {
    var switchOn by remember { mutableStateOf(true) }
    var switchOff by remember { mutableStateOf(false) }

    AwaraListGroup {
        switchItem(
            title = "默认开启",
            subtitle = "点击整行切换滑块与勾选图标",
            checked = switchOn,
            onCheckedChange = { switchOn = it },
        )
        switchItem(
            title = "默认关闭",
            checked = switchOff,
            onCheckedChange = { switchOff = it },
        )
        switchItem(
            title = "禁用开启",
            checked = true,
            onCheckedChange = {},
            enabled = false,
        )
        switchItem(
            title = "禁用关闭",
            checked = false,
            onCheckedChange = {},
            enabled = false,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonShowcase() {
    var playlistSelected by remember { mutableStateOf(false) }
    var likeIconSelected by remember { mutableStateOf(true) }
    val icons = Awara.icons

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AwaraButton(text = "主要操作", onClick = {}, variant = AwaraButtonVariant.Primary)
            AwaraButton(text = "次要操作", onClick = {}, variant = AwaraButtonVariant.Secondary)
            AwaraButton(
                text = if (playlistSelected) "已加播单" else "加入播单",
                onClick = { playlistSelected = !playlistSelected },
                variant = AwaraButtonVariant.Subtle,
                icon = if (playlistSelected) icons.playlistCheck else icons.playlistAdd,
                selected = playlistSelected,
            )
            AwaraButton(
                text = "已选中态",
                onClick = {},
                variant = AwaraButtonVariant.Subtle,
                icon = icons.check,
                selected = true,
            )
            AwaraButton(text = "文字按钮", onClick = {}, variant = AwaraButtonVariant.Text)
            AwaraButton(text = "删除作品", onClick = {}, variant = AwaraButtonVariant.Destructive)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AwaraButton(
                text = "小号按钮",
                onClick = {},
                variant = AwaraButtonVariant.Secondary,
                size = AwaraButtonSize.Small,
                icon = icons.add,
            )
            AwaraButton(
                text = "禁用主按钮",
                onClick = {},
                variant = AwaraButtonVariant.Primary,
                enabled = false,
            )
            AwaraButton(
                text = "禁用文字",
                onClick = {},
                variant = AwaraButtonVariant.Text,
                enabled = false,
            )
        }
        AwaraButton(
            text = "大号通栏主按钮",
            onClick = {},
            variant = AwaraButtonVariant.Primary,
            size = AwaraButtonSize.Large,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AwaraText("图标按钮：", style = Awara.typography.subhead, color = Awara.colors.labelSecondary)
            AwaraIconButton(icon = icons.share, contentDescription = "分享", onClick = {})
            AwaraIconButton(
                icon = if (likeIconSelected) icons.likeFilled else icons.like,
                contentDescription = "喜欢",
                selected = likeIconSelected,
                onClick = { likeIconSelected = !likeIconSelected },
            )
            AwaraIconButton(
                icon = icons.delete,
                contentDescription = "禁用删除",
                enabled = false,
                onClick = {},
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChipShowcase() {
    var chipSelected by remember { mutableStateOf(true) }
    var filterTagSelected by remember { mutableStateOf(true) }
    var chipCount by remember { mutableIntStateOf(3) }
    val icons = Awara.icons

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AwaraFilterChip(
            label = "按日期",
            selected = false,
            onClick = { chipSelected = !chipSelected },
            trailingIcon = icons.arrowDown,
            role = Role.Button,
        )
        AwaraFilterChip(
            label = "筛选",
            selected = chipSelected,
            onClick = { chipCount = (chipCount + 1) % 5 },
            leadingIcon = icons.tune,
            count = chipCount,
            role = Role.Button,
        )
        AwaraFilterChip(
            label = "全年龄",
            selected = filterTagSelected,
            onClick = { filterTagSelected = !filterTagSelected },
        )
        AwaraFilterChip(
            label = "已选标签",
            selected = true,
            onClick = { chipSelected = !chipSelected },
            trailingIcon = icons.close,
            role = Role.Button,
        )
        AwaraFilterChip(
            label = "禁用未选",
            selected = false,
            enabled = false,
            onClick = {},
        )
        AwaraFilterChip(
            label = "禁用已选",
            selected = true,
            enabled = false,
            onClick = {},
        )
    }
}

@Composable
private fun ListGroupShowcase() {
    var listSelectedIndex by remember { mutableIntStateOf(0) }
    val icons = Awara.icons

    AwaraListGroup(
        title = "离线与收藏",
        footer = "Material 3 为无边框分段容器（外圆角 20dp、内圆角 4dp、项间 2dp 缝），无披露箭头",
    ) {
        item(
            title = "下载任务",
            subtitle = joinFacts("2 个进行中", "剩余约 1 分钟"),
            leadingIcon = icons.download,
            leadingTone = AwaraItemTone.Accent,
            trailingText = "64%",
            selected = listSelectedIndex == 0,
            onClick = { listSelectedIndex = 0 },
        )
        item(
            title = "我的最爱",
            subtitle = joinFacts("86 个视频", "40 张图片"),
            leadingIcon = icons.likeFilled,
            leadingTone = AwaraItemTone.Like,
            selected = listSelectedIndex == 1,
            onClick = { listSelectedIndex = 1 },
        )
        item(
            title = "已下载视频",
            subtitle = joinFacts("12 个作品", "3.4 GB"),
            leadingIcon = icons.checkCircle,
            leadingTone = AwaraItemTone.Success,
            selected = listSelectedIndex == 2,
            onClick = { listSelectedIndex = 2 },
        )
        item(
            title = "下载文件夹",
            leadingIcon = icons.folder,
            leadingTone = AwaraItemTone.Neutral,
            trailingText = "/storage/emulated/0/Download/Awara/Iwara 视频/2026 年 12 月/下载",
            selected = listSelectedIndex == 3,
            onClick = { listSelectedIndex = 3 },
        )
        item(
            title = "禁用列表项",
            subtitle = "当前不可操作",
            leadingIcon = icons.privateLock,
            leadingTone = AwaraItemTone.Neutral,
            enabled = false,
            onClick = {},
        )
        item(
            title = "清空缓存",
            leadingIcon = icons.delete,
            leadingTone = AwaraItemTone.Danger,
            destructive = true,
            onClick = {},
        )
    }
}

@Composable
private fun TextFieldShowcase() {
    var emptyLabeledText by remember { mutableStateOf("") }
    var normalText by remember { mutableStateOf("Iwara - {title} [{id}]") }
    var searchText by remember { mutableStateOf("") }
    var multilineText by remember { mutableStateOf("第一行说明\n第二行正文展示") }
    var errorText by remember { mutableStateOf("无效格式") }
    val icons = Awara.icons

    Column(verticalArrangement = Arrangement.spacedBy(Awara.spacing.content)) {
        AwaraTextField(
            value = emptyLabeledText,
            onValueChange = { emptyLabeledText = it },
            label = "空值悬浮标签",
            placeholder = "聚焦后标签平滑上浮",
            showClearButton = true,
        )
        AwaraTextField(
            value = normalText,
            onValueChange = { normalText = it },
            label = "命名模板",
            placeholder = "输入文件命名格式",
            supportingText = "必须包含 {title} 与 {id}",
            showClearButton = true,
        )
        AwaraTextField(
            value = searchText,
            onValueChange = { searchText = it },
            placeholder = "搜索视频、标签或作者",
            leadingIcon = icons.search,
            showClearButton = true,
        )
        AwaraTextField(
            value = multilineText,
            onValueChange = { multilineText = it },
            label = "多行正文",
            singleLine = false,
            maxLines = 3,
        )
        AwaraTextField(
            value = errorText,
            onValueChange = { errorText = it },
            label = "错误状态",
            supportingText = "占位符之间需要分隔符",
            isError = true,
            showClearButton = true,
        )
        AwaraTextField(
            value = "已锁定字段",
            onValueChange = {},
            label = "禁用状态",
            enabled = false,
        )
    }
}

@Composable
private fun LoadingAndProgressShowcase() {
    var progress by remember { mutableFloatStateOf(0.64f) }
    var paused by remember { mutableStateOf(false) }

    AwaraListGroup {
        customItem {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AwaraLoadingIndicator(prominent = true)
                    Spacer(Modifier.height(4.dp))
                    AwaraText("醒目加载", style = Awara.typography.caption, color = Awara.colors.labelSecondary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AwaraLoadingIndicator(prominent = false)
                    Spacer(Modifier.height(4.dp))
                    AwaraText("轻量加载", style = Awara.typography.caption, color = Awara.colors.labelSecondary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AwaraLoadingIndicator(prominent = true, progress = { progress })
                    Spacer(Modifier.height(4.dp))
                    AwaraText("手势进度", style = Awara.typography.caption, color = Awara.colors.labelSecondary)
                }
            }
        }
        customItem {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Awara.spacing.content),
            ) {
                AwaraText("活跃波浪进度（${(progress * 100).toInt()}%）", style = Awara.typography.subhead)
                AwaraProgressBar(progress = { progress }, prominent = true, paused = paused)
                AwaraText("直线进度", style = Awara.typography.subhead)
                AwaraProgressBar(progress = { progress }, prominent = false, paused = paused)
                AwaraText("不确定进度", style = Awara.typography.subhead)
                AwaraIndeterminateProgressBar(prominent = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AwaraButton(
                        text = if (paused) "继续波浪" else "暂停展平",
                        onClick = { paused = !paused },
                        variant = AwaraButtonVariant.Secondary,
                        size = AwaraButtonSize.Small,
                    )
                    AwaraButton(
                        text = "推进进度",
                        onClick = {
                            progress =
                                if (progress >= 0.95f) 0.2f else (progress + 0.2f).coerceAtMost(1f)
                        },
                        variant = AwaraButtonVariant.Subtle,
                        size = AwaraButtonSize.Small,
                    )
                }
            }
        }
    }
}

/** 展示页共用分节标题与内容容器。 */
@Composable
internal fun GallerySection(
    title: String,
    fullBleed: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Awara.spacing.content),
    ) {
        AwaraText(
            text = title,
            style = Awara.typography.title3,
            color = Awara.colors.label,
            modifier =
                if (fullBleed) Modifier.padding(horizontal = Awara.spacing.pageEdge) else Modifier,
        )
        content()
    }
}

private tailrec fun android.content.Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Preview(name = "组件展示-浅色", showBackground = true, widthDp = 390, heightDp = 1200)
@Composable
private fun ComponentGalleryLightPreview() {
    AwaraStyleProvider(
        style = AwaraStyle.Material3,
        darkTheme = false,
        reducedMotion = false,
    ) {
        ComponentGalleryPage(
            style = AwaraStyle.Material3,
            onBack = {},
            initialDarkTheme = false,
        )
    }
}

@Preview(name = "组件展示-深色壁纸", showBackground = true, widthDp = 390, heightDp = 1200)
@Composable
private fun ComponentGalleryDarkWallpaperPreview() {
    AwaraStyleProvider(
        style = AwaraStyle.Material3,
        darkTheme = true,
        reducedMotion = false,
        wallpaperColor = true,
    ) {
        ComponentGalleryPage(
            style = AwaraStyle.Material3,
            onBack = {},
            initialDarkTheme = true,
            initialWallpaperColor = true,
        )
    }
}
