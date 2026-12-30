package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.component.iwara.AwaraUserRoleBadges
import me.rerere.awara.ui.component.iwara.rememberUserRoleLabelBadges
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 覆盖四操作按钮、关注按钮、作者卡片、身份徽标、标签「译/原」、骨架对齐、深浅双主题与 360dp 四语言窄屏。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w360dp-h780dp-xhdpi")
class AwaraVideoIntroControlsTest {

    @Test
    fun actionRowButtonsAreEqualWidthPreserveWidthOnLikeAndExposeAccessibleStates() {
        var liked by mutableStateOf(false)
        var likeCount by mutableIntStateOf(942)
        var inPlaylist by mutableStateOf(false)
        var downloadState by mutableStateOf(AwaraVideoDownloadState.NotDownloaded)
        var shares = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.width(328.dp)) {
                        AwaraVideoActionRow(
                            likeCountText = likeCount.toString(),
                            liked = liked,
                            inPlaylist = inPlaylist,
                            downloadState = downloadState,
                            onLikeClick = {
                                liked = !liked
                                likeCount = if (liked) 10_042 else 942
                            },
                            onPlaylistClick = { inPlaylist = !inPlaylist },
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
                            onShareClick = { shares++ },
                        )
                    }
                }
            }
        ) { screen ->
            val minTouchPx = 48f * screen.density() - 1f
            val likeDescInitial = screen.activity.getString(R.string.video_action_like_a11y, "942")
            val playlistDesc = screen.activity.getString(R.string.video_action_playlist)
            val downloadDesc = screen.activity.getString(R.string.video_action_download)
            val shareDesc = screen.activity.getString(R.string.video_action_share)

            val buttons =
                listOf(likeDescInitial, playlistDesc, downloadDesc, shareDesc).map { desc ->
                    requireNotNull(screen.findContentDescription(desc)) { "缺少按钮：$desc" }
                }
            val initialLikeWidth = buttons[0].boundsInRoot.width
            buttons.forEach { node ->
                assertTrue("按钮宽度应不小于 48dp", node.boundsInRoot.width >= minTouchPx)
                assertTrue("按钮高度应不小于 50dp", node.boundsInRoot.height >= 50f * screen.density() - 1f)
                assertEquals(
                    "四个按钮应等宽",
                    initialLikeWidth,
                    node.boundsInRoot.width,
                    1.5f,
                )
            }
            assertEquals(
                screen.activity.getString(R.string.video_action_not_liked_state),
                buttons[0].config.getOrNull(SemanticsProperties.StateDescription),
            )

            // 点喜欢后数字位数明显增加，按钮宽度保持不变且状态更新
            screen.clickContentDescription(likeDescInitial)
            screen.settle()
            val likeDescUpdated =
                screen.activity.getString(R.string.video_action_like_a11y, "10042")
            val updatedLikeNode = requireNotNull(screen.findContentDescription(likeDescUpdated))
            assertEquals(
                "点赞后数字变化但按钮宽度不能跳变",
                initialLikeWidth,
                updatedLikeNode.boundsInRoot.width,
                0.5f,
            )
            assertEquals(
                screen.activity.getString(R.string.video_action_liked_state),
                updatedLikeNode.config.getOrNull(SemanticsProperties.StateDescription),
            )

            // 播单、下载三态与分享状态
            screen.clickContentDescription(playlistDesc)
            screen.settle()
            assertEquals(
                screen.activity.getString(R.string.video_action_playlist_added_state),
                screen.findContentDescription(playlistDesc)
                    ?.config
                    ?.getOrNull(SemanticsProperties.StateDescription),
            )

            screen.clickContentDescription(downloadDesc)
            screen.settle()
            assertEquals(
                screen.activity.getString(R.string.video_action_downloading),
                screen.findContentDescription(downloadDesc)
                    ?.config
                    ?.getOrNull(SemanticsProperties.StateDescription),
            )

            screen.clickContentDescription(downloadDesc)
            screen.settle()
            assertEquals(
                screen.activity.getString(R.string.video_action_downloaded),
                screen.findContentDescription(downloadDesc)
                    ?.config
                    ?.getOrNull(SemanticsProperties.StateDescription),
            )

            screen.clickContentDescription(shareDesc)
            assertEquals(1, shares)
        }
    }

    @Test
    fun followButtonKeepsConstantWidthAcrossAllThreeStatesAndDisablesClickWhenLoading() {
        assertFollowButtonStableWidthInCurrentLocale()
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h780dp-xhdpi")
    fun followButtonKeepsConstantWidthInEnglish() {
        assertFollowButtonStableWidthInCurrentLocale()
    }

    @Test
    @Config(sdk = [33], qualifiers = "ja-w360dp-h780dp-xhdpi")
    fun followButtonKeepsConstantWidthInJapanese() {
        assertFollowButtonStableWidthInCurrentLocale()
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rTW-w360dp-h780dp-xhdpi")
    fun followButtonKeepsConstantWidthInTraditionalChinese() {
        assertFollowButtonStableWidthInCurrentLocale()
    }

    private fun assertFollowButtonStableWidthInCurrentLocale() {
        var state by mutableStateOf(AwaraFollowState.NotFollowing)
        var clicks = 0
        var measuredWidth = 0
        var measuredHeight = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    AwaraFollowButton(
                        state = state,
                        onClick = { clicks++ },
                        modifier =
                            Modifier.onSizeChanged {
                                measuredWidth = it.width
                                measuredHeight = it.height
                            },
                    )
                }
            }
        ) { screen ->
            val minTouchPx = (48f * screen.density()).roundToInt()
            val widthNotFollowing = measuredWidth
            assertTrue("关注按钮高度应 >= 48dp", measuredHeight >= minTouchPx - 1)
            assertTrue("关注按钮宽度应 >= 76dp", widthNotFollowing >= (76f * screen.density()).roundToInt() - 1)

            val followDesc = screen.activity.getString(R.string.follow_action)
            val followingState = screen.activity.getString(R.string.follow_state_following)

            val followNode = requireNotNull(screen.findContentDescription(followDesc))
            assertEquals(
                screen.activity.getString(R.string.follow_state_not_following),
                followNode.config.getOrNull(SemanticsProperties.StateDescription),
            )
            assertNull(
                "关注按钮外层已通过 contentDescription 播报，内层文字不应重复暴露语义",
                followNode.config.getOrNull(SemanticsProperties.Text),
            )
            screen.clickContentDescription(followDesc)
            assertEquals(1, clicks)

            state = AwaraFollowState.Following
            screen.settle()
            assertEquals("切到已关注宽度不能跳变", widthNotFollowing, measuredWidth)
            val followingNode = requireNotNull(screen.findContentDescription(followDesc))
            assertEquals(
                "已关注态 contentDescription 应固定为关注，避免与 stateDescription 重复念两遍",
                followingState,
                followingNode.config.getOrNull(SemanticsProperties.StateDescription),
            )

            state = AwaraFollowState.Loading
            screen.settle()
            assertEquals("切到请求中宽度不能跳变", widthNotFollowing, measuredWidth)
            val loadingNode = requireNotNull(screen.findContentDescription(followDesc))
            assertEquals(
                screen.activity.getString(R.string.follow_state_loading),
                loadingNode.config.getOrNull(SemanticsProperties.StateDescription),
            )
            assertTrue("请求中按钮应不可点击", SemanticsProperties.Disabled in loadingNode.config)
        }
    }

    @Test
    fun authorCardEllipsizesLongNameKeepsBadgesIntactAndNeverJumpsWhenStatsArrive() {
        var followers by mutableStateOf<Int?>(null)
        var works by mutableStateOf<Int?>(null)
        var cardHeight = 0
        var cardClicks = 0
        var followClicks = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.width(328.dp)) {
                            AwaraAuthorCard(
                                name = "ExtremelyLongCreatorStudioNicknameThatMustEllipsizeBeforeBadges",
                                avatarModel = null,
                                badges = rememberUserRoleLabelBadges(user = remember { sampleUser(role = "officer", premium = true) }),
                                followerCount = followers,
                                worksCount = works,
                                followState = AwaraFollowState.NotFollowing,
                                onFollowClick = { followClicks++ },
                                onClick = { cardClicks++ },
                                modifier = Modifier.onSizeChanged { cardHeight = it.height },
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val placeholderHeight = cardHeight
            val officerLabel = screen.activity.getString(R.string.user_role_officer)
            val premiumLabel = screen.activity.getString(R.string.premium)
            assertEquals("高级版主", officerLabel)

            // 身份徽标完整渲染不被省略或裁切
            val officerLayout = screen.textLayout(officerLabel)
            val premiumLayout = screen.textLayout(premiumLabel)
            assertBadgeIntact("高级版主", officerLayout)
            assertBadgeIntact("会员", premiumLayout)

            // 名字应单行截断且不挤掉徽标
            val nameLayout =
                screen.textLayout("ExtremelyLongCreatorStudioNicknameThatMustEllipsizeBeforeBadges")
            assertEquals(1, nameLayout.lineCount)
            assertTrue("超长作者名应被省略", nameLayout.isLineEllipsized(0))

            // 单侧数字到达后再双侧到达，卡片高度始终不跳
            works = 86
            screen.settle()
            assertEquals("仅作品数到达时高度不跳", placeholderHeight, cardHeight)
            assertNotNull(screen.findUnmergedText("— 粉丝\u200386 个作品"))

            followers = 12_840
            screen.settle()
            assertEquals("全部数字到达时高度不跳", placeholderHeight, cardHeight)
            assertNotNull(screen.findUnmergedText("12.8K 粉丝\u200386 个作品"))

            // 点关注按钮只触发 onFollowClick，不误触卡片跳作者主页
            screen.clickContentDescription(screen.activity.getString(R.string.follow_action))
            assertEquals(1, followClicks)
            assertEquals(0, cardClicks)
        }
    }

    @Test
    fun titleStyleMatchesM3BoldTightTrackingAndKeepsAppleDefaultTitle3() {
        var m3Title: TextStyle? = null
        var appleTitle: TextStyle? = null
        var appleBaseTitle3: TextStyle? = null

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) { m3Title = AwaraVideoIntroDefaults.TitleStyle }
                Styled(AwaraStyle.Apple) {
                    appleTitle = AwaraVideoIntroDefaults.TitleStyle
                    appleBaseTitle3 = Awara.typography.title3
                }
            }
        ) {
            assertEquals(FontWeight.Bold, m3Title?.fontWeight)
            assertEquals((-0.015).em, m3Title?.letterSpacing)
            assertEquals(appleBaseTitle3, appleTitle)
        }
    }

    @Test
    fun localizedRoleStringsReflectSeniorModeratorAndBannedInAllLocales() {
        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    AwaraUserRoleBadges(user = remember { sampleUser(role = "officer") })
                    AwaraUserRoleBadges(user = remember { sampleUser(role = "restricted") })
                }
            }
        ) { screen ->
            assertEquals("高级版主", screen.activity.getString(R.string.user_role_officer))
            assertEquals("封禁", screen.activity.getString(R.string.user_role_restricted))
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h780dp-xhdpi")
    fun localizedRoleStringsReflectSeniorModeratorAndBannedInEnglish() {
        runCompose(content = { Styled(AwaraStyle.Material3) {} }) { screen ->
            assertEquals("Senior Moderator", screen.activity.getString(R.string.user_role_officer))
            assertEquals("Banned", screen.activity.getString(R.string.user_role_restricted))
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rTW-w360dp-h780dp-xhdpi")
    fun localizedRoleStringsReflectSeniorModeratorAndBannedInTraditionalChinese() {
        runCompose(content = { Styled(AwaraStyle.Material3) {} }) { screen ->
            assertEquals("高級版主", screen.activity.getString(R.string.user_role_officer))
            assertEquals("封禁", screen.activity.getString(R.string.user_role_restricted))
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "ja-w360dp-h780dp-xhdpi")
    fun localizedRoleStringsReflectSeniorModeratorAndBannedInJapanese() {
        runCompose(content = { Styled(AwaraStyle.Material3) {} }) { screen ->
            assertEquals("上級モデレーター", screen.activity.getString(R.string.user_role_officer))
            assertEquals("凍結", screen.activity.getString(R.string.user_role_restricted))
        }
    }

    @Test
    fun tagFlowSupportsTapLongPressTranslationToggleAnd48dpTouchTargets() {
        var showOriginal by mutableStateOf(false)
        val clickedTags = mutableListOf<String>()
        val longClickedTags = mutableListOf<String>()

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.width(328.dp)) {
                        AwaraTagFlow(
                            tags =
                                listOf(
                                    AwaraTagItem(
                                        id = "genshin_impact",
                                        label = if (showOriginal) "genshin_impact" else "原神",
                                    ),
                                    AwaraTagItem(
                                        id = "dance",
                                        label = if (showOriginal) "dance" else "舞蹈",
                                    ),
                                ),
                            showOriginal = showOriginal,
                            showTranslationToggle = true,
                            onToggleOriginal = { showOriginal = !showOriginal },
                            onTagClick = { clickedTags += it.id },
                            onTagLongClick = { longClickedTags += it.id },
                        )
                    }
                }
            }
        ) { screen ->
            val minTouchPx = 48f * screen.density() - 1f
            val genshinNode = requireNotNull(screen.findText("原神"))
            assertTrue("标签触控宽度 >= 48dp", genshinNode.boundsInRoot.width >= minTouchPx)
            assertTrue("标签触控高度 >= 48dp", genshinNode.boundsInRoot.height >= minTouchPx)

            screen.clickText("原神")
            assertEquals(listOf("genshin_impact"), clickedTags)

            // 长按语义动作可用且触发长按回调
            val longClickAction = requireNotNull(genshinNode.config.getOrNull(SemanticsActions.OnLongClick))
            longClickAction.action?.invoke()
            assertEquals(listOf("genshin_impact"), longClickedTags)

            // 译 / 原切换按钮具备 48dp 热区并正确播报当前模式
            val modeDesc = screen.activity.getString(R.string.video_tag_mode_a11y)
            val toggleNode = requireNotNull(screen.findContentDescription(modeDesc))
            assertTrue("译/原按钮高度 >= 48dp", toggleNode.boundsInRoot.height >= minTouchPx)
            assertEquals(
                screen.activity.getString(R.string.video_tag_mode_translated_state),
                toggleNode.config.getOrNull(SemanticsProperties.StateDescription),
            )
            assertNull(
                "译/原切换按钮外层已播报模式名称，内层短字不应再被拆读",
                toggleNode.config.getOrNull(SemanticsProperties.Text),
            )

            screen.clickContentDescription(modeDesc)
            screen.settle()
            assertNotNull(screen.findText("genshin_impact"))
            assertNull(screen.findText("原神"))
            assertEquals(
                screen.activity.getString(R.string.video_tag_mode_original_state),
                screen.findContentDescription(modeDesc)
                    ?.config
                    ?.getOrNull(SemanticsProperties.StateDescription),
            )
        }
    }

    @Test
    fun videoIntroSkeletonMatchesRealIntroSectionPositionsAndTotalHeight() {
        var realTotalHeight = 0
        var skeletonTotalHeight = 0
        var realActionTop = 0f
        var realAuthorTop = 0f
        var realAuthorHeight = 0
        var titleFontWeight: FontWeight? = null
        var titleLetterSpacing = 0.em

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    val style = AwaraVideoIntroDefaults.TitleStyle
                    titleFontWeight = style.fontWeight
                    titleLetterSpacing = style.letterSpacing
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.width(360.dp)) {
                        Column(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .onSizeChanged { realTotalHeight = it.height }
                                    .padding(
                                        start = AwaraVideoIntroDefaults.HorizontalPadding,
                                        end = AwaraVideoIntroDefaults.HorizontalPadding,
                                        top = AwaraVideoIntroDefaults.TopPadding,
                                        bottom = AwaraVideoIntroDefaults.TagFlowBottomSpacing,
                                    )
                        ) {
                            AwaraText(
                                text = "雪夜钟楼 · 60fps 灯光与镜头重制完整版（第二行对齐验证文案）",
                                style = AwaraVideoIntroDefaults.TitleStyle,
                                maxLines = 2,
                            )
                            Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.StatTopSpacing))
                            AwaraText(
                                text = "1.8 万次播放\u20032 小时前\u2003942 人喜欢",
                                style = AwaraVideoIntroDefaults.StatStyle,
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.DescriptionTopSpacing))
                            AwaraFoldableText(
                                text =
                                    "这是一段超过两行的默认折叠简介文本，用来校验折叠态两行高度与简介骨架屏的两行高度是否严丝合缝对齐，超出两行部分会被收起。",
                                expanded = false,
                                onExpandedChange = {},
                                onLinkClick = {},
                            )
                            Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.ActionRowTopSpacing))
                            AwaraVideoActionRow(
                                likeCountText = "942",
                                liked = false,
                                inPlaylist = false,
                                downloadState = AwaraVideoDownloadState.NotDownloaded,
                                onLikeClick = {},
                                onPlaylistClick = {},
                                onDownloadClick = {},
                                onShareClick = {},
                                modifier =
                                    Modifier.onGloballyPositioned { realActionTop = it.positionInRoot().y },
                            )
                            Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.ActionRowBottomSpacing))
                            AwaraAuthorCard(
                                name = "KuroStudio",
                                avatarModel = null,
                                followerCount = 12_840,
                                worksCount = 86,
                                followState = AwaraFollowState.NotFollowing,
                                onFollowClick = {},
                                onClick = {},
                                modifier =
                                    Modifier.onGloballyPositioned {
                                        realAuthorTop = it.positionInRoot().y
                                        realAuthorHeight = it.size.height
                                    },
                            )
                            Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.AuthorToTagFlowSpacing))
                            AwaraTagFlow(
                                tags =
                                    listOf(
                                        AwaraTagItem("mmd", "原神 MMD"),
                                        AwaraTagItem("dance", "舞蹈"),
                                        AwaraTagItem("60fps", "60fps"),
                                    ),
                                showOriginal = false,
                                showTranslationToggle = true,
                                onToggleOriginal = {},
                                onTagClick = {},
                            )
                        }

                        AwaraVideoIntroSkeleton(
                            modifier =
                                Modifier.fillMaxWidth().onSizeChanged {
                                    skeletonTotalHeight = it.height
                                },
                        )
                        }
                    }
                }
            }
        ) { screen ->
            assertEquals("视频标题字重应为 Bold (700)", FontWeight.Bold, titleFontWeight)
            assertEquals("视频标题字距应为 -0.015em", (-0.015).em, titleLetterSpacing)
            assertTrue(realActionTop > 0f)
            assertTrue(realAuthorTop > realActionTop)
            assertTrue(realAuthorHeight >= (64f * screen.density()).roundToInt() - 1)
            val heightDiffPx = abs(realTotalHeight - skeletonTotalHeight)
            assertTrue(
                "骨架屏总高($skeletonTotalHeight)应与真实内容总高($realTotalHeight)一致，当前相差 ${heightDiffPx}px",
                heightDiffPx <= 2,
            )
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-w360dp-h780dp-xhdpi")
    fun compact360dpLayoutInSimplifiedChineseLightThemeStaysWithinBoundsWithoutClipping() {
        assertCompact360dpLocaleLayout(
            darkTheme = false,
            videoTitle = "超长简体中文视频标题用来验证三百六十宽度双行截断与整体不错位渲染检查完整版",
            authorName = "超长简体中文创作者工作室昵称用来验证作者卡徽标完整显示",
            localeLabel = "简中",
            liked = false,
            downloadState = AwaraVideoDownloadState.Downloading,
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "ja-w360dp-h780dp-xhdpi")
    fun compact360dpLayoutInJapaneseDarkThemeStaysWithinBoundsWithoutClipping() {
        assertCompact360dpLocaleLayout(
            darkTheme = true,
            videoTitle = "とても長い日本語の動画タイトルで三百六十幅の二行表示とレイアウト崩れを検証する完全版",
            authorName = "とても長いクリエイター名のレイアウト崩れ確認テストスタジオ",
            localeLabel = "日文",
            liked = true,
            downloadState = AwaraVideoDownloadState.Downloading,
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h780dp-xhdpi")
    fun compact360dpLayoutInEnglishLightThemeStaysWithinBoundsWithoutClipping() {
        assertCompact360dpLocaleLayout(
            darkTheme = false,
            videoTitle = "Ultra Long English Video Title To Verify 360dp Two Line Wrapping And Zero Misalignment",
            authorName = "UltraLongEnglishCreatorNameToVerifyAuthorCardWrapAndEllipsis",
            localeLabel = "英文",
            liked = false,
            downloadState = AwaraVideoDownloadState.Downloaded,
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rTW-w360dp-h780dp-xhdpi")
    fun compact360dpLayoutInTraditionalChineseDarkThemeStaysWithinBoundsWithoutClipping() {
        assertCompact360dpLocaleLayout(
            darkTheme = true,
            videoTitle = "超長繁體中文影片標題用來驗證三百六十寬度兩行換行與整體不錯位排版檢查完整版",
            authorName = "超長繁體中文創作者名稱用來驗證窄屏作者卡片徽標完整不裁切",
            localeLabel = "繁中",
            liked = true,
            downloadState = AwaraVideoDownloadState.Downloaded,
        )
    }

    private fun assertCompact360dpLocaleLayout(
        darkTheme: Boolean,
        videoTitle: String,
        authorName: String,
        localeLabel: String,
        liked: Boolean,
        downloadState: AwaraVideoDownloadState,
    ) {
        val shelfItems =
            listOf(
                AwaraWorkShelfItem(id = "a", title = videoTitle, coverModel = null, duration = "04:18"),
                AwaraWorkShelfItem(id = "b", title = "Second Work", coverModel = null, duration = "02:30"),
            )
        runCompose(
            content = {
                Styled(AwaraStyle.Material3, darkTheme = darkTheme) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.width(360.dp)) {
                            Column(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .padding(horizontal = AwaraVideoIntroDefaults.HorizontalPadding)
                            ) {
                                AwaraText(
                                    text = videoTitle,
                                    style = AwaraVideoIntroDefaults.TitleStyle,
                                    maxLines = 2,
                                    modifier = Modifier.testTag("video_title"),
                                )
                                Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.DescriptionTopSpacing))
                                AwaraFoldableText(
                                    text = "$videoTitle\nhttps://www.iwara.tv/video/k3J9xQ\n第三行溢出触发折叠按钮验证。",
                                    expanded = false,
                                    onExpandedChange = {},
                                    onLinkClick = {},
                                    modifier = Modifier.testTag("foldable_desc"),
                                )
                                Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.ActionRowTopSpacing))
                                AwaraVideoActionRow(
                                    likeCountText = "12.4K",
                                    liked = liked,
                                    inPlaylist = true,
                                    downloadState = downloadState,
                                    onLikeClick = {},
                                    onPlaylistClick = {},
                                    onDownloadClick = {},
                                    onShareClick = {},
                                    modifier = Modifier.testTag("action_row"),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                AwaraAuthorCard(
                                    name = authorName,
                                    avatarModel = null,
                                    badges = rememberUserRoleLabelBadges(user = remember { sampleUser(role = "officer", premium = true) }),
                                    followerCount = 54_321,
                                    worksCount = 128,
                                    followState = AwaraFollowState.Following,
                                    onFollowClick = {},
                                    onClick = {},
                                    modifier = Modifier.testTag("author_card"),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                AwaraTagFlow(
                                    tags = listOf(AwaraTagItem("mmd", "MMD"), AwaraTagItem("60fps", "60fps")),
                                    showOriginal = false,
                                    showTranslationToggle = true,
                                    onToggleOriginal = {},
                                    onTagClick = {},
                                    modifier = Modifier.testTag("tag_flow"),
                                )
                            }
                            AwaraWorkShelf(
                                title = authorName,
                                items = shelfItems,
                                onItemClick = {},
                                onActionClick = {},
                                modifier = Modifier.testTag("work_shelf"),
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val maxRightPx = 360f * screen.density() + 1f
            listOf("video_title", "foldable_desc", "action_row", "author_card", "tag_flow", "work_shelf")
                .forEach { tag ->
                    val node = requireNotNull(screen.findTestTag(tag)) { "360dp $localeLabel 缺少节点 $tag" }
                    assertTrue(
                        "360dp $localeLabel $tag 不能溢出 360dp（right=${node.boundsInRoot.right}, max=$maxRightPx）",
                        node.boundsInRoot.right <= maxRightPx,
                    )
                }

            val titleLayout = screen.textLayout(videoTitle)
            assertTrue("360dp $localeLabel 超长标题最多两行", titleLayout.lineCount <= 2)

            val officerBadge = screen.activity.getString(R.string.user_role_officer)
            val premiumBadge = screen.activity.getString(R.string.premium)
            assertBadgeIntact("360dp $localeLabel 高级版主", screen.textLayout(officerBadge))
            assertBadgeIntact("360dp $localeLabel 会员", screen.textLayout(premiumBadge))
            assertTrue(
                "360dp $localeLabel 徽标不能超出容器",
                requireNotNull(screen.findUnmergedText(officerBadge)).boundsInRoot.right <= maxRightPx,
            )

            // 作者统计行应完整保留粉丝数与作品数不被截断
            val expectedStats =
                joinFacts(
                    screen.activity.getString(R.string.video_author_followers, "54.3K"),
                    screen.activity.getString(R.string.video_author_works, "128"),
                )
            val statsLayout = screen.textLayout(expectedStats)
            assertFalse(
                "360dp $localeLabel 作者统计行不应截断作品数（text=$expectedStats, width=${statsLayout.size.width}）",
                statsLayout.isLineEllipsized(0),
            )
        }
    }

    @Test
    fun likeButtonBouncesHeartIconRecoversFromRapidUnlikeAndSkipsBounceUnderReducedMotion() {
        val normalMeasurement = measureLikeBounce(reducedMotion = false)
        assertTrue(
            "正常动态下点赞首帧心形应从缩放态起弹（firstFrame=${normalMeasurement.firstFrameLikedWidth}px, settled=${normalMeasurement.settledLikedWidth}px）",
            normalMeasurement.firstFrameLikedWidth <= normalMeasurement.settledLikedWidth - 4,
        )
        assertTrue(
            "点赞弹跳途中立刻取消点赞后应回到完整未点赞图标尺寸，不能卡在缩小态（initial=${normalMeasurement.initialUnlikedWidth}px, afterRapidUnlike=${normalMeasurement.afterRapidUnlikeWidth}px）",
            abs(normalMeasurement.initialUnlikedWidth - normalMeasurement.afterRapidUnlikeWidth) <= 1,
        )

        val reducedMeasurement = measureLikeBounce(reducedMotion = true)
        assertTrue(
            "减少动态效果下点赞心形不应缩小弹跳（firstFrame=${reducedMeasurement.firstFrameLikedWidth}px, settled=${reducedMeasurement.settledLikedWidth}px）",
            abs(reducedMeasurement.firstFrameLikedWidth - reducedMeasurement.settledLikedWidth) <= 1,
        )
    }

    private data class LikeBounceMeasurement(
        val initialUnlikedWidth: Int,
        val firstFrameLikedWidth: Int,
        val settledLikedWidth: Int,
        val afterRapidUnlikeWidth: Int,
    )

    private fun measureLikeBounce(reducedMotion: Boolean): LikeBounceMeasurement {
        var liked by mutableStateOf(false)
        lateinit var result: LikeBounceMeasurement
        runCompose(
            content = {
                Styled(AwaraStyle.Material3, reducedMotion = reducedMotion) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.width(328.dp)) {
                            AwaraVideoActionRow(
                                likeCountText = "942",
                                liked = liked,
                                inPlaylist = false,
                                downloadState = AwaraVideoDownloadState.NotDownloaded,
                                onLikeClick = { liked = !liked },
                                onPlaylistClick = {},
                                onDownloadClick = {},
                                onShareClick = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val likeDesc = screen.activity.getString(R.string.video_action_like_a11y, "942")
            val bounds = requireNotNull(screen.findContentDescription(likeDesc)).boundsInRoot
            val initialUnlikedWidth = measureLikeIconSpanPx(screen.renderToBitmap(), bounds)

            // 首次点喜欢：立即抓 1 帧观测起弹缩放，再落定测完整宽度
            screen.clickContentDescription(likeDesc)
            screen.frames(1)
            val firstFrameLikedWidth = measureLikeIconSpanPx(screen.renderToBitmap(), bounds)
            screen.settle()
            val settledLikedWidth = measureLikeIconSpanPx(screen.renderToBitmap(), bounds)

            // 回到未喜欢后再次点喜欢并在第 1 帧中途立刻取消点赞，验证能完整回到 1f
            screen.clickContentDescription(likeDesc)
            screen.settle()
            screen.clickContentDescription(likeDesc)
            screen.frames(1)
            screen.clickContentDescription(likeDesc)
            screen.settle()
            val afterRapidUnlikeWidth = measureLikeIconSpanPx(screen.renderToBitmap(), bounds)

            result =
                LikeBounceMeasurement(
                    initialUnlikedWidth = initialUnlikedWidth,
                    firstFrameLikedWidth = firstFrameLikedWidth,
                    settledLikedWidth = settledLikedWidth,
                    afterRapidUnlikeWidth = afterRapidUnlikeWidth,
                )
        }
        return result
    }

    private fun measureLikeIconSpanPx(
        bitmap: android.graphics.Bitmap,
        buttonBounds: androidx.compose.ui.geometry.Rect,
    ): Int {
        // 按钮圆角 16dp（32px），纵中左侧必位于平坦按钮底色内；仅扫描按钮上半区居中图标带
        val left = buttonBounds.left.roundToInt().coerceIn(0, bitmap.width - 1)
        val right = buttonBounds.right.roundToInt().coerceIn(left + 1, bitmap.width)
        val top = buttonBounds.top.roundToInt().coerceIn(0, bitmap.height - 1)
        val bottom = buttonBounds.bottom.roundToInt().coerceIn(top + 1, bitmap.height)
        val centerX = (left + right) / 2
        val halfIconScan = ((right - left) * 0.28f).roundToInt().coerceAtLeast(16)
        val scanLeft = (centerX - halfIconScan).coerceAtLeast(left + 6)
        val scanRight = (centerX + halfIconScan).coerceAtMost(right - 6)
        val iconTop = top + ((bottom - top) * 0.08f).roundToInt()
        val iconBottom = top + ((bottom - top) * 0.54f).roundToInt()
        val bgPixel =
            bitmap.getPixel((left + 10).coerceAtMost(right - 1), (top + bottom) / 2)
        var minX = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        for (y in iconTop until iconBottom) {
            for (x in scanLeft until scanRight) {
                if (colorDistance(bitmap.getPixel(x, y), bgPixel) > 35) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                }
            }
        }
        return if (maxX >= minX) maxX - minX + 1 else 0
    }

    private fun colorDistance(first: Int, second: Int): Int {
        val dr = abs(((first shr 16) and 0xFF) - ((second shr 16) and 0xFF))
        val dg = abs(((first shr 8) and 0xFF) - ((second shr 8) and 0xFF))
        val db = abs((first and 0xFF) - (second and 0xFF))
        return dr + dg + db
    }

    private fun assertBadgeIntact(
        label: String,
        layout: androidx.compose.ui.text.TextLayoutResult,
    ) {
        assertEquals("$label 应保持单行", 1, layout.lineCount)
        assertFalse("$label 不应被省略", layout.isLineEllipsized(0))
        assertTrue(
            "$label 不应被横向裁切（lineR=${layout.getLineRight(0)}, sizeW=${layout.size.width}）",
            layout.getLineRight(0) <= layout.size.width + 1f,
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h780dp-xhdpi")
    fun actionRowExpandsHeightAtLargeFontScaleWithoutClippingLabels() {
        runCompose(
            content = {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1.5f)
                ) {
                    Styled(AwaraStyle.Material3) {
                        Box(modifier = Modifier.width(328.dp)) {
                            AwaraVideoActionRow(
                                likeCountText = "942",
                                liked = false,
                                inPlaylist = false,
                                downloadState = AwaraVideoDownloadState.Downloading,
                                onLikeClick = {},
                                onPlaylistClick = {},
                                onDownloadClick = {},
                                onShareClick = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val d = screen.density()
            val likeButton =
                requireNotNull(
                    screen.findContentDescription(
                        screen.activity.getString(R.string.video_action_like_a11y, "942")
                    )
                )
            val downloadButton =
                requireNotNull(
                    screen.findContentDescription(
                        screen.activity.getString(R.string.video_action_download)
                    )
                )
            val shareLabel = screen.activity.getString(R.string.video_action_share)
            val shareButton = requireNotNull(screen.findContentDescription(shareLabel))
            val bounds = shareButton.boundsInRoot
            assertTrue(
                "1.5x 系统字号下操作按钮高度应随文字自然撑高（height=${bounds.height / d}dp）",
                bounds.height > 50f * d,
            )
            assertEquals(
                "1.5x 字号下即使长短文案自动缩字不同，四个按钮仍应保持等高",
                likeButton.boundsInRoot.height,
                downloadButton.boundsInRoot.height,
                1f,
            )
            assertEquals(
                "1.5x 字号下四个按钮仍应保持等高",
                likeButton.boundsInRoot.height,
                bounds.height,
                1f,
            )
            // 位图扫描避开左右 16dp 圆角区域，确认下半区绘制了完整文字且按钮底边距不被切字
            val bitmap = screen.renderToBitmap()
            val left = bounds.left.roundToInt().coerceIn(0, bitmap.width - 1)
            val right = bounds.right.roundToInt().coerceIn(left + 1, bitmap.width)
            val top = bounds.top.roundToInt().coerceIn(0, bitmap.height - 1)
            val bottom = bounds.bottom.roundToInt().coerceIn(top + 1, bitmap.height)
            val cornerInset = (18f * d).roundToInt()
            val bgPixel = bitmap.getPixel((left + 10).coerceAtMost(right - 1), (top + bottom) / 2)
            val textScanLeft = (left + cornerInset).coerceAtMost(right - 1)
            val textScanRight = (right - cornerInset).coerceAtLeast(textScanLeft + 1)
            var lowestInkY = -1
            for (y in (top + (bottom - top) / 2) until bottom) {
                for (x in textScanLeft until textScanRight) {
                    if (colorDistance(bitmap.getPixel(x, y), bgPixel) > 35) {
                        lowestInkY = y
                    }
                }
            }
            assertTrue("1.5x 字号下按钮下半区应实际绘制出文字像素", lowestInkY > top + (bottom - top) / 2)
            assertTrue(
                "1.5x 字号下文字最低像素($lowestInkY)距离按钮底边($bottom)应保留完整底边距不被切字",
                bottom - lowestInkY >= (4f * d).roundToInt(),
            )
        }
    }

    private fun sampleUser(role: String, premium: Boolean = false): User =
        User(
            id = "test-$role-$premium",
            username = "test_$role",
            name = "Tester",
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

    @Composable
    private fun Styled(
        style: AwaraStyle,
        darkTheme: Boolean = false,
        reducedMotion: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        MaterialTheme {
            AwaraStyleProvider(style = style, darkTheme = darkTheme, reducedMotion = reducedMotion) {
                content()
            }
        }
    }
}
