package me.rerere.awara.ui.page.image

import android.os.Looper
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.graphics.Insets
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.iwara.ImageFeed
import me.rerere.awara.ui.component.iwara.PagedFeedState
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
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

    private fun ComposeTestScreen.likeButton() = requireNotNull(findContentDescription("喜欢"))

    private fun ComposeTestScreen.isLiked() =
        likeButton().config.getOrNull(SemanticsProperties.Selected) == true

    private fun ComposeTestScreen.clickLike() {
        clickContentDescription("喜欢")
        settle()
    }

    private fun ComposeTestScreen.clickFollow() {
        clickContentDescription("关注")
        settle()
    }

    private fun ComposeTestScreen.isFollowing() =
        findContentDescription("关注")?.config?.getOrNull(SemanticsProperties.StateDescription) == "已关注"

    /** 三天前发布的图片，标题下面那一行的字：几项之间只空开，不用「·」 */
    private fun facts(likes: Int) = "3 天前\u2003浏览 1.2K\u2003喜欢 $likes"

    @Test
    fun likingShowsAtOnceAndIsTakenBackWhenItFails() {
        logIn()
        val threeDaysAgo = Instant.now() - Duration.ofHours(3 * 24 + 1)
        image = { onlineImage().copy(createdAt = threeDaysAgo) }
        held += "likeImage"
        onPage { screen ->
            assertNotNull(screen.findText(facts(likes = 10)))
            assertTrue(!screen.isLiked())
            screen.clickLike()
            assertNotNull(screen.findText(facts(likes = 11)))
            assertTrue("读屏要说出已经喜欢了", screen.isLiked())
            assertEquals(listOf(HapticFeedbackType.ToggleOn), haptics.vibrations)
            answer("likeImage", Unit, failure = IOException("断网"))
            screen.settle()
            assertNotNull(screen.findText(facts(likes = 10)))
            assertNotNull(screen.findTextStartingWith("喜欢失败"))
        }
    }

    /** 详情接口给的数字能旧几个小时，刚发布的图片一直是 0 和 1 */
    @Test
    fun theCountsAreNotTheStaleOnesFromTheDetails() {
        logIn()
        image = { onlineImage().copy(liked = true, numLikes = 0, numViews = 1) }
        authorImages = listOf(onlineImage().copy(liked = true, numLikes = 3, numViews = 81))
        likeTotal = 5
        onPage { screen ->
            assertNotNull(screen.findTextContaining("浏览 81\u2003喜欢 5"))
            screen.clickLike()
            assertNotNull("5 里有自己一个", screen.findTextContaining("喜欢 4"))
        }
        failing += "getImageLikes"
        onPage { assertNotNull("名单拿不到就用列表里的", it.findTextContaining("浏览 81\u2003喜欢 3")) }
    }

    /** 列表里的作品是点之前拿到的，退回去要已经变了 */
    @Test
    fun whatWasLikedHereShowsInTheListsToo() {
        logIn()
        onPage { it.clickLike() }
        val feed = PagedFeedState(items = listOf(onlineImage()), loadedPage = 1, uiState = UiState.Success)
        runCompose(
            content = { Themed { ImageFeed(feed, { it }, onRetry = {}, onLoadNext = {}) } }
        ) { screen ->
            assertNotNull(screen.findUnmergedContentDescription("11 人喜欢，包括你"))
        }
    }

    /** 喜欢按钮一半在抽屉外面：那一半也点得到，按住它也能把抽屉拉起来 */
    @Test
    fun theLikeButtonSitsOnTheEdgeOfTheSheetAndMovesWithIt() {
        logIn()
        onPage(reducedMotion = false) { screen ->
            val collapsed = screen.sheetTop
            val button = screen.likeButton().boundsInRoot
            assertEquals("一半在外面", collapsed, button.center.y, 1f)
            screen.press(button.center.x, button.top + 10f).lift()
            screen.settle()
            assertTrue(screen.isLiked())
            screen.press(button.center.x, button.top + 10f).apply { moveTo(button.center.x, button.top - 300f) }.lift()
            screen.settle()
            assertTrue("抽屉拉起来了", screen.showsDescription())
            assertTrue("拖动不算点", screen.isLiked())
            assertEquals("按钮跟着走", screen.sheetTop, screen.likeButton().boundsInRoot.center.y, 1f)
        }
    }

    /** 手机横过来，抽屉拉到最高，伸在上面的喜欢按钮也不压住顶栏的按钮 */
    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-w800dp-h360dp-land-xhdpi")
    fun theLikeButtonStaysBelowTheTopBarInLandscape() {
        image = { onlineImage().copy(body = longText()) }
        val vm = viewModel().settled()
        runOverlayCompose(1600, 720, content = { Themed { ImagePage(vm) } }) { screen ->
            screen.setSystemInsets(systemBars = Insets.of(0, 48, 0, 0))
            fun bounds(description: String) =
                requireNotNull(screen.findContentDescription(description)).boundsInRoot
            val collapsed = bounds("喜欢").top
            requireNotNull(screen.findContentDescription(SHEET))
                .config[SemanticsActions.OnClick].action?.invoke()
            screen.settle()
            assertTrue("拉开了", bounds("喜欢").top < collapsed)
            assertTrue("${bounds("喜欢")} ${bounds("分享")}", bounds("喜欢").top >= bounds("分享").bottom)
        }
    }

    /** 关注立刻变，粉丝数跟着变，图片信息不重新加载 */
    @Test
    fun followingShowsAtOnceWithoutReloading() {
        logIn()
        held += "followUser"
        onPage { screen ->
            assertNotNull(screen.findText("100 粉丝\u20037 个作品"))
            screen.clickFollow()
            assertTrue(screen.isFollowing())
            assertNotNull(screen.findText("101 粉丝\u20037 个作品"))
            answer("followUser", retrofit2.Response.success(Unit))
            screen.settle()
            assertNotNull("办成以后不再多加一个", screen.findText("101 粉丝\u20037 个作品"))
            screen.clickFollow()
            assertTrue(!screen.isFollowing())
            assertNotNull(screen.findText("100 粉丝\u20037 个作品"))
            assertEquals(1, calls.count { it == "getImage" })
        }
    }

    /** 拿到的粉丝数已经算上了自己，取消关注后少一个 */
    @Test
    fun unfollowingLowersTheFollowerCount() {
        logIn()
        image = { onlineImage().run { copy(user = user.copy(following = true)) } }
        onPage { screen ->
            assertNotNull(screen.findText("100 粉丝\u20037 个作品"))
            screen.clickFollow()
            assertNotNull(screen.findText("99 粉丝\u20037 个作品"))
        }
    }

    @Test
    fun aFailedCountIsLeftBlank() {
        failing += "getUserFollowers"
        onPage { screen -> assertNotNull(screen.findText("— 粉丝\u20037 个作品")) }
    }

    /** 自己的图不能关注自己，作者注销了也没法关注 */
    @Test
    fun followingIsHiddenWhenItMakesNoSense() {
        logIn(AUTHOR_ID)
        onPage { screen -> assertNull(screen.findContentDescription("关注")) }
        logIn()
        image = { onlineImage().run { copy(user = user.copy(deletedAt = Instant.EPOCH)) } }
        onPage { screen ->
            assertNull(screen.findContentDescription("关注"))
            assertNotNull(screen.findContentDescription("喜欢"))
        }
    }

    @Test
    fun withoutAnAccountTheButtonsLeadToLogin() = onPage { screen ->
        screen.clickLike()
        assertEquals("login", destination().first)
        assertTrue("likeImage" !in calls)
    }

    /** 点喜欢去登录，回来以后换成这个账号的喜欢和关注 */
    @Test
    fun loggingInRefreshesTheReactions() = onPage { screen ->
        assertTrue(!screen.isFollowing())
        image = { onlineImage().run { copy(liked = true, user = user.copy(following = true)) } }
        logIn()
        screen.settle()
        shadowOf(Looper.getMainLooper()).idle()
        screen.settle()
        assertTrue(screen.isFollowing())
        assertTrue(screen.isLiked())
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
