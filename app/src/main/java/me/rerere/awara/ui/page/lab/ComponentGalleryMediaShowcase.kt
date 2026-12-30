package me.rerere.awara.ui.page.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import me.rerere.awara.ui.component.awara.AwaraCoverBadge
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraFeedTail
import me.rerere.awara.ui.component.awara.AwaraFilterChip
import me.rerere.awara.ui.component.awara.AwaraImageCard
import me.rerere.awara.ui.component.awara.AwaraImageMasonrySkeleton
import me.rerere.awara.ui.component.awara.AwaraLastSeenDivider
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraMediaCardDefaults
import me.rerere.awara.ui.component.awara.AwaraPullToRefresh
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraVideoCard
import me.rerere.awara.ui.component.awara.AwaraVideoGridSkeleton
import me.rerere.awara.ui.component.awara.AwaraVideoListSkeleton
import me.rerere.awara.ui.component.awara.AwaraVideoRow
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.FeedTail
import me.rerere.awara.ui.component.iwara.UiText
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.formatDayAndTime

private enum class SkeletonCompareKind(val label: String) {
    VideoGrid("双列视频"),
    VideoList("单列作品行"),
    ImageMasonry("图片瀑布流"),
}

private data class SampleVideoItem(
    val id: String,
    val title: String,
    val author: String?,
    val likes: String,
    val relativeTime: String,
    val duration: String?,
    val isLiked: Boolean = false,
    val isPrivate: Boolean = false,
    val paletteIndex: Int? = 0,
    val avatarPaletteIndex: Int? = null,
)

private data class SampleImageItem(
    val id: String,
    val title: String,
    val author: String?,
    val likes: String,
    val relativeTime: String,
    val aspectRatio: Float,
    val imageCount: Int = 1,
    val isLiked: Boolean = false,
    val isPrivate: Boolean = false,
    val paletteIndex: Int? = 0,
    val avatarPaletteIndex: Int? = null,
)

private val CoverPalettes =
    listOf(
        Triple(0xFF1E3A5F.toInt(), 0xFF4A90D9.toInt(), 0xFFFFD166.toInt()),
        Triple(0xFF3A1C5A.toInt(), 0xFF9B5DE5.toInt(), 0xFFF15BB5.toInt()),
        Triple(0xFF134E4A.toInt(), 0xFF2DD4BF.toInt(), 0xFFFEF08A.toInt()),
        Triple(0xFF5C2B29.toInt(), 0xFFE07A5F.toInt(), 0xFFF4F1DE.toInt()),
        Triple(0xFF1D3557.toInt(), 0xFF457B9D.toInt(), 0xFFA8DADC.toInt()),
        Triple(0xFF4A2545.toInt(), 0xFFC8553D.toInt(), 0xFFFFD5C2.toInt()),
    )

private val GalleryVideoSamples =
    listOf(
        SampleVideoItem(
            id = "v1",
            title = "【MMD 4K 60fps】星光舞台镜头重制版 · 夜景光影测试",
            author = "白露工坊",
            likes = "1.2K",
            isLiked = true,
            relativeTime = "2 小时前",
            duration = "04:18",
            paletteIndex = 0,
            avatarPaletteIndex = 0,
        ),
        SampleVideoItem(
            id = "v2",
            title = "雪夜茶会限定私享片段（双机位导演剪辑版）",
            author = "月见里绫音",
            likes = "864",
            relativeTime = "5 小时前",
            duration = "02:56",
            isPrivate = true,
            paletteIndex = 1,
        ),
        SampleVideoItem(
            id = "v3",
            title = "深海镜面反射渲染实验",
            author = "青空渲染室",
            likes = "3.4K",
            relativeTime = "昨天",
            duration = "06:12",
            paletteIndex = 2,
            avatarPaletteIndex = 2,
        ),
        SampleVideoItem(
            id = "v4",
            title = "【私享】黄昏电车站长镜头运镜练习与粒子特效",
            author = "风车影业",
            likes = "529",
            relativeTime = "3 天前",
            duration = "03:05",
            isPrivate = true,
            paletteIndex = 3,
        ),
    )

private val GalleryEdgeCaseVideos =
    listOf(
        SampleVideoItem(
            id = "edge_long",
            title =
                "SuperLongUnbreakableEnglishAndChineseTitleWithoutSpaces_2026UltraHighDefinitionShowcase_超长标题测试两行截断表现不撑爆网格高度",
            author = "这是一个超级无敌长而且没有任何空格的作者显示名称测试溢出省略号表现",
            likes = "99.9K",
            relativeTime = "12 分钟前",
            duration = "1:23:45",
            isPrivate = true,
            paletteIndex = 4,
            avatarPaletteIndex = 4,
        ),
        SampleVideoItem(
            id = "edge_missing",
            title = "缺少封面与作者信息时的兜底卡片排版核对",
            author = null,
            likes = "18",
            relativeTime = "刚刚",
            duration = "00:48",
            paletteIndex = null,
        ),
    )

private val GalleryImageSamples =
    listOf(
        SampleImageItem(
            id = "i1",
            title = "雨后玻璃橱窗光影习作合集",
            author = "朝雾画社",
            likes = "642",
            relativeTime = "1 小时前",
            aspectRatio = 0.78f,
            imageCount = 12,
            paletteIndex = 1,
            avatarPaletteIndex = 1,
        ),
        SampleImageItem(
            id = "i2",
            title = "午后天台广角构图测试",
            author = "白露工坊",
            likes = "215",
            isLiked = true,
            relativeTime = "4 小时前",
            aspectRatio = 1.25f,
            imageCount = 1,
            paletteIndex = 2,
        ),
        SampleImageItem(
            id = "i3",
            title = "夕阳走廊配色参考与材质拆解",
            author = "风车影业",
            likes = "1.1K",
            relativeTime = "2 天前",
            aspectRatio = 1.0f,
            imageCount = 4,
            isPrivate = true,
            paletteIndex = 3,
        ),
        SampleImageItem(
            id = "i4",
            title = "缺封面缺作者图片卡片兜底",
            author = null,
            likes = "9",
            relativeTime = "昨天",
            aspectRatio = 0.88f,
            imageCount = 3,
            paletteIndex = null,
        ),
    )

private val GalleryImageCompareRatios =
    listOf(
        listOf(0.78f, 1.0f),
        listOf(1.25f, 0.88f),
    )

private val DensityBenchmarkVideos =
    listOf(
        SampleVideoItem("d1", "【4K 60fps】夏夜花火祭典完整舞台重置版与景深微调", "白露工坊", "2.4K", "1 小时前", "03:42", paletteIndex = 0, avatarPaletteIndex = 0),
        SampleVideoItem("d2", "冬日温泉旅馆走廊运镜 · 私享镜头合集第二弹", "月见里绫音", "1.8K", "3 小时前", "05:19", isPrivate = true, paletteIndex = 1),
        SampleVideoItem("d3", "霓虹雨夜街区实时光线追踪演示", "青空渲染室", "4.1K", "5 小时前", "04:08", paletteIndex = 2, avatarPaletteIndex = 2),
        SampleVideoItem("d4", "镜面湖畔清晨薄雾物理布料解算成品预览", "风车影业", "956", "8 小时前", "02:34", paletteIndex = 3),
        SampleVideoItem("d5", "樱花坡道慢动作镜头调度与角色表情绑定记录", "朝雾画社", "3.2K", "昨天", "06:45", paletteIndex = 4, avatarPaletteIndex = 4),
        SampleVideoItem("d6", "星穹天文台双人协作舞蹈镜头 · 原画直出版本", "星砂映像", "6.7K", "昨天", "03:58", paletteIndex = 5),
        SampleVideoItem("d7", "古镇灯笼长街夜景色彩分级前后对照展示", "白露工坊", "1.1K", "2 天前", "04:27", paletteIndex = 0),
        SampleVideoItem("d8", "海岸公路落日航拍风格相机路径测试片段", "青空渲染室", "784", "3 天前", "02:51", paletteIndex = 2),
    )

/**
 * 组件展示页「卡片与列表」分页：集中展示双列作品卡片、单列作品行、图片卡片、封面角标、
 * 下拉刷新指示器、骨架屏原地对齐对照、空状态、加载失败与瀑布末尾全部状态。
 *
 * @param env 预览环境开关与回调（深浅、壁纸、减少动态效果、工作模式）
 * @param listState 外层列表滚动状态，供顶栏抬升与下拉刷新联动
 * @param contentPadding 避开顶栏与底部导航的内边距
 */
@Composable
internal fun MediaCardsAndListStatesShowcase(
    env: GalleryPreviewEnv,
    listState: LazyListState,
    contentPadding: PaddingValues,
) {
    val coverBitmaps = rememberSampleCoverBitmaps()
    val avatarBitmaps = rememberSampleAvatarBitmaps()
    var showSkeletonCompare by remember { mutableStateOf(false) }
    var skeletonKind by remember { mutableStateOf(SkeletonCompareKind.VideoGrid) }
    var refreshCount by remember { mutableIntStateOf(0) }
    var retryCount by remember { mutableIntStateOf(0) }
    var tailClicks by remember { mutableIntStateOf(0) }

    AwaraPullToRefresh(
        onRefresh = {
            delay(500)
            refreshCount++
            RefreshResult.Success
        },
        listState = listState,
        modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    top = Awara.spacing.content,
                    bottom = contentPadding.calculateBottomPadding() + Awara.spacing.content,
                ),
            verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
        ) {
            item { MediaPreviewControls(env = env, refreshCount = refreshCount) }

            item {
                GallerySection(title = "封面角标", fullBleed = true) {
                    Box(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
                        CoverBadgeShowcase()
                    }
                }
            }

            item {
                GallerySection(
                    title = "双列视频卡片（含私享）",
                    fullBleed = true,
                ) {
                    VideoCardPairRows(
                        items = GalleryVideoSamples,
                        coverBitmaps = coverBitmaps,
                        avatarBitmaps = avatarBitmaps,
                        workMode = env.workMode,
                    )
                }
            }

            item {
                GallerySection(
                    title = "极端内容压测（超长标题 / 超长作者 / 缺封面 / 缺作者）",
                    fullBleed = true,
                ) {
                    VideoCardPairRows(
                        items = GalleryEdgeCaseVideos,
                        coverBitmaps = coverBitmaps,
                        avatarBitmaps = avatarBitmaps,
                        workMode = env.workMode,
                    )
                }
            }

            item {
                GallerySection(title = "单列作品行", fullBleed = true) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AwaraVideoRow(
                            title = GalleryVideoSamples[0].title,
                            coverModel = coverBitmaps[0],
                            likesText = GalleryVideoSamples[0].likes,
                            relativeTime = GalleryVideoSamples[0].relativeTime,
                            duration = GalleryVideoSamples[0].duration,
                            authorName = GalleryVideoSamples[0].author,
                            authorAvatarModel = avatarBitmaps[0],
                            isLiked = true,
                            onClick = {},
                            onAuthorClick = {},
                            workMode = env.workMode,
                        )
                        AwaraVideoRow(
                            title = GalleryVideoSamples[3].title,
                            coverModel = coverBitmaps[3],
                            likesText = GalleryVideoSamples[3].likes,
                            relativeTime = GalleryVideoSamples[3].relativeTime,
                            duration = GalleryVideoSamples[3].duration,
                            authorName = GalleryVideoSamples[3].author,
                            authorAvatarModel = null,
                            isPrivate = true,
                            onClick = {},
                            workMode = env.workMode,
                        )
                        AwaraVideoRow(
                            title = "历史记录样式：进度条贴齐封面底边",
                            coverModel = coverBitmaps[2],
                            likesText = "1.5K",
                            relativeTime = "昨天",
                            duration = "08:20",
                            authorName = "青空渲染室",
                            authorAvatarModel = avatarBitmaps[2],
                            watchProgress = 0.45f,
                            metaOverride = joinFacts("看到 03:45", "昨天"),
                            onClick = {},
                            workMode = env.workMode,
                        )
                        AwaraVideoRow(
                            title = GalleryEdgeCaseVideos[0].title,
                            coverModel = null,
                            likesText = "0",
                            relativeTime = "刚刚",
                            duration = "01:12",
                            authorName = null,
                            authorAvatarModel = null,
                            onClick = {},
                            workMode = env.workMode,
                        )
                    }
                }
            }

            item {
                GallerySection(title = "「上次看到这里」分隔线", fullBleed = true) {
                    LastSeenShowcase(coverBitmaps, avatarBitmaps, env.workMode)
                }
            }

            item {
                GallerySection(title = "双列图片卡片（瀑布流与多图角标）", fullBleed = true) {
                    SampleImageMasonry(
                        items = GalleryImageSamples,
                        coverBitmaps = coverBitmaps,
                        avatarBitmaps = avatarBitmaps,
                        workMode = env.workMode,
                    )
                }
            }

            item {
                GallerySection(title = "骨架屏与加载完成对照", fullBleed = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = Awara.spacing.pageEdge),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AwaraSegmentedControl(
                                options = listOf("真实内容", "骨架屏"),
                                selectedIndex = if (showSkeletonCompare) 1 else 0,
                                onSelect = { showSkeletonCompare = it == 1 },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AwaraSegmentedControl(
                                options = SkeletonCompareKind.entries.map { it.label },
                                selectedIndex = skeletonKind.ordinal,
                                onSelect = { skeletonKind = SkeletonCompareKind.entries[it] },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        when (skeletonKind) {
                            SkeletonCompareKind.VideoGrid ->
                                if (showSkeletonCompare) {
                                    AwaraVideoGridSkeleton(itemCount = 2)
                                } else {
                                    VideoCardPairRows(
                                        items = GalleryVideoSamples.take(2),
                                        coverBitmaps = coverBitmaps,
                                        avatarBitmaps = avatarBitmaps,
                                        workMode = env.workMode,
                                    )
                                }
                            SkeletonCompareKind.VideoList ->
                                if (showSkeletonCompare) {
                                    AwaraVideoListSkeleton(itemCount = 2)
                                } else {
                                    Column {
                                        GalleryVideoSamples.take(2).forEach { sample ->
                                            AwaraVideoRow(
                                                title = sample.title,
                                                coverModel =
                                                    sample.paletteIndex?.let { coverBitmaps[it] },
                                                likesText = sample.likes,
                                                relativeTime = sample.relativeTime,
                                                duration = sample.duration,
                                                authorName = sample.author,
                                                authorAvatarModel =
                                                    sample.avatarPaletteIndex?.let {
                                                        avatarBitmaps[it]
                                                    },
                                                isPrivate = sample.isPrivate,
                                                onClick = {},
                                                workMode = env.workMode,
                                            )
                                        }
                                    }
                                }
                            SkeletonCompareKind.ImageMasonry ->
                                if (showSkeletonCompare) {
                                    AwaraImageMasonrySkeleton(
                                        columnAspectRatios = GalleryImageCompareRatios
                                    )
                                } else {
                                    SampleImageMasonry(
                                        items = GalleryImageSamples,
                                        coverBitmaps = coverBitmaps,
                                        avatarBitmaps = avatarBitmaps,
                                        workMode = env.workMode,
                                    )
                                }
                        }
                    }
                }
            }

            item {
                GallerySection(title = "空状态与加载失败", fullBleed = true) {
                    Column(
                        modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatusPreviewCard {
                            AwaraEmptyState(
                                message = "暂无匹配内容",
                                scrollable = false,
                            )
                        }
                        StatusPreviewCard {
                            AwaraEmptyState(
                                message = "还没有收藏的作品",
                                description = "浏览时点「喜欢」或加入播单，作品会集中出现在这里",
                                actionLabel = "去发现看看",
                                onAction = {},
                                scrollable = false,
                            )
                        }
                        StatusPreviewCard {
                            AwaraErrorState(
                                reason =
                                    if (retryCount == 0) "连接 iwara.tv 超时，请检查网络后重试"
                                    else "连接 iwara.tv 超时（已触发重试 $retryCount 次）",
                                onRetry = { retryCount++ },
                                scrollable = false,
                            )
                        }
                    }
                }
            }

            item {
                GallerySection(title = "瀑布列表末尾状态（已点击 $tailClicks 次）", fullBleed = true) {
                    Box(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
                        StatusPreviewCard {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AwaraFeedTail(tail = FeedTail.Loading, onLoadNext = {})
                                AwaraFeedTail(
                                    tail = FeedTail.Failed(UiText.Dynamic("下一页请求超时")),
                                    onLoadNext = { tailClicks++ },
                                )
                                AwaraFeedTail(
                                    tail = FeedTail.Paused,
                                    onLoadNext = { tailClicks++ },
                                )
                                AwaraFeedTail(tail = FeedTail.End, onLoadNext = {})
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 一屏密度对照视图：按改版后发现页真实比例排布 48dp 工具行与双列视频网格，用于同设备核对一屏可见作品数。
 *
 * @param workMode 是否启用工作模式封面遮罩
 * @param gridState 双列网格滚动状态，供顶栏抬升与下拉刷新联动
 * @param contentPadding 避开顶栏与底部导航的内边距
 */
@Composable
internal fun DensityBenchmarkShowcase(
    workMode: Boolean,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
) {
    val coverBitmaps = rememberSampleCoverBitmaps()
    val avatarBitmaps = rememberSampleAvatarBitmaps()
    var browseMode by remember { mutableIntStateOf(0) }
    val icons = Awara.icons

    AwaraPullToRefresh(
        onRefresh = {
            delay(400)
            RefreshResult.Success
        },
        listState = gridState,
        modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()),
        header = {
            // 筛选芯片与紧凑分段控件自身触控高度均为 48dp，不再叠加额外上下留白以对齐原型 48dp 工具行
            Row(
                modifier =
                    Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AwaraFilterChip(
                        label = "按日期",
                        selected = false,
                        onClick = {},
                        trailingIcon = icons.arrowDown,
                        role = Role.Button,
                    )
                    AwaraFilterChip(
                        label = "筛选",
                        selected = true,
                        onClick = {},
                        leadingIcon = icons.tune,
                        count = 2,
                        role = Role.Button,
                    )
                }
                AwaraSegmentedControl(
                    options = listOf("瀑布", "分页"),
                    selectedIndex = browseMode,
                    onSelect = { browseMode = it },
                    compact = true,
                )
            }
        },
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                AwaraMediaCardDefaults.gridContentPadding(
                    bottom = contentPadding.calculateBottomPadding() + 12.dp
                ),
            horizontalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.GridColumnSpacing),
            verticalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.GridRowSpacing),
        ) {
            items(DensityBenchmarkVideos, key = { it.id }) { item ->
                AwaraVideoCard(
                    title = item.title,
                    coverModel = item.paletteIndex?.let { coverBitmaps[it] },
                    likesText = item.likes,
                    relativeTime = item.relativeTime,
                    duration = item.duration,
                    authorName = item.author,
                    authorAvatarModel = item.avatarPaletteIndex?.let { avatarBitmaps[it] },
                    isPrivate = item.isPrivate,
                    onClick = {},
                    workMode = workMode,
                )
            }
        }
    }
}

@Composable
private fun MediaPreviewControls(env: GalleryPreviewEnv, refreshCount: Int) {
    Column(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
        AwaraListGroup(
            title = "显示环境",
            footer =
                if (refreshCount == 0) "在页面顶部下拉可体验 48dp 变形下拉刷新指示器"
                else "已完成下拉刷新 $refreshCount 次",
        ) {
            customItem {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AwaraSegmentedControl(
                        options = listOf("浅色", "深色"),
                        selectedIndex = if (env.darkTheme) 1 else 0,
                        onSelect = { env.onDarkThemeChange(it == 1) },
                        modifier = Modifier.weight(1f),
                    )
                    AwaraSegmentedControl(
                        options = listOf("默认", "壁纸"),
                        selectedIndex = if (env.wallpaperColor) 1 else 0,
                        onSelect = { env.onWallpaperColorChange(it == 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            switchItem(
                title = "工作模式",
                subtitle = "开启后封面受模糊/遮罩保护，角标与进度条保持清晰",
                checked = env.workMode,
                onCheckedChange = env.onWorkModeChange,
            )
            switchItem(
                title = "减少动态效果",
                subtitle = "关闭骨架呼吸与卡片按压缩放，下拉刷新保持静止形态",
                checked = env.reducedMotion,
                onCheckedChange = env.onReducedMotionChange,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoverBadgeShowcase() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AwaraCoverBadge(
            text = "私享",
            icon = Awara.icons.privateLockFilled,
            pill = true,
        )
        AwaraCoverBadge(
            text = "12",
            icon = Awara.icons.imagesFilled,
            pill = true,
            emphasized = true,
        )
        AwaraCoverBadge(
            text = "04:18",
            pill = false,
            emphasized = true,
        )
        AwaraCoverBadge(
            text = "1:23:45",
            pill = false,
            emphasized = true,
        )
    }
}

@Composable
private fun VideoCardPairRows(
    items: List<SampleVideoItem>,
    coverBitmaps: List<Bitmap>,
    avatarBitmaps: List<Bitmap>,
    workMode: Boolean,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = AwaraMediaCardDefaults.GridHorizontalPadding,
                    end = AwaraMediaCardDefaults.GridHorizontalPadding,
                    top = AwaraMediaCardDefaults.GridTopPadding,
                ),
        verticalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.GridRowSpacing),
    ) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.spacedBy(AwaraMediaCardDefaults.GridColumnSpacing),
            ) {
                pair.forEach { sample ->
                    AwaraVideoCard(
                        title = sample.title,
                        coverModel = sample.paletteIndex?.let { coverBitmaps[it] },
                        likesText = sample.likes,
                        relativeTime = sample.relativeTime,
                        duration = sample.duration,
                        authorName = sample.author,
                        authorAvatarModel = sample.avatarPaletteIndex?.let { avatarBitmaps[it] },
                        isLiked = sample.isLiked,
                        isPrivate = sample.isPrivate,
                        onClick = {},
                        onAuthorClick = {},
                        workMode = workMode,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** 双列和单列里各放一条，再列出更早的时间怎么写。 */
@Composable
private fun LastSeenShowcase(
    coverBitmaps: List<Bitmap>,
    avatarBitmaps: List<Bitmap>,
    workMode: Boolean,
) {
    val now = remember { Instant.now() }
    val startOfToday = remember { LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant() }
    val gridEdge = Modifier.padding(horizontal = AwaraMediaCardDefaults.GridHorizontalPadding)
    Column(verticalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.GridRowSpacing)) {
        VideoCardPairRows(GalleryVideoSamples.take(2), coverBitmaps, avatarBitmaps, workMode)
        AwaraLastSeenDivider(formatDayAndTime(startOfToday, now), gridEdge)
        VideoCardPairRows(GalleryVideoSamples.drop(2), coverBitmaps, avatarBitmaps, workMode)
        Column {
            for ((index, sample) in GalleryVideoSamples.take(2).withIndex()) {
                if (index == 1) {
                    val yesterday = startOfToday - Duration.ofMinutes(20)
                    AwaraLastSeenDivider(formatDayAndTime(yesterday, now), inRows = true)
                }
                AwaraVideoRow(
                    title = sample.title,
                    coverModel = coverBitmaps[index],
                    likesText = sample.likes,
                    relativeTime = sample.relativeTime,
                    duration = sample.duration,
                    authorName = sample.author,
                    authorAvatarModel = avatarBitmaps[index],
                    onClick = {},
                    workMode = workMode,
                )
            }
        }
        for (days in listOf(5L, 400L)) {
            AwaraLastSeenDivider(formatDayAndTime(now - Duration.ofDays(days), now), gridEdge)
        }
    }
}

@Composable
private fun SampleImageMasonry(
    items: List<SampleImageItem>,
    coverBitmaps: List<Bitmap>,
    avatarBitmaps: List<Bitmap>,
    workMode: Boolean,
) {
    val leftColumn = items.filterIndexed { index, _ -> index % 2 == 0 }
    val rightColumn = items.filterIndexed { index, _ -> index % 2 == 1 }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = AwaraMediaCardDefaults.GridHorizontalPadding,
                    end = AwaraMediaCardDefaults.GridHorizontalPadding,
                    top = AwaraMediaCardDefaults.GridTopPadding,
                ),
        horizontalArrangement = Arrangement.spacedBy(AwaraMediaCardDefaults.GridColumnSpacing),
        verticalAlignment = Alignment.Top,
    ) {
        listOf(leftColumn, rightColumn).forEach { columnItems ->
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement =
                    Arrangement.spacedBy(AwaraMediaCardDefaults.MasonryVerticalSpacing),
            ) {
                columnItems.forEach { sample ->
                    AwaraImageCard(
                        title = sample.title,
                        coverModel = sample.paletteIndex?.let { coverBitmaps[it] },
                        likesText = sample.likes,
                        relativeTime = sample.relativeTime,
                        authorName = sample.author,
                        authorAvatarModel = sample.avatarPaletteIndex?.let { avatarBitmaps[it] },
                        coverAspectRatio = sample.aspectRatio,
                        imageCount = sample.imageCount,
                        isLiked = sample.isLiked,
                        isPrivate = sample.isPrivate,
                        onClick = {},
                        onAuthorClick = {},
                        workMode = workMode,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPreviewCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Awara.shapes.extraLarge)
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(Awara.colors.card)
                .border(Awara.spacing.hairline, Awara.colors.separator, shape)
    ) {
        content()
    }
}

@Composable
internal fun rememberSampleCoverBitmaps(): List<Bitmap> = remember {
    CoverPalettes.mapIndexed { index, (startColor, endColor, glowColor) ->
        createSampleCoverBitmap(
            startColor = startColor,
            endColor = endColor,
            glowColor = glowColor,
            seed = index,
        )
    }
}

@Composable
private fun rememberSampleAvatarBitmaps(): List<Bitmap> = remember {
    CoverPalettes.map { (startColor, endColor, glowColor) ->
        createSampleAvatarBitmap(startColor, endColor, glowColor)
    }
}

private fun createSampleCoverBitmap(
    startColor: Int,
    endColor: Int,
    glowColor: Int,
    seed: Int,
): Bitmap {
    val width = 220
    val height = 160
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val bgPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                LinearGradient(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    startColor,
                    endColor,
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val cx = width * (0.28f + (seed % 3) * 0.22f)
    val cy = height * (0.30f + (seed % 2) * 0.25f)
    val glowPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                RadialGradient(
                    cx,
                    cy,
                    width * 0.45f,
                    (glowColor and 0x00FFFFFF) or 0xCC000000.toInt(),
                    0x00000000,
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawCircle(cx, cy, width * 0.45f, glowPaint)

    // 清晰几何亮带便于直观验证工作模式开启前后的模糊与遮罩效果
    val accentPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (glowColor and 0x00FFFFFF) or 0x66000000
        }
    canvas.drawRoundRect(
        width * 0.14f,
        height * 0.56f,
        width * 0.86f,
        height * 0.68f,
        12f,
        12f,
        accentPaint,
    )
    return bitmap
}

private fun createSampleAvatarBitmap(
    startColor: Int,
    endColor: Int,
    highlightColor: Int,
): Bitmap {
    val size = 48
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val bgPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                LinearGradient(
                    0f,
                    0f,
                    size.toFloat(),
                    size.toFloat(),
                    startColor,
                    endColor,
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = highlightColor }
    canvas.drawCircle(size * 0.5f, size * 0.42f, size * 0.2f, dotPaint)
    canvas.drawCircle(size * 0.5f, size * 0.92f, size * 0.34f, dotPaint)
    return bitmap
}
