package com.idola.game.net

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** Utilitaires réseau local (JVM pur, sans dépendance Android). */
object LocalNetwork {
    private fun upInterfaces(): List<NetworkInterface> =
        runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }.getOrDefault(emptyList())
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }

    /** Adresses IPv4 privées, interfaces Wi-Fi / point d'accès en premier. */
    fun ipv4Addresses(): List<String> =
        upInterfaces()
            .flatMap { ni ->
                ni.interfaceAddresses
                    .filter { it.address is Inet4Address && it.address.isSiteLocalAddress }
                    .map { ni.name to (it.address.hostAddress ?: "") }
            }
            .filter { it.second.isNotEmpty() }
            .sortedBy { (name, _) ->
                when {
                    name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") -> 0
                    name.startsWith("eth") -> 1
                    else -> 2
                }
            }
            .map { it.second }
            .distinct()

    fun broadcastAddresses(): List<InetAddress> {
        val list = upInterfaces().flatMap { ni -> ni.interfaceAddresses.mapNotNull { it.broadcast } }.toMutableList()
        runCatching { list += InetAddress.getByName("255.255.255.255") }
        return list.distinct()
    }
}
