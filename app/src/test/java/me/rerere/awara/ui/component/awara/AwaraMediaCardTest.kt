package me.rerere.awara.ui.component.awara

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.EventListener
import coil.ImageLoader
import coil.decode.DataSource
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import java.io.File
import kotlinx.coroutines.Dispatchers
import me.rerere.awara.R
import me.rerere.awara.ui.LocalMessageProvider
import me.rerere.awara.ui.component.common.LocalWorkMode
import me.rerere.awara.ui.component.common.MessageHolder
import me.rerere.awara.ui.component.common.WORK_MODE_COVER_CONTENT_TEST_TAG
import me.rerere.awara.ui.component.common.WORK_MODE_LEGACY_SCRIM_TEST_TAG
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.page.lab.ComponentGalleryPage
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 作品卡片、封面角标、骨架屏、空状态、加载失败与一屏密度的行为验证。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraMediaCardTest {

    @Test
    fun videoCardShowsAllMetadataAndDedicatedAuthorLine() = inBothStyles { style ->
        var clicks = 0
        runCompose(
            content = {
                Styled(style) {
                    Box(Modifier.width(183.dp)) {
                        AwaraVideoCard(
                            title = "【MMD 4K】夜景舞台重制版 · 完整光影测试",
                            coverModel = null,
                            likesText = "1.2K",
                            relativeTime = "2 小时前",
                            duration = "04:18",
                            authorName = "白露工坊",
                            authorAvatarModel = null,
                            isPrivate = true,
                            onClick = { clicks++ },
                        )
                    }
                }
            }
        ) { screen ->
            val likesDesc = screen.activity.getString(R.string.media_likes_accessibility, "1.2K")

            // 没有主页可去时，整张卡片只产生一个读屏焦点
            val focusNodes = screen.accessibilityFocusNodes()
            assertEquals("$style 作品卡片应只有一个读屏焦点", 1, focusNodes.size)
            val cardNode = focusNodes.single()
            val cardTexts =
                cardNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            val cardDescriptions =
                cardNode.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            assertTrue("$style 卡片应展示私享角标", "私享" in cardTexts)
            assertTrue("$style 卡片应展示视频时长", "04:18" in cardTexts)
            assertTrue("$style 卡片应展示作者名", "白露工坊" in cardTexts)
            assertTrue("$style 卡片应展示发布时间", "2 小时前" in cardTexts)
            assertFalse("$style 卡片不应重复朗读点赞视觉文案", "1.2K" in cardTexts)
            assertTrue("$style 卡片焦点应包含点赞读屏语义", likesDesc in cardDescriptions)

            // 从上到下：封面信息条、标题、作者名、发布时间
            val titleNode = requireNotNull(screen.findUnmergedText("【MMD 4K】夜景舞台重制版 · 完整光影测试"))
            val authorNode = requireNotNull(screen.findUnmergedText("白露工坊"))
            val stripNode = requireNotNull(screen.findUnmergedContentDescription(likesDesc))
            assertTrue(
                "$style 作者行应在标题下方",
                authorNode.boundsInRoot.top >= titleNode.boundsInRoot.bottom - 1f,
            )
            val timeNode = requireNotNull(screen.findUnmergedText("2 小时前"))
            assertTrue(
                "$style 发布时间应在作者名下面",
                timeNode.boundsInRoot.top >= authorNode.boundsInRoot.bottom - 1f,
            )
            assertTrue(
                "$style 点赞数应在封面信息条上，不与作者名同行",
                stripNode.boundsInRoot.bottom <= titleNode.boundsInRoot.top + 1f,
            )

            screen.clickText("白露工坊")
            assertEquals("$style 点击卡片应触发回调", 1, clicks)
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w400dp-h860dp-xhdpi")
    fun likesAndTimeAccessibilityUsesLocalizedSeparatorInEnglishAndSingleFocusOnRowAndImage() {
        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Column(modifier = Modifier.width(360.dp)) {
                        AwaraVideoRow(
                            title = "English row metadata test",
                            coverModel = null,
                            likesText = "1.2K",
                            relativeTime = "2h ago",
                            duration = "04:18",
                            authorName = "Studio A",
                            authorAvatarModel = null,
                            onClick = {},
                        )
                        Box(modifier = Modifier.width(183.dp)) {
                            AwaraImageCard(
                                title = "English image card test",
                                coverModel = null,
                                likesText = "86",
                                relativeTime = "5m ago",
                                authorName = "Studio B",
                                authorAvatarModel = null,
                                imageCount = 4,
                                onClick = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val focusNodes = screen.accessibilityFocusNodes()
            assertEquals("单列行与图片卡片应各自只有一个读屏焦点", 2, focusNodes.size)
            assertNotNull("英文单列行应使用英文逗号拼接读屏描述", screen.findContentDescription("1.2K likes, 2h ago"))
            assertNotNull("图片卡的发布时间单独念", screen.findContentDescription("86 likes"))
            assertNull("合并语义树不应重复暴露视觉分隔文本", screen.findText("1.2K\u20032h ago"))
            val allDescriptions =
                focusNodes.flatMap {
                    it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                }
            assertTrue("英文读屏描述不应混入中文全角逗号", allDescriptions.none { "，" in it })
        }
    }

    /** 双列视频、双列图片、单列各一张，点了记下点到什么 */
    @Composable
    private fun EachKindOfCard(isLiked: Boolean, onTap: (String) -> Unit) {
        Column(Modifier.width(360.dp)) {
            Box(Modifier.width(183.dp)) {
                AwaraVideoCard(
                    title = "双列视频",
                    coverModel = null,
                    likesText = "12",
                    relativeTime = "刚刚",
                    duration = "01:00",
                    authorName = "视频作者",
                    authorAvatarModel = null,
                    onClick = { onTap("双列视频") },
                    onAuthorClick = { onTap("视频作者") },
                    isLiked = isLiked,
                )
            }
            Box(Modifier.width(183.dp)) {
                AwaraImageCard(
                    title = "双列图片",
                    coverModel = null,
                    likesText = "34",
                    relativeTime = "昨天",
                    authorName = "图片作者",
                    authorAvatarModel = null,
                    onClick = { onTap("双列图片") },
                    onAuthorClick = { onTap("图片作者") },
                    isLiked = isLiked,
                )
            }
            AwaraVideoRow(
                title = "单列视频",
                coverModel = null,
                likesText = "56",
                relativeTime = "前天",
                duration = null,
                authorName = "单列作者",
                authorAvatarModel = null,
                onClick = { onTap("单列视频") },
                onAuthorClick = { onTap("单列作者") },
                isLiked = isLiked,
            )
        }
    }

    @Test
    fun theAuthorOpensTheProfileAndTheRestOpensTheWork() = inBothStyles { style ->
        var tapped = ""
        runCompose(content = { Styled(style) { EachKindOfCard(isLiked = false) { tapped = it } } }) {
            screen ->
            for (text in listOf("双列视频", "视频作者", "双列图片", "图片作者", "单列视频", "单列作者")) {
                val center = requireNotNull(screen.findUnmergedText(text)).boundsInRoot.center
                screen.press(center.x, center.y).lift()
                screen.settle()
                assertEquals("$style", text, tapped)
            }
            // 单列的作者只有一行高，点按范围不能盖到标题和下面那行
            val title = requireNotNull(screen.findUnmergedText("单列视频")).boundsInRoot
            val meta = requireNotNull(screen.findUnmergedContentDescription("56 人喜欢，前天")).boundsInRoot
            for (y in listOf(title.bottom - 2, meta.top + 2)) {
                tapped = ""
                screen.press(title.center.x, y).lift()
                screen.settle()
                assertEquals("$style 点在 $y，标题到 ${title.bottom}，下面那行从 ${meta.top} 开始", "单列视频", tapped)
            }
            for (text in listOf("刚刚", "昨天")) {
                val center = requireNotNull(screen.findUnmergedText(text)).boundsInRoot.center
                screen.press(center.x, center.y).lift()
                screen.settle()
                assertTrue("$style 名字下面的时间也算作者那一块", tapped.endsWith("作者"))
                tapped = ""
            }
        }
    }

    @Test
    fun aLikedWorkHasAPinkHeart() = inBothStyles { style ->
        for (isLiked in listOf(false, true)) {
            runCompose(content = { Styled(style) { EachKindOfCard(isLiked) {} } }) { screen ->
                val rendered = screen.renderToBitmap()
                for (count in listOf("12", "34", "56")) {
                    val description = if (isLiked) "$count 人喜欢，包括你" else "$count 人喜欢"
                    val spoken = listOf(description, "$description，前天")
                    val bounds =
                        requireNotNull(spoken.firstNotNullOfOrNull(screen::findUnmergedContentDescription)) {
                                "$style 要念「$description」"
                            }
                            .boundsInRoot
                    // 心形占最前面的 12dp
                    val y = bounds.center.y.toInt()
                    val isPink =
                        (0 until 24).any { offset ->
                            val color = rendered.getPixel(bounds.left.toInt() + offset, y)
                            AndroidColor.red(color) - AndroidColor.green(color) > 100
                        }
                    assertEquals("$style「$count」喜欢过=$isLiked", isLiked, isPink)
                }
            }
        }
    }

    @Test
    fun skeletonsMatchRealCardsWithoutVerticalJump() = inBothStyles { style ->
        var gridCardSize = IntSize.Zero
        var gridSkeletonSize = IntSize.Zero
        var rowCardSize = IntSize.Zero
        var rowSkeletonSize = IntSize.Zero
        var imageCardSize = IntSize.Zero
        var imageSkeletonSize = IntSize.Zero
        val twoLineTitle = "第一行和第二行都会占满标准两行高度的测试视频标题内容展示"

        runCompose(
            content = {
                Styled(style) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            AwaraVideoCard(
                                title = twoLineTitle,
                                coverModel = null,
                                likesText = "942",
                                relativeTime = "2 小时前",
                                duration = "03:20",
                                authorName = "白露工坊",
                                authorAvatarModel = null,
                                onClick = {},
                                modifier =
                                    Modifier.weight(1f).onSizeChanged { gridCardSize = it },
                            )
                            AwaraVideoCardSkeleton(
                                modifier =
                                    Modifier.weight(1f).onSizeChanged { gridSkeletonSize = it }
                            )
                        }
                        AwaraVideoRow(
                            title = twoLineTitle,
                            coverModel = null,
                            likesText = "942",
                            relativeTime = "2 小时前",
                            duration = "03:20",
                            authorName = "白露工坊",
                            authorAvatarModel = null,
                            onClick = {},
                            modifier = Modifier.onSizeChanged { rowCardSize = it },
                        )
                        AwaraVideoRowSkeleton(
                            modifier = Modifier.onSizeChanged { rowSkeletonSize = it }
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            AwaraImageCard(
                                title = "单行短标题",
                                coverModel = null,
                                likesText = "320",
                                relativeTime = "1 小时前",
                                authorName = "朝雾画社",
                                authorAvatarModel = null,
                                coverAspectRatio = 0.8f,
                                imageCount = 5,
                                onClick = {},
                                modifier =
                                    Modifier.weight(1f).onSizeChanged { imageCardSize = it },
                            )
                            AwaraImageCardSkeleton(
                                coverAspectRatio = 0.8f,
                                titleLineCount = 1,
                                modifier =
                                    Modifier.weight(1f).onSizeChanged { imageSkeletonSize = it },
                            )
                        }
                    }
                }
            }
        ) { _ ->
            assertEquals("$style 双列卡片与骨架宽度应一致", gridCardSize.width, gridSkeletonSize.width)
            assertEquals("$style 双列卡片高与骨架高应严格一致", gridCardSize.height, gridSkeletonSize.height)
            assertEquals("$style 单列作品行与骨架宽度应一致", rowCardSize.width, rowSkeletonSize.width)
            assertEquals("$style 单列作品行高与骨架高应严格一致", rowCardSize.height, rowSkeletonSize.height)
            assertEquals("$style 图片卡片与骨架宽度应一致", imageCardSize.width, imageSkeletonSize.width)
            assertEquals("$style 图片卡片高与骨架高应严格一致", imageCardSize.height, imageSkeletonSize.height)
        }
    }

    @Test
    fun extremeInputsMissingCoverAndMissingAuthorStayWellFormed() = inBothStyles { style ->
        val longTitle = "VeryLongContinuousTitleWithoutAnySpaces_2026_超长无空格标题防溢出测试".repeat(3)
        val longAuthor = "VeryLongAuthorDisplayNameWithoutSpaces_超长作者昵称测试".repeat(2)
        var cardSize = IntSize.Zero
        var imageCardSize = IntSize.Zero

        runCompose(
            content = {
                Styled(style) {
                    Column(modifier = Modifier.width(183.dp)) {
                        AwaraVideoCard(
                            title = longTitle,
                            coverModel = null,
                            likesText = "999.9K",
                            relativeTime = "刚刚",
                            duration = "12:34:56",
                            authorName = longAuthor,
                            authorAvatarModel = null,
                            onClick = {},
                            modifier = Modifier.onSizeChanged { cardSize = it },
                        )
                        AwaraVideoCard(
                            title = "无作者无封面作品",
                            coverModel = null,
                            likesText = "0",
                            relativeTime = "刚刚",
                            duration = null,
                            authorName = "   ",
                            authorAvatarModel = null,
                            onClick = {},
                        )
                        AwaraImageCard(
                            title = "极端比例图片兜底",
                            coverModel = null,
                            likesText = "5",
                            relativeTime = "1 天前",
                            authorName = null,
                            authorAvatarModel = null,
                            coverAspectRatio = Float.NaN,
                            imageCount = 8,
                            onClick = {},
                            modifier = Modifier.onSizeChanged { imageCardSize = it },
                        )
                    }
                }
            }
        ) { screen ->
            val titleLayout = screen.textLayout(longTitle)
            assertTrue("$style 标题最多两行", titleLayout.lineCount <= 2)
            assertTrue("$style 超长标题应省略", titleLayout.isLineEllipsized(titleLayout.lineCount - 1))

            val authorLayout = screen.textLayout(longAuthor)
            assertEquals("$style 作者名应独占单行", 1, authorLayout.lineCount)
            assertTrue("$style 超长作者名应省略", authorLayout.isLineEllipsized(0))

            val unknownAuthor = screen.activity.getString(R.string.download_unknown_author)
            assertNotNull("$style 缺作者应回退未知作者文案", screen.findText(unknownAuthor))
            assertNotNull(
                "$style 多图角标应暴露无障碍张数说明",
                screen.findContentDescription(
                    screen.activity.getString(R.string.media_image_count_accessibility, 8)
                ),
            )
            assertTrue("$style 缺封面视频卡尺寸应有效", cardSize.width > 0 && cardSize.height > 0)
            assertTrue("$style 异常比例图片卡尺寸应有效", imageCardSize.width > 0 && imageCardSize.height > 0)
        }
    }

    @Test
    @Config(sdk = [30])
    fun workModeProtectsMediaCoversOnLegacyAndroidWhileKeepingBadgesVisible() {
        var workMode by mutableStateOf(false)
        runCompose(
            content = {
                CompositionLocalProvider(LocalWorkMode provides workMode) {
                    Styled(AwaraStyle.Material3) {
                        Column(Modifier.width(360.dp)) {
                            AwaraVideoCard(
                                title = "工作模式测试作品",
                                coverModel = null,
                                likesText = "320",
                                relativeTime = "1 小时前",
                                duration = "03:15",
                                authorName = "作者甲",
                                authorAvatarModel = null,
                                isPrivate = true,
                                onClick = {},
                            )
                            AwaraVideoRow(
                                title = "工作模式单列作品",
                                coverModel = null,
                                likesText = "128",
                                relativeTime = "2 小时前",
                                duration = "02:10",
                                authorName = "作者乙",
                                authorAvatarModel = null,
                                onClick = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            assertNotNull(screen.findTestTag(WORK_MODE_COVER_CONTENT_TEST_TAG))
            assertTrue("关闭工作模式不应显示兜底遮罩", screen.findTestTag(WORK_MODE_LEGACY_SCRIM_TEST_TAG) == null)

            workMode = true
            screen.settle()
            assertNotNull("开启工作模式应展示遮罩保护封面", screen.findTestTag(WORK_MODE_LEGACY_SCRIM_TEST_TAG))
            assertNotNull("工作模式下私享角标仍应可读", screen.findText("私享"))
            assertNotNull("工作模式下时长角标仍应可读", screen.findText("03:15"))
        }
    }

    @Test
    fun errorAndEmptyStatesShowContentOfferRetryAndSupportPullToRefresh() = inBothStyles { style ->
        val messages = MessageHolder()
        var retries = 0
        var refreshes = 0
        var showError by mutableStateOf(true)
        runCompose(
            content = {
                CompositionLocalProvider(LocalMessageProvider provides messages) {
                    Styled(style) {
                        val listState = rememberLazyGridState()
                        AwaraPullToRefresh(
                            onRefresh = {
                                refreshes++
                                RefreshResult.Success
                            },
                            listState = listState,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (showError) {
                                AwaraErrorState(
                                    reason = "连接 iwara.tv 超时",
                                    onRetry = { retries++ },
                                )
                            } else {
                                AwaraEmptyState(
                                    message = "还没有作品",
                                    actionLabel = "刷新列表",
                                    onAction = { retries++ },
                                )
                            }
                        }
                    }
                }
            }
        ) { screen ->
            assertNotNull("$style 加载失败应显示标题", screen.findText("加载失败"))
            assertNotNull("$style 加载失败应显示原因", screen.findText("连接 iwara.tv 超时"))
            screen.clickText("重试")
            assertEquals("$style 点击重试应触发回调", 1, retries)

            screen.dragVertically(fromY = 500f, toY = 1200f)
            assertEquals("$style 加载失败页应支持下拉刷新", 1, refreshes)

            showError = false
            screen.settle()
            assertNotNull("$style 空状态应显示说明", screen.findText("还没有作品"))
            screen.clickText("刷新列表")
            assertEquals("$style 空状态操作按钮应可点", 2, retries)

            screen.dragVertically(fromY = 500f, toY = 1200f)
            assertEquals("$style 空状态页应支持下拉刷新", 2, refreshes)
        }
    }

    @Test
    fun reducedMotionKeepsSkeletonStaticAndPullRefreshWorking() = inBothStyles { style ->
        val messages = MessageHolder()
        var refreshes = 0
        runCompose(
            content = {
                CompositionLocalProvider(LocalMessageProvider provides messages) {
                    Styled(style, reducedMotion = true) {
                        val listState = rememberLazyGridState()
                        AwaraPullToRefresh(
                            onRefresh = {
                                refreshes++
                                RefreshResult.Success
                            },
                            listState = listState,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                AwaraVideoGridSkeleton(itemCount = 2)
                                AwaraEmptyState(message = "减少动态效果下拉测试")
                            }
                        }
                    }
                }
            }
        ) { screen ->
            val first = screen.renderToBitmap(width = 400, height = 400)
            screen.settle()
            val second = screen.renderToBitmap(width = 400, height = 400)
            assertTrue("$style 减少动态效果时骨架屏应保持静止不闪烁", first.sameAs(second))
            assertTrue(
                "$style 下拉刷新静止态不应向无障碍树泄露进度条语义",
                screen.progressRangeInfos().isEmpty(),
            )

            screen.dragVertically(fromY = 600f, toY = 1300f)
            assertEquals("$style 减少动态效果下仍应支持下拉刷新", 1, refreshes)
        }
    }

    @Test
    fun bitmapCoverAndAvatarFinishLoadingInsteadOfStickingOnSkeleton() {
        val coverBitmap =
            Bitmap.createBitmap(220, 160, Bitmap.Config.ARGB_8888).apply {
                eraseColor(SAMPLE_GREEN_COVER_COLOR)
            }
        val avatarBitmap =
            Bitmap.createBitmap(36, 36, Bitmap.Config.ARGB_8888).apply {
                eraseColor(AndroidColor.rgb(240, 80, 30))
            }
        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                        Box(Modifier.width(220.dp)) {
                            AwaraVideoCard(
                                title = "真实位图封面加载测试",
                                coverModel = coverBitmap,
                                likesText = "12",
                                relativeTime = "刚刚",
                                duration = "01:00",
                                authorName = "测试作者",
                                authorAvatarModel = avatarBitmap,
                                onClick = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val rendered = screen.renderToBitmap()
            // 封面中心附近应真正绘制出绿色位图，而非卡死在灰色骨架上
            assertGreenCoverPixel(
                bitmap = rendered,
                x = 220,
                y = 120,
                message = "封面应加载出绿色位图而非停留在灰骨架",
            )

            // 作者行头像区域应真正绘制出橙色位图，而非卡死在灰色骨架上
            val authorBounds = requireNotNull(screen.findUnmergedText("测试作者")).boundsInRoot
            val avatarCenterY = ((authorBounds.top + authorBounds.bottom) / 2f).toInt()
            val avatarCenterX = (authorBounds.left / 2f).toInt().coerceAtLeast(18)
            val avatarPixel = rendered.getPixel(avatarCenterX, avatarCenterY)
            val avatarRed = AndroidColor.red(avatarPixel)
            val avatarGreen = AndroidColor.green(avatarPixel)
            val avatarBlue = AndroidColor.blue(avatarPixel)
            assertTrue(
                "作者头像应加载出橙色位图而非停留在灰骨架，采样=($avatarCenterX,$avatarCenterY) RGB=($avatarRed,$avatarGreen,$avatarBlue)",
                avatarRed > 180 && avatarRed - avatarBlue > 120,
            )
        }
    }

    @Test
    fun coverDecodesWithFillScaleForCropAndRemountsFromCacheOnFirstFrameWithoutGrayFlash() {
        val context = RuntimeEnvironment.getApplication()
        val tempFile = File.createTempFile("awara_cover_1280x720_", ".png", context.cacheDir)
        var capturedScale: Scale? = null
        var decodedSize: IntSize? = null
        var lastDataSource: DataSource? = null
        var lastError: Throwable? = null
        val previousLoader = Coil.imageLoader(context)
        var testLoader: ImageLoader? = null

        try {
            val sourceBitmap =
                Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(SAMPLE_GREEN_COVER_COLOR)
                }
            try {
                tempFile.outputStream().use { output ->
                    assertTrue(sourceBitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                }
            } finally {
                sourceBitmap.recycle()
            }

            val loader =
                ImageLoader.Builder(context)
                    .dispatcher(Dispatchers.Main.immediate)
                    .allowHardware(false)
                    .eventListener(
                        object : EventListener {
                            override fun onSuccess(request: ImageRequest, result: SuccessResult) {
                                if (request.data != tempFile) return
                                capturedScale = request.scale
                                lastDataSource = result.dataSource
                                val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
                                if (bitmap != null) {
                                    decodedSize = IntSize(bitmap.width, bitmap.height)
                                }
                            }

                            override fun onError(request: ImageRequest, result: ErrorResult) {
                                // 作者没有头像，另外会去要网站的默认头像，和封面无关
                                if (request.data == tempFile) lastError = result.throwable
                            }
                        }
                    )
                    .build()
            testLoader = loader
            Coil.setImageLoader(loader)

            var visible by mutableStateOf(true)
            runCompose(
                content = {
                    Styled(AwaraStyle.Material3) {
                        if (visible) {
                            Box(Modifier.fillMaxWidth()) {
                                AwaraVideoCard(
                                    title = "裁切解码与缓存首帧测试",
                                    coverModel = tempFile,
                                    likesText = "12",
                                    relativeTime = "刚刚",
                                    duration = "01:00",
                                    authorName = "测试作者",
                                    authorAvatarModel = null,
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            ) { screen ->
                assertNull("封面解码不应出错：${lastError?.stackTraceToString()}", lastError)
                assertEquals("封面应按 Scale.FILL（Crop）解码而非 FIT", Scale.FILL, capturedScale)
                val size = requireNotNull(decodedSize) { "应成功解码 1280×720 封面位图" }
                // 400dp 宽 xhdpi 目标封面为 800×582 px，1280×720 按 FILL 解码应为 1035×582（FIT 会缩到 800×450）
                assertTrue(
                    "按裁切解码尺寸应填满 582px 高度而非按 FIT 缩到 800×450，实际=${size.width}×${size.height}",
                    size.width >= 1030 && size.height >= 580,
                )

                // 模拟离开列表再返回：销毁后重新挂载，检查命中内存缓存且唯一那次第 1 帧绘制直接出封面而非灰块
                lastDataSource = null
                visible = false
                screen.settle()
                visible = true
                val firstFrame = screen.renderNextFrame()

                assertEquals(
                    "重新挂载同封面应直接命中内存缓存",
                    DataSource.MEMORY_CACHE,
                    lastDataSource,
                )
                assertGreenCoverPixel(
                    bitmap = firstFrame,
                    x = 400,
                    y = 290,
                    message = "已缓存封面重新出现时第一帧应直接显示封面绿色而非灰色骨架",
                )
            }
        } finally {
            Coil.setImageLoader(previousLoader)
            testLoader?.shutdown()
            tempFile.delete()
        }
    }

    @Test
    fun videoRowHistoryProgressExposesAccessibilityDescription() = inBothStyles { style ->
        runCompose(
            content = {
                Styled(style) {
                    AwaraVideoRow(
                        title = "单列历史进度无障碍核对",
                        coverModel = null,
                        likesText = "50",
                        relativeTime = "昨天",
                        duration = "04:00",
                        authorName = "作者甲",
                        authorAvatarModel = null,
                        watchProgress = 0.45f,
                        metaOverride = "看到 01:48\u2003昨天",
                        onClick = {},
                    )
                }
            }
        ) { screen ->
            val progressDesc =
                screen.activity.getString(R.string.media_watch_progress_accessibility, 45)
            assertNotNull(
                "$style 单列元信息下方观看进度条应暴露百分比读屏描述",
                screen.findContentDescription(progressDesc),
            )
        }
    }

    @Test
    fun componentGalleryMediaAndDensityTabsRenderCleanlyInLightAndDark() {
        val messages = MessageHolder()
        runCompose(
            content = {
                CompositionLocalProvider(LocalMessageProvider provides messages) {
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
            }
        ) { screen ->
            screen.clickText("卡片与列表")
            screen.settle()
            assertNotNull(screen.findText("封面角标"))
            assertNotNull(screen.findText("工作模式"))
            screen.clickText("工作模式")
            screen.clickText("深色")
            screen.settle()
            assertNotNull(screen.findText("封面角标"))

            screen.clickText("一屏密度")
            screen.settle()
            assertNotNull(screen.findText("按日期"))
            assertNotNull(screen.findText("瀑布"))
        }
    }

    @Composable
    private fun Styled(
        style: AwaraStyle,
        reducedMotion: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        MaterialTheme {
            AwaraStyleProvider(
                style = style,
                darkTheme = false,
                reducedMotion = reducedMotion,
                content = content,
            )
        }
    }

    private fun inBothStyles(check: (AwaraStyle) -> Unit) = AwaraStyle.entries.forEach(check)

    private fun assertGreenCoverPixel(bitmap: Bitmap, x: Int, y: Int, message: String) {
        val pixel = bitmap.getPixel(x, y)
        val red = AndroidColor.red(pixel)
        val green = AndroidColor.green(pixel)
        val blue = AndroidColor.blue(pixel)
        assertTrue(
            "$message，实际 RGB=($red,$green,$blue)",
            green > 160 && green - red > 80,
        )
    }

    private companion object {
        val SAMPLE_GREEN_COVER_COLOR: Int = AndroidColor.rgb(0, 210, 120)
    }
}
