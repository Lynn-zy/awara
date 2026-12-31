package me.rerere.awara.ui.page.image

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.IOException
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val LIKERS_TITLE = "谁喜欢了这组图片"

/** 图片详情里点「喜欢 N」看是谁喜欢了。名单本身怎么翻页、怎么关注，见 `VideoLikersTest`。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class ImageLikersTest : ImagePageTestBase() {
    private fun onScreen(check: (OverlayTestScreen) -> Unit) {
        val vm = viewModel().settled()
        runOverlayCompose(content = { Themed { ImagePage(vm) } }) { screen ->
            screen.settle()
            check(screen)
        }
    }

    private fun OverlayTestScreen.likeCount(count: Int): SemanticsNode =
        requireNotNull(findText("喜欢 $count")) { "没有「喜欢 $count」" }

    private fun OverlayTestScreen.tapLikeCount(count: Int) {
        val center = likeCount(count).boundsInRoot.center
        tap(center.x, center.y)
        settle()
    }

    /** 每个关注按钮现在的样子 */
    private fun OverlayTestScreen.followStates() =
        allNodes()
            .filter { "关注" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            .map { it.config.getOrNull(SemanticsProperties.StateDescription) }

    @Test
    fun theLikeCountOpensWhoLikedTheImages() {
        logIn()
        likeTotal = 21
        likers = List(21) { user("u$it") }
        onScreen { screen ->
            screen.tapLikeCount(21)
            assertNotNull(screen.findText(LIKERS_TITLE))
            assertNotNull(screen.findText("第 1 / 2 页"))
            screen.clickText("名字u0")
            screen.settle()
            assertNull("进主页时收起名单", screen.findText(LIKERS_TITLE))
            assertEquals("user/{name}" to "u0", destination())
        }
    }

    @Test
    fun withNobodyInItTheListSaysSo() {
        logIn()
        onScreen { screen ->
            screen.tapLikeCount(10)
            assertNotNull(screen.findText("暂时还没有用户喜欢这组图片"))
        }
    }

    /** 作者也喜欢了自己的图：名单里和作者卡片上是同一个关注，只发一次请求 */
    @Test
    fun followingTheAuthorInTheListAlsoChangesTheirCard() {
        logIn()
        likers = listOf(user(AUTHOR_ID))
        held += "followUser"
        onScreen { screen ->
            screen.tapLikeCount(10)
            assertEquals(listOf("未关注", "未关注"), screen.followStates())
            val inList =
                screen.allNodes().last {
                    "关注" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                }
            inList.config[SemanticsActions.OnClick].action?.invoke()
            screen.settle()
            assertEquals(listOf("已关注", "已关注"), screen.followStates())
            assertEquals(1, calls.count { it == "followUser" })
            answer("followUser", Unit, failure = IOException("断网"))
            screen.settle()
            assertEquals(listOf("未关注", "未关注"), screen.followStates())
            assertEquals(
                "名单开着，页面上的提示被挡住，名单里也要有一条",
                2,
                screen.findAllText("关注失败：断网").size,
            )
        }
    }

    /** 从这几个字开始往上拖，拉起来的是信息抽屉 */
    @Test
    fun draggingFromTheLikeCountPullsTheSheetUp() {
        logIn()
        onScreen { screen ->
            val before = screen.likeCount(10).boundsInRoot
            screen.press(before.center.x, before.center.y).apply {
                moveTo(before.center.x, before.center.y - 200f)
                lift()
            }
            screen.settle()
            assertTrue("拉起来了", screen.likeCount(10).boundsInRoot.top < before.top - 50f)
            assertNull(screen.findText(LIKERS_TITLE))
        }
    }

    @Test
    fun withoutAnAccountTheLikeCountIsOnlyText() = onScreen { screen ->
        assertTrue(SemanticsActions.OnClick !in screen.likeCount(10).config)
    }
}
