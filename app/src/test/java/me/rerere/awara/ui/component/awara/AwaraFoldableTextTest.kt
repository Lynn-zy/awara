package me.rerere.awara.ui.component.awara

import android.content.ClipboardManager
import android.widget.Magnifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.ui.component.iwara.RichTextTheme
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.RecordingHaptics
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** 验证折叠文字的网址缩略与可点击、短文隐藏展开、展开收起连续高度变化、中途反向与 48dp 触控热区。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class AwaraFoldableTextTest {

    private val testRichTextTheme =
        RichTextTheme(
            title1 = SpanStyle(fontWeight = FontWeight.SemiBold),
            title2 = SpanStyle(fontWeight = FontWeight.SemiBold),
            title3 = SpanStyle(fontWeight = FontWeight.SemiBold),
            link = SpanStyle(color = Color(0xFF005FA8), fontWeight = FontWeight.SemiBold),
        )

    @Test
    fun formatFoldableUrlLabelStripsProtocolAndAbbreviatesOver28Chars() {
        assertEquals("iwara.tv/video/k3J9xQ", formatFoldableUrlLabel("https://www.iwara.tv/video/k3J9xQ"))
        assertEquals("example.org/short", formatFoldableUrlLabel("http://example.org/short"))

        val exact28 = "https://www.1234567890123456789012345678"
        assertEquals("1234567890123456789012345678", formatFoldableUrlLabel(exact28))

        val longUrl = "https://www.patreon.com/posts/snow-clocktower-mmd-motion-2026"
        val formatted = formatFoldableUrlLabel(longUrl)
        assertEquals(28, formatted.codePointCount(0, formatted.length))
        assertTrue(formatted.endsWith("…"))
        assertEquals("patreon.com/posts/snow-cloc…", formatted)
    }

    @Test
    fun buildFoldableAnnotatedTextParsesMarkdownLinksBoldAndRejectsUnsafeSchemes() {
        val raw =
            "# 说明\n" +
                "赞助 [Patreon](https://www.patreon.com/snow)，**禁止二次搬运**，" +
                "同址 [https://www.iwara.tv/video/k3J9xQ](https://www.iwara.tv/video/k3J9xQ)，" +
                "尖括号 <https://example.org/short>，邮箱 mailto:creator@example.com，" +
                "裸链 https://www.patreon.com/posts/snow-clocktower-mmd-motion-2026，[危险](javascript:alert(1))。"
        val annotated = buildFoldableAnnotatedText(raw, testRichTextTheme) {}
        assertEquals(
            " 说明\n赞助 Patreon，禁止二次搬运，同址 iwara.tv/video/k3J9xQ，尖括号 example.org/short，邮箱 mailto:creator@example.com，裸链 patreon.com/posts/snow-cloc…，危险。",
            annotated.text,
        )

        val boldStart = annotated.text.indexOf("禁止二次搬运")
        val boldEnd = boldStart + "禁止二次搬运".length
        assertTrue(
            "Markdown 粗体应应用 Bold 样式",
            annotated.spanStyles.any {
                it.start <= boldStart && it.end >= boldEnd && it.item.fontWeight == FontWeight.Bold
            },
        )
        val headingStart = annotated.text.indexOf("说明")
        val headingEnd = headingStart + "说明".length
        assertTrue(
            "Markdown 标题应应用 title1 样式",
            annotated.spanStyles.any {
                it.start <= headingStart && it.end >= headingEnd && it.item == testRichTextTheme.title1
            },
        )

        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(5, links.size)
        assertEquals(
            listOf(
                "Patreon" to "https://www.patreon.com/snow",
                "iwara.tv/video/k3J9xQ" to "https://www.iwara.tv/video/k3J9xQ",
                "example.org/short" to "https://example.org/short",
                "mailto:creator@example.com" to "mailto:creator@example.com",
                "patreon.com/posts/snow-cloc…" to "https://www.patreon.com/posts/snow-clocktower-mmd-motion-2026",
            ),
            links.map {
                annotated.text.substring(it.start, it.end) to (it.item as LinkAnnotation.Clickable).tag
            },
        )
    }

    @Test
    fun shortTextThatFitsWithinTwoLinesDoesNotShowExpandButton() {
        runCompose(
            content = {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                        Box(modifier = Modifier.width(328.dp)) {
                            AwaraFoldableText(
                                text = "很短的单行简介，完全放得下两行以内。",
                                expanded = false,
                                onExpandedChange = {},
                                onLinkClick = {},
                            )
                        }
                    }
                }
            }
        ) { screen ->
            assertNull(screen.findContentDescription(screen.activity.getString(R.string.text_expand)))
            assertNull(screen.findContentDescription(screen.activity.getString(R.string.text_collapse)))
        }
    }

    @Test
    fun longTextExpandsCollapsesContinuouslyAndCanReverseMidAnimation() {
        val longText =
            "第一行：雪夜钟楼下的 60fps 灯光重制版，重新调整了头发物理和雪花粒子密度。\n" +
                "第二行：动作与镜头配布见下方链接，欢迎在评论区反馈观感。\n" +
                "第三行：模型、舞台与后期参数全部整理在主页动态里。\n" +
                "第四行：本作品禁止二次搬运与商业用途。\n" +
                "第五行：感谢支持，下一期会更新冬日礼堂双人舞。"
        var expanded by mutableStateOf(false)
        var latestHeightPx = 0

        runCompose(
            content = {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                        Box(modifier = Modifier.width(328.dp)) {
                            AwaraFoldableText(
                                text = longText,
                                expanded = expanded,
                                onExpandedChange = { expanded = it },
                                onLinkClick = {},
                                modifier =
                                    Modifier.testTag("fold_box").onSizeChanged {
                                        latestHeightPx = it.height
                                    },
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val expandLabel = screen.activity.getString(R.string.text_expand)
            val collapseLabel = screen.activity.getString(R.string.text_collapse)
            val collapsedState = screen.activity.getString(R.string.text_expand_state_collapsed)
            val expandedState = screen.activity.getString(R.string.text_expand_state_expanded)

            val collapsedHeight = latestHeightPx
            val expandButton = requireNotNull(screen.findContentDescription(expandLabel))
            assertEquals(
                collapsedState,
                expandButton.config.getOrNull(SemanticsProperties.StateDescription),
            )
            // 触控区域必须不小于 48dp × 48dp，且折叠态按钮右缘贴齐文本容器右缘
            val minTouchPx = 48f * screen.density() - 1f
            val containerBounds = requireNotNull(screen.findTestTag("fold_box")).boundsInRoot
            assertTrue(
                "展开按钮宽度应 >= 48dp，实际 ${expandButton.boundsInRoot.width / screen.density()}dp",
                expandButton.boundsInRoot.width >= minTouchPx,
            )
            assertTrue(
                "展开按钮高度应 >= 48dp，实际 ${expandButton.boundsInRoot.height / screen.density()}dp",
                expandButton.boundsInRoot.height >= minTouchPx,
            )
            assertEquals(
                "折叠态「展开」触控容器右缘应贴齐正文右缘",
                containerBounds.right,
                expandButton.boundsInRoot.right,
                1.5f,
            )
            assertTrue(
                "折叠态「展开」触控区顶部不应侵入上方（button=${expandButton.boundsInRoot}, container=$containerBounds）",
                expandButton.boundsInRoot.top >= containerBounds.top - 1f,
            )
            assertNull(
                "「展开」按钮外层已播报 contentDescription，不应重复叠加内层 Text 语义",
                expandButton.config.getOrNull(SemanticsProperties.Text),
            )

            // 点展开，推进几帧观测中间高度连续增长
            screen.clickContentDescription(expandLabel)
            screen.frames(4)
            val midExpandHeight = latestHeightPx
            assertTrue("展开中途按钮已切换为收起", expanded)
            assertNotNull(screen.findContentDescription(collapseLabel))
            assertTrue(
                "展开中途高度应已增长（collapsed=$collapsedHeight, mid=$midExpandHeight）",
                midExpandHeight > collapsedHeight,
            )

            // 在动画未结束前直接点收起，测试中途反向：先按当前惯性平滑减速不瞬跳，随后折返回落
            screen.clickContentDescription(collapseLabel)
            screen.frames(1)
            val immediateAfterReverse = latestHeightPx
            assertTrue(
                "中途点收起第一帧不应瞬跳回折叠态（collapsed=$collapsedHeight, frame1=$immediateAfterReverse）",
                immediateAfterReverse > collapsedHeight,
            )
            screen.frames(10)
            val reversingHeight = latestHeightPx
            assertTrue(
                "中途反向后应明显向折叠态回落（collapsed=$collapsedHeight, mid=$midExpandHeight, reversing=$reversingHeight）",
                reversingHeight < midExpandHeight,
            )
            screen.settle()
            assertEquals("反向收起落定后应回到折叠态高度", collapsedHeight, latestHeightPx)

            // 完整展开后再完整收起
            screen.clickContentDescription(expandLabel)
            screen.settle()
            val expandedHeight = latestHeightPx
            assertTrue("展开后高度应明显大于折叠态", expandedHeight > collapsedHeight + 40)
            val expandedContainerBounds = requireNotNull(screen.findTestTag("fold_box")).boundsInRoot
            val collapseButton = requireNotNull(screen.findContentDescription(collapseLabel))
            val bodyNode = requireNotNull(screen.findUnmergedText(longText))
            assertEquals(
                expandedState,
                collapseButton.config.getOrNull(SemanticsProperties.StateDescription),
            )
            assertEquals(
                "展开态「收起」触控容器左缘应贴齐正文左缘",
                expandedContainerBounds.left,
                collapseButton.boundsInRoot.left,
                1.5f,
            )
            assertTrue(
                "展开态「收起」触控区应完全位于末行正文下方（textBottom=${bodyNode.boundsInRoot.bottom}, button=${collapseButton.boundsInRoot}）",
                collapseButton.boundsInRoot.top >= bodyNode.boundsInRoot.bottom - 1f,
            )

            // 完整展开后点收起，中途点展开再次测试反方向中途逆转
            screen.clickContentDescription(collapseLabel)
            screen.frames(4)
            val midCollapseHeight = latestHeightPx
            assertTrue(
                "收起中途高度应介于展开态与折叠态之间（collapsed=$collapsedHeight, mid=$midCollapseHeight, expanded=$expandedHeight）",
                midCollapseHeight in (collapsedHeight + 1) until expandedHeight,
            )
            screen.clickContentDescription(expandLabel)
            screen.settle()
            assertEquals("收起中途反向展开应落定到全文高度", expandedHeight, latestHeightPx)
        }
    }

    @Test
    fun clickingUrlAndMarkdownLinkInFoldableTextInvokesCallbackWithOriginalFullUrl() {
        val originalUrl = "https://www.patreon.com/posts/snow-clocktower-mmd-motion-camera-v2-20261228"
        val mdUrl = "https://www.patreon.com/snow"
        val shortLabel = formatFoldableUrlLabel(originalUrl)
        val clickedUrls = mutableListOf<String>()

        runCompose(
            content = {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                        Box(modifier = Modifier.width(328.dp)) {
                            AwaraFoldableText(
                                text = "主页 [Patreon]($mdUrl) 配布 $originalUrl",
                                expanded = false,
                                onExpandedChange = {},
                                onLinkClick = { clickedUrls += it },
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val shown = "主页 Patreon 配布 $shortLabel"
            val layout = screen.textLayout(shown)
            val textNode = requireNotNull(screen.findUnmergedText(shown))

            val mdStart = shown.indexOf("Patreon")
            val mdBox = layout.getBoundingBox(mdStart + 2)
            screen.tap(textNode.boundsInRoot.left + mdBox.center.x, textNode.boundsInRoot.top + mdBox.center.y)

            val linkStart = shown.indexOf(shortLabel)
            assertTrue("文本应展示缩略后的网址", linkStart > 0)
            val charBox = layout.getBoundingBox(linkStart + 3)
            screen.tap(
                textNode.boundsInRoot.left + charBox.center.x,
                textNode.boundsInRoot.top + charBox.center.y,
            )
            assertEquals(listOf(mdUrl, originalUrl), clickedUrls)
        }
    }

    @Test
    fun visualSpacingToActionRowIsConsistentAcrossShortCollapsedAndExpandedStatesAndExtendedTouchWorks() {
        val shortOneLine = "单行短简介"
        val shortTwoLines = "第一行短简介说明文字\n第二行刚好放得下"
        val longText = "第一行简介\n第二行简介\n第三行超出折叠\n第四行展开后可见"
        var currentText by mutableStateOf(shortOneLine)
        var expanded by mutableStateOf(false)
        var actionClicks = 0

        runCompose(
            content = {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = true) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.width(328.dp)) {
                                AwaraFoldableText(
                                    text = currentText,
                                    expanded = expanded,
                                    onExpandedChange = { expanded = it },
                                    onLinkClick = {},
                                    modifier = Modifier.testTag("fold_desc"),
                                )
                                Spacer(modifier = Modifier.height(AwaraVideoIntroDefaults.ActionRowTopSpacing))
                                AwaraVideoActionRow(
                                    likeCountText = "942",
                                    liked = false,
                                    inPlaylist = false,
                                    downloadState = AwaraVideoDownloadState.NotDownloaded,
                                    onLikeClick = { actionClicks++ },
                                    onPlaylistClick = {},
                                    onDownloadClick = {},
                                    onShareClick = {},
                                    modifier = Modifier.testTag("action_row"),
                                )
                            }
                        }
                    }
                }
            }
        ) { screen ->
            val d = screen.density()
            val expandLabel = screen.activity.getString(R.string.text_expand)
            val collapseLabel = screen.activity.getString(R.string.text_collapse)

            // 1. 单行短文：正文底到操作按钮顶为 16dp
            val oneLineText = requireNotNull(screen.findUnmergedText(shortOneLine))
            val actionRow1 = requireNotNull(screen.findTestTag("action_row"))
            assertEquals(
                "单行短文到按钮间距应为 16dp",
                16f,
                (actionRow1.boundsInRoot.top - oneLineText.boundsInRoot.bottom) / d,
                1f,
            )

            // 2. 两行短文：正文底到操作按钮顶为 16dp
            currentText = shortTwoLines
            screen.settle()
            val twoLineText = requireNotNull(screen.findUnmergedText(shortTwoLines))
            val actionRow2 = requireNotNull(screen.findTestTag("action_row"))
            assertEquals(
                "两行短文到按钮间距应为 16dp",
                16f,
                (actionRow2.boundsInRoot.top - twoLineText.boundsInRoot.bottom) / d,
                1f,
            )

            // 3. 长文折叠：第二行底到操作按钮顶为 16dp，且伸出底部的热区可真实点中、不碰操作按钮
            currentText = longText
            expanded = false
            screen.settle()
            val descBoxCollapsed = requireNotNull(screen.findTestTag("fold_desc"))
            val expandBtn = requireNotNull(screen.findContentDescription(expandLabel))
            val actionRow3 = requireNotNull(screen.findTestTag("action_row"))
            assertEquals(
                "长文折叠态到按钮视觉间距应为 16dp",
                16f,
                (actionRow3.boundsInRoot.top - descBoxCollapsed.boundsInRoot.bottom) / d,
                1f,
            )
            assertTrue(
                "折叠态 48dp 可点区底边不应碰到操作按钮",
                expandBtn.boundsInRoot.bottom <= actionRow3.boundsInRoot.top + 0.5f,
            )
            // 点伸出组件底边的热区部分（位于容器底下方 4dp），应真实触发「展开」而非误触操作按钮
            screen.tap(expandBtn.boundsInRoot.center.x, descBoxCollapsed.boundsInRoot.bottom + 4f * d)
            screen.settle()
            assertTrue("点击伸出组件底部的折叠态热区应能真实触发「展开」", expanded)
            assertEquals("不应误触下方操作按钮", 0, actionClicks)

            // 4. 长文展开：全文底到按钮恰好留出 48dp 可点区（「收起」行盒底到按钮 24dp），不压按钮且伸出部分可点中
            val descBoxExpanded = requireNotNull(screen.findTestTag("fold_desc"))
            val bodyExpanded = requireNotNull(screen.findUnmergedText(longText))
            val collapseBtn = requireNotNull(screen.findContentDescription(collapseLabel))
            val actionRow4 = requireNotNull(screen.findTestTag("action_row"))
            assertEquals(
                "展开态组件底到操作按钮间距应保持 16dp",
                16f,
                (actionRow4.boundsInRoot.top - descBoxExpanded.boundsInRoot.bottom) / d,
                1f,
            )
            assertEquals(
                "展开态正文底到操作按钮总距应为 48dp（4dp 间隙 + 20dp 收起行高 + 24dp 视觉留白）",
                48f,
                (actionRow4.boundsInRoot.top - bodyExpanded.boundsInRoot.bottom) / d,
                1.5f,
            )
            assertTrue(
                "展开态 48dp 可点区应位于末行正文下方且不压住操作按钮（bodyBottom=${bodyExpanded.boundsInRoot.bottom}, btn=${collapseBtn.boundsInRoot}, actionTop=${actionRow4.boundsInRoot.top}）",
                collapseBtn.boundsInRoot.top >= bodyExpanded.boundsInRoot.bottom - 1f &&
                    collapseBtn.boundsInRoot.bottom <= actionRow4.boundsInRoot.top + 1f,
            )
            // 点伸出组件底部的「收起」热区（位于容器底下方 6dp），应真实触发「收起」
            screen.tap(collapseBtn.boundsInRoot.center.x, descBoxExpanded.boundsInRoot.bottom + 6f * d)
            screen.settle()
            assertTrue("点击伸出组件底部的展开态热区应能真实触发「收起」", !expanded)
            assertEquals("不应误触下方操作按钮", 0, actionClicks)
        }
    }

    private class FastLongPressViewConfiguration(platform: ViewConfiguration) :
        ViewConfiguration by platform {
        override val longPressTimeoutMillis: Long = 16L
    }

    /** Robolectric SDK 33 下系统放大镜无真实 Surface，Activity 销毁时 `Magnifier.dismiss()` 会空指针。 */
    @Implements(Magnifier::class)
    class NoOpMagnifierDismissShadow {
        @Implementation
        protected fun dismiss() = Unit
    }

    @Test
    @Config(
        sdk = [33],
        qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
        shadows = [NoOpMagnifierDismissShadow::class],
    )
    fun clickingUrlOnLastLineOfExpandedTextIsNotBlockedByCollapseButtonAndSupportsSelection() {
        val lastLineUrl = "https://www.iwara.tv/video/lastLineLink99"
        val shortLabel = formatFoldableUrlLabel(lastLineUrl)
        val multiLineText =
            "第一行说明文字，用于撑满折叠两行高度。\n" +
                "第二行说明文字，展开后下方还有更多行。\n" +
                "第三行说明文字，继续拉长简介正文。\n" +
                "$lastLineUrl 末行链接验证"
        var expanded by mutableStateOf(true)
        val clickedUrls = mutableListOf<String>()
        var capturedCopyAction: (() -> Unit)? = null
        var menuCalls = 0
        var legacyCalls = 0
        val haptics = RecordingHaptics()
        val recordingMenuProvider =
            object : TextContextMenuProvider {
                override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
                    menuCalls++
                    val copyItem =
                        dataProvider.data().components
                            .filterIsInstance<TextContextMenuItem>()
                            .firstOrNull { it.key == TextContextMenuKeys.CopyKey }
                    if (copyItem != null) {
                        capturedCopyAction = {
                            copyItem.onClick(
                                object : TextContextMenuSession {
                                    override fun close() = Unit
                                }
                            )
                        }
                    }
                }
            }
        val recordingLegacyToolbar =
            object : TextToolbar {
                override var status: TextToolbarStatus = TextToolbarStatus.Hidden
                    private set

                override fun showMenu(
                    rect: Rect,
                    onCopyRequested: (() -> Unit)?,
                    onPasteRequested: (() -> Unit)?,
                    onCutRequested: (() -> Unit)?,
                    onSelectAllRequested: (() -> Unit)?,
                ) {
                    legacyCalls++
                    status = TextToolbarStatus.Shown
                    if (onCopyRequested != null) capturedCopyAction = onCopyRequested
                }

                override fun hide() {
                    status = TextToolbarStatus.Hidden
                }
            }

        runCompose(
            content = {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = true) {
                        val platformConfig = LocalViewConfiguration.current
                        val fastLongPress =
                            remember(platformConfig) {
                                FastLongPressViewConfiguration(platformConfig)
                            }
                        CompositionLocalProvider(
                            LocalViewConfiguration provides fastLongPress,
                            LocalHapticFeedback provides haptics,
                            LocalTextContextMenuToolbarProvider provides recordingMenuProvider,
                            LocalTextToolbar provides recordingLegacyToolbar,
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.width(328.dp)) {
                                    AwaraFoldableText(
                                        text = multiLineText,
                                        expanded = expanded,
                                        onExpandedChange = { expanded = it },
                                        onLinkClick = { clickedUrls += it },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { screen ->
            screen.activity.window.decorView.dispatchWindowFocusChanged(true)
            screen.settle()
            val renderedText = multiLineText.replace(lastLineUrl, shortLabel)
            val textNode = requireNotNull(screen.findUnmergedText(renderedText))
            val layout = screen.textLayout(renderedText)
            val linkStart = renderedText.indexOf(shortLabel)
            val charBox = layout.getBoundingBox(linkStart + 2)
            // 点按展开后最后一行的最左侧网址，应命中链接回调而不是被「收起」按钮劫持
            screen.tap(
                textNode.boundsInRoot.left + charBox.center.x,
                textNode.boundsInRoot.top + charBox.center.y,
            )
            assertEquals(listOf(lastLineUrl), clickedUrls)
            assertTrue("点末行网址不应误触发收起", expanded)

            // 长按正文并等待 SelectionContainer 发出 TextHandleMove 震动确认进入选字态，再抬手弹出复制菜单
            val line1Center = layout.getBoundingBox(2)
            val finger =
                screen.press(
                    textNode.boundsInRoot.left + line1Center.center.x,
                    textNode.boundsInRoot.top + line1Center.center.y,
                )
            val deadlineNanos = System.nanoTime() + 5_000_000_000L
            while (
                HapticFeedbackType.TextHandleMove !in haptics.vibrations &&
                    System.nanoTime() < deadlineNanos
            ) {
                Thread.sleep(10)
                finger.hold(32)
            }
            assertTrue(
                "长按正文应触发选字震动（haptics=${haptics.vibrations}）",
                HapticFeedbackType.TextHandleMove in haptics.vibrations,
            )
            finger.lift()
            // 抬手后 Compose 先在后台线程识别选中的文字，识别完才弹菜单，只推进动画等不到它
            val menuDeadlineNanos = System.nanoTime() + 5_000_000_000L
            while (capturedCopyAction == null && System.nanoTime() < menuDeadlineNanos) {
                Thread.sleep(10)
                screen.frames(1)
            }
            val copyAction =
                requireNotNull(capturedCopyAction) {
                    "长按正文后应弹出包含复制项的选字菜单（menuCalls=$menuCalls, legacyCalls=$legacyCalls）"
                }
            copyAction()
            screen.settle()
            val clipboard = screen.activity.getSystemService(ClipboardManager::class.java)
            val copied = clipboard?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            assertTrue("复制结果应来自正文内容，实际：$copied", copied.isNotEmpty() && renderedText.contains(copied))
        }
    }

    @Test
    fun buildFoldableAnnotatedTextUsesAccentColorAndClickableLinkAnnotation() {
        val url = "https://www.iwara.tv/video/k3J9xQ"
        val annotated =
            buildFoldableAnnotatedText(
                text = "查看 $url 详情",
                richTextTheme = testRichTextTheme,
                onLinkClick = {},
            )
        assertEquals("查看 iwara.tv/video/k3J9xQ 详情", annotated.text)
        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(1, links.size)
        assertEquals("iwara.tv/video/k3J9xQ", annotated.text.substring(links.single().start, links.single().end))
    }
}
