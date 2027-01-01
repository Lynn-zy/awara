package me.rerere.awara.worker

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 下载用的网络：有没有、断过没有、回来以后稳不稳。
 *
 * 不看系统有没有验证过能上网，国内网络和代理下常常通不过。
 *
 * @param settleTime 断过以后，网要连着稳住这么久才算回来
 */
internal class DownloadNetwork(
    context: Context,
    private val settleTime: Duration = 5.seconds,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /** 现在用着的网络，开着 VPN 时连同它外面的，没网时为空。传输开始时记下来，出错后交给 [wasLostSince] 比较。 */
    val current: Set<Network>
        get() {
            val active = connectivity.activeNetwork ?: return emptySet()
            if (!active.has(NetworkCapabilities.TRANSPORT_VPN)) return setOf(active)
            // Wi-Fi 和移动网络都断了，VPN 自己还显示连着，要看它外面的
            @Suppress("DEPRECATION")
            val outside =
                connectivity.allNetworks.filter {
                    !it.has(NetworkCapabilities.TRANSPORT_VPN) && it.reachesInternet()
                }
            return if (outside.isEmpty()) emptySet() else outside.toSet() + active
        }

    private fun Network.has(transport: Int): Boolean =
        connectivity.getNetworkCapabilities(this)?.hasTransport(transport) == true

    private fun Network.reachesInternet(): Boolean =
        connectivity
            .getNetworkCapabilities(this)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    /**
     * 等到有网。
     *
     * @param justLost 刚因为断网停下来。这时有网也要先稳住一会儿，网络时断时续时才不会反复重来
     * @return 等了一分钟还没等到时为 false。前台服务会一直不让手机休眠，不能无限等下去
     */
    suspend fun awaitOnline(justLost: Boolean): Boolean {
        if (!justLost && current.isNotEmpty()) return true
        return withTimeoutOrNull(WAIT_LIMIT) {
            var steady = Duration.ZERO
            while (steady < settleTime) {
                delay(CHECK_INTERVAL)
                steady = if (current.isEmpty()) Duration.ZERO else steady + CHECK_INTERVAL
            }
            true
        } ?: false
    }

    /**
     * 从 [before] 到现在网络断过或换过没有，用来分清传输出错是因为断网还是别的。
     *
     * 连接出错常常比系统报告断网早一点，所以没变时要多看一会儿。
     */
    suspend fun wasLostSince(before: Set<Network>): Boolean =
        withTimeoutOrNull(REPORT_LIMIT) {
            while (current.isNotEmpty() && current == before) delay(CHECK_INTERVAL)
            true
        } ?: false

    private companion object {
        val WAIT_LIMIT = 1.minutes
        val REPORT_LIMIT = 2.seconds
        val CHECK_INTERVAL = 250.milliseconds
    }
}
