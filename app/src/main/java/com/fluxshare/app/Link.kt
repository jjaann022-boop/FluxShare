package com.fluxshare.app

import java.net.URLDecoder
import java.net.URLEncoder

private const val PREFIX = "fluxshare://connect/"

fun connectLink(host: String, port: Int) = "$PREFIX$host:$port"

/** Accepts only a FluxShare code that points to an address on a local network. */
fun parseConnectLink(text: String): Pair<String, Int>? {
    if (!text.startsWith(PREFIX)) return null
    val parts = text.removePrefix(PREFIX).split(":")
    if (parts.size != 2) return null
    val octets = parts[0].split(".").map { it.toIntOrNull() ?: return null }
    if (octets.size != 4 || octets.any { it !in 0..255 }) return null
    val (a, b) = octets
    val local = a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
    val port = parts[1].toIntOrNull() ?: return null
    return if (local && port in 1..65535) parts[0] to port else null
}

/** A receiver that made its own Wi-Fi network: no router and no internet needed. */
class DirectLink(val port: Int, val hosts: List<String>, val ssid: String, val password: String)

private const val DIRECT = "fluxshare://ap/"

fun directText(link: DirectLink): String = DIRECT + listOf(
    link.port.toString(), link.hosts.joinToString(","),
    URLEncoder.encode(link.ssid, "UTF-8"), URLEncoder.encode(link.password, "UTF-8"),
).joinToString("/")

fun parseDirect(text: String): DirectLink? {
    if (!text.startsWith(DIRECT)) return null
    val parts = text.removePrefix(DIRECT).split("/")
    if (parts.size != 4) return null
    val port = parts[0].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    // reuse the local-address check
    val hosts = parts[1].split(",").filter { parseConnectLink(connectLink(it, port)) != null }
    val ssid = runCatching { URLDecoder.decode(parts[2], "UTF-8") }.getOrNull() ?: return null
    val password = runCatching { URLDecoder.decode(parts[3], "UTF-8") }.getOrNull() ?: return null
    return if (hosts.isEmpty() || ssid.isEmpty() || password.length < 8) null
    else DirectLink(port, hosts, ssid, password)
}
