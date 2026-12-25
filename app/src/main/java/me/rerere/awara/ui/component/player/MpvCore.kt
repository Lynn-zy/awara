package me.rerere.awara.ui.component.player

import android.content.Context
import android.view.Surface
import dev.jdtech.mpv.MPVLib

internal enum class MpvPropertyFormat {
    FLAG,
    INT64,
    DOUBLE,
}

internal enum class MpvCoreEvent {
    START_FILE,
    END_FILE,
    FILE_LOADED,
    VIDEO_RECONFIG,
    PLAYBACK_RESTART,
}

internal interface MpvCoreListener {
    fun onLongProperty(property: String, value: Long)
    fun onDoubleProperty(property: String, value: Double)
    fun onBooleanProperty(property: String, value: Boolean)
    fun onEvent(event: MpvCoreEvent)
    fun onLog(prefix: String, isError: Boolean, message: String)
}

/**
 * 抽象 `libmpv` 原生句柄操作，将 `MPVLib` 的 Java 21 字节码边界隔离在 [AndroidMpvCore] 内部，
 * 既支持生产环境直连原生渲染，也支持 JVM 单元测试在 JDK 17 下无 JNI 驱动 [MpvPlayer] 状态机。
 */
internal interface MpvCore {
    fun init()
    fun destroy()
    fun attachSurface(surface: Surface)
    fun detachSurface()
    fun command(cmd: Array<String>)
    fun setOptionString(name: String, value: String): Int
    fun setPropertyString(name: String, value: String)
    fun setPropertyBoolean(name: String, value: Boolean)
    fun setPropertyDouble(name: String, value: Double)
    fun getPropertyInt(name: String): Int?
    fun getPropertyBoolean(name: String): Boolean?
    fun observeProperty(name: String, format: MpvPropertyFormat)
    fun setListener(listener: MpvCoreListener?)
}

internal class AndroidMpvCore(context: Context) : MpvCore {
    private val mpv: MPVLib =
        MPVLib.create(context.applicationContext)
            ?: error("无法创建 libmpv 原生实例")

    @Volatile private var listener: MpvCoreListener? = null

    private val nativeObserver =
        object : MPVLib.EventObserver {
            override fun eventProperty(property: String) = Unit

            override fun eventProperty(property: String, value: Long) {
                listener?.onLongProperty(property, value)
            }

            override fun eventProperty(property: String, value: Double) {
                listener?.onDoubleProperty(property, value)
            }

            override fun eventProperty(property: String, value: Boolean) {
                listener?.onBooleanProperty(property, value)
            }

            override fun eventProperty(property: String, value: String) = Unit

            override fun event(eventId: Int) {
                val mapped =
                    when (eventId) {
                        MPVLib.MpvEvent.MPV_EVENT_START_FILE -> MpvCoreEvent.START_FILE
                        MPVLib.MpvEvent.MPV_EVENT_END_FILE -> MpvCoreEvent.END_FILE
                        MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> MpvCoreEvent.FILE_LOADED
                        MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> MpvCoreEvent.VIDEO_RECONFIG
                        MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> MpvCoreEvent.PLAYBACK_RESTART
                        else -> null
                    } ?: return
                listener?.onEvent(mapped)
            }
        }

    private val nativeLogObserver =
        object : MPVLib.LogObserver {
            override fun logMessage(prefix: String, level: Int, text: String) {
                val clean = text.trim()
                if (clean.isEmpty()) return
                if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR) {
                    listener?.onLog(prefix, isError = true, message = clean)
                } else if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_WARN) {
                    listener?.onLog(prefix, isError = false, message = clean)
                }
            }
        }

    override fun init() {
        mpv.init()
        mpv.addObserver(nativeObserver)
        mpv.addLogObserver(nativeLogObserver)
    }

    override fun destroy() {
        mpv.removeObserver(nativeObserver)
        mpv.removeLogObserver(nativeLogObserver)
        listener = null
        mpv.destroy()
    }

    override fun attachSurface(surface: Surface) = mpv.attachSurface(surface)

    override fun detachSurface() = mpv.detachSurface()

    override fun command(cmd: Array<String>) = mpv.command(cmd)

    override fun setOptionString(name: String, value: String): Int = mpv.setOptionString(name, value)

    override fun setPropertyString(name: String, value: String) =
        mpv.setPropertyString(name, value)

    override fun setPropertyBoolean(name: String, value: Boolean) =
        mpv.setPropertyBoolean(name, value)

    override fun setPropertyDouble(name: String, value: Double) = mpv.setPropertyDouble(name, value)

    override fun getPropertyInt(name: String): Int? = mpv.getPropertyInt(name)

    override fun getPropertyBoolean(name: String): Boolean? = mpv.getPropertyBoolean(name)

    override fun observeProperty(name: String, format: MpvPropertyFormat) {
        val nativeFormat =
            when (format) {
                MpvPropertyFormat.FLAG -> MPVLib.MpvFormat.MPV_FORMAT_FLAG
                MpvPropertyFormat.INT64 -> MPVLib.MpvFormat.MPV_FORMAT_INT64
                MpvPropertyFormat.DOUBLE -> MPVLib.MpvFormat.MPV_FORMAT_DOUBLE
            }
        mpv.observeProperty(name, nativeFormat)
    }

    override fun setListener(listener: MpvCoreListener?) {
        this.listener = listener
    }
}
