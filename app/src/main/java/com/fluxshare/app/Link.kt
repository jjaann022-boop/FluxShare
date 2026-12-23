package com.fluxshare.app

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
