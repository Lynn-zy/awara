package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import kotlin.math.abs
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.ComposeTestScreen
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 长按拖动排序。屏幕 800 × 1720 px，每行高 160 px，一屏不到 11 行。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w400dp-h860dp-xhdpi")
class ReorderTest {
    private data class Task(val id: Int, val progress: Int = 0)

    private var tasks by mutableStateOf(List(30) { Task(it) })
    private val reorders = mutableListOf<List<Int>>()
    private val opened = mutableListOf<Int>()
    private lateinit var listState: LazyListState

    @Composable
    private fun TaskList(reducedMotion: Boolean) {
        MaterialTheme {
            AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion) {
                listState = rememberLazyListState()
                val reorder =
                    rememberReorderState(tasks, listState, key = { it.id }) { newOrder ->
                        reorders += newOrder.map { it.id }
                        tasks = newOrder
                    }
                LazyColumn(Modifier.fillMaxSize().reordersOnLongPress(reorder), listState) {
                    items(reorder.items, key = { it.id }) { task ->
                        Row(
                            reorderableItem(reorder, task.id)
                                .clickable { opened += task.id }
                                .fillMaxWidth()
                                .height(80.dp)
                        ) {
                            AwaraText("任务 ${task.id}")
                            AwaraText("进度 ${task.progress}")
                        }
                    }
                }
            }
        }
    }

    private fun onList(reducedMotion: Boolean = false, block: (ComposeTestScreen) -> Unit) =
        runCompose(content = { TaskList(reducedMotion) }, block = block)

    private fun rowY(index: Int) = index * 160f + 80f

    /** 从 [from] 行拖到刚刚越过 [to] 行中心的地方 */
    private fun past(to: Int, from: Int) = rowY(to) + if (to > from) 20f else -20f

    private fun ComposeTestScreen.liftRow(index: Int): ComposeTestScreen.Finger =
        press(300f, rowY(index)).also { it.hold(800) }

    /** 这一行画出来的中心，超出屏幕也照算 */
    private fun ComposeTestScreen.rowCenter(id: Int): Float {
        val row = checkNotNull(findText("任务 $id")) { "任务 $id 不在界面上" }
        return row.layoutInfo.coordinates.localToRoot(row.size.center.toOffset()).y
    }

    @Test
    fun draggedRowFollowsTheFingerAndDropsInOrder() = onList { screen ->
        val finger = screen.liftRow(1)
        var y = rowY(1)
        finger.moveTo(300f, past(4, from = 1), steps = 24) {
            y += (past(4, from = 1) - rowY(1)) / 24
            val gap = abs(screen.rowCenter(1) - y)
            assertTrue("换位时也不能跳开手指，差了 $gap px", gap < 4f)
        }
        assertEquals("松手前不通知页面", emptyList<List<Int>>(), reorders)
        finger.lift()
        screen.settle()
        assertEquals(listOf(listOf(0, 2, 3, 4, 1, 5)), reorders.map { it.take(6) })
        assertEquals("落在第 4 行的位置", rowY(4), screen.rowCenter(1), 1f)
        assertEquals("让位的行都归位", rowY(1), screen.rowCenter(2), 1f)
        assertEquals("拖动不算点按", emptyList<Int>(), opened)
    }

    @Test
    fun firstRowCanBeMovedWithoutTheListJumping() = onList { screen ->
        val finger = screen.liftRow(0)
        finger.moveTo(300f, past(2, from = 0), steps = 20)
        finger.lift()
        screen.settle()
        assertEquals(listOf(1, 2, 0), tasks.take(3).map { it.id })
        assertEquals("列表停在原处", 0, listState.firstVisibleItemIndex)

        val backwards = screen.liftRow(2)
        backwards.moveTo(300f, past(0, from = 2), steps = 20)
        backwards.lift()
        screen.settle()
        assertEquals("往上拖回第一行", listOf(0, 1, 2), tasks.take(3).map { it.id })
        assertEquals(0, listState.firstVisibleItemIndex)
    }

    @Test
    fun holdingAtTheEdgeScrollsTheList() = onList { screen ->
        val finger = screen.liftRow(2)
        finger.moveTo(300f, 1700f, steps = 20)
        finger.hold(4000)
        assertTrue("拖到下边缘要自动滚动", listState.firstVisibleItemIndex > 5)
        assertEquals("滚动时还在手指下面", 1700f, screen.rowCenter(2), 4f)
        finger.moveTo(300f, 900f, steps = 20)
        val below = listState.layoutInfo.visibleItemsInfo.first { it.offset > 900 && it.key != 2 }.key
        finger.lift()
        screen.settle()

        val order = reorders.single()
        assertEquals("每一项都还在，没有重复", (0..29).toSet(), order.toSet())
        assertEquals(30, order.size)
        assertEquals("排在松手处下面那一行的前面", order.indexOf(below) - 1, order.indexOf(2))
        assertEquals("其他行的先后不变", (0..29) - 2, order - 2)
    }

    @Test
    fun scrollingBackUpWorksToo() = onList { screen ->
        listState.requestScrollToItem(15)
        screen.settle()
        val picked = listState.firstVisibleItemIndex + 3
        val finger = screen.liftRow(3)
        finger.moveTo(300f, 10f, steps = 20)
        finger.hold(12_000)
        finger.lift()
        screen.settle()
        assertEquals("一直滚到顶，排到第一", picked, tasks.first().id)
        assertEquals(0, listState.firstVisibleItemIndex)
    }

    @Test
    fun tappingScrollingAndPuttingBackDoNotReorder() = onList { screen ->
        screen.tap(300f, rowY(1))
        assertEquals("轻点照常打开", listOf(1), opened)

        val finger = screen.press(300f, 1400f)
        finger.moveTo(300f, 800f)
        finger.hold(800)
        finger.lift()
        screen.settle()
        assertTrue("没按住就拖是滚动", listState.firstVisibleItemIndex > 0)

        listState.requestScrollToItem(0)
        screen.settle()
        screen.liftRow(1).lift()
        screen.settle()
        assertEquals("原地放下不改顺序", emptyList<List<Int>>(), reorders)
        assertEquals("也不算点按", listOf(1), opened)
    }

    @Test
    fun updatesDuringTheDragAreKept() = onList { screen ->
        val finger = screen.liftRow(1)
        finger.moveTo(300f, past(3, from = 1), steps = 20)
        tasks = tasks.map { it.copy(progress = 50) }.filter { it.id != 2 } + Task(99)
        screen.frames(2)
        assertTrue("进度照常更新", screen.findText("任务 1")?.config.toString().contains("进度 50"))
        finger.lift()
        screen.settle()
        assertEquals("删掉一行后仍排在手指所在的位置", listOf(0, 3, 4, 1), tasks.take(4).map { it.id })
        assertEquals("拖动途中新加的还在", 99, tasks.last().id)
    }

    @Test
    fun removingTheDraggedRowCancels() = onList { screen ->
        val finger = screen.liftRow(1)
        finger.moveTo(300f, past(3, from = 1), steps = 20)
        tasks = tasks.filter { it.id != 1 }
        screen.frames(2)
        finger.moveTo(300f, 1700f)
        finger.hold(1000)
        assertEquals("行没了就不再自动滚动", 0, listState.firstVisibleItemIndex)
        finger.lift()
        screen.settle()
        assertEquals(emptyList<List<Int>>(), reorders)
        assertEquals("其他行回到原来的顺序", rowY(1), screen.rowCenter(2), 1f)
    }

    @Test
    fun interruptedDragKeepsTheOldOrder() = onList { screen ->
        val finger = screen.liftRow(1)
        finger.moveTo(300f, past(3, from = 1), steps = 20)
        val lifted = screen.rowCenter(1)
        finger.cancel()
        assertEquals("从手指的位置滑回去，不能跳一下", lifted, screen.rowCenter(1), 40f)
        screen.settle()
        assertEquals("被系统打断不算放下", emptyList<List<Int>>(), reorders)
        assertEquals("回到原来的位置", rowY(1), screen.rowCenter(1), 1f)
        assertEquals(rowY(3), screen.rowCenter(3), 1f)
    }

    @Test
    fun interruptingAfterAutoScrollKeepsTheListStill() = onList { screen ->
        val finger = screen.liftRow(3)
        finger.moveTo(300f, 1700f, steps = 20)
        finger.hold(400)
        val first = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        assertTrue("已经滚了一段", first != 0 to 0)
        val lifted = screen.rowCenter(3)
        finger.cancel()
        assertEquals("从手指的位置滑回去", lifted, screen.rowCenter(3), 60f)
        screen.settle()
        assertEquals(emptyList<List<Int>>(), reorders)
        assertEquals(first, listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset)
        assertEquals("紧跟在上一行后面", screen.rowCenter(2) + 160f, screen.rowCenter(3), 1f)
    }

    @Test
    fun reducedMotionStillReorders() = onList(reducedMotion = true) { screen ->
        val finger = screen.liftRow(1)
        finger.moveTo(300f, past(3, from = 1), steps = 20)
        finger.lift()
        screen.frames(2)
        assertEquals(listOf(0, 2, 3, 1), tasks.take(4).map { it.id })
        assertEquals("直接到位", rowY(3), screen.rowCenter(1), 1f)
    }

    @Test
    fun screenReaderCanMoveRows() = onList { screen ->
        fun actions(id: Int) =
            checkNotNull(screen.findText("任务 $id")).config[SemanticsActions.CustomActions]
        assertEquals("第一行不能上移", listOf("下移"), actions(0).map { it.label })
        assertEquals(listOf("上移", "下移"), actions(1).map { it.label })

        actions(1).first { it.label == "上移" }.action()
        screen.settle()
        assertEquals(listOf(1, 0, 2), tasks.take(3).map { it.id })
    }
}
