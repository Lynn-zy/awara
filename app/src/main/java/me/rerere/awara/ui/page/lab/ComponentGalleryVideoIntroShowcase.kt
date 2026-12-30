package me.rerere.awara.ui.page.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlinx.coroutines.delay
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.component.awara.AwaraAuthorCard
import me.rerere.awara.ui.component.awara.AwaraAvatar
import me.rerere.awara.ui.component.awara.AwaraFoldableText
import me.rerere.awara.ui.component.awara.AwaraFollowButton
import me.rerere.awara.ui.component.awara.AwaraFollowState
import me.rerere.awara.ui.component.awara.AwaraLabelTag
import me.rerere.awara.ui.component.awara.AwaraLabelTagTone
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraSegmentedControl
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraTabRow
import me.rerere.awara.ui.component.awara.AwaraTagFlow
import me.rerere.awara.ui.component.awara.AwaraTagItem
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraVideoActionRow
import me.rerere.awara.ui.component.awara.AwaraVideoDownloadState
import me.rerere.awara.ui.component.awara.AwaraVideoIntroDefaults
import me.rerere.awara.ui.component.awara.AwaraVideoIntroSkeleton
import me.rerere.awara.ui.component.awara.AwaraWorkShelf
import me.rerere.awara.ui.component.awara.AwaraWorkShelfItem
import me.rerere.awara.ui.component.awara.joinFacts
import me.rerere.awara.ui.component.awara.performToggle
import me.rerere.awara.ui.component.ext.plus
import me.rerere.awara.ui.component.iwara.AwaraUserRoleBadges
import me.rerere.awara.ui.component.iwara.rememberUserRoleLabelBadges
import me.rerere.awara.ui.style.Awara

private val SampleVideoIntroTags =
    listOf(
        "genshin_impact" to "原神 MMD",
        "dance" to "舞蹈",
        "60fps" to "60fps",
        "ray_mmd" to "Ray-MMD 渲染",
        "camera_motion" to "镜头配布",
    )

private val SampleShelfPalettes =
    listOf(
        Color(0xFF1D4ED8) to Color(0xFF7C3AED),
        Color(0xFF0F766E) to Color(0xFF0284C7),
        Color(0xFFBE185D) to Color(0xFF9333EA),
        Color(0xFFB45309) to Color(0xFFDC2626),
        Color(0xFF4338CA) to Color(0xFF0891B2),
        Color(0xFF15803D) to Color(0xFF0D9488),
    )

private const val SAMPLE_LONG_DESCRIPTION =
    "雪夜钟楼下的 60fps 灯光重制版，重新调整了头发物理、衣摆权重和雪花粒子密度，欢迎在评论区反馈观感与建议。\n" +
        "赞助与配布见 [Patreon](https://www.patreon.com/snow)，原帖：https://www.patreon.com/posts/snow-clocktower-mmd-motion-camera-v2-20261228\n" +
        "合集页：https://www.iwara.tv/video/k3J9xQ\n" +
        "模型与场景素材清单已附在作者主页置顶动态中，**禁止二次搬运或商用**。"

private fun sampleShowcaseUser(role: String, premium: Boolean = false): User =
    User(
        id = "showcase-$role-$premium",
        username = "showcase_$role",
        name = "Showcase",
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        deletedAt = null,
        followedBy = false,
        following = false,
        friend = false,
        premium = premium,
        role = role,
        seenAt = null,
        avatar = null,
    )

private const val SAMPLE_SHORT_DESCRIPTION =
    "单行简短简介，放得下时不显示「展开」按钮。主站：https://iwara.tv"

/**
 * 组件展示页「视频简介」标签页：逐个展示并支持交互验证折叠文字、四操作按钮、作者卡片、
 * 关注三态、全套身份徽标、标签「译 / 原」、横排货架嵌套翻页与简介骨架屏。
 *
 * @param env 预览环境配置（深浅色、壁纸取色、减少动态效果与工作模式）
 * @param listState 展示页外层列表滚动状态
 * @param contentPadding 外层页面安全区内边距
 * @param snackbarState 交互反馈提示条状态
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoIntroControlsShowcase(
    env: GalleryPreviewEnv,
    listState: LazyListState,
    contentPadding: PaddingValues,
    snackbarState: AwaraSnackbarState,
) {
    val haptics = LocalHapticFeedback.current
    var showSkeleton by remember { mutableStateOf(false) }
    var showAuthorStatsPlaceholder by remember { mutableStateOf(false) }
    var introExpanded by remember { mutableStateOf(false) }
    var liked by remember { mutableStateOf(false) }
    var likeCount by remember { mutableIntStateOf(942) }
    var inPlaylist by remember { mutableStateOf(false) }
    var downloadState by remember { mutableStateOf(AwaraVideoDownloadState.NotDownloaded) }
    var followState by remember { mutableStateOf(AwaraFollowState.NotFollowing) }
    var pendingFollowTarget by remember { mutableStateOf<AwaraFollowState?>(null) }
    var showOriginalTags by remember { mutableStateOf(false) }

    LaunchedEffect(followState, pendingFollowTarget) {
        val target = pendingFollowTarget
        if (followState == AwaraFollowState.Loading && target != null) {
            delay(850)
            followState = target
            pendingFollowTarget = null
            haptics.performToggle(target == AwaraFollowState.Following)
        }
    }

    val shelfItems =
        remember {
            listOf(
                AwaraWorkShelfItem(
                    id = "s1",
                    title = "月光港湾 · 60fps 镜头重制版（夜色布光）",
                    coverModel = buildGradientThumbBitmap(SampleShelfPalettes[0]),
                    duration = "04:18",
                ),
                AwaraWorkShelfItem(
                    id = "s2",
                    title = "星海回廊 Ray-MMD 流体测试",
                    coverModel = buildGradientThumbBitmap(SampleShelfPalettes[1]),
                    duration = "02:45",
                    isPrivate = true,
                ),
                AwaraWorkShelfItem(
                    id = "s3",
                    title = "樱吹雪舞台 · 2K 高码率成片",
                    coverModel = buildGradientThumbBitmap(SampleShelfPalettes[2]),
                    duration = "03:52",
                ),
                AwaraWorkShelfItem(
                    id = "s4",
                    title = "冬日礼堂双人舞与物理布料精修",
                    coverModel = buildGradientThumbBitmap(SampleShelfPalettes[3]),
                    duration = "05:06",
                ),
                AwaraWorkShelfItem(
                    id = "s5",
                    title = "霓虹雨夜慢镜运镜演示",
                    coverModel = buildGradientThumbBitmap(SampleShelfPalettes[4]),
                    duration = "01:58",
                ),
                AwaraWorkShelfItem(
                    id = "s6",
                    title = "晨光温室花架光影练习",
                    coverModel = buildGradientThumbBitmap(SampleShelfPalettes[5]),
                    duration = "03:11",
                ),
            )
        }

    val tagItems =
        remember(showOriginalTags) {
            SampleVideoIntroTags.map { (id, zh) ->
                AwaraTagItem(id = id, label = if (showOriginalTags) id else zh)
            }
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding =
            contentPadding + PaddingValues(vertical = Awara.spacing.content),
        verticalArrangement = Arrangement.spacedBy(Awara.spacing.group),
    ) {
        item {
            Box(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
                ThemePreviewPanel(env = env)
            }
        }

        item {
            Box(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
                AwaraListGroup(title = "简介预览控制") {
                    customItem {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AwaraText(
                                text = "显示模式",
                                style = Awara.typography.subhead,
                                color = Awara.colors.labelSecondary,
                            )
                            AwaraSegmentedControl(
                                options = listOf("真实内容", "骨架屏"),
                                selectedIndex = if (showSkeleton) 1 else 0,
                                onSelect = { showSkeleton = it == 1 },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    switchItem(
                        title = "作者粉丝与作品数占位",
                        subtitle = "切换后观察作者卡片高度与位置是否保持不跳",
                        checked = showAuthorStatsPlaceholder,
                        onCheckedChange = { showAuthorStatsPlaceholder = it },
                    )
                    switchItem(
                        title = "工作模式封面遮罩",
                        subtitle = "核对横排作品货架的封面模糊与右下时长角标",
                        checked = env.workMode,
                        onCheckedChange = env.onWorkModeChange,
                    )
                }
            }
        }

        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge)) {
                    AwaraText(
                        text = if (showSkeleton) "简介区骨架屏" else "完整视频简介组合",
                        style = Awara.typography.headline,
                        color = Awara.colors.label,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (showSkeleton) {
                    AwaraVideoIntroSkeleton()
                } else {
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .padding(
                                    start = AwaraVideoIntroDefaults.HorizontalPadding,
                                    end = AwaraVideoIntroDefaults.HorizontalPadding,
                                    top = AwaraVideoIntroDefaults.TopPadding,
                                    bottom = AwaraVideoIntroDefaults.TagFlowBottomSpacing,
                                )
                    ) {
                        AwaraText(
                            text = "雪夜钟楼 · 60fps 灯光与镜头重制完整版（4K / Ray-MMD 渲染测试）",
                            style = AwaraVideoIntroDefaults.TitleStyle,
                            color = Awara.colors.label,
                            maxLines = 2,
                        )
                        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.StatTopSpacing))
                        AwaraText(
                            text = joinFacts("1.8 万次播放", "2 小时前", "$likeCount 人喜欢"),
                            style = AwaraVideoIntroDefaults.StatStyle,
                            color = Awara.colors.labelSecondary,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.DescriptionTopSpacing))
                        AwaraFoldableText(
                            text = SAMPLE_LONG_DESCRIPTION,
                            expanded = introExpanded,
                            onExpandedChange = { introExpanded = it },
                            onLinkClick = { url -> snackbarState.show("打开链接：$url") },
                            fadeColor = Awara.colors.background,
                        )
                        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.ActionRowTopSpacing))
                        AwaraVideoActionRow(
                            likeCountText = likeCount.toString(),
                            liked = liked,
                            inPlaylist = inPlaylist,
                            downloadState = downloadState,
                            onLikeClick = {
                                val next = !liked
                                liked = next
                                likeCount += if (next) 1 else -1
                                haptics.performToggle(next)
                            },
                            onPlaylistClick = {
                                inPlaylist = !inPlaylist
                                snackbarState.show(if (inPlaylist) "已加入播单" else "已移出播单")
                            },
                            onDownloadClick = {
                                downloadState =
                                    when (downloadState) {
                                        AwaraVideoDownloadState.NotDownloaded ->
                                            AwaraVideoDownloadState.Downloading
                                        AwaraVideoDownloadState.Downloading ->
                                            AwaraVideoDownloadState.Downloaded
                                        AwaraVideoDownloadState.Downloaded ->
                                            AwaraVideoDownloadState.NotDownloaded
                                    }
                            },
                            onShareClick = { snackbarState.show("已触发系统分享") },
                        )
                        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.ActionRowBottomSpacing))
                        val introAuthorBadges =
                            rememberUserRoleLabelBadges(
                                user = remember { sampleShowcaseUser(role = "officer", premium = true) }
                            )
                        AwaraAuthorCard(
                            name = "KuroStudio_Official",
                            avatarModel = null,
                            badges = introAuthorBadges,
                            followerCount = if (showAuthorStatsPlaceholder) null else 12_840,
                            worksCount = if (showAuthorStatsPlaceholder) null else 86,
                            followState = followState,
                            onFollowClick = {
                                if (followState != AwaraFollowState.Loading) {
                                    pendingFollowTarget =
                                        if (followState == AwaraFollowState.NotFollowing) {
                                            AwaraFollowState.Following
                                        } else {
                                            AwaraFollowState.NotFollowing
                                        }
                                    followState = AwaraFollowState.Loading
                                }
                            },
                            onClick = { snackbarState.show("打开作者主页") },
                        )
                        Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.AuthorToTagFlowSpacing))
                        AwaraTagFlow(
                            tags = tagItems,
                            showOriginal = showOriginalTags,
                            showTranslationToggle = true,
                            onToggleOriginal = { showOriginalTags = !showOriginalTags },
                            onTagClick = { tag -> snackbarState.show("搜索标签：${tag.id}") },
                            onTagLongClick = { tag -> snackbarState.show("查看标签信息：${tag.label} (${tag.id})") },
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
                verticalArrangement = Arrangement.spacedBy(Awara.spacing.content),
            ) {
                AwaraText("折叠文字（短文不显示展开）", style = Awara.typography.headline)
                AwaraFoldableText(
                    text = SAMPLE_SHORT_DESCRIPTION,
                    expanded = false,
                    onExpandedChange = {},
                    onLinkClick = { url -> snackbarState.show("打开链接：$url") },
                    fadeColor = Awara.colors.background,
                )
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
                verticalArrangement = Arrangement.spacedBy(Awara.spacing.content),
            ) {
                AwaraText("操作按钮各状态一览", style = Awara.typography.headline)
                AwaraVideoActionRow(
                    likeCountText = "943",
                    liked = true,
                    inPlaylist = true,
                    downloadState = AwaraVideoDownloadState.Downloading,
                    onLikeClick = {},
                    onPlaylistClick = {},
                    onDownloadClick = {},
                    onShareClick = {},
                )
                AwaraVideoActionRow(
                    likeCountText = "12.4K",
                    liked = false,
                    inPlaylist = false,
                    downloadState = AwaraVideoDownloadState.Downloaded,
                    onLikeClick = {},
                    onPlaylistClick = {},
                    onDownloadClick = {},
                    onShareClick = {},
                )
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
                verticalArrangement = Arrangement.spacedBy(Awara.spacing.content),
            ) {
                AwaraText("作者卡片极端名称与关注按钮三态", style = Awara.typography.headline)
                val extremeAuthorBadges =
                    rememberUserRoleLabelBadges(
                        user = remember { sampleShowcaseUser(role = "admin", premium = true) }
                    )
                AwaraAuthorCard(
                    name = "SuperLongCreatorNickname_WithVeryLongStudioSuffix_2026_Official",
                    avatarModel = null,
                    badges = extremeAuthorBadges,
                    followerCount = 98_500,
                    worksCount = null,
                    followState = AwaraFollowState.Following,
                    onFollowClick = { snackbarState.show("点击超长作者名卡片关注按钮") },
                    onClick = { snackbarState.show("点击超长作者名卡片") },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AwaraFollowButton(
                        state = AwaraFollowState.NotFollowing,
                        onClick = { snackbarState.show("状态：未关注") },
                    )
                    AwaraFollowButton(
                        state = AwaraFollowState.Following,
                        onClick = { snackbarState.show("状态：已关注") },
                    )
                    AwaraFollowButton(
                        state = AwaraFollowState.Loading,
                        onClick = {},
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Awara.spacing.pageEdge),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AwaraText("身份与账号状态徽标", style = Awara.typography.headline)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AwaraUserRoleBadges(user = remember { sampleShowcaseUser(role = "admin") })
                    AwaraUserRoleBadges(user = remember { sampleShowcaseUser(role = "officer") })
                    AwaraUserRoleBadges(user = remember { sampleShowcaseUser(role = "moderator") })
                    AwaraUserRoleBadges(user = remember { sampleShowcaseUser(role = "janitor") })
                    AwaraUserRoleBadges(
                        user = remember { sampleShowcaseUser(role = "limited") },
                        showLimited = true,
                    )
                    AwaraUserRoleBadges(user = remember { sampleShowcaseUser(role = "restricted") })
                    AwaraUserRoleBadges(
                        user = remember { sampleShowcaseUser(role = "user", premium = true) }
                    )
                    AwaraUserRoleBadges(user = remember { sampleShowcaseUser(role = "partner") })
                    AwaraLabelTag(
                        text = stringResource(R.string.comment_tag_author),
                        tone = AwaraLabelTagTone.Accent,
                    )
                    AwaraLabelTag(
                        text = stringResource(R.string.comment_me_badge),
                        tone = AwaraLabelTagTone.Neutral,
                    )
                }
            }
        }

        item {
            EmbeddedShelfInPagerShowcase(
                shelfItems = shelfItems,
                snackbarState = snackbarState,
            )
        }
    }
}

@Composable
private fun EmbeddedShelfInPagerShowcase(
    shelfItems: List<AwaraWorkShelfItem>,
    snackbarState: AwaraSnackbarState,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val colors = Awara.colors

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = Awara.spacing.pageEdge),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AwaraText("横排作品货架（置于左右翻页内）", style = Awara.typography.headline)
            AwaraText(
                text = "横滑货架时先滚作品，滚到头再拖翻到「评论」页",
                style = Awara.typography.footnote,
                color = colors.labelSecondary,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        AwaraTabRow(
            tabs = listOf("简介", "评论 129"),
            pager = pagerState,
        )
        AwaraPager(
            state = pagerState,
            isListMoving = { false },
            modifier = Modifier.fillMaxWidth().height(216.dp),
        ) { page ->
            if (page == 0) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AwaraWorkShelf(
                        title = stringResource(R.string.video_author_more),
                        items = shelfItems,
                        onItemClick = { item -> snackbarState.show("打开作品：${item.title}") },
                        onActionClick = { snackbarState.show("查看全部作者作品") },
                    )
                }
            } else {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .padding(Awara.spacing.pageEdge)
                            .clip(RoundedCornerShape(Awara.shapes.large))
                            .background(colors.card)
                            .border(
                                width = Awara.spacing.hairline,
                                color = colors.separator,
                                shape = RoundedCornerShape(Awara.shapes.large),
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AwaraAvatar(model = null, size = 32.dp)
                        AwaraText(
                            text = "已翻到「评论」页，向右拖可返回「简介」",
                            style = Awara.typography.subhead,
                            color = colors.labelSecondary,
                        )
                    }
                }
            }
        }
    }
}

private fun buildGradientThumbBitmap(palette: Pair<Color, Color>): Bitmap {
    val width = 300
    val height = 168
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader =
                LinearGradient(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    palette.first.toArgb(),
                    palette.second.toArgb(),
                    Shader.TileMode.CLAMP,
                )
        }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    return bitmap
}
