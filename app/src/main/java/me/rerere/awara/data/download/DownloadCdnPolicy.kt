package me.rerere.awara.data.download

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore

/** 下载侧专属的 CDN 并发与块重试上限；共享主机白名单、抽样、强校验器与故障映射均位于 [me.rerere.awara.data.cdn.CdnPolicy]。 */
internal object DownloadCdnPolicy {
    const val DATA_CONNECTIONS = 2
    const val MAX_BLOCK_ATTEMPTS = 3
}

/**
 * 一个下载任务的连接名额，最多 [DownloadCdnPolicy.DATA_CONNECTIONS] 路；目录和探测也占名额，不产生额外无界连接。
 *
 * 每个任务各用各的。同时下载几个任务由 [DownloadQueue] 管，任务之间再抢名额，排上的任务就会显示在下载却没有在传。
 */
internal class DownloadCdnBudget {
    private val permits = Semaphore(DownloadCdnPolicy.DATA_CONNECTIONS)

    suspend fun <T> withPermit(block: suspend () -> T): T {
        permits.acquire()
        try {
            currentCoroutineContext().ensureActive()
            return block()
        } finally {
            permits.release()
        }
    }
}
