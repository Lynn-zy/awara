package me.rerere.awara.ui.page.video

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.ui.component.iwara.UiText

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
 * @param onConfirmed 服务器答复成功，把 [confirmed] 也改过来
 * @param onFailed 请求失败，界面已经变回来了
 */
internal class OptimisticSwitch(
    private val scope: CoroutineScope,
    private val confirmed: () -> Boolean?,
    private val wanted: () -> Boolean?,
    private val setWanted: (Boolean?) -> Unit,
    private val send: suspend (Boolean) -> Unit,
    private val onConfirmed: (Boolean) -> Unit,
    private val onFailed: suspend (target: Boolean, reason: UiText) -> Unit,
) {
    private var isSending = false

    /** 换成和现在显示的相反的样子。 */
    fun flip() {
        val shown = wanted() ?: confirmed() ?: return
        setWanted(!shown)
        if (isSending) return
        isSending = true
        scope.launch { sendUntilSettled() }
    }

    private suspend fun sendUntilSettled() {
        while (true) {
            val target = wanted()
            val current = confirmed()
            // 中途视频没了也停下，没有可以改的对象了
            if (target == null || current == null || target == current) break
            val result = runAPICatching { send(target) }
            currentCoroutineContext().ensureActive()
            val reason =
                when (result) {
                    is APIResult.Success -> {
                        onConfirmed(target)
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
