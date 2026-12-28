package me.rerere.awara.ui.component.awara

import android.content.ClipboardManager
import android.widget.Magnifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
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
    fun findFoldableUrlsStripsTrailingPunctuationAndKeepsBalancedParens() {
        val text =
            "参考 https://example.com/path_(v2)。另外见 (https://www.iwara.tv/video/abc123)，以及 http://foo.bar/test."
        val urls = findFoldableUrls(text).map { it.url }
        assertEquals(
            listOf(
                "https://example.com/path_(v2)",
                "https://www.iwara.tv/video/abc123",
                "http://foo.bar/test",
            ),
            urls,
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
                "折叠态「展开」触控区不应探出组件边界（button=${expandButton.boundsInRoot}, container=$containerBounds）",
                expandButton.boundsInRoot.top >= containerBounds.top - 1f &&
                    expandButton.boundsInRoot.bottom <= containerBounds.bottom + 1f,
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
                "展开态「收起」触控区应完全位于末行正文下方且不探出组件底部（textBottom=${bodyNode.boundsInRoot.bottom}, button=${collapseButton.boundsInRoot}, container=$expandedContainerBounds）",
                collapseButton.boundsInRoot.top >= bodyNode.boundsInRoot.bottom - 1f &&
                    collapseButton.boundsInRoot.bottom <= expandedContainerBounds.bottom + 1f,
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
    fun clickingUrlInFoldableTextInvokesCallbackWithOriginalFullUrl() {
        val originalUrl = "https://www.patreon.com/posts/snow-clocktower-mmd-motion-camera-v2-20261228"
        val shortLabel = formatFoldableUrlLabel(originalUrl)
        val clickedUrls = mutableListOf<String>()

        runCompose(
            content = {
                MaterialTheme {
                    AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                        Box(modifier = Modifier.width(328.dp)) {
                            AwaraFoldableText(
                                text = "配布地址 $originalUrl",
                                expanded = false,
                                onExpandedChange = {},
                                onLinkClick = { clickedUrls += it },
                            )
                        }
                    }
                }
            }
        ) { screen ->
            val shown = "配布地址 $shortLabel"
            val layout = screen.textLayout(shown)
            val linkStart = shown.indexOf(shortLabel)
            assertTrue("文本应展示缩略后的网址", linkStart > 0)
            val charBox = layout.getBoundingBox(linkStart + 3)
            val textNode = requireNotNull(screen.findUnmergedText(shown))
            val tapX = textNode.boundsInRoot.left + charBox.center.x
            val tapY = textNode.boundsInRoot.top + charBox.center.y
            screen.tap(tapX, tapY)
            assertEquals(listOf(originalUrl), clickedUrls)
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
            screen.settle()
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
                linkColor = Color(0xFF005FA8),
                onLinkClick = {},
            )
        assertEquals("查看 iwara.tv/video/k3J9xQ 详情", annotated.text)
        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(1, links.size)
        assertEquals("iwara.tv/video/k3J9xQ", annotated.text.substring(links.single().start, links.single().end))
    }
}
