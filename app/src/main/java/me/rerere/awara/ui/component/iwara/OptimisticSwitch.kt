package me.rerere.awara.ui.component.iwara

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.runAPICatching

/**
 * 点了立刻变的开关，例如喜欢、关注。界面先显示用户想要的样子，请求在后面一个一个地发。
 *
 * 请求还没回来又点了几下，等它回来后只补发最后想要的结果。失败了就变回服务器上的样子。
 * 只在主线程用。
 *
 * @param confirmed 服务器上现在的样子，没有可以操作的对象时为空
 * @param wanted 用户想要、但服务器还没答复的样子，没有时为空
 * @param setWanted 改 [wanted]
 * @param send 告诉服务器改成什么样
 * @param setConfirmed 改 [confirmed]
 * @param onConfirmed 办成了以后还要跟着变的，例如粉丝数
 * @param onFailed 请求失败，界面已经变回来了
 */
internal class OptimisticSwitch(
    private val scope: CoroutineScope,
    private val confirmed: () -> Boolean?,
    private val wanted: () -> Boolean?,
    private val setWanted: (Boolean?) -> Unit,
    private val send: suspend (Boolean) -> Unit,
    private val setConfirmed: (Boolean) -> Unit,
    private val onConfirmed: (Boolean) -> Unit = {},
    private val onFailed: suspend (target: Boolean, reason: UiText) -> Unit,
) {
    /** 一次已经办成的改动。每次都是新的对象，比较是不是同一个就知道后来有没有再改过 */
    private class Change(val on: Boolean)

    private var isSending = false
    private var lastChange: Change? = null

    /** 换成和现在显示的相反的样子。 */
    fun flip() {
        val shown = wanted() ?: confirmed() ?: return
        setWanted(!shown)
        if (isSending) return
        isSending = true
        scope.launch { sendUntilSettled() }
    }

    /** 已经改成 [on] 了。在别处改的也告诉这里，例如拉黑时取消了关注。 */
    fun confirm(on: Boolean) {
        lastChange = Change(on)
        setConfirmed(on)
        onConfirmed(on)
    }

    /**
     * 执行 [refresh] 重新拿数据，期间办成的改动留着：拿回来的可能还是改之前的样子。
     *
     * @return [refresh] 的结果
     */
    suspend fun <T> keepDuring(refresh: suspend () -> T): T {
        val before = lastChange
        val result = refresh()
        lastChange?.takeIf { it !== before }?.let { setConfirmed(it.on) }
        return result
    }

    private suspend fun sendUntilSettled() {
        while (true) {
            val target = wanted()
            val current = confirmed()
            // 中途作品没了也停下，没有可以改的对象了
            if (target == null || current == null || target == current) break
            val result = runAPICatching { send(target) }
            currentCoroutineContext().ensureActive()
            val reason =
                when (result) {
                    is APIResult.Success -> {
                        confirm(target)
                        continue
                    }
                    is APIResult.Error -> UiText.ApiError(result)
                    is APIResult.Exception -> UiText.fromException(result.exception)
                }
            // 等答复的时候用户已经改主意了，这次失败和他现在想要的无关
            if (wanted() != target) continue
            settle()
            onFailed(target, reason)
            return
        }
        settle()
    }

    private fun settle() {
        setWanted(null)
        isSending = false
    }
}
