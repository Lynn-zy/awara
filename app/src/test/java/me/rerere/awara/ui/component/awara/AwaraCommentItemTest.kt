package me.rerere.awara.ui.component.awara

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.ErrorResult
import coil.request.ImageResult
import coil.request.SuccessResult
import java.io.IOException
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.image.ImageGallery
import me.rerere.awara.ui.component.image.ImagePreviewHost
import me.rerere.awara.ui.component.image.ImagePreviewState
import me.rerere.awara.ui.component.image.LocalImagePreview
import me.rerere.awara.ui.component.iwara.rememberUserRoleLabelBadges
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.runCompose
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.LocalKoinScope
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val COMMENT_IMAGE_URL = "https://example.com/comment-shot.png"

/** 覆盖评论条目、Markdown 与网址点击、评论图片三态与大图预览、缩进回复展开区动画、骨架对齐及四语言 360dp 窄屏。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w360dp-h780dp-xhdpi")
class AwaraCommentItemTest {
    private val context = RuntimeEnvironment.getApplication()
    private val blueBitmap =
        Bitmap.createBitmap(400, 240, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }

    private enum class ImageLoadBehavior {
        Pending,
        Error,
        Success,
    }

    private var imageBehavior = ImageLoadBehavior.Success
    private var pendingGate = CompletableDeferred<Unit>()
    private var imageRequestCount = 0

    @Before
    fun setUp() {
        startKoin { modules(module { single { ImageGallery(context, OkHttpClient()) } }) }
        imageRequestCount = 0
        pendingGate = CompletableDeferred()
        val loader =
            ImageLoader.Builder(context)
                .dispatcher(Dispatchers.Main.immediate)
                .interceptorDispatcher(Dispatchers.Main.immediate)
                // 模拟全局 ImageLoader 配置了显眼红底默认 error 图，确保评论图片失败态不会将其透出
                .error(ColorDrawable(android.graphics.Color.RED))
                .components {
                    add(
                        object : Interceptor {
                            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                                imageRequestCount++
                                return when (imageBehavior) {
                                    ImageLoadBehavior.Pending -> {
                                        pendingGate.await()
                                        SuccessResult(
                                            BitmapDrawable(context.resources, blueBitmap),
                                            chain.request,
                                            DataSource.MEMORY,
                                        )
                                    }
                                    ImageLoadBehavior.Error ->
                                        ErrorResult(null, chain.request, IOException("断网"))
                                    ImageLoadBehavior.Success ->
                                        SuccessResult(
                                            BitmapDrawable(context.resources, blueBitmap),
                                            chain.request,
                                            DataSource.MEMORY,
                                        )
                                }
                            }
                        }
                    )
                }
                .build()
        Coil.setImageLoader(loader)
    }

    @After
    fun tearDown() {
        if (!pendingGate.isCompleted) pendingGate.complete(Unit)
        Coil.reset()
        stopKoin()
    }

    @Test
    fun commentItemRendersAllPartsHandlesClicksAndMeetsMinTouchTargets() {
        var authorClicks = 0
        var replyClicks = 0
        var moreClicks = 0
        var toggleClicks = 0
        var clickedLink: String? = null
        var expanded by mutableStateOf(false)

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    val roleBadges =
                        rememberUserRoleLabelBadges(user = sampleUser(role = "officer", premium = true))
                    AwaraCommentThread(
                        comment =
                            AwaraCommentItemData(
                                id = "c1",
                                authorName = "AoiRender",
                                roleBadges = roleBadges,
                                authorRole = AwaraCommentAuthorRole.Author,
                                relativeTimeText = "2 小时前",
                                body = "请看 **Ray-MMD** 配置：[配布链接](https://www.iwara.tv/video/abc)",
                            ),
                        onLinkClick = { clickedLink = it },
                        replyCount = 3,
                        repliesExpanded = expanded,
                        onAuthorClick = { authorClicks++ },
                        onReplyClick = { replyClicks++ },
                        onMoreClick = { moreClicks++ },
                        onToggleReplies = {
                            toggleClicks++
                            expanded = !expanded
                        },
                    )
                }
            }
        ) { screen ->
            val minTouchPx = 48f * screen.density() - 1f
            assertNotNull(screen.findText("AoiRender"))
            assertNotNull(screen.findText("高级版主"))
            assertNotNull(screen.findText("会员"))
            assertNotNull(screen.findText("作者"))
            assertNotNull(screen.findText("· 2 小时前"))

            val profileDesc = screen.activity.getString(R.string.comment_open_author_profile_a11y, "AoiRender")
            val avatarNode = requireNotNull(screen.findContentDescription(profileDesc))
            val nameNode = requireNotNull(screen.findText("AoiRender"))
            listOf(avatarNode, nameNode).forEach { node ->
                assertTrue("头像/名字可点宽 >= 48dp: ${node.boundsInRoot}", node.boundsInRoot.width >= minTouchPx)
                assertTrue("头像/名字可点高 >= 48dp: ${node.boundsInRoot}", node.boundsInRoot.height >= minTouchPx)
            }
            screen.tap(avatarNode.boundsInRoot.center.x, avatarNode.boundsInRoot.center.y)
            screen.tap(nameNode.boundsInRoot.center.x, nameNode.boundsInRoot.center.y)
            assertEquals(2, authorClicks)

            val moreDesc = screen.activity.getString(R.string.comment_action_more)
            val moreNode = requireNotNull(screen.findContentDescription(moreDesc))
            assertTrue(moreNode.boundsInRoot.width >= minTouchPx)
            assertTrue(moreNode.boundsInRoot.height >= minTouchPx)
            screen.clickContentDescription(moreDesc)
            assertEquals(1, moreClicks)

            val replyDesc = screen.activity.getString(R.string.comment_reply)
            val replyNode = requireNotNull(screen.findContentDescription(replyDesc))
            assertTrue(replyNode.boundsInRoot.width >= minTouchPx)
            assertTrue(replyNode.boundsInRoot.height >= minTouchPx)
            screen.clickContentDescription(replyDesc)
            assertEquals(1, replyClicks)

            val expandDesc =
                screen.activity.resources.getQuantityString(R.plurals.comment_expand_replies, 3, 3)
            val expandNode = requireNotNull(screen.findContentDescription(expandDesc))
            assertTrue(expandNode.boundsInRoot.width >= minTouchPx)
            assertTrue(expandNode.boundsInRoot.height >= minTouchPx)
            screen.clickContentDescription(expandDesc)
            screen.settle()
            assertEquals(1, toggleClicks)
            assertNotNull(
                screen.findContentDescription(screen.activity.getString(R.string.comment_collapse_replies))
            )

            val bodyNode =
                screen.accessibilityFocusNodes().first { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("配布链接")
                    } == true
                }
            // 链接位于正文后半段，点击其靠右位置触发链接回调
            val linkX = bodyNode.boundsInRoot.right - 20f
            val linkY = bodyNode.boundsInRoot.center.y
            screen.tap(linkX, linkY)
            assertEquals("https://www.iwara.tv/video/abc", clickedLink)
        }
    }

    @Test
    fun repliesExpandCollapseContinuouslyReverseMidFlightWithoutJumpingFollowingComments() {
        var expanded by mutableStateOf(false)
        var secondThreadTopPx = -1f
        val replies =
            listOf(
                AwaraCommentItemData(
                    id = "r1",
                    authorName = "回复者甲",
                    relativeTimeText = "1 小时前",
                    body = "第一条缩进回复，用来测试展开和收起时的连续高度变化。",
                ),
                AwaraCommentItemData(
                    id = "r2",
                    authorName = "回复者乙",
                    relativeTimeText = "30 分钟前",
                    body = "第二条缩进回复，保证展开区有足够的纵向位移可供采样验证。",
                ),
            )

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Awara.colors.backgroundPlain)
                    ) {
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "c1",
                                    authorName = "一楼",
                                    relativeTimeText = "2 小时前",
                                    body = "一级评论正文",
                                ),
                            onLinkClick = {},
                            replies = replies,
                            replyCount = replies.size,
                            repliesExpanded = expanded,
                            onAuthorClick = {},
                            onToggleReplies = { expanded = !expanded },
                        )
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "c2",
                                    authorName = "二楼",
                                    relativeTimeText = "3 小时前",
                                    body = "下面紧跟着的评论，展开与中途反向时不能跳动",
                                ),
                            onLinkClick = {},
                            showTopDivider = true,
                            modifier =
                                Modifier.onGloballyPositioned {
                                    secondThreadTopPx = it.positionInRoot().y
                                },
                        )
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val collapsedTop = secondThreadTopPx
            assertTrue("收起态二楼已有合法位置", collapsedTop > 0f)

            // 触发展开：第一帧仍应从收起位置起步，再连续增高
            expanded = true
            screen.frames(1)
            val firstFrameTop = secondThreadTopPx
            assertTrue(
                "展开首帧不应直接跳到最终满高：collapsed=$collapsedTop first=$firstFrameTop",
                firstFrameTop - collapsedTop < 40f,
            )

            // 连续推进 4 帧，采集位移确认单调递增且尚在中途
            val openingSamples = mutableListOf(firstFrameTop)
            repeat(4) {
                screen.frames(1)
                openingSamples += secondThreadTopPx
            }
            for (i in 1 until openingSamples.size) {
                assertTrue(
                    "展开过程中二楼应连续下移：$openingSamples",
                    openingSamples[i] >= openingSamples[i - 1] - 0.5f,
                )
            }
            val midTop = openingSamples.last()
            assertTrue("应已明显展开一段距离：collapsed=$collapsedTop mid=$midTop", midTop > collapsedTop + 20f)

            // 中途反向收起：不能瞬间跳回或先跳满高，应从当前位置平滑退回
            expanded = false
            screen.frames(1)
            val reverseFirstFrame = secondThreadTopPx
            assertTrue(
                "中途反向首帧应紧挨当前位置，不能瞬移：mid=$midTop reverse1=$reverseFirstFrame",
                abs(reverseFirstFrame - midTop) < 80f,
            )
            screen.settle()
            assertEquals("完全收起后二楼应精准回到原位", collapsedTop, secondThreadTopPx, 1f)

            // 再次完整展开，确认缩进对齐与左侧竖线存在
            expanded = true
            screen.settle()
            val expandedTop = secondThreadTopPx
            assertTrue("完整展开后二楼位置应明显低于中途：mid=$midTop expanded=$expandedTop", expandedTop > midTop + 20f)

            val firstBodyLeft = requireNotNull(screen.findText("一级评论正文")).boundsInRoot.left
            val replyProfileDesc =
                screen.activity.getString(R.string.comment_open_author_profile_a11y, "回复者甲")
            val replyAvatar = requireNotNull(screen.findContentDescription(replyProfileDesc))
            // 回复头像视觉中心对齐一级评论正文左缘 + 12dp（24dp 头像一半）
            val expectedReplyAvatarCenterX =
                firstBodyLeft + AwaraCommentDefaults.ReplyAvatarSize.value * screen.density() / 2f
            assertEquals(
                "缩进回复应与一级评论正文左边缘对齐",
                expectedReplyAvatarCenterX,
                replyAvatar.boundsInRoot.center.x,
                3f,
            )

            // 验证展开区左侧竖线与组间分隔线真实绘制在位图上
            val bitmap = screen.renderToBitmap()
            val bgPixel = bitmap.getPixel(4, (expandedTop + 40).toInt())
            val lineX =
                ((AwaraCommentDefaults.ThreadHorizontalPadding +
                            AwaraCommentDefaults.ThreadLineOffsetX)
                        .value * screen.density())
                    .toInt()
            val lineY = replyAvatar.boundsInRoot.center.y.toInt()
            val hasThreadLine =
                ((lineX - 2)..(lineX + 2)).any { x -> bitmap.getPixel(x, lineY) != bgPixel }
            assertTrue("回复区左侧应绘制连接竖线（x=$lineX, y=$lineY）", hasThreadLine)

            val dividerY = secondThreadTopPx.toInt()
            val hasGroupDivider =
                ((dividerY - 1)..(dividerY + 2)).any { y ->
                    bitmap.getPixel((180f * screen.density()).toInt(), y) != bgPixel
                }
            assertTrue("两组评论之间应绘制分隔线（y=$dividerY）", hasGroupDivider)
        }
    }

    @Test
    fun repliesTailSupportsLoadingErrorRetryAndLoadMore() {
        var tail by mutableStateOf<AwaraCommentRepliesTail>(AwaraCommentRepliesTail.Loading)
        var retryClicks = 0
        var loadMoreClicks = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    AwaraCommentThread(
                        comment =
                            AwaraCommentItemData(
                                id = "c1",
                                authorName = "测试用户",
                                relativeTimeText = "刚刚",
                                body = "测试展开区尾部状态",
                            ),
                        onLinkClick = {},
                        replyCount = 5,
                        repliesExpanded = true,
                        repliesTail = tail,
                        onToggleReplies = {},
                    )
                }
            }
        ) { screen ->
            screen.settle()
            assertNotNull(screen.findText(screen.activity.getString(R.string.comment_replies_loading)))

            tail = AwaraCommentRepliesTail.Error(message = "连接超时", onRetry = { retryClicks++ })
            screen.settle()
            assertNotNull(screen.findText("连接超时"))
            screen.clickText(screen.activity.getString(R.string.retry))
            assertEquals(1, retryClicks)

            tail = AwaraCommentRepliesTail.HasMore(remainingCount = 4, onLoadMore = { loadMoreClicks++ })
            screen.settle()
            val moreLabel = screen.activity.getString(R.string.comment_load_more_replies_remaining, 4)
            val moreNode = requireNotNull(screen.findContentDescription(moreLabel))
            assertTrue("查看更多按钮高度 >= 48dp", moreNode.boundsInRoot.height >= 48f * screen.density() - 1f)
            screen.clickContentDescription(moreLabel)
            assertEquals(1, loadMoreClicks)
        }
    }

    @Test
    fun commentImageHandlesManualLoadPlaceholderRatioErrorRetryAndPreview() {
        imageBehavior = ImageLoadBehavior.Pending
        lateinit var preview: ImagePreviewState
        var boxWidth = 0
        var boxHeight = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    ImagePreviewHost {
                        preview = LocalImagePreview.current
                        Box(
                            modifier =
                                Modifier.fillMaxSize().background(Awara.colors.backgroundPlain)
                        ) {
                            AwaraCommentImage(
                                url = COMMENT_IMAGE_URL,
                                alt = "夜景示例图",
                                autoLoad = false,
                                modifier =
                                    Modifier.onSizeChanged {
                                        boxWidth = it.width
                                        boxHeight = it.height
                                    },
                            )
                        }
                    }
                }
            }
        ) { screen ->
            // 关闭自动加载时只显示「加载图片」按钮，不发起图片请求
            val loadBtnText = screen.activity.getString(R.string.comment_image_load)
            assertNotNull(screen.findText(loadBtnText))
            assertEquals(0, imageRequestCount)

            // 点击「加载图片」进入加载中，按 5:3 比例占位，且未加载成功前不暴露冗余图片语义
            screen.clickText(loadBtnText)
            screen.settle()
            assertEquals(1, imageRequestCount)
            assertNull("加载中不应提前暴露图片预览语义", screen.findContentDescription("夜景示例图"))
            assertTrue("占位宽度应大于 0", boxWidth > 0)
            assertEquals(
                "加载中应按 5:3 比例占位",
                AwaraCommentDefaults.ImageAspectRatio,
                boxWidth.toFloat() / boxHeight.toFloat(),
                0.05f,
            )

            // 释放挂起后切至已加载成功并点开大图预览
            pendingGate.complete(Unit)
            screen.settle()
            assertNotNull(screen.findContentDescription("夜景示例图"))
            screen.clickContentDescription("夜景示例图")
            screen.settle()
            assertTrue("点开评论图应进入全屏大图预览", preview.isOpen)
        }
    }

    @Test
    fun commentImageErrorStateAllowsTapToRetryAndRecovers() {
        imageBehavior = ImageLoadBehavior.Error
        var boxWidth = 0
        var boxHeight = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    ImagePreviewHost {
                        AwaraCommentImage(
                            url = COMMENT_IMAGE_URL,
                            alt = "恢复示例图",
                            autoLoad = true,
                            modifier =
                                Modifier.onSizeChanged {
                                    boxWidth = it.width
                                    boxHeight = it.height
                                },
                        )
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val failText = screen.activity.getString(R.string.comment_image_load_failed)
            assertNotNull("加载失败应显示失败重试提示", screen.findContentDescription(failText))
            assertNull("加载失败态不应暴露冗余图片语义", screen.findContentDescription("恢复示例图"))
            val failedHeight = boxHeight
            assertEquals(1, imageRequestCount)

            // 模拟全局 Coil 默认红底 error 图存在时，失败卡片内绝不能透出红色像素
            val bitmap = screen.renderToBitmap()
            val errorBounds = requireNotNull(screen.findContentDescription(failText)).boundsInRoot
            var hasRedLeak = false
            for (y in errorBounds.top.toInt()..errorBounds.bottom.toInt() step 4) {
                for (x in errorBounds.left.toInt()..errorBounds.right.toInt() step 4) {
                    if (
                        x in 0 until bitmap.width &&
                            y in 0 until bitmap.height &&
                            bitmap.getPixel(x, y) == android.graphics.Color.RED
                    ) {
                        hasRedLeak = true
                    }
                }
            }
            assertFalse("图片加载失败态不应透出全局 ImageLoader 默认 error 图", hasRedLeak)

            // 恢复正常并点击重试，高度保持恒定不跳
            imageBehavior = ImageLoadBehavior.Success
            screen.clickContentDescription(failText)
            screen.settle()
            assertEquals(2, imageRequestCount)
            assertNull("重试成功后失败提示应消失", screen.findContentDescription(failText))
            assertNotNull("重试成功后应显示真实图片", screen.findContentDescription("恢复示例图"))
            assertEquals("失败占位与成功图片高度应保持一致", failedHeight, boxHeight)
        }
    }

    @Test
    fun commentBodyTrimsTrailingNewlineBeforeEmbeddedImage() {
        var gapPx = -1f
        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    ImagePreviewHost {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.width(360.dp)) {
                                AwaraCommentBody(
                                    body = "发张对比截图看看：\n![夜景图]($COMMENT_IMAGE_URL)",
                                    onLinkClick = {},
                                    autoLoadImages = true,
                                )
                            }
                        }
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val textBounds = requireNotNull(screen.findText("发张对比截图看看：")).boundsInRoot
            val imageBounds = requireNotNull(screen.findContentDescription("夜景图")).boundsInRoot
            gapPx = imageBounds.top - textBounds.bottom
            val expectedGapPx = 8f * screen.density()
            assertEquals(
                "图片前换行不应渲染成多余空行，文本到图片间距应贴近 8dp（实际=$gapPx，期望=$expectedGapPx）",
                expectedGapPx,
                gapPx,
                4f * screen.density(),
            )
        }
    }

    @Test
    fun skeletonMatchesRealCommentHeightAndVerticalPositions() {
        var realHeight = 0
        var skeletonHeight = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Column(modifier = Modifier.width(360.dp)) {
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "real",
                                    authorName = "测试作者",
                                    relativeTimeText = "1 小时前",
                                    body = "这是第一行评论内容，长度足够在一行内显示完。",
                                ),
                            onLinkClick = {},
                            onReplyClick = {},
                            onMoreClick = {},
                            modifier = Modifier.onSizeChanged { realHeight = it.height },
                        )
                        AwaraCommentItemSkeleton(
                            bodyLineWidthFractions = listOf(0.88f),
                            modifier = Modifier.onSizeChanged { skeletonHeight = it.height },
                        )
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val diffPx = abs(realHeight - skeletonHeight)
            assertTrue(
                "评论骨架高度应与同换行数真实评论一致：real=$realHeight skeleton=$skeletonHeight",
                diffPx <= (2f * screen.density()).toInt(),
            )
        }
    }

    @Test
    fun markdownBareUrlAndReducedMotionExpandWorkCleanly() {
        var clickedUrl: String? = null
        var expanded by mutableStateOf(false)
        var replies by mutableStateOf<List<AwaraCommentItemData>>(emptyList())
        var tail by mutableStateOf<AwaraCommentRepliesTail>(AwaraCommentRepliesTail.Loading)
        var secondTop = -1f

        runCompose(
            content = {
                Styled(AwaraStyle.Material3, reducedMotion = true) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "bare-url",
                                    authorName = "链接作者",
                                    relativeTimeText = "5 分钟前",
                                    body = "请看裸链 https://www.patreon.com/snow",
                                ),
                            onLinkClick = { clickedUrl = it },
                            replies = replies,
                            replyCount = 2,
                            repliesExpanded = expanded,
                            repliesTail = tail,
                            onToggleReplies = { expanded = !expanded },
                        )
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "next",
                                    authorName = "下一楼",
                                    relativeTimeText = "10 分钟前",
                                    body = "下方评论",
                                ),
                            onLinkClick = {},
                            showTopDivider = true,
                            modifier =
                                Modifier.onGloballyPositioned { secondTop = it.positionInRoot().y },
                        )
                    }
                }
            }
        ) { screen ->
            screen.settle()
            // RichText 会把已知站点裸链简写为站点名（patreon.com -> Patreon），点击仍回调完整链接
            val bodyNode =
                screen.accessibilityFocusNodes().first { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any {
                        it.text.contains("Patreon")
                    } == true
                }
            screen.tap(bodyNode.boundsInRoot.right - 20f, bodyNode.boundsInRoot.center.y)
            assertEquals("https://www.patreon.com/snow", clickedUrl)

            // 减少动态效果下展开直接到位，随后 Loading 转为回复列表高度平滑更新
            val collapsedTop = secondTop
            expanded = true
            screen.frames(2)
            val loadingTop = secondTop
            assertTrue("展开 Loading 后二楼应下移：$collapsedTop -> $loadingTop", loadingTop > collapsedTop)

            replies =
                listOf(
                    AwaraCommentItemData(
                        id = "r-loaded",
                        authorName = "已加载回复",
                        relativeTimeText = "1 分钟前",
                        body = "从 Loading 切换为真实回复内容",
                    )
                )
            tail = AwaraCommentRepliesTail.HasMore(onLoadMore = {})
            screen.settle()
            assertTrue("加载出回复后二楼应继续下移：$loadingTop -> $secondTop", secondTop > loadingTop)
            assertNotNull(screen.findText("已加载回复"))
            assertNotNull(
                screen.findContentDescription(
                    screen.activity.getString(R.string.comment_load_more_replies)
                )
            )
        }
    }

    @Test
    fun expandedRepliesShrinkSmoothlyAndGrowingDoesNotDimVisibleReply() {
        val reply1 =
            AwaraCommentItemData(
                id = "r1",
                authorName = "一楼回复者",
                relativeTimeText = "1 小时前",
                body = "已经可见的第一条回复内容，新增回复时不能闪烁变暗。",
            )
        val reply2 =
            AwaraCommentItemData(
                id = "r2",
                authorName = "二楼回复者",
                relativeTimeText = "30 分钟前",
                body = "追加的第二条回复内容，有足够多文字让展开区明显增高和收缩以便逐帧验证。",
            )
        var replies by mutableStateOf(listOf(reply1))
        var secondThreadTopPx = -1f

        runCompose(
            content = {
                Styled(AwaraStyle.Material3, reducedMotion = false) {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Awara.colors.backgroundPlain)
                    ) {
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "c1",
                                    authorName = "主楼",
                                    relativeTimeText = "2 小时前",
                                    body = "主楼内容",
                                ),
                            onLinkClick = {},
                            replies = replies,
                            replyCount = 2,
                            repliesExpanded = true,
                            onToggleReplies = {},
                        )
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "c2",
                                    authorName = "后续楼层",
                                    relativeTimeText = "3 小时前",
                                    body = "跟随楼层",
                                ),
                            onLinkClick = {},
                            showTopDivider = true,
                            modifier =
                                Modifier.onGloballyPositioned {
                                    secondThreadTopPx = it.positionInRoot().y
                                },
                        )
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val oneReplyTop = secondThreadTopPx
            val reply1Bounds = requireNotNull(screen.findText("一楼回复者")).boundsInRoot
            val settledBitmap = screen.renderToBitmap()

            // 展开态下追加回复（增高）：第一条可见回复的像素不应因高度增长变暗
            replies = listOf(reply1, reply2)
            screen.frames(2)
            val growingBitmap = screen.renderToBitmap()
            val sampleRectLeft = reply1Bounds.left.toInt().coerceAtLeast(0)
            val sampleRectTop = reply1Bounds.top.toInt().coerceAtLeast(0)
            val sampleRectRight = reply1Bounds.right.toInt().coerceAtMost(settledBitmap.width - 1)
            val sampleRectBottom =
                reply1Bounds.bottom.toInt().coerceAtMost(settledBitmap.height - 1)
            var matchedPixels = 0
            var totalPixels = 0
            for (y in sampleRectTop..sampleRectBottom step 2) {
                for (x in sampleRectLeft..sampleRectRight step 2) {
                    totalPixels++
                    if (settledBitmap.getPixel(x, y) == growingBitmap.getPixel(x, y)) {
                        matchedPixels++
                    }
                }
            }
            assertTrue(
                "已展开态追加回复时，原可见回复不应变暗（一致像素 $matchedPixels/$totalPixels）",
                totalPixels > 0 && matchedPixels == totalPixels,
            )

            screen.settle()
            val twoRepliesTop = secondThreadTopPx
            assertTrue(
                "两条回复时后续楼层应显著低于一条回复：$oneReplyTop -> $twoRepliesTop",
                twoRepliesTop > oneReplyTop + 40f,
            )

            // 展开态下内容变矮（2 条 -> 1 条）：首帧不应瞬间跳到目标高度，应连续平滑收缩
            replies = listOf(reply1)
            screen.frames(1)
            val shrinkFrame1 = secondThreadTopPx
            assertTrue(
                "展开态内容变矮首帧不应瞬间跳回目标高度：two=$twoRepliesTop frame1=$shrinkFrame1 one=$oneReplyTop",
                shrinkFrame1 > oneReplyTop + 20f && shrinkFrame1 <= twoRepliesTop + 1f,
            )
            val shrinkSamples = mutableListOf(shrinkFrame1)
            repeat(4) {
                screen.frames(1)
                shrinkSamples += secondThreadTopPx
            }
            for (i in 1 until shrinkSamples.size) {
                assertTrue(
                    "收缩过程中后续楼层应连续上移：$shrinkSamples",
                    shrinkSamples[i] <= shrinkSamples[i - 1] + 0.5f,
                )
            }
            screen.settle()
            assertEquals("收缩落定后应精确回到一条回复高度", oneReplyTop, secondThreadTopPx, 1f)
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h780dp-xhdpi")
    fun englishPluralAndCollapsedExpandButtonFitUntruncatedOn360dp() {
        assertCollapsedExpandButtonFitsUntruncated(replyCount = 1, expectedLabel = "Show 1 reply")
        assertCollapsedExpandButtonFitsUntruncated(replyCount = 12, expectedLabel = "Show 12 replies")
    }

    @Test
    @Config(sdk = [33], qualifiers = "ja-w360dp-h780dp-xhdpi")
    fun japaneseCollapsedExpandButtonFitsUntruncatedOn360dp() {
        assertCollapsedExpandButtonFitsUntruncated(replyCount = 12, expectedLabel = "12 件の返信を表示")
    }

    private fun assertCollapsedExpandButtonFitsUntruncated(
        replyCount: Int,
        expectedLabel: String,
    ) {
        val density = context.resources.displayMetrics.density
        val narrowWidthPx = 360f * density
        var wideButtonWidth = 0f
        var narrowButtonWidth = 0f
        var narrowButtonRight = 0f
        var narrowReplyRight = 0f

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AwaraCommentThread(
                            comment =
                                AwaraCommentItemData(
                                    id = "wide",
                                    authorName = "Author",
                                    relativeTimeText = "2h ago",
                                    body = "Wide baseline",
                                ),
                            onLinkClick = {},
                            replyCount = replyCount,
                            repliesExpanded = false,
                            onReplyClick = {},
                            onToggleReplies = {},
                        )
                    }
                }
            }
        ) { screen ->
            val node = requireNotNull(screen.findContentDescription(expectedLabel))
            wideButtonWidth = node.boundsInRoot.width
        }

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.width(360.dp)) {
                            AwaraCommentThread(
                                comment =
                                    AwaraCommentItemData(
                                        id = "narrow",
                                        authorName = "Author",
                                        relativeTimeText = "2h ago",
                                        body = "360dp collapsed action row check",
                                    ),
                                onLinkClick = {},
                                replyCount = replyCount,
                                repliesExpanded = false,
                                onReplyClick = {},
                                onToggleReplies = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val replyNode =
                requireNotNull(
                    screen.findContentDescription(screen.activity.getString(R.string.comment_reply))
                )
            val expandNode = requireNotNull(screen.findContentDescription(expectedLabel))
            narrowReplyRight = replyNode.boundsInRoot.right
            narrowButtonWidth = expandNode.boundsInRoot.width
            narrowButtonRight = expandNode.boundsInRoot.right
            assertTrue(
                "360dp 下「$expectedLabel」按钮不应与左侧回复按钮重叠：replyRight=$narrowReplyRight expandLeft=${expandNode.boundsInRoot.left}",
                expandNode.boundsInRoot.left >= narrowReplyRight - 1f,
            )
        }

        assertEquals(
            "360dp 窄屏下「$expectedLabel」不应被提前截断（宽屏=$wideButtonWidth，360dp=$narrowButtonWidth）",
            wideButtonWidth,
            narrowButtonWidth,
            1f,
        )
        assertTrue(
            "360dp 窄屏下「$expectedLabel」右缘不应越界：right=$narrowButtonRight max=$narrowWidthPx",
            narrowButtonRight <= narrowWidthPx + 1f,
        )
    }

    @Test
    fun deletedAccountDisablesAuthorClicksAndShowsPlaceholderInAllFourLocales() {
        assertExtremeLayoutInCurrentLocale(darkTheme = false)
        assertExtremeLayoutInCurrentLocale(darkTheme = true)
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h780dp-xhdpi")
    fun extremeCommentLayoutDoesNotOverflowInEnglish360dp() {
        assertExtremeLayoutInCurrentLocale(darkTheme = false)
    }

    @Test
    @Config(sdk = [33], qualifiers = "ja-w360dp-h780dp-xhdpi")
    fun extremeCommentLayoutDoesNotOverflowInJapanese360dp() {
        assertExtremeLayoutInCurrentLocale(darkTheme = true)
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rTW-w360dp-h780dp-xhdpi")
    fun extremeCommentLayoutDoesNotOverflowInTraditionalChinese360dp() {
        assertExtremeLayoutInCurrentLocale(darkTheme = false)
    }

    private fun assertExtremeLayoutInCurrentLocale(darkTheme: Boolean) {
        var deletedClicks = 0
        val screenWidthPx = 360f * context.resources.displayMetrics.density

        runCompose(
            content = {
                Styled(AwaraStyle.Material3, darkTheme = darkTheme) {
                    val heavyBadges =
                        rememberUserRoleLabelBadges(
                            user = sampleUser(role = "officer", premium = true)
                        )
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.width(360.dp)) {
                            // 超长名字 + 多枚身份徽标 + 作者标记 + 相对时间 + 无头像 + 缩进回复
                            AwaraCommentThread(
                                comment =
                                    AwaraCommentItemData(
                                        id = "extreme",
                                        authorName =
                                            "ExtremelyLongUsername_ThatMustEllipsizeCleanlyOn360dp_2026",
                                        avatarModel = null,
                                        roleBadges = heavyBadges,
                                        authorRole = AwaraCommentAuthorRole.Author,
                                        relativeTimeText = "2 hours ago",
                                        body = "360dp 窄屏与四语言排布核查",
                                    ),
                                onLinkClick = {},
                                replies =
                                    listOf(
                                        AwaraCommentItemData(
                                            id = "deleted-reply",
                                            authorName = null,
                                            authorDeleted = true,
                                            avatarModel = null,
                                            relativeTimeText = "1 day ago",
                                            body = "已注销账号的缩进回复",
                                        )
                                    ),
                                replyCount = 1,
                                repliesExpanded = true,
                                onAuthorClick = { target ->
                                    if (target.authorDeleted) deletedClicks++
                                },
                                onReplyClick = {},
                                onMoreClick = {},
                                onToggleReplies = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val deletedLabel = screen.activity.getString(R.string.comment_user_deleted)
            val deletedNode = requireNotNull(screen.findText(deletedLabel))
            screen.tap(deletedNode.boundsInRoot.center.x, deletedNode.boundsInRoot.center.y)
            assertEquals("已注销用户不可点击进主页", 0, deletedClicks)

            val moreDesc = screen.activity.getString(R.string.comment_action_more)
            val moreNodes =
                screen.accessibilityFocusNodes().filter { node ->
                    node.config
                        .getOrNull(SemanticsProperties.ContentDescription)
                        ?.contains(moreDesc) == true
                }
            assertEquals(2, moreNodes.size)
            moreNodes.forEach { node ->
                assertTrue(
                    "右侧更多按钮不应被挤出 360dp 屏外：${node.boundsInRoot}",
                    node.boundsInRoot.right <= screenWidthPx + 1f,
                )
            }

            val timeNode = requireNotNull(screen.findText("· 2 hours ago"))
            assertTrue(
                "相对时间应保持可见且不超出 360dp 边界：${timeNode.boundsInRoot}",
                timeNode.boundsInRoot.width > 0f && timeNode.boundsInRoot.right <= screenWidthPx + 1f,
            )
        }
    }

    private fun sampleUser(role: String, premium: Boolean = false): User =
        User(
            id = "u-$role",
            username = "u_$role",
            name = "User",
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

    @OptIn(KoinInternalApi::class)
    @Composable
    private fun Styled(
        style: AwaraStyle,
        darkTheme: Boolean = false,
        reducedMotion: Boolean = false,
        content: @Composable () -> Unit,
    ) =
        CompositionLocalProvider(
            LocalKoinScope provides GlobalContext.get().scopeRegistry.rootScope
        ) {
            MaterialTheme {
                AwaraStyleProvider(
                    style = style,
                    darkTheme = darkTheme,
                    reducedMotion = reducedMotion,
                    content = content,
                )
            }
        }
}
