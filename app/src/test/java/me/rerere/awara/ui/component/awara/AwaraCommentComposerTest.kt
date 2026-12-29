package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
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

/** 覆盖底部评论输入栏：多行增高与四行上限、空值/发送中状态、回复提示条与取消、未登录态与 48dp 触控区。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w360dp-h780dp-xhdpi")
class AwaraCommentComposerTest {

    @Test
    fun composerEnforcesSendStatesAndMeetsMinTouchTarget() {
        var value by mutableStateOf("")
        var sending by mutableStateOf(false)
        var sendCount = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.width(336.dp)) {
                        AwaraCommentComposer(
                            value = value,
                            onValueChange = { value = it },
                            onSend = { sendCount++ },
                            avatar = AwaraComposerAvatar(model = null, displayName = "我"),
                            sending = sending,
                            staysAboveImagePreview = false,
                        )
                    }
                }
            }
        ) { screen ->
            val minTouchPx = 48f * screen.density() - 1f
            val sendDesc = screen.activity.getString(R.string.comment_send)
            val sendNode = requireNotNull(screen.findContentDescription(sendDesc))
            assertTrue("发送按钮宽 >= 48dp", sendNode.boundsInRoot.width >= minTouchPx)
            assertTrue("发送按钮高 >= 48dp", sendNode.boundsInRoot.height >= minTouchPx)

            val fieldNode =
                screen.accessibilityFocusNodes().first {
                    SemanticsProperties.EditableText in it.config
                }
            assertTrue(
                "单行输入框触控高度 >= 48dp：${fieldNode.boundsInRoot}",
                fieldNode.boundsInRoot.height >= minTouchPx,
            )
            assertEquals(
                "输入框应声明 ImeAction.Send",
                ImeAction.Send,
                fieldNode.config.getOrNull(SemanticsProperties.ImeAction),
            )

            // 空内容与纯空白字符禁用发送按钮，真实触摸与键盘发送键均不触发回调
            assertTrue("空内容时发送按钮应标记禁用", SemanticsProperties.Disabled in sendNode.config)
            screen.tap(sendNode.boundsInRoot.center.x, sendNode.boundsInRoot.center.y)
            fieldNode.config[SemanticsActions.OnImeAction].action?.invoke()
            assertEquals(0, sendCount)

            value = "   \n  "
            screen.settle()
            val blankNode = requireNotNull(screen.findContentDescription(sendDesc))
            assertTrue("纯空白时发送按钮应标记禁用", SemanticsProperties.Disabled in blankNode.config)
            screen.tap(blankNode.boundsInRoot.center.x, blankNode.boundsInRoot.center.y)
            screen
                .accessibilityFocusNodes()
                .first { SemanticsProperties.EditableText in it.config }
                .config[SemanticsActions.OnImeAction]
                .action
                ?.invoke()
            assertEquals(0, sendCount)

            // 有内容时可点按钮或按键盘发送键提交
            value = "很棒的视频！"
            screen.settle()
            val activeNode = requireNotNull(screen.findContentDescription(sendDesc))
            assertTrue("有内容时发送按钮应启用", SemanticsProperties.Disabled !in activeNode.config)
            screen.tap(activeNode.boundsInRoot.center.x, activeNode.boundsInRoot.center.y)
            assertEquals(1, sendCount)
            screen
                .accessibilityFocusNodes()
                .first { SemanticsProperties.EditableText in it.config }
                .config[SemanticsActions.OnImeAction]
                .action
                ?.invoke()
            assertEquals("有内容时按键盘发送键应触发 onSend", 2, sendCount)

            // 发送中禁用重复提交并暴露发送中状态
            sending = true
            screen.settle()
            val sendingNode = requireNotNull(screen.findContentDescription(sendDesc))
            assertTrue("发送中按钮应禁用", SemanticsProperties.Disabled in sendingNode.config)
            assertEquals(
                screen.activity.getString(R.string.comment_composer_sending),
                sendingNode.config.getOrNull(SemanticsProperties.StateDescription),
            )
            screen.tap(sendingNode.boundsInRoot.center.x, sendingNode.boundsInRoot.center.y)
            assertEquals("发送中不应重复触发 onSend", 2, sendCount)
        }
    }

    @Test
    fun composerGrowsUpToFourLinesAndCapsHeightBeyondFourLines() {
        var text by mutableStateOf("第 1 行")
        var measuredHeight = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.width(336.dp)) {
                        AwaraCommentComposer(
                            value = text,
                            onValueChange = { text = it },
                            onSend = {},
                            avatar = AwaraComposerAvatar(model = null, displayName = "我"),
                            staysAboveImagePreview = false,
                            modifier = Modifier.onSizeChanged { measuredHeight = it.height },
                        )
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val h1 = measuredHeight

            text = "第 1 行\n第 2 行"
            screen.settle()
            val h2 = measuredHeight
            assertTrue("两行应高于单行：h1=$h1 h2=$h2", h2 > h1)

            text = "第 1 行\n第 2 行\n第 3 行\n第 4 行"
            screen.settle()
            val h4 = measuredHeight
            assertTrue("四行应高于两行：h2=$h2 h4=$h4", h4 > h2)

            text = (1..8).joinToString("\n") { "第 $it 行内容" }
            screen.settle()
            val h8 = measuredHeight
            assertEquals("超过四行高度应锁定在四行，再多在框内滚动", h4, h8)
            val fieldNode =
                screen.accessibilityFocusNodes().first {
                    SemanticsProperties.EditableText in it.config
                }
            val layouts = mutableListOf<TextLayoutResult>()
            fieldNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            assertEquals("8 行输入应完整保留全部 8 行文本", 8, layout.lineCount)
            assertTrue(
                "文本排版高度应超出四行容器高度（框内可滚）：layout=${layout.size.height} box=${fieldNode.boundsInRoot.height}",
                layout.size.height > fieldNode.boundsInRoot.height,
            )
        }
    }

    @Test
    fun replyBannerShowsAboveComposerCancelsCleanlyAndHandlesLongName() {
        var replyTarget by mutableStateOf<String?>("SuperLongReplyTargetNickname_For360dpVerification")
        var cancels = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.fillMaxSize().padding(top = 24.dp)) {
                        Box(modifier = Modifier.width(336.dp)) {
                            AwaraCommentComposer(
                                value = "",
                                onValueChange = {},
                                onSend = {},
                                replyTargetName = replyTarget,
                                onCancelReply = {
                                    cancels++
                                    replyTarget = null
                                },
                                staysAboveImagePreview = false,
                            )
                        }
                    }
                }
            }
        ) { screen ->
            screen.settle()
            val minTouchPx = 48f * screen.density() - 1f
            val cancelDesc = screen.activity.getString(R.string.comment_composer_cancel_reply)
            val cancelNode = requireNotNull(screen.findContentDescription(cancelDesc))
            assertTrue("取消回复按钮宽 >= 48dp", cancelNode.boundsInRoot.width >= minTouchPx)
            assertTrue("取消回复按钮高 >= 48dp", cancelNode.boundsInRoot.height >= minTouchPx)
            assertTrue(
                "超长用户名不应将取消按钮挤出输入栏",
                cancelNode.boundsInRoot.right <= 336f * screen.density() + 20f,
            )

            screen.clickContentDescription(cancelDesc)
            screen.settle()
            assertEquals(1, cancels)
            assertNull("取消后回复提示条应消失", screen.findContentDescription(cancelDesc))
        }
    }

    @Test
    fun loggedOutComposerSwitchesToLoginPromptAndAcceptsCustomCopy() {
        var loggedIn by mutableStateOf(false)
        var loginClicks = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.width(336.dp)) {
                        AwaraCommentComposer(
                            value = "",
                            onValueChange = {},
                            onSend = {},
                            loggedIn = loggedIn,
                            onLoginClick = {
                                loginClicks++
                                loggedIn = true
                            },
                            placeholder = "输入私信内容…",
                            staysAboveImagePreview = false,
                        )
                    }
                }
            }
        ) { screen ->
            val loginPrompt = screen.activity.getString(R.string.comment_login_to_post)
            val loginNode = requireNotNull(screen.findText(loginPrompt))
            assertTrue("登录引导按钮应完整展示且可点", loginNode.boundsInRoot.height > 0f)
            screen.clickText(loginPrompt)
            screen.settle()
            assertEquals(1, loginClicks)
            assertNull("登录后登录按钮应切换为输入栏", screen.findText(loginPrompt))
            assertNotNull("登录后应展示外部传入的自定义占位文案", screen.findText("输入私信内容…"))
        }
    }

    @Test
    fun composerRespectsMaxLengthOptionalAvatarAndDarkTheme() {
        var value by mutableStateOf("abc")
        var heightWithoutAvatar = 0
        var heightWithAvatar = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3, darkTheme = true) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.width(336.dp)) {
                            AwaraCommentComposer(
                                value = value,
                                onValueChange = { value = it },
                                onSend = {},
                                avatar = null,
                                maxLength = 5,
                                placeholder = "输入消息",
                                staysAboveImagePreview = false,
                                modifier = Modifier.onSizeChanged { heightWithoutAvatar = it.height },
                            )
                        }
                    }
                }
            }
        ) { screen ->
            screen.settle()
            assertTrue("深色主题无头像输入栏应正常测量", heightWithoutAvatar > 0)
            screen.typeText("123456789")
            screen.settle()
            assertEquals("超出 maxLength 的粘贴应截断到上限", "12345", value)
            screen.typeText("123")
            screen.settle()
            assertEquals("长度在 maxLength 以内应正常更新", "123", value)
        }

        runCompose(
            content = {
                Styled(AwaraStyle.Apple, darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.width(336.dp)) {
                            AwaraCommentComposer(
                                value = "",
                                onValueChange = {},
                                onSend = {},
                                avatar = AwaraComposerAvatar(model = null, displayName = "我"),
                                staysAboveImagePreview = false,
                                modifier = Modifier.onSizeChanged { heightWithAvatar = it.height },
                            )
                        }
                    }
                }
            }
        ) { screen ->
            screen.settle()
            assertEquals("有无头像单行输入栏高度应保持一致", heightWithoutAvatar, heightWithAvatar)
        }
    }

    @Test
    fun composerKeepsFocusDuringAndAfterSendingWhileIgnoringEdits() {
        var value by mutableStateOf("准备发送的内容")
        var sending by mutableStateOf(false)
        var sendCount = 0

        runCompose(
            content = {
                Styled(AwaraStyle.Material3) {
                    Box(modifier = Modifier.width(336.dp)) {
                        AwaraCommentComposer(
                            value = value,
                            onValueChange = { value = it },
                            onSend = {
                                sendCount++
                                sending = true
                            },
                            sending = sending,
                            staysAboveImagePreview = false,
                        )
                    }
                }
            }
        ) { screen ->
            fun fieldNode() =
                screen.accessibilityFocusNodes().first {
                    SemanticsProperties.EditableText in it.config
                }

            val initialField = fieldNode()
            screen.tap(initialField.boundsInRoot.center.x, initialField.boundsInRoot.center.y)
            screen.settle()
            assertEquals("点进输入框后应获得焦点", true, fieldNode().config.getOrNull(SemanticsProperties.Focused))

            // 点击发送进入发送中：焦点不丢失，键盘不收起，且发送中忽略输入改动与重复提交
            val sendDesc = screen.activity.getString(R.string.comment_send)
            screen.clickContentDescription(sendDesc)
            screen.settle()
            assertEquals(1, sendCount)
            assertEquals("发送中输入框仍应保持焦点", true, fieldNode().config.getOrNull(SemanticsProperties.Focused))

            screen.typeText("发送期间改动")
            screen.settle()
            assertEquals("发送中应忽略输入改动", "准备发送的内容", value)
            fieldNode().config[SemanticsActions.OnImeAction].action?.invoke()
            assertEquals("发送中按键盘发送键不应重复提交", 1, sendCount)

            // 模拟发送失败结束：焦点仍在输入框内，可直接继续修改
            sending = false
            screen.settle()
            assertEquals("发送结束后输入框仍应保持焦点", true, fieldNode().config.getOrNull(SemanticsProperties.Focused))
            screen.typeText("修改后再发")
            screen.settle()
            assertEquals("发送结束后应恢复正常输入", "修改后再发", value)
        }
    }

    @Test
    fun clampComposerInputPreservesSurrogatePairsAndAllowsShrinkingOversizedText() {
        assertEquals("12345", clampComposerInput(current = "abc", next = "123456789", maxLength = 5))
        // 索引 4 为 emoji 高代理，不能把代理对截成半个字符
        assertEquals("abcd", clampComposerInput(current = "abcd", next = "abcd\uD83D\uDE00", maxLength = 5))
        assertEquals("abcd\uD83D\uDE00", clampComposerInput(current = "", next = "abcd\uD83D\uDE00", maxLength = 6))
        // 初始已超长时允许用户退格删减
        assertEquals("123456", clampComposerInput(current = "1234567", next = "123456", maxLength = 5))
        assertFalse(clampComposerInput(current = "", next = "a\uD83D\uDE00", maxLength = 2).last().isHighSurrogate())
    }

    @Test
    fun replyBannerPreservesJapaneseAndEnglishWordOrderWithEmphasis() {
        val ja =
            buildReplyTargetBannerText(
                template = "\u0000 に返信",
                targetName = "AoiRender",
                secondaryColor = Color.Gray,
                emphasisColor = Color.Black,
            )
        assertEquals("AoiRender に返信", ja.text)
        val jaBold = ja.spanStyles.first { it.item.fontWeight == FontWeight.SemiBold }
        assertEquals("AoiRender", ja.text.substring(jaBold.start, jaBold.end))

        val en =
            buildReplyTargetBannerText(
                template = "Reply to \u0000",
                targetName = "AoiRender",
                secondaryColor = Color.Gray,
                emphasisColor = Color.Black,
            )
        assertEquals("Reply to AoiRender", en.text)
        val enBold = en.spanStyles.first { it.item.fontWeight == FontWeight.SemiBold }
        assertEquals("AoiRender", en.text.substring(enBold.start, enBold.end))
    }

    @Composable
    private fun Styled(
        style: AwaraStyle,
        darkTheme: Boolean = false,
        content: @Composable () -> Unit,
    ) = MaterialTheme {
        AwaraStyleProvider(
            style = style,
            darkTheme = darkTheme,
            reducedMotion = false,
            content = content,
        )
    }
}
