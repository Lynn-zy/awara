package me.rerere.awara.ui.page.video.pager

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** 验证视频详情页标签栏的横向滑动隔离连接，确保不向简介/评论分页透传横向位移与余速且不阻断纵向滚动。 */
class VideoOverviewTagScrollTest {

    @Test
    fun consumesRemainingHorizontalDragAndFlingWithoutBlockingPreScrollOrVerticalAxis() =
        runBlocking {
            val connection = HorizontalScrollIsolationConnection

            // Pre 阶段不拦截，确保子 LazyRow 自身可以正常横向滑动与惯性滚动
            assertEquals(
                Offset.Zero,
                connection.onPreScroll(Offset(x = -120f, y = 48f), NestedScrollSource.Drag),
            )
            assertEquals(
                Velocity.Zero,
                connection.onPreFling(Velocity(x = -1500f, y = 600f)),
            )

            // PostScroll 仅消费剩余横向分量，纵向分量完全保留给外层列表与播放器联动
            assertEquals(
                Offset(x = -180f, y = 0f),
                connection.onPostScroll(
                    consumed = Offset(x = -40f, y = 0f),
                    available = Offset(x = -180f, y = -90f),
                    source = NestedScrollSource.Drag,
                ),
            )
            assertEquals(
                Offset(x = 160f, y = 0f),
                connection.onPostScroll(
                    consumed = Offset.Zero,
                    available = Offset(x = 160f, y = 75f),
                    source = NestedScrollSource.Fling,
                ),
            )

            // PostFling 仅消费剩余横向余速，纵向余速完全透传
            assertEquals(
                Velocity(x = -2400f, y = 0f),
                connection.onPostFling(
                    consumed = Velocity(x = -300f, y = 0f),
                    available = Velocity(x = -2400f, y = 1200f),
                ),
            )
            assertEquals(
                Velocity(x = 1800f, y = 0f),
                connection.onPostFling(
                    consumed = Velocity.Zero,
                    available = Velocity(x = 1800f, y = -900f),
                ),
            )
        }
}
