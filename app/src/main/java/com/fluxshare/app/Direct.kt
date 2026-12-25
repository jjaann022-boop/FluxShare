package com.fluxshare.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Handler
import android.os.Looper
import javax.net.SocketFactory

fun directPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/** Receiver side: a temporary Wi-Fi network with no internet. */
class DirectHost(private val context: Context) {
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var stopped = false

    fun start(failed: () -> Unit, ready: (ssid: String, password: String) -> Unit) {
        val allowed = directPermissions().first().let { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!allowed) return failed()
        val wifi = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
        try {
            wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(r: WifiManager.LocalOnlyHotspotReservation) {
                    if (stopped) return r.close()
                    reservation = r
                    @Suppress("DEPRECATION")
                    val pair = if (Build.VERSION.SDK_INT >= 30) {
                        r.softApConfiguration.ssid to r.softApConfiguration.passphrase
                    } else {
                        r.wifiConfiguration?.SSID to r.wifiConfiguration?.preSharedKey
                    }
                    val ssid = pair.first?.removeSurrounding("\"")
                    val password = pair.second?.removeSurrounding("\"")
                    if (ssid == null || password == null) failed()
                    // give the new network a moment to get its address
                    else Handler(Looper.getMainLooper()).postDelayed({ if (!stopped) ready(ssid, password) }, 1200)
                }

                override fun onFailed(reason: Int) = failed()
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            failed()
        }
    }

    fun stop() {
        stopped = true
        reservation?.close()
        reservation = null
    }
}

/** Sender side: joins the receiver's network. Android asks the user to approve. */
class DirectClient(context: Context) {
    private val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var callback: ConnectivityManager.NetworkCallback? = null
    var ssid: String? = null
        private set

    fun join(link: DirectLink, failed: () -> Unit, joined: (SocketFactory) -> Unit) {
        leave()
        val main = Handler(Looper.getMainLooper())
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(
                WifiNetworkSpecifier.Builder().setSsid(link.ssid).setWpa2Passphrase(link.password).build(),
            )
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            private var used = false
            override fun onAvailable(network: Network) {
                if (used) return
                used = true
                main.post { joined(network.socketFactory) }
            }

            override fun onUnavailable() {
                main.post { failed() }
            }
        }
        callback = cb
        ssid = link.ssid
        try {
            manager.requestNetwork(request, cb, 40_000)
        } catch (e: Exception) {
            callback = null
            ssid = null
            failed()
        }
    }

    fun leave() {
        callback?.let { runCatching { manager.unregisterNetworkCallback(it) } }
        callback = null
        ssid = null
    }
}

/** Keeps the receiver's network alive during a transfer, until the next one. */
object DirectKeeper {
    private var held: DirectHost? = null

    fun hold(host: DirectHost?) {
        if (host != null) held = host
    }

    fun release() {
        held?.stop()
        held = null
    }
}
