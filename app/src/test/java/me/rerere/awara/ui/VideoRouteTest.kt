package me.rerere.awara.ui

import androidx.compose.material3.Text
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import me.rerere.awara.data.entity.File
import me.rerere.awara.ui.page.video.VideoPlaybackLoadTest
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 打开视频详情页时，知道宽高的带过去，不知道的也能打开。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class VideoRouteTest {
    private fun assertOpens(route: String, expected: String) {
        lateinit var navController: NavHostController
        runCompose(
            content = {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                    navController = rememberNavController()
                    PageNavHost(navController, startRoute = "home") {
                        page("home") { Text("首页") }
                        page(VIDEO_ROUTE, videoRouteArguments) { entry ->
                            val args = requireNotNull(entry.arguments)
                            Text("${args.getString("id")} ${args.getInt("width")}×${args.getInt("height")}")
                        }
                    }
                }
            },
            block = { screen ->
                navController.navigate(route)
                screen.settle()
                assertNotNull("$route 应该打开「$expected」", screen.findText(expected))
            },
        )
    }

    @Test
    fun aListedVideoBringsItsSize() {
        val file =
            File(
                id = "f1",
                mime = "video/mp4",
                name = "v.mp4",
                path = "/v",
                type = "video",
                width = 1080,
                height = 1920,
            )
        val video = VideoPlaybackLoadTest.createDummyVideo("abc").copy(file = file)
        assertOpens(video.detailRoute(), "abc 1080×1920")
    }

    @Test
    fun aVideoOfUnknownSizeStillOpens() {
        assertOpens(videoRoute("abc", width = 0, height = 0), "abc 0×0")
        assertOpens("video/abc", "abc 0×0")
    }
}
