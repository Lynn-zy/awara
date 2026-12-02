package me.rerere.awara.ui.component.player

import android.os.Build
import android.view.Surface
import android.view.SurfaceControl
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

private const val VIDEO_SURFACE_CONTROL_NAME = "AwaraVideoSurface"

/**
 * 抽象 `SurfaceControl` 持久输出层操作，使 [VideoSurfaceSession] 的前后台与引擎切换状态机
 * 可以在 JVM 单元测试中无真实 SurfaceFlinger 依赖下确定性验证。
 */
internal interface PersistentVideoSurface {
    val surface: Surface

    /** 将持久视频层挂载到当前宿主 [SurfaceView] 并同步目标像素尺寸与可见性。 */
    fun reparentTo(surfaceView: SurfaceView, width: Int, height: Int): Boolean

    /** 仅从宿主窗口脱离并隐藏，不销毁底层 [Surface] 与已提交帧缓冲。 */
    fun detachFromParent()

    /** 彻底释放 [Surface] 与底层 `SurfaceControl` 原生句柄。 */
    fun release()
}

/** 构造 API 29+ [PersistentVideoSurface] 的工厂接口。 */
internal fun interface PersistentVideoSurfaceFactory {
    fun create(): PersistentVideoSurface
}

/**
 * 基于 Android 10+ [SurfaceControl] 的持久视频表面实现。
 *
 * ExoPlayer 始终向该固定 [Surface] 输出帧；App 切后台触发 `SurfaceView.surfaceDestroyed` 时
 * 仅通过 `Transaction.reparent(control, null)` 隐藏而不更换解码器输出表面，
 * 切回前台再 `reparent` 回新 `SurfaceView`，避免 MediaCodec 切 Surface 时被迫向前推进一帧。
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class AndroidPersistentVideoSurface : PersistentVideoSurface {
    private val control: SurfaceControl =
        SurfaceControl.Builder()
            .setName(VIDEO_SURFACE_CONTROL_NAME)
            .setBufferSize(0, 0)
            .build()

    override val surface: Surface = Surface(control)
    private var released = false

    override fun reparentTo(surfaceView: SurfaceView, width: Int, height: Int): Boolean {
        if (released || !control.isValid || width <= 0 || height <= 0) return false
        val parentControl = surfaceView.surfaceControl ?: return false
        if (!parentControl.isValid) return false
        SurfaceControl.Transaction().use { transaction ->
            transaction
                .reparent(control, parentControl)
                .setBufferSize(control, width, height)
                .setVisibility(control, true)
                .apply()
        }
        return true
    }

    override fun detachFromParent() {
        if (released || !control.isValid) return
        SurfaceControl.Transaction().use { transaction ->
            transaction
                .reparent(control, null)
                .setBufferSize(control, 0, 0)
                .setVisibility(control, false)
                .apply()
        }
    }

    override fun release() {
        if (released) return
        runCatching { detachFromParent() }
        released = true
        runCatching { surface.release() }
        runCatching { control.release() }
    }
}

/**
 * 协调 [SurfaceView] 生命周期与当前活跃播放器（ExoPlayer / libmpv）之间的视频输出绑定。
 *
 * - API 29+ 且播放器为 [ExoPlayer] 时，使用持久 [PersistentVideoSurface] 避免前后台切换触发解码器换面跳帧；
 * - API 26–28 或切换至 `libmpv` 软解兜底时，直接通过 `setVideoSurfaceView` 绑定原 [SurfaceView]。
 */
internal class VideoSurfaceSession(
    private val surfaceView: SurfaceView,
    private val supportsPersistentSurface: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
    private val isPersistentSurfaceEligible: (Player) -> Boolean = { it is ExoPlayer },
    private val persistentSurfaceFactory: PersistentVideoSurfaceFactory =
        PersistentVideoSurfaceFactory {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                AndroidPersistentVideoSurface()
            } else {
                error("Persistent SurfaceControl requires API 29+")
            }
        },
) {
    private var boundPlayer: Player? = null
    private var persistentSurface: PersistentVideoSurface? = null
    private var holderSurfaceAvailable = false
    private var lastSurfaceWidth = 0
    private var lastSurfaceHeight = 0
    private var reparentedWidth = 0
    private var reparentedHeight = 0
    private var released = false

    private val holderCallback =
        object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                onHostSurfaceReady(
                    width = resolveWidth(holder, fallback = 0),
                    height = resolveHeight(holder, fallback = 0),
                )
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                onHostSurfaceReady(width = width, height = height)
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                onSurfaceDestroyed()
            }
        }

    init {
        surfaceView.holder.addCallback(holderCallback)
        val initialSurface = surfaceView.holder.surface
        if (initialSurface != null && initialSurface.isValid) {
            holderSurfaceAvailable = true
            lastSurfaceWidth = resolveWidth(surfaceView.holder, fallback = 0)
            lastSurfaceHeight = resolveHeight(surfaceView.holder, fallback = 0)
        }
    }

    /** 将指定播放器绑定到当前会话；若切换了引擎类型，先释放旧渲染占用再挂载新播放器。 */
    fun bindPlayer(player: Player) {
        if (released || boundPlayer === player) return
        unbindCurrentPlayer()
        boundPlayer = player
        if (supportsPersistentSurface && isPersistentSurfaceEligible(player)) {
            val persistent = persistentSurfaceFactory.create()
            persistentSurface = persistent
            player.setVideoSurface(persistent.surface)
            syncReparentIfReady()
        } else {
            player.setVideoSurfaceView(surfaceView)
        }
    }

    /** 宿主布局尺寸变更时同步更新 `SurfaceControl` 缓冲区尺寸，保证缩放/折叠/旋屏画面贴合。 */
    fun onLayoutSizeChanged(width: Int, height: Int) {
        if (released || persistentSurface == null || width <= 0 || height <= 0) return
        if (width == reparentedWidth && height == reparentedHeight) return
        lastSurfaceWidth = width
        lastSurfaceHeight = height
        syncReparentIfReady()
    }

    internal fun onHostSurfaceReady(width: Int, height: Int) {
        if (released) return
        holderSurfaceAvailable = true
        if (width > 0 && height > 0) {
            lastSurfaceWidth = width
            lastSurfaceHeight = height
        }
        syncReparentIfReady()
    }

    internal fun onSurfaceDestroyed() {
        if (released) return
        holderSurfaceAvailable = false
        reparentedWidth = 0
        reparentedHeight = 0
        // 仅脱离父级窗口并隐藏，保留底层 Surface 与当前暂停帧，切回前台时不触发 MediaCodec 换面。
        persistentSurface?.detachFromParent()
    }

    /** 释放所有表面回调、播放器输出引用与原生 `SurfaceControl` 句柄；幂等可重复调用。 */
    fun release() {
        if (released) return
        released = true
        surfaceView.holder.removeCallback(holderCallback)
        unbindCurrentPlayer()
    }

    private fun unbindCurrentPlayer() {
        val previousPlayer = boundPlayer
        val previousPersistent = persistentSurface
        boundPlayer = null
        persistentSurface = null
        reparentedWidth = 0
        reparentedHeight = 0
        if (previousPersistent != null) {
            runCatching { previousPlayer?.clearVideoSurface(previousPersistent.surface) }
            previousPersistent.release()
        } else if (previousPlayer != null) {
            runCatching { previousPlayer.clearVideoSurfaceView(surfaceView) }
        }
    }

    private fun syncReparentIfReady() {
        val persistent = persistentSurface ?: return
        if (!holderSurfaceAvailable) return
        val width = if (lastSurfaceWidth > 0) lastSurfaceWidth else surfaceView.width
        val height = if (lastSurfaceHeight > 0) lastSurfaceHeight else surfaceView.height
        if (width > 0 && height > 0 && persistent.reparentTo(surfaceView, width, height)) {
            reparentedWidth = width
            reparentedHeight = height
        }
    }

    private fun resolveWidth(holder: SurfaceHolder, fallback: Int): Int =
        when {
            surfaceView.width > 0 -> surfaceView.width
            holder.surfaceFrame.width() > 0 -> holder.surfaceFrame.width()
            else -> fallback
        }

    private fun resolveHeight(holder: SurfaceHolder, fallback: Int): Int =
        when {
            surfaceView.height > 0 -> surfaceView.height
            holder.surfaceFrame.height() > 0 -> holder.surfaceFrame.height()
            else -> fallback
        }
}
