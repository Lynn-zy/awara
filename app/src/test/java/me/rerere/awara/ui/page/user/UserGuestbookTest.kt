package me.rerere.awara.ui.page.user

import android.view.ViewConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.lifecycle.SavedStateHandle
import java.lang.reflect.Proxy
import java.time.Instant
import me.rerere.awara.data.dto.FriendStatusDto
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.ui.page.video.VideoPageTestBase
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 标签栏吸顶时，标签上的字离屏幕顶多远，像素 */
private const val PINNED_TAB_TOP = 113f

/** 作者主页的「留言」和视频评论用同一套，外层环境也借视频页的。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class UserGuestbookTest : VideoPageTestBase() {
    private val author = requireNotNull(onlineVideo().user)
    private val works = List(20) { onlineVideo("作品 $it").copy(id = "w$it") }
    private val requests = mutableListOf<String>()

    private val profileApi =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                _,
                method,
                _ ->
            requests += method.name
            when (method.name) {
                "getProfile" -> ProfileDto(author, null, Instant.EPOCH, null)
                "getProfileComments" -> Pager(comments.size, 32, 0, comments)
                "getFriendStatus" -> FriendStatusDto("none")
                "getVideoList" -> Pager(works.size, 32, 0, works)
                else -> Pager<Any>(0, 32, 0, emptyList())
            }
        } as IwaraAPI

    private fun authorPage() =
        UserVM(
            SavedStateHandle(mapOf("id" to author.username)),
            UserRepo(profileApi),
            MediaRepo(OkHttpClient(), profileApi),
            CommentRepo(profileApi),
            UserBlocker(blocklist, UserRepo(profileApi)),
            browseMode,
        )

    /** 主动进到黑名单里的人的主页，他自己写的留言照常显示，别的黑名单里的人的不显示 */
    @Test
    fun theHostsOwnMessagesAreShownEvenWhenBlocked() {
        comments =
            listOf(comment("c1", "主页主人写的").copy(user = author), comment("c2", "路人写的", author = "x"))
        blocklist.block(author)
        blocklist.block(requireNotNull(comments[1].user))
        val vm = authorPage()
        waitUntil({ "留言没加载出来" }) { vm.comments.feed.items.isNotEmpty() }
        runCompose(content = { Themed { UserPage(vm) } }) { screen ->
            screen.settle()
            screen.clickText("留言")
            screen.settle()
            assertNotNull(screen.findText("主页主人写的"))
            assertNull(screen.findText("路人写的"))
        }
    }

    /** 打开作者主页的 [tab]，先往上推到标签栏吸顶、列表还在开头 */
    private fun onPinnedTab(tab: String, check: (ComposeTestScreen) -> Unit) {
        comments = List(30) { comment("c$it", "留言 $it", author = "c$it") }
        logIn()
        val vm = authorPage()
        waitUntil({ "主页没加载出来" }) { vm.comments.feed.items.isNotEmpty() }
        runCompose(content = { Themed { UserPage(vm) } }) { screen ->
            screen.settle()
            screen.clickText(tab)
            screen.settle()
            // 推得正好，多推列表就会跟着滚走
            val slop = ViewConfiguration.get(screen.activity).scaledTouchSlop.toFloat()
            screen.press(400f, 1500f).run {
                moveTo(400f, 1500f - (screen.tabTop(tab) - PINNED_TAB_TOP) - slop)
                hold(200)
                lift()
            }
            screen.settle()
            assertEquals("推上去了", PINNED_TAB_TOP, screen.tabTop(tab), 1f)
            check(screen)
        }
    }

    private fun ComposeTestScreen.tabTop(tab: String) =
        requireNotNull(findText(tab)).boundsInRoot.top

    /** 慢慢往下拉：先出头图，这时不刷新；头图全露出来了还往下拉，才刷新 */
    private fun pullsTheHeaderOutFirst(tab: String, request: String) = onPinnedTab(tab) { screen ->
        fun count() = requests.count { it == request }
        val before = count()
        screen.press(400f, 700f).run {
            moveTo(400f, 900f)
            hold(200)
            assertEquals("头图跟着手指，只差触摸阈值", PINNED_TAB_TOP + 200f, screen.tabTop(tab), 40f)
            lift()
        }
        screen.settle()
        assertEquals("还没拉到底，不刷新", before, count())

        screen.press(400f, 800f).run {
            moveTo(400f, 1710f)
            hold(200)
            lift()
        }
        screen.settle()
        assertEquals(before + 1, count())
    }

    @Test
    fun pullingTheGuestbookDownBringsTheHeaderBackFirst() =
        pullsTheHeaderOutFirst("留言", "getProfileComments")

    @Test
    fun pullingTheWorksDownBringsTheHeaderBackFirst() =
        pullsTheHeaderOutFirst("视频", "getVideoList")

    /** 换到没有内容的标签，往下拉照样先出头图 */
    @Test
    fun emptyTabsBringTheHeaderBackToo() = onPinnedTab("视频") { screen ->
        screen.clickText("图片")
        screen.settle()
        val before = requests.size
        screen.press(400f, 700f).run {
            moveTo(400f, 900f)
            hold(200)
            lift()
        }
        assertEquals(PINNED_TAB_TOP + 200f, screen.tabTop("图片"), 40f)
        assertEquals(before, requests.size)
    }

    /** 快速一甩，松手后头图接着出来，和慢慢拉是同一个结果，也不刷新 */
    @Test
    fun aFlickBringsTheHeaderBackToo() = onPinnedTab("留言") { screen ->
        val before = requests.size
        screen.press(400f, 700f).run {
            moveTo(400f, 860f, steps = 4)
            lift()
        }
        screen.settle()
        assertTrue("松手后还在走，到了 ${screen.tabTop("留言")}", screen.tabTop("留言") > PINNED_TAB_TOP + 300f)
        assertEquals(before, requests.size)
    }

    /** 头图和资料占了大半屏，开始写留言时收起来，不然键盘上面只剩头图 */
    @Test
    fun writingInTheGuestbookPutsTheProfileAway() {
        comments = List(30) { comment("c$it", "留言 $it", author = "c$it") }
        logIn()
        val vm = authorPage()
        waitUntil({ "留言没加载出来" }) { vm.comments.feed.items.isNotEmpty() }
        runCompose(content = { Themed { UserPage(vm) } }) { screen ->
            screen.settle()
            screen.clickText("留言")
            screen.settle()
            fun top() = requireNotNull(screen.findText("30 条留言")).boundsInRoot.top
            val before = top()
            val field =
                screen.accessibilityFocusNodes().first { SemanticsProperties.EditableText in it.config }
            screen.tap(field.boundsInRoot.center.x, field.boundsInRoot.center.y)
            screen.showKeyboard(true)
            assertTrue("$before → ${top()}", top() < before - 400f)
        }
    }
}
