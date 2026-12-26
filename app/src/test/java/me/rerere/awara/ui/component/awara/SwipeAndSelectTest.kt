package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.RecordingHaptics
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 左滑露出操作和长按多选。屏幕 800 × 1720 px，每行高 160 px，操作按钮宽 176 px。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class SwipeAndSelectTest {
    private var videos by mutableStateOf(List(6) { "视频 $it" })
    private val swipeRows = SwipeRowsState()
    private val selection = SelectionState<String>()
    private val opened = mutableListOf<String>()
    private val deleteRequests = mutableListOf<String>()
    private val haptics = RecordingHaptics()
    private lateinit var pager: PagerState

    @Composable
    private fun VideoPages() {
        MaterialTheme {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = false) {
                pager = rememberPagerState(initialPage = 1) { 3 }
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    AwaraPager(pager, isListMoving = { false }, Modifier.fillMaxSize()) {
                        VideoList()
                    }
                }
            }
        }
    }

    @Composable
    private fun VideoList() {
        LazyColumn(Modifier.fillMaxSize().closesSwipeOnTouchOutside(swipeRows)) {
            items(videos, key = { it }) { video ->
                AwaraSwipeRow(
                    rows = swipeRows,
                    key = video,
                    actionLabel = "删除",
                    actionIcon = Awara.icons.deleteFilled,
                    onAction = { deleteRequests += video },
                    enabled = !selection.isActive,
                ) { rowModifier ->
                    Row(
                        rowModifier
                            .selectsOnLongPress(selection, video, onOpen = { opened += video })
                            .fillMaxWidth()
                            .height(80.dp)
                    ) {
                        AwaraText(video)
                    }
                }
            }
        }
    }

    private fun onList(block: (ComposeTestScreen) -> Unit) =
        runCompose(content = { VideoPages() }, block = block)

    private fun rowY(index: Int) = index * 160f + 80f

    private fun ComposeTestScreen.swipe(row: Int, fromX: Float, toX: Float) {
        val finger = press(fromX, rowY(row))
        finger.moveTo(toX, rowY(row))
        finger.hold(200)
        finger.lift()
        settle()
    }

    private fun ComposeTestScreen.longPress(row: Int) {
        val finger = press(300f, rowY(row))
        finger.hold(800)
        finger.lift()
        settle()
    }

    private fun ComposeTestScreen.left(row: Int) =
        checkNotNull(findText(videos[row])).positionInRoot.x

    @Test
    fun swipingLeftRevealsTheAction() = onList { screen ->
        screen.swipe(row = 1, fromX = 700f, toX = 520f)
        assertEquals("停在按钮的宽度上", -176f, screen.left(1), 1f)
        assertEquals("露出按钮不等于执行", emptyList<String>(), deleteRequests)

        screen.clickText("删除")
        assertEquals(listOf("视频 1"), deleteRequests)
    }

    @Test
    fun shortSwipeSpringsBack() = onList { screen ->
        screen.swipe(row = 1, fromX = 700f, toX = 620f)
        assertEquals(0f, screen.left(1), 1f)
        assertNull("收回后按钮不再存在", screen.findText("删除"))
    }

    @Test
    fun touchingElsewhereCloses() = onList { screen ->
        screen.swipe(row = 1, fromX = 700f, toX = 520f)
        screen.swipe(row = 3, fromX = 700f, toX = 520f)
        assertEquals("滑开另一行时收回", 0f, screen.left(1), 1f)
        assertEquals(-176f, screen.left(3), 1f)

        screen.tap(200f, rowY(3))
        assertEquals("点露着按钮的这一行只收回", 0f, screen.left(3), 1f)
        assertEquals(emptyList<String>(), opened)

        screen.swipe(row = 3, fromX = 700f, toX = 520f)
        screen.tap(200f, rowY(0))
        assertEquals("点别的行也收回", 0f, screen.left(3), 1f)
    }

    @Test
    fun swipingMostOfTheRowRunsTheAction() = onList { screen ->
        screen.swipe(row = 2, fromX = 780f, toX = 200f)
        assertEquals(listOf("视频 2"), deleteRequests)
        assertEquals("整行滑走", -800f, screen.left(2), 1f)
        assertEquals(
            "滑过松手就删的那条线时震，松手不再震",
            listOf(HapticFeedbackType.GestureThresholdActivate),
            haptics.vibrations,
        )

        swipeRows.close()
        screen.settle()
        assertEquals("取消后滑回来", 0f, screen.left(2), 1f)
    }

    @Test
    fun interruptedSwipeDoesNotRunTheAction() = onList { screen ->
        val finger = screen.press(780f, rowY(2))
        finger.moveTo(200f, rowY(2))
        finger.cancel()
        screen.settle()
        assertEquals("被系统打断不能当成滑到底", emptyList<String>(), deleteRequests)
        assertEquals(0f, screen.left(2), 1f)
    }

    @Test
    fun startingSelectionClosesTheOpenRow() = onList { screen ->
        screen.swipe(row = 1, fromX = 700f, toX = 520f)
        selection.start() // 从顶栏的「选择」进入，没有碰到列表
        screen.settle()
        assertEquals(0f, screen.left(1), 1f)
        assertNull(screen.findText("删除"))
        selection.stop()
        screen.settle()
        assertEquals("退出多选后不会自己滑开", 0f, screen.left(1), 1f)
    }

    @Test
    fun swipingRightTurnsThePage() = onList { screen ->
        screen.swipe(row = 1, fromX = 100f, toX = 700f)
        assertEquals("往右滑交给外层分页", 0, pager.currentPage)
    }

    @Test
    fun swipingLeftDoesNotTurnThePage() = onList { screen ->
        val finger = screen.press(700f, rowY(1))
        finger.moveTo(200f, rowY(1))
        finger.hold(200) // 停住时外层也不能接手
        assertEquals("页面一点也不能动", 0f, pager.currentPageOffsetFraction, 0f)
        finger.lift()
        screen.settle()
        assertEquals(1, pager.currentPage)
    }

    /** 手指很少滑得完全水平，斜着左滑一行也不能变成翻页。 */
    @Test
    fun aSlantedSwipeStillBelongsToTheRow() = onList { screen ->
        val finger = screen.press(700f, rowY(1))
        finger.moveTo(560f, rowY(1) + 110f, steps = 20)
        assertEquals("页面不动", 0f, pager.currentPageOffsetFraction, 0f)
        assertTrue("行跟着手指 ${screen.left(1)}", screen.left(1) < -60f)
        finger.lift()
        screen.settle()
        assertEquals(1, pager.currentPage)
    }

    @Test
    fun screenReaderGetsTheSameActions() = onList { screen ->
        val row = checkNotNull(screen.findText("视频 1")).config
        assertTrue("操作要在可以点按的那个节点上", SemanticsActions.OnClick in row)
        val delete = row[SemanticsActions.CustomActions].single { it.label == "删除" }
        delete.action()
        assertEquals(listOf("视频 1"), deleteRequests)
        assertEquals("多选", row[SemanticsActions.OnLongClick].label)
    }

    @Test
    fun longPressStartsSelectingAndTapsToggle() = onList { screen ->
        screen.tap(300f, rowY(0))
        assertEquals(listOf("视频 0"), opened)

        screen.longPress(row = 1)
        assertTrue(selection.isActive)
        assertEquals("长按的那一行一起选上", setOf("视频 1"), selection.selected)
        assertEquals("松手不会再算一次点按", listOf("视频 0"), opened)

        haptics.vibrations.clear()
        screen.tap(300f, rowY(2))
        screen.tap(300f, rowY(1))
        assertEquals(
            "勾上和去掉各震一下",
            listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff),
            haptics.vibrations,
        )
        screen.longPress(row = 3)
        assertEquals(
            "多选时长按也是勾选",
            HapticFeedbackType.ToggleOn,
            haptics.vibrations.drop(2).single(),
        )
        assertEquals("多选时点按和长按都是勾选", setOf("视频 2", "视频 3"), selection.selected)
        assertEquals(
            ToggleableState.On,
            screen.findText("视频 2")?.config?.getOrNull(SemanticsProperties.ToggleableState),
        )

        screen.swipe(row = 2, fromX = 700f, toX = 520f)
        assertEquals("多选时不能左滑", 0f, screen.left(2), 1f)
    }

    @Test
    fun deselectingEverythingStaysInSelection() {
        selection.start("a")
        selection.toggle("a")
        assertTrue("全部取消后还在多选里", selection.isActive)

        selection.toggleAll(listOf("a", "b"))
        assertEquals(setOf("a", "b"), selection.selected)
        selection.toggleAll(listOf("a", "b"))
        assertEquals(emptySet<String>(), selection.selected)

        selection.toggle("b")
        selection.stop()
        assertFalse(selection.isActive)
        assertEquals("退出后不留下勾选", emptySet<String>(), selection.selected)
    }
}
