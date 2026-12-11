package me.rerere.awara.ui.page.video.pager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证视频详情页标签栏独立横向滚动的方向映射与边界衰减停止判定。 */
class VideoOverviewTagScrollTest {

    @Test
    fun mapsHorizontalGestureDeltaAccordingToLayoutDirection() {
        // LTR：手指向左滑（负值）应正向滚出右侧标签，向右滑（正值）回退左侧标签
        assertEquals(48f, mapHorizontalGestureToListDelta(gestureDeltaX = -48f, isRtl = false), 0f)
        assertEquals(-32f, mapHorizontalGestureToListDelta(gestureDeltaX = 32f, isRtl = false), 0f)

        // RTL：手势方向与滚动增量符号一致
        assertEquals(-48f, mapHorizontalGestureToListDelta(gestureDeltaX = -48f, isRtl = true), 0f)
        assertEquals(32f, mapHorizontalGestureToListDelta(gestureDeltaX = 32f, isRtl = true), 0f)
    }

    @Test
    fun stopsFlingWhenListHitsBoundaryAndContinuesWhileConsuming() {
        // 正常消费增量时不提前终止
        assertFalse(shouldStopHorizontalFling(requestedDelta = 12f, consumedDelta = 12f))
        assertFalse(shouldStopHorizontalFling(requestedDelta = -10f, consumedDelta = -9.5f))

        // 触达首尾边界（请求大于 0.5px 但消费不足 0.5px）应立即停止惯性衰减
        assertTrue(shouldStopHorizontalFling(requestedDelta = 8f, consumedDelta = 0f))
        assertTrue(shouldStopHorizontalFling(requestedDelta = -8f, consumedDelta = -0.1f))

        // 亚像素微小请求本身不误判为撞墙
        assertFalse(shouldStopHorizontalFling(requestedDelta = 0.3f, consumedDelta = 0f))
    }
}
