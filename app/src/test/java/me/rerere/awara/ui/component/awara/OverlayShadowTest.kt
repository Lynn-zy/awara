package me.rerere.awara.ui.component.awara

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.media.ImageReader
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 浮层淡入淡出时，阴影要和停下来时一样伸到卡片外面，不能被切成一块直角灰底，也不能从半透明的卡片里透出来。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class OverlayShadowTest {

    @Test
    fun snackbarKeepsItsShadowWhileFading() {
        val state = AwaraSnackbarState()
        assertShadowSurvivesFading(
            show = { state.show("已保存") },
            hide = { state.dismiss() },
        ) {
            Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                AwaraSnackbarHost(state, extraBottomPadding = 160.dp)
            }
        }
    }

    @Test
    fun dropdownMenuKeepsItsShadowWhileFading() {
        var expanded by mutableStateOf(false)
        assertShadowSurvivesFading(show = { expanded = true }, hide = { expanded = false }) {
            Box(Modifier.padding(80.dp)) {
                AwaraText("排序")
                AwaraDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    item(label = "最新", onClick = {})
                    item(label = "最热", onClick = {})
                }
            }
        }
    }

    @Test
    fun alertDialogKeepsItsShadowWhileFading() {
        var visible by mutableStateOf(false)
        assertShadowSurvivesFading(show = { visible = true }, hide = { visible = false }) {
            AwaraAlertDialog(
                visible = visible,
                onDismissRequest = { visible = false },
                title = "清空历史记录",
                message = "清空后无法恢复。",
                actions = listOf(AwaraDialogAction(label = "清空", onClick = {})),
            )
        }
    }

    @Test
    fun scrollToTopButtonKeepsItsShadowWhileFading() {
        var visible by mutableStateOf(false)
        assertShadowSurvivesFading(
            show = { visible = true },
            hide = { visible = false },
            // 回顶按钮高 44–46dp，正中 22dp 是箭头图标，取 18px 既能越过底缘透影又避开图标笔画
            cardInsidePx = 18,
        ) {
            Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                AwaraScrollToTopButton(
                    visible = visible,
                    onClick = {},
                    modifier = Modifier.padding(bottom = 160.dp),
                )
            }
        }
    }

    private fun assertShadowSurvivesFading(
        show: () -> Unit,
        hide: () -> Unit,
        cardInsidePx: Int = CARD_INSIDE_PX,
        content: @Composable () -> Unit,
    ) {
        AwaraStyle.entries.forEach { style ->
            runOverlayCompose(
                content = {
                    AwaraStyleProvider(
                        style = style,
                        darkTheme = false,
                        reducedMotion = false,
                    ) {
                        Box(Modifier.fillMaxSize().background(ComposeColor(BACKDROP))) { content() }
                    }
                }
            ) { screen ->
                show()
                val entering = screen.recordBottomEdges(cardInsidePx)
                val settled = requireNotNull(entering.last()) { "$style 打开后看不到卡片" }
                assertTrue("$style 停下时应有阴影：$settled", settled.shadowHeight >= 6)
                hide()
                val leaving = screen.recordBottomEdges(cardInsidePx)

                mapOf("淡入" to entering, "淡出" to leaving).forEach { (phase, edges) ->
                    val translucent = edges.filterNotNull().filter { it.opacity(settled) in 0.4f..0.95f }
                    assertTrue("$style ${phase}没有截到半透明的画面：$edges", translucent.isNotEmpty())
                    translucent.forEach { edge ->
                        assertTrue(
                            "$style ${phase}时阴影被切掉了：$edge，停下时 $settled",
                            edge.shadowHeight >= settled.shadowHeight / 2,
                        )
                        assertTrue(
                            "$style ${phase}时卡片里透出了阴影：$edge",
                            abs(edge.card - edge.cardInside) <= 2,
                        )
                    }
                }
            }
        }
    }

    /** 逐帧记录卡片下沿，直到动画结束；卡片不在画面里的帧记为 null。 */
    private fun OverlayTestScreen.recordBottomEdges(cardInsidePx: Int): List<BottomEdge?> =
        List(MAX_ANIMATION_FRAMES) {
            frames(1)
            findBottomEdge(renderTopWindow(), cardInsidePx)
        }

    /**
     * 卡片下沿在画面正中那一列的样子。
     *
     * @property shadowHeight 卡片下面比背景暗的像素行数
     * @property card 卡片靠近下沿处的亮度
     * @property cardInside 卡片再往里一些的亮度，和 [card] 不同说明阴影透到了卡片里
     * @property backdrop 卡片周围的背景亮度
     */
    private data class BottomEdge(
        val shadowHeight: Int,
        val card: Int,
        val cardInside: Int,
        val backdrop: Int,
    ) {
        fun opacity(settled: BottomEdge): Float =
            (card - backdrop).toFloat() / (settled.card - settled.backdrop)
    }

    private fun findBottomEdge(frame: Bitmap, cardInsidePx: Int): BottomEdge? {
        val column = List(frame.height) { Color.red(frame.getPixel(frame.width / 2, it)) }.reversed()
        val backdrop = column.first()
        val belowCard = column.takeWhile { backdrop - it in -1..MAX_SHADOW_DARKNESS }
        val edge = belowCard.size + EDGE_SMOOTHING_PX
        return BottomEdge(
            shadowHeight = belowCard.count { backdrop - it >= 2 },
            card = column.getOrNull(edge) ?: return null,
            cardInside = column.getOrNull(edge + cardInsidePx) ?: return null,
            backdrop = backdrop,
        )
    }

    /** 按真机的硬件渲染方式画出最上层窗口；`View.draw(Canvas(bitmap))` 不画阴影，查不出问题。 */
    private fun renderTopWindow(): Bitmap {
        val window = WindowInspector.getGlobalWindowViews().last()
        val root = window.findViewById<ViewGroup>(android.R.id.content)?.getChildAt(0) ?: window
        // 菜单的窗口和卡片一样大，要留出边距才看得到阴影；其余窗口占满屏幕
        val margin = if (root.height < OverlayTestScreen.SCREEN_HEIGHT_PX) 40 else 0
        val width = root.width + margin * 2
        val height = root.height + margin * 2
        val node =
            RenderNode("window").apply {
                setPosition(0, 0, width, height)
                val canvas = beginRecording()
                canvas.drawColor(BACKDROP)
                canvas.translate(margin.toFloat(), margin.toFloat())
                root.draw(canvas)
                endRecording()
            }
        return ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1).use { reader ->
            val renderer = HardwareRenderer()
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.setLightSourceAlpha(0.039f, 0.19f)
            renderer.setLightSourceGeometry(width / 2f, 0f, 1200f, 1600f)
            renderer.createRenderRequest().syncAndDraw()
            renderer.destroy()
            reader.acquireNextImage().use { image ->
                val plane = image.planes.single()
                Bitmap.createBitmap(
                        plane.rowStride / plane.pixelStride,
                        height,
                        Bitmap.Config.ARGB_8888,
                    )
                    .apply { copyPixelsFromBuffer(plane.buffer) }
            }
        }
    }

    private companion object {
        const val MAX_ANIMATION_FRAMES = 45
        /** 卡片边缘有一两行抗锯齿的过渡色，读卡片颜色时跳过。 */
        const val EDGE_SMOOTHING_PX = 4
        /** 足够越过透进卡片的阴影，又碰不到菜单和弹窗的文字。 */
        const val CARD_INSIDE_PX = 36
        /** 比背景暗得更多的像素是深色卡片，不是阴影。 */
        const val MAX_SHADOW_DARKNESS = 45
        /** 中灰底：浅色卡片比它亮，阴影比它暗，两者不会混淆。 */
        val BACKDROP = Color.rgb(176, 176, 176)
    }
}
