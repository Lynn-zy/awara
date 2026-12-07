package me.rerere.awara.ui.component.common

import android.app.Application
import android.os.Build
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 验证工作模式静态封面遮罩的版本策略解析与 `LocalWorkMode` 组合渲染行为。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class WorkModeMaskTest {

    @Test
    fun resolveWorkModeCoverEffectMatchesSdkThresholdAndToggle() {
        assertEquals(
            WorkModeCoverEffect.NONE,
            resolveWorkModeCoverEffect(enabled = false, sdkInt = Build.VERSION_CODES.S),
        )
        assertEquals(
            WorkModeCoverEffect.NONE,
            resolveWorkModeCoverEffect(enabled = false, sdkInt = Build.VERSION_CODES.O),
        )
        assertEquals(
            WorkModeCoverEffect.LEGACY_SCRIM,
            resolveWorkModeCoverEffect(enabled = true, sdkInt = Build.VERSION_CODES.O),
        )
        assertEquals(
            WorkModeCoverEffect.LEGACY_SCRIM,
            resolveWorkModeCoverEffect(enabled = true, sdkInt = Build.VERSION_CODES.R),
        )
        assertEquals(
            WorkModeCoverEffect.BLUR,
            resolveWorkModeCoverEffect(enabled = true, sdkInt = Build.VERSION_CODES.S),
        )
        assertEquals(
            WorkModeCoverEffect.BLUR,
            resolveWorkModeCoverEffect(enabled = true, sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE),
        )
    }

    @Test
    @Config(sdk = [30])
    fun workModeCoverBoxShowsAndHidesLegacyScrimOnAndroid11() {
        runCoverHarness { setWorkMode, hasTag ->
            assertTrue(hasTag(WORK_MODE_COVER_CONTENT_TEST_TAG))
            assertFalse("关闭工作模式时不应展示低版本兜底遮罩", hasTag(WORK_MODE_LEGACY_SCRIM_TEST_TAG))

            setWorkMode(true)
            assertTrue("Android 11 开启工作模式时应展示兜底遮罩", hasTag(WORK_MODE_LEGACY_SCRIM_TEST_TAG))

            setWorkMode(false)
            assertFalse("关闭工作模式后应立即撤下兜底遮罩", hasTag(WORK_MODE_LEGACY_SCRIM_TEST_TAG))
        }
    }

    @Test
    @Config(sdk = [33])
    fun workModeCoverBoxUsesBlurWithoutLegacyScrimOnAndroid12Plus() {
        runCoverHarness { setWorkMode, hasTag ->
            setWorkMode(true)
            assertTrue(hasTag(WORK_MODE_COVER_CONTENT_TEST_TAG))
            assertFalse("Android 12+ 走原生模糊，不应叠加低版本遮罩", hasTag(WORK_MODE_LEGACY_SCRIM_TEST_TAG))
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun runCoverHarness(
        block: (setWorkMode: (Boolean) -> Unit, hasTag: (String) -> Boolean) -> Unit
    ) {
        var workMode by mutableStateOf(false)
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val clock = BroadcastFrameClock()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + clock)
        val recomposer = Recomposer(scope.coroutineContext as CoroutineContext)
        val composeView = ComposeView(activity)
        composeView.setParentCompositionContext(recomposer)
        composeView.setContent {
            CompositionLocalProvider(LocalWorkMode provides workMode) {
                MaterialTheme {
                    WorkModeCoverBox(modifier = Modifier.size(160.dp, 90.dp)) {
                        Box(modifier = Modifier.size(160.dp, 90.dp))
                    }
                }
            }
        }
        activity.setContentView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        val recomposerJob = scope.launch { recomposer.runRecomposeAndApplyChanges() }
        val decorView = activity.window.decorView
        val widthSpec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        var frameTimeNanos = 1_000_000_000L

        fun pumpUi() {
            repeat(4) {
                Snapshot.sendApplyNotifications()
                frameTimeNanos += 16_666_667L
                clock.sendFrame(frameTimeNanos)
                shadowOf(Looper.getMainLooper()).idle()
                decorView.measure(widthSpec, heightSpec)
                decorView.layout(0, 0, 1080, 1920)
                (composeView.getChildAt(0) as? RootForTest)?.measureAndLayoutForTest()
            }
        }

        fun hasTag(tag: String): Boolean {
            val root =
                (composeView.getChildAt(0) as? RootForTest)?.semanticsOwner?.unmergedRootSemanticsNode
                    ?: return false
            return containsTag(root, tag)
        }

        try {
            pumpUi()
            block(
                { enabled ->
                    workMode = enabled
                    pumpUi()
                },
                ::hasTag,
            )
        } finally {
            recomposer.cancel()
            recomposerJob.cancel()
            scope.cancel()
            runCatching { controller.destroy() }
        }
    }

    private fun containsTag(node: SemanticsNode, tag: String): Boolean {
        if (node.config.getOrNull(SemanticsProperties.TestTag) == tag) return true
        return node.children.any { containsTag(it, tag) }
    }
}
