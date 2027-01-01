package me.rerere.awara.worker

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo

/** 有网没网怎么判断。等多久、等到以后怎么接着下，在 [DownloadHandoverTest] 里测。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DownloadNetworkTest {
    private val connectivity =
        RuntimeEnvironment.getApplication().getSystemService(ConnectivityManager::class.java)
    private val shadow = shadowOf(connectivity)
    private val network = DownloadNetwork(RuntimeEnvironment.getApplication())
    private val wifi = ShadowNetwork.newInstance(501)
    private val mobile = ShadowNetwork.newInstance(502)

    /** 手机断网以后，VPN 自己还显示连着。 */
    @Test
    fun aVpnWithNothingUnderneathIsOffline() = runBlocking {
        turnOnVpn()
        connect(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        val before = network.current
        assertTrue(before.isNotEmpty())
        assertFalse("什么都没变", network.wasLostSince(before))

        shadow.removeNetwork(wifi)
        assertEquals(emptySet<Network>(), network.current)
        assertTrue(network.wasLostSince(before))
    }

    @Test
    fun switchingFromWifiToMobileUnderAVpnBreaksTheTransfer() = runBlocking {
        turnOnVpn()
        connect(wifi, NetworkCapabilities.TRANSPORT_WIFI)
        val before = network.current

        shadow.removeNetwork(wifi)
        connect(mobile, NetworkCapabilities.TRANSPORT_CELLULAR)

        assertTrue(network.current.isNotEmpty())
        assertTrue(network.wasLostSince(before))
    }

    /** 从 Wi-Fi 换到移动网络时转眼又有网了，也要先稳住，不然换来换去会反复重来。 */
    @Test
    fun onlyAFreshLossMakesItWaitForTheNetworkToSettle() = runBlocking {
        val network = DownloadNetwork(RuntimeEnvironment.getApplication(), settleTime = 1.seconds)

        assertTrue(measureTime { network.awaitOnline(justLost = false) } < 1.seconds)
        assertTrue(measureTime { network.awaitOnline(justLost = true) } >= 1.seconds)
    }

    /** 让现在用的网络变成 VPN，外面什么都没有。 */
    private fun turnOnVpn() {
        val vpn = requireNotNull(connectivity.activeNetwork)
        @Suppress("DEPRECATION")
        connectivity.allNetworks.filter { it != vpn }.forEach(shadow::removeNetwork)
        shadow.setNetworkCapabilities(vpn, capabilities(NetworkCapabilities.TRANSPORT_VPN))
    }

    private fun connect(network: Network, transport: Int) {
        val info =
            ShadowNetworkInfo.newInstance(
                NetworkInfo.DetailedState.CONNECTED,
                ConnectivityManager.TYPE_WIFI,
                0,
                true,
                NetworkInfo.State.CONNECTED,
            )
        shadow.addNetwork(network, info)
        shadow.setNetworkCapabilities(network, capabilities(transport))
    }

    private fun capabilities(transport: Int): NetworkCapabilities =
        ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addTransportType(transport)
            shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
}
