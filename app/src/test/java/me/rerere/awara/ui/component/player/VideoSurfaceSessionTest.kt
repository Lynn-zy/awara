package me.rerere.awara.ui.component.player

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.SurfaceView
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 验证 [VideoSurfaceSession] 在前后台切换、尺寸变化及双引擎切换时的视频表面托管契约。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class VideoSurfaceSessionTest {

    private class FakePersistentSurface : PersistentVideoSurface {
        private val texture = SurfaceTexture(0)
        override val surface: Surface = Surface(texture)
        val reparentCalls = mutableListOf<Pair<Int, Int>>()
        var nextReparentResult = true
        var detachCount = 0
        var releaseCount = 0

        override fun reparentTo(surfaceView: SurfaceView, width: Int, height: Int): Boolean {
            reparentCalls += width to height
            return nextReparentResult
        }

        override fun detachFromParent() {
            detachCount++
        }

        override fun release() {
            releaseCount++
            surface.release()
            texture.release()
        }
    }

    private class RecordingPlayerHandle {
        var setVideoSurfaceCount = 0
        var clearVideoSurfaceCount = 0
        var setVideoSurfaceViewCount = 0
        var clearVideoSurfaceViewCount = 0
        var lastSurface: Surface? = null

        val player: Player =
            Proxy.newProxyInstance(
                Player::class.java.classLoader,
                arrayOf(Player::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "setVideoSurface" -> {
                        setVideoSurfaceCount++
                        lastSurface = args?.getOrNull(0) as? Surface
                        Unit
                    }
                    "clearVideoSurface" -> {
                        clearVideoSurfaceCount++
                        Unit
                    }
                    "setVideoSurfaceView" -> {
                        setVideoSurfaceViewCount++
                        Unit
                    }
                    "clearVideoSurfaceView" -> {
                        clearVideoSurfaceViewCount++
                        Unit
                    }
                    "equals" -> false
                    "hashCode" -> System.identityHashCode(this)
                    "toString" -> "RecordingPlayer"
                    else -> null
                }
            } as Player
    }

    @Test
    fun backgroundAndForegroundKeepPersistentSurfaceBoundWithoutReassigningPlayerSurface() {
        val context = RuntimeEnvironment.getApplication()
        val surfaceView = SurfaceView(context)
        val createdSurfaces = mutableListOf<FakePersistentSurface>()
        val exoHandle = RecordingPlayerHandle()

        val session =
            VideoSurfaceSession(
                surfaceView = surfaceView,
                supportsPersistentSurface = true,
                isPersistentSurfaceEligible = { it === exoHandle.player },
                persistentSurfaceFactory = {
                    FakePersistentSurface().also { createdSurfaces += it }
                },
            )

        session.bindPlayer(exoHandle.player)
        assertEquals(1, createdSurfaces.size)
        assertEquals(1, exoHandle.setVideoSurfaceCount)
        assertEquals(createdSurfaces.first().surface, exoHandle.lastSurface)

        // 首次创建时若父 SurfaceControl 尚未就绪（reparent 返回 false），后续同尺寸回调必须重试而非短路
        createdSurfaces.first().nextReparentResult = false
        session.onHostSurfaceReady(width = 1080, height = 608)
        assertEquals(listOf(1080 to 608), createdSurfaces.first().reparentCalls)

        createdSurfaces.first().nextReparentResult = true
        session.onLayoutSizeChanged(width = 1080, height = 608)
        assertEquals(listOf(1080 to 608, 1080 to 608), createdSurfaces.first().reparentCalls)

        // 切到后台销毁宿主 Surface -> 仅脱离父层隐藏，绝不清除或重设播放器视频表面
        session.onSurfaceDestroyed()
        assertEquals(1, createdSurfaces.first().detachCount)
        assertEquals(0, exoHandle.clearVideoSurfaceCount)
        assertEquals(1, exoHandle.setVideoSurfaceCount)

        // 切回前台重建宿主 Surface -> 仅 reparent 回新父层，播放器仍保持同一个固定 Surface
        session.onHostSurfaceReady(width = 1080, height = 608)
        assertEquals(
            listOf(1080 to 608, 1080 to 608, 1080 to 608),
            createdSurfaces.first().reparentCalls,
        )
        assertEquals(1, exoHandle.setVideoSurfaceCount)
        assertEquals(0, exoHandle.clearVideoSurfaceCount)

        // 全屏或折叠布局变化 -> 同步更新缓冲区尺寸
        session.onLayoutSizeChanged(width = 2400, height = 1080)
        assertEquals(2400 to 1080, createdSurfaces.first().reparentCalls.last())

        // 释放幂等
        session.release()
        session.release()
        assertEquals(1, exoHandle.clearVideoSurfaceCount)
        assertEquals(1, createdSurfaces.first().releaseCount)
    }

    @Test
    fun switchingBetweenExoPlayerAndFallbackReleasesPersistentSurfaceCleanly() {
        val context = RuntimeEnvironment.getApplication()
        val surfaceView = SurfaceView(context)
        val createdSurfaces = mutableListOf<FakePersistentSurface>()
        val exoHandle = RecordingPlayerHandle()
        val mpvHandle = RecordingPlayerHandle()

        val session =
            VideoSurfaceSession(
                surfaceView = surfaceView,
                supportsPersistentSurface = true,
                isPersistentSurfaceEligible = { it === exoHandle.player },
                persistentSurfaceFactory = {
                    FakePersistentSurface().also { createdSurfaces += it }
                },
            )

        session.onHostSurfaceReady(width = 1280, height = 720)
        session.bindPlayer(exoHandle.player)
        assertEquals(1, createdSurfaces.size)
        assertEquals(1, exoHandle.setVideoSurfaceCount)

        // 切换至 libmpv 兜底：必须释放旧 SurfaceControl 防止遮挡，并直连 SurfaceView
        session.bindPlayer(mpvHandle.player)
        assertEquals(1, exoHandle.clearVideoSurfaceCount)
        assertEquals(1, createdSurfaces.first().releaseCount)
        assertEquals(1, mpvHandle.setVideoSurfaceViewCount)

        // 切回主 ExoPlayer：先解绑 libmpv，再重新建立持久 SurfaceControl
        session.bindPlayer(exoHandle.player)
        assertEquals(1, mpvHandle.clearVideoSurfaceViewCount)
        assertEquals(2, createdSurfaces.size)
        assertEquals(2, exoHandle.setVideoSurfaceCount)
        assertTrue(createdSurfaces.last().reparentCalls.contains(1280 to 720))

        session.release()
        assertEquals(1, createdSurfaces.last().releaseCount)
    }

    @Test
    fun preApi29FallsBackDirectlyToSurfaceViewBinding() {
        val context = RuntimeEnvironment.getApplication()
        val surfaceView = SurfaceView(context)
        var factoryCalls = 0
        val exoHandle = RecordingPlayerHandle()

        val session =
            VideoSurfaceSession(
                surfaceView = surfaceView,
                supportsPersistentSurface = false,
                isPersistentSurfaceEligible = { true },
                persistentSurfaceFactory = {
                    factoryCalls++
                    FakePersistentSurface()
                },
            )

        session.bindPlayer(exoHandle.player)
        assertEquals(0, factoryCalls)
        assertEquals(0, exoHandle.setVideoSurfaceCount)
        assertEquals(1, exoHandle.setVideoSurfaceViewCount)

        session.release()
        assertEquals(1, exoHandle.clearVideoSurfaceViewCount)
    }
}
