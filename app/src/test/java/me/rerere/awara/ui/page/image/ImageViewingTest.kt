package me.rerere.awara.ui.page.image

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

/** 图片详情页看图的部分：翻页、页码、点开大图、保存分享，以及加载不出来的样子。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class ImageViewingTest : ImagePageTestBase() {
    /** 往左翻一页 */
    private fun ComposeTestScreen.nextPage() {
        press(600f, 700f).apply { moveTo(100f, 700f) }.lift()
        settle()
    }

    private fun ComposeTestScreen.previousPage() {
        press(200f, 700f).apply { moveTo(700f, 700f) }.lift()
        settle()
    }

    private fun ComposeTestScreen.doubleTapImage() {
        press(400f, 860f).lift()
        waitFor(80)
        press(400f, 860f).lift()
    }

    /** 旁边那张已经提前加载，它的「重试」在屏幕外面 */
    private fun ComposeTestScreen.retryOnScreen() =
        findText("重试")?.takeIf { it.boundsInRoot.center.x in 200f..600f }

    /** 大图放大以后会盖到这里，没放大时是黑的 */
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

    private fun ComposeTestScreen.imageOnPage(number: Int = 1) =
        requireNotNull(findContentDescription("$TITLE，第 $number 张，共 3 张")).boundsInRoot

    /** 图片在顶栏和收起的抽屉中间，铺满宽度；点开后抽屉让开，图片挪到整个屏幕的中间 */
    @Test
    fun openingAnImageMakesRoomForIt() = onPage(reducedMotion = false) { screen ->
        val place = screen.imageOnPage()
        val sheet = screen.sheetTop
        assertEquals("铺满宽度", 800f, place.width, 1f)
        assertTrue("不压着抽屉", place.bottom <= sheet)
        assertTrue("比整个屏幕的中间高", place.center.y < 860f - 60f)
        screen.press(400f, 700f).lift()
        screen.frames(6)
        assertTrue("抽屉跟着往下走", screen.sheetTop > sheet + 20f)
        screen.settle()
        assertTrue(screen.showsFullImage())
        assertNull("底下的页面读屏读不到", screen.findContentDescription("分享"))
        assertTrue("抽屉在屏幕外", screen.isSheetOffScreen())
        val opened = screen.renderToBitmap()
        assertEquals(Color.BLUE, opened.getPixel(2, 1050))
        assertEquals("图片以外是黑的", Color.BLACK, opened.getPixel(400, 1100))
        screen.tapFullImage()
        assertTrue(!screen.showsFullImage())
        assertEquals(place, screen.imageOnPage())
        assertEquals("抽屉回来了", sheet, screen.sheetTop, 1f)
    }

    /** 往下拖着大图时，抽屉跟着露头，松手弹回去又让开 */
    @Test
    fun draggingTheFullImageBringsTheSheetBack() = onPage(reducedMotion = false) { screen ->
        screen.openImage()
        val finger = screen.press(400f, 860f)
        finger.moveTo(400f, 1160f)
        assertTrue("露出来了", !screen.isSheetOffScreen())
        finger.moveTo(400f, 900f)
        finger.hold(160)
        finger.lift()
        screen.settle()
        assertTrue(screen.showsFullImage())
        assertTrue(screen.isSheetOffScreen())
    }

    /** 抽屉拉开时盖在图片上，图片不动也不变小 */
    @Test
    fun theOpenSheetCoversTheImageWithoutMovingIt() {
        image = { onlineImage().copy(body = "很长的简介\n".repeat(40)) }
        onPage(reducedMotion = false) { screen ->
            val place = screen.imageOnPage()
            screen.clickContentDescription(SHEET)
            screen.settle()
            assertTrue("盖住了一截", screen.sheetTop < place.bottom)
            assertEquals(place, screen.imageOnPage())
        }
    }

    /** 看大图时返回先回到详情页，再返回才离开 */
    @Test
    fun backLeavesTheFullImageBeforeThePage() = onPage { screen ->
        router.navigate("login")
        screen.settle()
        screen.openImage()
        assertTrue(screen.showsFullImage())
        screen.activity.onBackPressedDispatcher.onBackPressed()
        screen.settle()
        assertTrue(!screen.showsFullImage())
        assertEquals("login", destination().first)
        assertNotNull(screen.findContentDescription("分享"))
        screen.clickContentDescription("返回")
        screen.settle()
        assertEquals("home", destination().first)
    }

    /** 在大图里翻到哪张，关掉以后详情页也停在哪张 */
    @Test
    fun turningPagesInTheFullImageTurnsThePageBelow() = onPage(reducedMotion = false) { screen ->
        screen.openImage()
        assertNotNull(screen.findText("1 / 3"))
        repeat(2) {
            screen.press(700f, 860f).apply { moveTo(100f, 860f) }.lift()
            screen.settle()
        }
        assertNotNull(screen.findText("3 / 3"))
        screen.press(400f, 860f).apply { moveTo(420f, 1400f) }.lift()
        screen.settle()
        assertTrue("往下拖就关掉", !screen.showsFullImage())
        assertNotNull(screen.findText("3 / 3"))
        val place = requireNotNull(screen.findContentDescription("$TITLE，第 3 张，共 3 张")).boundsInRoot
        assertEquals(400f, place.center.x, 1f)
        assertEquals(Color.BLUE, screen.renderToBitmap().getPixel(400, place.center.y.toInt()))
    }

    /** 正在看的才下载原图，旁边的和一路翻过去的只用压缩过的 */
    @Test
    fun onlyTheImageBeingViewedLoadsItsOriginal() = onPage { screen ->
        screen.waitFor(400)
        screen.settle()
        assertEquals(setOf("large/0.png", "large/1.png", "original/0.png"), loadedImages.toSet())
        screen.openImage()
        assertTrue("旁边的不下载原图", "original/1.png" !in loadedImages)
        screen.press(700f, 860f).apply { moveTo(100f, 860f) }.lift()
        screen.settle()
        screen.waitFor(400)
        screen.settle()
        assertEquals("翻到了才下载，页面在底下不重复下", 1, loadedImages.count { it == "original/1.png" })
    }

    @Test
    fun aDoubleTapZoomsWithoutClosing() = onPage(reducedMotion = false) { screen ->
        screen.openImage()
        assertTrue(!screen.isZoomedIn())
        screen.doubleTapImage()
        screen.waitFor(AFTER_DOUBLE_TAP)
        screen.settle()
        assertTrue(screen.showsFullImage())
        assertTrue(screen.isZoomedIn())
        assertEquals("双击不震", emptyList<HapticFeedbackType>(), haptics.vibrations)
    }

    /** 放大着翻走，再翻回来是原来的大小 */
    @Test
    fun anImageLeftZoomedInIsRestored() = onPage { screen ->
        fun turn(from: Float, to: Float) {
            screen.press(from, 860f).apply { moveTo(to, 860f) }.lift()
            screen.settle()
        }
        screen.openImage()
        screen.doubleTapImage()
        screen.waitFor(AFTER_DOUBLE_TAP)
        screen.settle()
        repeat(3) { turn(700f, 100f) }
        assertNull("还停在第 1 张", screen.findText("1 / 3"))
        repeat(2) { turn(100f, 700f) }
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
    fun aSingleImageIsSavedRightAway() {
        image = { onlineImage(count = 1) }
        withMenus { screen ->
            screen.clickSave()
            screen.waitForText("图片已保存")
            assertEquals(listOf("0.png"), downloads)
        }
    }

    @Test
    fun theImageOnScreenCanBeSaved() = withMenus { screen ->
        screen.press(600f, 700f).apply { moveTo(100f, 700f) }.lift()
        screen.settle()
        screen.clickSave()
        screen.click("保存这一张")
        screen.waitForText("图片已保存")
        assertEquals(listOf("1.png"), downloads)
    }

    @Test
    fun allImagesAreSavedInOrder() = withMenus { screen ->
        screen.clickSave()
        screen.click("保存全部 3 张")
        screen.waitForText("已保存 3 张图片")
        assertEquals(listOf("0.png", "1.png", "2.png"), downloads)
    }

    /** 当前这张先勾上，再点几张，按原来的先后保存 */
    @Test
    fun pickedImagesAreSavedInOrder() = withMenus { screen ->
        screen.press(600f, 700f).apply { moveTo(100f, 700f) }.lift()
        screen.settle()
        screen.clickSave()
        screen.click("选几张保存…")
        assertNotNull(screen.findText("保存 1 张"))
        screen.clickDescribed("第 3 张")
        screen.clickDescribed("第 1 张")
        screen.clickDescribed("第 2 张")
        screen.click("保存 2 张")
        screen.waitForText("已保存 2 张图片")
        assertEquals(listOf("0.png", "2.png"), downloads)
        assertNull("抽屉关上了", screen.findText("选择要保存的图片"))
    }

    @Test
    fun allImagesCanBePickedAtOnceAndNothingPickedCannotBeSaved() = withMenus { screen ->
        screen.clickSave()
        screen.click("选几张保存…")
        screen.click("全选")
        assertNotNull(screen.findText("保存 3 张"))
        screen.click("取消全选")
        val save = requireNotNull(screen.findText("保存 0 张"))
        assertTrue(SemanticsProperties.Disabled in save.config)
    }

    /** 有几张没存成就说清楚，重试只下载那几张 */
    @Test
    fun imagesThatFailedToSaveCanBeRetried() {
        unsavable += "1.png"
        withMenus { screen ->
            screen.clickSave()
            screen.click("保存全部 3 张")
            screen.waitForText("存好了 2 张，1 张没存成")
            unsavable.clear()
            downloads.clear()
            screen.click("重试")
            screen.waitForText("图片已保存")
            assertEquals(listOf("1.png"), downloads)
        }
    }

    @Test
    fun aBatchThatFailsAltogetherSaysSo() {
        unsavable += listOf("0.png", "1.png", "2.png")
        withMenus { screen ->
            screen.clickSave()
            screen.click("保存全部 3 张")
            screen.waitForText("保存图片失败")
        }
    }

    /** 网站还没处理好时一张图也没有，点保存不能闪退 */
    @Test
    fun anImageWithoutFilesCannotBeSaved() {
        image = { onlineImage().copy(files = emptyList()) }
        onPage { screen ->
            val save = requireNotNull(screen.findContentDescription("保存图片"))
            assertTrue(SemanticsProperties.Disabled in save.config)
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

    /** 菜单在单独的窗口里，要用能看到所有窗口的测试屏幕 */
    private fun withMenus(check: (OverlayTestScreen) -> Unit) {
        val vm = viewModel().settled()
        runOverlayCompose(content = { Themed { ImagePage(vm) } }) { screen ->
            screen.settle()
            check(screen)
        }
    }

    private fun OverlayTestScreen.clickSave() = clickDescribed("保存图片")

    private fun OverlayTestScreen.clickDescribed(description: String) {
        val node = requireNotNull(findContentDescription(description)) { "没有「$description」" }
        node.config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    private fun OverlayTestScreen.click(text: String) {
        clickText(text)
        settle()
    }

    private fun OverlayTestScreen.waitForText(text: String) =
        waitUntil({ "没有出现「$text」" }) {
            frames(2)
            findText(text) != null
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
