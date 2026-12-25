package com.example.share

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Looper
import androidx.annotation.RequiresApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import kotlin.coroutines.resume

/** The Wi-Fi Direct group between the two devices. The receiver owns it. */
@RequiresApi(29)
@SuppressLint("MissingPermission") // The Share page asks before a session starts.
internal class DirectLink(private val context: Context) {
    private val manager = context.getSystemService(WifiP2pManager::class.java)
        ?: throw ShareException("This device has no Wi-Fi Direct")
    private val channel = manager.initialize(context, Looper.getMainLooper(), null)
        ?: throw ShareException("Wi-Fi Direct couldn't start")

    fun checkReady() {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        if (!wifi.isWifiEnabled) throw ShareException("Turn on Wi-Fi and try again")
        if (Build.VERSION.SDK_INT < 33) {
            val location = context.getSystemService(android.location.LocationManager::class.java)
            val on = location.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
                location.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
            if (!on) throw ShareException("Turn on Location and try again")
        }
    }

    private suspend fun action(run: (WifiP2pManager.ActionListener) -> Unit): Boolean =
        withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { waiting ->
                run(object : WifiP2pManager.ActionListener {
                    override fun onSuccess() { if (waiting.isActive) waiting.resume(true) }
                    override fun onFailure(reason: Int) { if (waiting.isActive) waiting.resume(false) }
                })
            }
        } ?: false

    private suspend fun group(): WifiP2pGroup? = withTimeoutOrNull(3_000) {
        suspendCancellableCoroutine { waiting ->
            manager.requestGroupInfo(channel) { if (waiting.isActive) waiting.resume(it) }
        }
    }

    private suspend fun info(): WifiP2pInfo? = withTimeoutOrNull(3_000) {
        suspendCancellableCoroutine { waiting ->
            manager.requestConnectionInfo(channel) { if (waiting.isActive) waiting.resume(it) }
        }
    }

    private fun config(network: String, passphrase: String, fiveGhz: Boolean) = WifiP2pConfig.Builder()
        .setNetworkName(network)
        .setPassphrase(passphrase)
        .enablePersistentMode(false)
        .apply { if (fiveGhz) setGroupOperatingBand(WifiP2pConfig.GROUP_OWNER_BAND_5GHZ) }
        .build()

    private suspend fun remove() {
        action { manager.removeGroup(channel, it) }
    }

    /** Creates the group, on 5 GHz if the device allows it. Returns the band. */
    suspend fun host(network: String, passphrase: String): String {
        checkReady()
        remove()
        delay(500)
        for (fiveGhz in listOf(true, false)) {
            if (action { manager.createGroup(channel, config(network, passphrase, fiveGhz), it) }) {
                repeat(20) {
                    val made = group()
                    if (made != null && made.isGroupOwner && made.networkName == network) return band(made)
                    delay(500)
                }
            }
            remove()
            delay(1_000)
        }
        throw ShareException("Couldn't start a direct link. Turn Wi-Fi off and on, then try again")
    }

    /** Joins the receiver's group: three tries of 20 seconds. Returns its address and the band. */
    suspend fun join(network: String, passphrase: String): Pair<InetAddress, String> {
        checkReady()
        repeat(3) {
            remove()
            delay(1_000)
            val joined = withTimeoutOrNull(20_000) {
                if (!action { manager.connect(channel, config(network, passphrase, false), it) }) {
                    delay(2_000)
                    return@withTimeoutOrNull null
                }
                var found: Pair<InetAddress, String>? = null
                while (found == null) {
                    delay(500)
                    val now = info() ?: continue
                    val address = now.groupOwnerAddress
                    if (now.groupFormed && !now.isGroupOwner && address != null) {
                        found = address to (group()?.let { g -> band(g) } ?: "")
                    }
                }
                found
            }
            if (joined != null) return joined
            action { manager.cancelConnect(channel, it) }
        }
        throw ShareException("Couldn't connect. On the receiver, tap Use hotspot, then scan the new code")
    }

    private fun band(group: WifiP2pGroup) = when {
        group.frequency >= 5925 -> "6 GHz"
        group.frequency >= 4900 -> "5 GHz"
        group.frequency > 0 -> "2.4 GHz"
        else -> ""
    }

    /** Safe to call from a cancelled session. */
    fun close() {
        manager.cancelConnect(channel, null)
        manager.removeGroup(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { channel.close() }
            override fun onFailure(reason: Int) { channel.close() }
        })
    }
}
