package com.example.share

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.SoftApConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import kotlin.coroutines.resume

/** The fallback when Wi-Fi Direct fails: the receiver opens a hotspot without internet. */
@RequiresApi(29)
@SuppressLint("MissingPermission") // The Share page asks before a session starts.
internal class Hotspot(private val context: Context) {
    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var callback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var closed = false

    /** Returns the network name and passphrase Android chose. */
    suspend fun host(): Pair<String, String> {
        val started = withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<WifiManager.LocalOnlyHotspotReservation?> { waiting ->
                val listener = object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(result: WifiManager.LocalOnlyHotspotReservation) {
                        reservation = result
                        if (closed || !waiting.isActive) result.close() else waiting.resume(result)
                    }

                    override fun onFailed(reason: Int) {
                        if (waiting.isActive) waiting.resume(null)
                    }
                }
                runCatching { wifi.startLocalOnlyHotspot(listener, Handler(Looper.getMainLooper())) }
                    .onFailure { if (waiting.isActive) waiting.resume(null) }
            }
        } ?: throw ShareException("Couldn't start a hotspot. Turn off tethering, turn on Location and try again")
        return credentials(started) ?: throw ShareException("This device doesn't share its hotspot details")
    }

    @Suppress("DEPRECATION")
    private fun credentials(from: WifiManager.LocalOnlyHotspotReservation): Pair<String, String>? {
        val name: String?
        val password: String?
        if (Build.VERSION.SDK_INT >= 30) {
            val config: SoftApConfiguration = from.softApConfiguration
            name = if (Build.VERSION.SDK_INT >= 33) config.wifiSsid?.toString()?.removeSurrounding("\"") else config.ssid
            password = config.passphrase
        } else {
            val config = from.wifiConfiguration
            name = config?.SSID
            password = config?.preSharedKey
        }
        return if (name.isNullOrEmpty() || password.isNullOrEmpty()) null else name to password
    }

    /** Asks Android to join the hotspot; it shows its own confirmation. */
    suspend fun join(name: String, password: String): Pair<Network, InetAddress> {
        // The code doesn't say which security the hotspot uses, so try WPA2 and then WPA3.
        for (wpa3 in listOf(false, true)) {
            val found = withTimeoutOrNull(30_000) { request(name, password, wpa3) }
            if (found != null) return found
            release()
        }
        throw ShareException("Couldn't join the hotspot. Keep both devices close and allow the connection")
    }

    private suspend fun request(name: String, password: String, wpa3: Boolean): Pair<Network, InetAddress>? =
        suspendCancellableCoroutine { waiting ->
            val specifier = WifiNetworkSpecifier.Builder().setSsid(name)
                .apply { if (wpa3) setWpa3Passphrase(password) else setWpa2Passphrase(password) }
                .build()
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(specifier)
                .build()
            val listener = object : ConnectivityManager.NetworkCallback() {
                override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
                    val address = gateway(properties) ?: return
                    if (waiting.isActive) waiting.resume(network to address)
                }

                override fun onUnavailable() {
                    if (waiting.isActive) waiting.resume(null)
                }
            }
            callback = listener
            runCatching { connectivity.requestNetwork(request, listener) }
                .onFailure { if (waiting.isActive) waiting.resume(null) }
        }

    private fun gateway(properties: LinkProperties): InetAddress? {
        if (Build.VERSION.SDK_INT >= 30) properties.dhcpServerAddress?.let { return it }
        properties.routes.mapNotNull { it.gateway }
            .firstOrNull { it is Inet4Address && !it.isAnyLocalAddress }
            ?.let { return it }
        // A hotspot sits at .1 of the subnet it hands out.
        val own = properties.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>().firstOrNull()
            ?: return null
        val bytes = own.address
        bytes[3] = 1
        return InetAddress.getByAddress(bytes)
    }

    private fun release() {
        callback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        callback = null
    }

    fun close() {
        closed = true
        release()
        reservation?.close()
        reservation = null
    }
}
