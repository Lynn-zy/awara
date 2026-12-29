package me.rerere.awara.ui.page.user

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
import me.rerere.awara.ui.page.video.VideoPageTestBase
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

    private val profileApi =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IwaraAPI::class.java)) {
                _,
                method,
                _ ->
            when (method.name) {
                "getProfile" -> ProfileDto(author, null, Instant.EPOCH, null)
                "getProfileComments" -> Pager(comments.size, 32, 0, comments)
                "getFriendStatus" -> FriendStatusDto("none")
                else -> Pager<Any>(0, 32, 0, emptyList())
            }
        } as IwaraAPI

    private fun authorPage() =
        UserVM(
            SavedStateHandle(mapOf("id" to author.username)),
            UserRepo(profileApi),
            MediaRepo(OkHttpClient(), profileApi),
            CommentRepo(profileApi),
            blocklist,
            browseMode,
        )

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
