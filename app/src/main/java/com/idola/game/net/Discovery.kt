package com.idola.game.net

import com.idola.game.core.DiscoveryInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.net.SocketTimeoutException

/**
 * Découverte des salles sur le réseau local par diffusion UDP (sans Internet).
 * Si le point d'accès isole les clients, la connexion par QR code ou par adresse IP reste possible.
 */
object Discovery {
    const val PORT = 8764
    private const val QUERY = "IDOLA_DISCOVER_V1"

    fun startResponder(scope: CoroutineScope, json: Json, info: () -> DiscoveryInfo): Job =
        scope.launch(Dispatchers.IO) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(null as SocketAddress?).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(PORT))
                    soTimeout = 1000
                }
                val buf = ByteArray(256)
                while (isActive) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                    } catch (e: SocketTimeoutException) {
                        continue
                    }
                    if (String(packet.data, 0, packet.length) == QUERY) {
                        val reply = json.encodeToString(DiscoveryInfo.serializer(), info()).toByteArray()
                        socket.send(DatagramPacket(reply, reply.size, packet.address, packet.port))
                    }
                }
            } catch (e: Exception) {
                // Découverte indisponible : le QR code et la saisie de l'IP restent utilisables.
            } finally {
                socket?.close()
            }
        }

    suspend fun find(json: Json, timeoutMs: Long = 1500): List<DiscoveryInfo> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, DiscoveryInfo>()
        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 300
                val query = QUERY.toByteArray()
                for (addr in LocalNetwork.broadcastAddresses()) {
                    runCatching { socket.send(DatagramPacket(query, query.size, addr, PORT)) }
                }
                val end = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(p)
                    } catch (e: SocketTimeoutException) {
                        continue
                    }
                    val info = runCatching {
                        json.decodeFromString(DiscoveryInfo.serializer(), String(p.data, 0, p.length))
                    }.getOrNull() ?: continue
                    found[info.code] = info.copy(ip = p.address.hostAddress.orEmpty())
                }
            }
        } catch (e: Exception) {
            // réseau indisponible : liste vide
        }
        found.values.toList()
    }
}
