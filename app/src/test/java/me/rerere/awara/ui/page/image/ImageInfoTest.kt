package me.rerere.awara.ui.page.image

import android.os.Looper
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
        finger.hold(160)
        assertEquals("按住就停", halfway, screen.sheetTop, 1f)
        var last = screen.sheetTop
        finger.moveTo(400f, halfway + 200f) {
            assertTrue("跳了 ${screen.sheetTop - last}", abs(screen.sheetTop - last) < 40f)
            last = screen.sheetTop
        }
        finger.lift()
        screen.settle()
        assertEquals(collapsed, screen.sheetTop, 1f)
    }

    /** 按在里面的文字上也一样能抓住。没拖动就松手，接着走完 */
    @Test
    fun aMovingSheetStopsUnderAFingerOnItsText() {
        image = { onlineImage().copy(body = longText()) }
        onPage(reducedMotion = false) { screen ->
            val collapsed = screen.sheetTop
            screen.clickContentDescription(SHEET)
            screen.frames(4)
            val halfway = screen.sheetTop
            assertTrue("在半路 $halfway", halfway < collapsed)
            val finger = screen.press(400f, 1700f)
            finger.hold(160)
            assertEquals("按住就停", halfway, screen.sheetTop, 1f)
            finger.lift()
            screen.settle()
            val expanded = screen.sheetTop
            assertTrue("松手后展开到头 $expanded", expanded < halfway - 100f)

            screen.clickContentDescription(SHEET)
            screen.frames(4)
            val closing = screen.sheetTop
            var last = closing
            screen.press(400f, 1600f).apply {
                moveTo(400f, 1400f) {
                    assertTrue("跳了 ${screen.sheetTop - last}", abs(screen.sheetTop - last) < 40f)
                    last = screen.sheetTop
                }
                liftAt(400f, 1370f)
            }
            screen.settle()
            assertEquals("收到一半往上拽，又展开", expanded, screen.sheetTop, 1f)
        }
    }

    @Test
    fun aSheetPushedBackCanBePulledDownAgain() = pushBackAndPullDown(DESCRIPTION)

    /** 推回去时文字会跟着滚一点，也不能因此收不起来 */
    @Test
    fun aSheetWithLongTextPushedBackCanBePulledDownAgain() = pushBackAndPullDown(longText())

    /** 往下拖一点又推回去，手指没松开，再往下拖还能收起 */
    private fun pushBackAndPullDown(description: String) {
        image = { onlineImage().copy(body = description) }
        onPage(reducedMotion = false) { screen ->
            val collapsed = screen.sheetTop
            screen.clickContentDescription(SHEET)
            screen.settle()
            val expanded = screen.sheetTop
            screen.press(400f, 1500f).apply {
                moveTo(400f, 1620f)
                assertTrue("跟着往下", screen.sheetTop > expanded + 60f)
                moveTo(400f, 1500f)
                assertEquals("推回去了", expanded, screen.sheetTop, 1f)
                moveTo(400f, 1650f)
                assertTrue("又跟着往下", screen.sheetTop > expanded + 100f)
                liftAt(400f, 1680f)
            }
            screen.settle()
            assertEquals(collapsed, screen.sheetTop, 1f)
        }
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

    /** 还没有内容可看，拖动条点了没用，读屏也不说能展开 */
    @Test
    fun theSheetCannotOpenWhileLoading() {
        held += "getImage"
        onPage(viewModel()) { screen ->
            assertNotNull(screen.findTestTag(IMAGE_INFO_SHEET_TEST_TAG))
            assertNull(screen.grabber())
        }
    }

    /** 屏幕宽的时候抽屉靠右，左边的图片露出来 */
    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-w800dp-h1720dp-mdpi")
    fun onAWideScreenTheSheetLeavesTheImageVisible() = onPage { screen ->
        val sheet = requireNotNull(screen.findTestTag(IMAGE_INFO_SHEET_TEST_TAG)).boundsInRoot
        assertTrue("左边露出 ${sheet.left}", sheet.left >= 800f / 3)
    }

    private fun ComposeTestScreen.isSelected(text: String) =
        requireNotNull(findText(text)).config.getOrNull(SemanticsProperties.Selected) == true

    @Test
    fun likingShowsAtOnceAndIsTakenBackWhenItFails() {
        logIn()
        held += "likeImage"
        onPage { screen ->
            assertNotNull(screen.findText("10"))
            assertTrue(!screen.isSelected("喜欢"))
            screen.click("喜欢")
            assertNotNull(screen.findText("11"))
            assertTrue("读屏要说出已经喜欢了", screen.isSelected("喜欢"))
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

    /** 拉开时头像和名字变大，按在这一行哪里都能进主页 */
    @Test
    fun theAuthorGrowsWithTheSheetAndTheWholeRowIsClickable() = onPage(reducedMotion = false) { screen ->
        fun name() = requireNotNull(screen.findUnmergedText("名字$AUTHOR_ID")).boundsInRoot
        val small = name()
        val facts = { requireNotNull(screen.findUnmergedText("10")).boundsInRoot }
        assertEquals("收起时和数据排在一行", small.center.y, facts().center.y, 6f)
        val finger = screen.press(400f, screen.sheetTop + 20f)
        finger.moveTo(400f, screen.sheetTop - 100f)
        val growing = name()
        finger.moveTo(400f, 900f)
        finger.lift()
        screen.settle()
        val large = name()
        assertTrue("跟着手指变大 $small $growing $large", small.height < growing.height && growing.height < large.height)
        screen.press(700f, large.center.y).lift()
        screen.settle()
        assertEquals("user/{name}" to AUTHOR_ID, destination())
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
