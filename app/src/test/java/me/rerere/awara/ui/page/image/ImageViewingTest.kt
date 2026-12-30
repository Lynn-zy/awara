package me.rerere.awara.ui.page.image

import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import java.time.Instant
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import me.rerere.awara.ui.style.saveCopy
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

private const val LINK = "https://www.iwara.tv/image/$IMAGE_ID"

/** 图片详情页看图的部分：翻页、页码、显示和隐藏按钮、保存分享，以及加载不出来的样子。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class ImageViewingTest : ImagePageTestBase() {
    /** 往左翻一页 */
    private fun ComposeTestScreen.nextPage() {
        press(700f, 860f).apply { moveTo(100f, 860f) }.lift()
        settle()
    }

    private fun ComposeTestScreen.previousPage() {
        press(100f, 860f).apply { moveTo(700f, 860f) }.lift()
        settle()
    }

    private fun ComposeTestScreen.doubleTapImage() {
        press(400f, 860f).lift()
        waitFor(80)
        press(400f, 860f).lift()
    }

    /** 相邻的页已经提前加载好了，但还在屏幕外面 */
    private fun ComposeTestScreen.retryOnScreen() =
        findText("重试")?.takeIf { it.boundsInRoot.width > 0f }

    /** 放大以后图片会盖到这里，没放大时是黑的 */
    private fun ComposeTestScreen.isZoomedIn() = renderToBitmap().getPixel(400, 500) == Color.BLUE

    @Test
    fun swipingTurnsThePageAndTheNumberFollows() = onPage { screen ->
        assertNotNull(screen.findText("1 / 3"))
        assertNotNull(screen.findContentDescription("$TITLE，第 1 张，共 3 张"))
        screen.nextPage()
        assertNotNull(screen.findText("2 / 3"))
        assertNotNull(screen.findContentDescription("$TITLE，第 2 张，共 3 张"))
        assertEquals(listOf(HapticFeedbackType.SegmentTick), haptics.vibrations)
        screen.previousPage()
        assertNotNull(screen.findText("1 / 3"))
    }

    /** 开关控制、读屏的动作菜单里有「上一张」「下一张」 */
    @Test
    fun assistiveActionsTurnThePage() = onPage { screen ->
        fun actions(number: Int) =
            requireNotNull(screen.findContentDescription("$TITLE，第 $number 张，共 3 张"))
                .config[SemanticsActions.CustomActions]
        assertEquals(listOf("下一张"), actions(1).map { it.label })
        actions(1).single().action()
        screen.settle()
        assertNotNull(screen.findText("2 / 3"))
        assertEquals("最后一张后面没有了", listOf("上一张"), actions(3).map { it.label })
        actions(2).first { it.label == "上一张" }.action()
        screen.settle()
        assertNotNull(screen.findText("1 / 3"))
    }

    @Test
    fun aSingleImageHasNoPageNumber() {
        image = { onlineImage(count = 1) }
        onPage { screen ->
            assertNotNull(screen.findContentDescription("$TITLE，第 1 张，共 1 张"))
            assertNull(screen.findText("1 / 1"))
        }
    }

    @Test
    fun aTapHidesTheControlsAndTheNextBringsThemBack() = onPage { screen ->
        screen.tapImage()
        for (control in listOf("返回", "分享", SHEET)) {
            assertNull("$control 还在", screen.findContentDescription(control))
        }
        screen.tapImage()
        for (control in listOf("返回", "分享", SHEET)) {
            assertNotNull("$control 没回来", screen.findContentDescription(control))
        }
    }

    /** 点一下图片时抽屉开着，再点出来的是收起的样子 */
    @Test
    fun theSheetComesBackCollapsed() = onPage { screen ->
        val collapsed = screen.sheetTop
        screen.clickContentDescription(SHEET)
        screen.settle()
        assertTrue(screen.sheetTop < collapsed)
        screen.press(400f, 300f).lift()
        screen.waitFor(AFTER_DOUBLE_TAP)
        screen.settle()
        assertNull(screen.grabber())
        screen.tapImage()
        assertEquals(collapsed, screen.sheetTop, 1f)
    }

    @Test
    fun aDoubleTapZoomsWithoutFlashingTheControls() = onPage(reducedMotion = false) { screen ->
        assertTrue(!screen.isZoomedIn())
        screen.doubleTapImage()
        repeat(AFTER_DOUBLE_TAP / 16) {
            screen.waitFor(16)
            assertNotNull("按钮闪了一下", screen.findContentDescription("返回"))
        }
        screen.settle()
        assertTrue(screen.isZoomedIn())
        assertEquals("双击不震", emptyList<HapticFeedbackType>(), haptics.vibrations)
    }

    /** 放大着翻走，再翻回来是原来的大小 */
    @Test
    fun anImageLeftZoomedInIsRestored() = onPage { screen ->
        screen.doubleTapImage()
        screen.waitFor(AFTER_DOUBLE_TAP)
        screen.settle()
        repeat(3) { screen.nextPage() }
        assertNull("还停在第 1 张", screen.findText("1 / 3"))
        repeat(2) { screen.previousPage() }
        assertNotNull(screen.findText("1 / 3"))
        assertTrue(!screen.isZoomedIn())
    }

    @Test
    fun oneBrokenImageIsRetriedAlone() {
        brokenFiles += "1.png"
        onPage { screen ->
            assertNull("第 1 张是好的", screen.retryOnScreen())
            screen.nextPage()
            assertNotNull(screen.retryOnScreen())
            brokenFiles.clear()
            screen.click("重试")
            assertNull(screen.retryOnScreen())
            assertNotNull(screen.findText("2 / 3"))
            assertEquals("图片信息不用重新加载", 1, calls.count { it == "getImage" })
        }
    }

    /** 被系统回收以后重新打开，要重新加载，还停在原来那一张 */
    @Test
    fun aRestoredPageShowsTheSameImage() {
        val before = SaveableStateRegistry(null) { true }
        var saved = emptyMap<String, List<Any?>>()
        fun onRestored(registry: SaveableStateRegistry, vm: ImageVM, check: (ComposeTestScreen) -> Unit) =
            runCompose(
                content = {
                    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                        Themed { ImagePage(vm) }
                    }
                },
                check,
            )
        onRestored(before, viewModel().settled()) { screen ->
            screen.settle()
            screen.nextPage()
            screen.nextPage()
            assertNotNull(screen.findText("3 / 3"))
            saved = before.saveCopy()
        }
        held += "getImage"
        val vm = viewModel()
        shadowOf(Looper.getMainLooper()).idle()
        onRestored(SaveableStateRegistry(saved) { true }, vm) { screen ->
            answer("getImage", onlineImage())
            screen.settle()
            assertNotNull(screen.findText("3 / 3"))
        }
    }

    @Test
    fun theBackButtonWorksWhileLoading() {
        held += "getImage"
        val vm = viewModel()
        onPage(vm) { screen ->
            router.navigate("login")
            screen.settle()
            screen.clickContentDescription("返回")
            screen.settle()
            assertEquals("home", destination().first)
            val sheetTop = screen.sheetTop
            answer("getImage", onlineImage())
            screen.settle()
            assertNotNull(screen.findText(TITLE))
            assertEquals("图片信息到了，抽屉不跳", sheetTop, screen.sheetTop, 1f)
        }
    }

    @Test
    fun aFailedLoadCanBeRetried() {
        failing += "getImage"
        onPage { screen ->
            assertNotNull(screen.findContentDescription("返回"))
            assertNull(screen.findText(TITLE))
            failing.clear()
            screen.click("重试")
            waitUntil({ "没有重新加载" }) { calls.count { it == "getImage" } == 2 }
            screen.settle()
            assertNotNull(screen.findText(TITLE))
        }
    }

    @Test
    fun aDeletedImageSaysSoAndOffersNoRetry() {
        val answers =
            listOf<() -> Any>(
                { throw httpError(404, """{"message":"errors.notFound"}""") },
                { onlineImage().copy(deletedAt = Instant.EPOCH) },
            )
        for (each in answers) {
            image = each
            onPage { screen ->
                assertNotNull(screen.findText("图片已删除或不存在"))
                assertNull(screen.findText("重试"))
                assertNotNull(screen.findContentDescription("返回"))
            }
        }
    }

    @Test
    fun savingTakesTheOriginalOfTheImageOnScreen() = withMenus { screen ->
        screen.press(700f, 860f).apply { moveTo(100f, 860f) }.lift()
        screen.settle()
        screen.chooseFromMenu("保存图片")
        waitUntil({ "没有开始下载" }) { downloads.isNotEmpty() }
        assertEquals(listOf("https://i.iwara.tv/image/original/file1/1.png"), downloads)
    }

    /** 网站还没处理好时一张图也没有，点保存不能闪退 */
    @Test
    fun anImageWithoutFilesCannotBeSaved() {
        image = { onlineImage().copy(files = emptyList()) }
        withMenus { screen ->
            screen.openMenu()
            val item = requireNotNull(screen.findText("保存图片"))
            assertTrue(SemanticsProperties.Disabled in item.config)
        }
    }

    @Test
    fun theLinkCanBeShared() = onPage { screen ->
        screen.clickContentDescription("分享")
        shadowOf(Looper.getMainLooper()).idle()
        val chooser = shadowOf(app).nextStartedActivity
        @Suppress("DEPRECATION")
        val shared = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertEquals(LINK, shared?.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun theLinkCanBeCopied() = withMenus { screen ->
        screen.chooseFromMenu("复制链接")
        val clipboard = app.getSystemService(ClipboardManager::class.java)
        assertEquals(LINK, clipboard.primaryClip?.getItemAt(0)?.text.toString())
        assertNotNull(screen.findText("已复制到剪贴板"))
    }

    /** 菜单在单独的窗口里，要用能看到所有窗口的测试屏幕 */
    private fun withMenus(check: (OverlayTestScreen) -> Unit) {
        val vm = viewModel().settled()
        runOverlayCompose(content = { Themed { ImagePage(vm) } }) { screen ->
            screen.settle()
            check(screen)
        }
    }

    private fun OverlayTestScreen.openMenu() {
        val more = requireNotNull(findContentDescription("更多操作"))
        more.config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    private fun OverlayTestScreen.chooseFromMenu(item: String) {
        openMenu()
        clickText(item)
        settle()
    }

    @Test
    fun theVisitIsWrittenToHistory() {
        fun titles() =
            db.query("SELECT title FROM history_items", null).use { rows ->
                buildList { while (rows.moveToNext()) add(rows.getString(0)) }
            }
        viewModel().settled()
        waitUntil({ "没有写进历史" }) { titles().isNotEmpty() }
        assertEquals(listOf(TITLE), titles())
    }
}
