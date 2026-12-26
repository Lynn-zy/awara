package me.rerere.awara.data.lastseen

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.time.Duration
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 真实的 Activity 生命周期里，哪些算新的一次浏览。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class VisitLifecycleCallbacksTest {
    private var now = Instant.parse("2026-12-26T08:12:00Z")
    private val store = LastSeenStore(readText = { "" }, writeText = { _, _ -> }, now = { now })
    private val callbacks = VisitLifecycleCallbacks(store)
    private val app = RuntimeEnvironment.getApplication()

    @Before fun setUp() = app.registerActivityLifecycleCallbacks(callbacks)

    @After fun tearDown() = app.unregisterActivityLifecycleCallbacks(callbacks)

    private fun visitsDuring(action: () -> Unit): Int {
        val before = store.visit.value
        action()
        return store.visit.value - before
    }

    @Test
    fun onlyALongAbsenceOrOpeningAgainCounts() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup()
        fun leaveFor(minutes: Long) = visitsDuring {
            activity.pause().stop()
            now += Duration.ofMinutes(minutes)
            activity.start().resume()
        }
        assertEquals("离开 30 分钟", 0, leaveFor(30))
        assertEquals("离开 31 分钟", 1, leaveFor(31))
        assertEquals(
            "弹出系统窗口，一直没有离开",
            0,
            visitsDuring {
                activity.pause()
                now += Duration.ofHours(2)
                activity.resume()
            },
        )
        activity.pause().stop().destroy()
        assertEquals(
            "马上重新打开",
            1,
            visitsDuring { Robolectric.buildActivity(Activity::class.java).setup() },
        )
    }

    /** 系统重建界面时带着保存的状态，不是用户重新打开 */
    @Test
    fun aRecreatedActivityContinuesTheVisit() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup()
        val saved = Bundle()
        val visits = visitsDuring {
            activity.pause().stop().saveInstanceState(saved).destroy()
            Robolectric.buildActivity(Activity::class.java).setup(saved)
        }
        assertEquals(0, visits)
    }
}
