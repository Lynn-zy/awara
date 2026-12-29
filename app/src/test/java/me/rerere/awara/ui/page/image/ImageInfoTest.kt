package me.rerere.awara.ui.page.image

import android.os.Looper
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import java.io.IOException
import java.time.Instant
import kotlin.math.abs
import me.rerere.awara.ui.style.ComposeTestScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DESCRIPTION = "这组图的简介"

/** 图片详情页的信息抽屉：收放、里面的内容、喜欢和关注。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class ImageInfoTest : ImagePageTestBase() {
    /** 收起时简介不在屏幕上，读屏读不到，里面的链接也点不到 */
    private fun ComposeTestScreen.showsDescription() =
        findText(DESCRIPTION)?.layoutInfo?.isPlaced == true

    private fun longText() = List(80) { "第 $it 行" }.joinToString("\n")

    @Test
    fun theSheetFollowsTheFingerAndOpens() = onPage(reducedMotion = false) { screen ->
        assertTrue(!screen.showsDescription())
        val collapsed = screen.sheetTop
        val finger = screen.press(400f, collapsed + 60f)
        finger.moveTo(400f, collapsed + 20f)
        val top = screen.sheetTop
        finger.moveTo(400f, collapsed - 30f)
        assertEquals("手指走 50，抽屉也走 50", top - 50f, screen.sheetTop, 1f)
        finger.moveTo(400f, collapsed - 100f)
        finger.lift()
        screen.settle()
        assertTrue(screen.showsDescription())
        assertEquals("整个露出来，贴着屏幕底边", 1720f, screen.sheetBottom(), 1f)
    }

    private fun ComposeTestScreen.sheetBottom() =
        requireNotNull(findTestTag(IMAGE_INFO_SHEET_TEST_TAG)).boundsInRoot.bottom

    @Test
    fun aShortFlickIsEnough() = onPage(reducedMotion = false) { screen ->
        val collapsed = screen.sheetTop
        screen.press(400f, collapsed + 60f).apply { moveTo(400f, collapsed, steps = 3) }.liftAt(400f, collapsed - 20f)
        screen.settle()
        assertTrue(screen.showsDescription())
        val expanded = screen.sheetTop
        screen.press(400f, expanded + 20f).apply { moveTo(400f, expanded + 80f, steps = 3) }.liftAt(400f, expanded + 100f)
        screen.settle()
        assertEquals(collapsed, screen.sheetTop, 1f)
    }

    /** 正在展开时往下拽，从当时的位置接着走，不跳 */
    @Test
    fun aMovingSheetCanBeCaughtAndTurnedAround() = onPage(reducedMotion = false) { screen ->
        val collapsed = screen.sheetTop
        screen.clickContentDescription(SHEET)
        screen.frames(4)
        val halfway = screen.sheetTop
        assertTrue("在半路 $halfway", halfway < collapsed)
        val finger = screen.press(400f, halfway + 30f)
        assertTrue("按住就停", abs(screen.sheetTop - halfway) < 40f)
        var last = screen.sheetTop
        finger.moveTo(400f, halfway + 200f) {
            assertTrue("跳了 ${screen.sheetTop - last}", abs(screen.sheetTop - last) < 40f)
            last = screen.sheetTop
        }
        finger.lift()
        screen.settle()
        assertEquals(collapsed, screen.sheetTop, 1f)
    }

    @Test
    fun backClosesTheSheetBeforeLeaving() = onPage { screen ->
        router.navigate("login")
        screen.settle()
        screen.clickContentDescription(SHEET)
        screen.settle()
        assertTrue(screen.showsDescription())
        screen.activity.onBackPressedDispatcher.onBackPressed()
        screen.settle()
        assertTrue(!screen.showsDescription())
        assertEquals("login", destination().first)
        screen.clickContentDescription("返回")
        screen.settle()
        assertEquals("home", destination().first)
    }

    /** 长简介在抽屉里滚。滚回顶上不接着收，松手再往下拖才收 */
    @Test
    fun aLongDescriptionScrollsBeforeTheSheetCloses() {
        image = { onlineImage().copy(body = longText()) }
        onPage(reducedMotion = false) { screen ->
            val collapsed = screen.sheetTop
            screen.clickContentDescription(SHEET)
            screen.settle()
            val expanded = screen.sheetTop
            assertTrue("图片至少露出三分之一", expanded >= 1720f * 0.35f)
            val text = { requireNotNull(screen.findText(longText())).positionInRoot.y }
            val start = text()
            screen.press(400f, 1500f).apply { moveTo(400f, 1300f) }.apply { hold(100) }.lift()
            screen.settle()
            assertTrue("文字滚了", text() < start - 100f)
            assertEquals("抽屉没动", expanded, screen.sheetTop, 1f)

            screen.press(400f, 1100f).apply { moveTo(400f, 1600f) }.apply { hold(100) }.lift()
            screen.settle()
            assertEquals("只滚回顶上", expanded, screen.sheetTop, 1f)
            assertEquals(start, text(), 1f)
            screen.press(400f, 1000f).apply { moveTo(400f, 1600f) }.lift()
            screen.settle()
            assertEquals(collapsed, screen.sheetTop, 1f)
        }
    }

    /** 屏幕宽的时候抽屉靠右，左边的图片露出来 */
    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-w800dp-h1720dp-mdpi")
    fun onAWideScreenTheSheetLeavesTheImageVisible() = onPage { screen ->
        val sheet = requireNotNull(screen.findTestTag(IMAGE_INFO_SHEET_TEST_TAG)).boundsInRoot
        assertTrue("左边露出 ${sheet.left}", sheet.left >= 800f / 3)
    }

    @Test
    fun likingShowsAtOnceAndIsTakenBackWhenItFails() {
        logIn()
        held += "likeImage"
        onPage { screen ->
            assertNotNull(screen.findText("10"))
            screen.click("喜欢")
            assertNotNull(screen.findText("11"))
            assertEquals(listOf(HapticFeedbackType.ToggleOn), haptics.vibrations)
            answer("likeImage", Unit, failure = IOException("断网"))
            screen.settle()
            assertNotNull(screen.findText("10"))
            assertNotNull(screen.findTextStartingWith("喜欢失败"))
        }
    }

    @Test
    fun followingShowsAtOnceWithoutReloading() {
        logIn()
        held += "followUser"
        onPage { screen ->
            screen.click("关注作者")
            assertNotNull(screen.findText("已关注"))
            answer("followUser", retrofit2.Response.success(Unit))
            screen.settle()
            screen.click("已关注")
            assertNotNull(screen.findText("关注作者"))
            assertEquals(listOf("getImage", "followUser", "unfollowUser"), calls)
        }
    }

    /** 自己的图不能关注自己，作者注销了也没法关注 */
    @Test
    fun followingIsHiddenWhenItMakesNoSense() {
        logIn(AUTHOR_ID)
        onPage { screen -> assertNull(screen.findText("关注作者")) }
        logIn()
        image = { onlineImage().run { copy(user = user.copy(deletedAt = Instant.EPOCH)) } }
        onPage { screen ->
            assertNull(screen.findText("关注作者"))
            assertNotNull(screen.findText("喜欢"))
        }
    }

    @Test
    fun withoutAnAccountTheButtonsLeadToLogin() = onPage { screen ->
        screen.click("喜欢")
        assertEquals("login", destination().first)
        assertEquals(listOf("getImage"), calls)
    }

    /** 点喜欢去登录，回来以后换成这个账号的喜欢和关注 */
    @Test
    fun loggingInRefreshesTheReactions() = onPage { screen ->
        assertNotNull(screen.findText("关注作者"))
        image = { onlineImage().run { copy(liked = true, user = user.copy(following = true)) } }
        logIn()
        screen.settle()
        shadowOf(Looper.getMainLooper()).idle()
        screen.settle()
        assertNotNull(screen.findText("已关注"))
    }

    @Test
    fun theAuthorAndTagsLeadToTheirPages() = onPage { screen ->
        screen.click("名字$AUTHOR_ID")
        assertEquals("user/{name}" to AUTHOR_ID, destination())
        screen.clickContentDescription(SHEET)
        screen.settle()
        screen.click("tag one")
        assertEquals("search?tag={tag}" to "tag_one", destination())
    }

    @Test
    fun anEmptyDescriptionSaysSo() {
        image = { onlineImage().copy(body = " ") }
        onPage { screen ->
            screen.clickContentDescription(SHEET)
            screen.settle()
            assertNotNull(screen.findText("作者没有填写简介"))
        }
    }
}
