package com.fluxshare.app

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.compose.runtime.mutableStateMapOf
import java.net.Inet4Address
import java.net.NetworkInterface

private const val TYPE = "_fluxshare._tcp."

fun localAddresses(): List<String> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && listOf("wlan", "ap", "swlan", "softap", "eth").any { p -> it.name.startsWith(p) } }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .mapNotNull { it.hostAddress }
}.getOrDefault(emptyList())

/** Announces this phone while it is waiting to receive. */
class Advertiser(context: Context, localPort: Int) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val listener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(info: NsdServiceInfo) {}
        override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) {}
        override fun onServiceUnregistered(info: NsdServiceInfo) {}
        override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {}
    }

    init {
        val info = NsdServiceInfo().apply {
            serviceName = Config.deviceName.trim().take(20).ifEmpty { "FluxShare " + Build.MODEL }
            serviceType = TYPE
            setPort(localPort)
        }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun stop() {
        runCatching { nsd.unregisterService(listener) }
    }
}

/** Finds nearby receivers. Name -> (host, port). */
class Browser(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    val peers = mutableStateMapOf<String, Pair<String, Int>>()
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    private val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) {}
        override fun onDiscoveryStopped(type: String) {}
        override fun onStartDiscoveryFailed(type: String, code: Int) {}
        override fun onStopDiscoveryFailed(type: String, code: Int) {}
        override fun onServiceFound(info: NsdServiceInfo) = enqueue(info)
        override fun onServiceLost(info: NsdServiceInfo) {
            peers.remove(info.serviceName)
        }
    }

    init {
        runCatching { nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    // Older Android versions can only resolve one service at a time.
    @Synchronized
    private fun enqueue(info: NsdServiceInfo) {
        queue.addLast(info)
        next()
    }

    @Synchronized
    private fun next() {
        if (resolving) return
        val info = queue.removeFirstOrNull() ?: return
        resolving = true
        @Suppress("DEPRECATION")
        nsd.resolveService(info, object : NsdManager.ResolveListener {
            override fun onResolveFailed(s: NsdServiceInfo, code: Int) = done()
            override fun onServiceResolved(s: NsdServiceInfo) {
                val host = s.host?.hostAddress
                if (host != null) peers[s.serviceName] = host to s.port
                done()
            }
        })
    }

    @Synchronized
    private fun done() {
        resolving = false
        next()
    }

    fun stop() {
        runCatching { nsd.stopServiceDiscovery(listener) }
    }
}
