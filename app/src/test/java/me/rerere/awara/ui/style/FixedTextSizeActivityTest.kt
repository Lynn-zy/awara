package me.rerere.awara.ui.style

import android.app.Dialog
import androidx.activity.ComponentActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 系统字体调大时，应用里的文字大小不变。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33])
class FixedTextSizeActivityTest {
    class SampleActivity : FixedTextSizeActivity()

    @Test
    fun systemFontScaleIsIgnored() {
        RuntimeEnvironment.setFontScale(1.5f)
        val ordinary = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        assertEquals("测试环境没有真的调大字体", 1.5f, ordinary.resources.configuration.fontScale, 0f)

        val activity = Robolectric.buildActivity(SampleActivity::class.java).setup().get()
        assertEquals(1f, activity.resources.configuration.fontScale, 0f)
        assertEquals(1f, Dialog(activity).context.resources.configuration.fontScale, 0f)
    }
}
