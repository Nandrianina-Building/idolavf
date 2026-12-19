package com.idola.game.net

import com.idola.game.core.ClientMsg
import com.idola.game.core.DiscoveryInfo
import com.idola.game.core.ErrorCode
import com.idola.game.core.GameEngine
import com.idola.game.core.GameSave
import com.idola.game.core.Outcome
import com.idola.game.core.PROTOCOL_VERSION
import com.idola.game.core.Phase
import com.idola.game.core.PlayerState
import com.idola.game.core.ServerMsg
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap

/**
 * Serveur de jeu hébergé sur le téléphone de l'hôte (Ktor CIO + WebSocket).
 * Le moteur reste l'unique source de vérité ; toutes les commandes passent par un verrou.
 */
class GameHost(
    private val engine: GameEngine,
    private val json: Json,
    private val scope: CoroutineScope,
    private val onSave: suspend (GameSave) -> Unit = {},
    private val onFinished: suspend (GameSave) -> Unit = {},
    private val tickMs: Long = 500,
) {
    private class Conn(val session: DefaultWebSocketServerSession) {
        var playerId: String? = null
        var failures = 0
        fun trySend(text: String) {
            session.outgoing.trySend(Frame.Text(text))
        }
    }

    private val mutex = Mutex()
    private val sessions = ConcurrentHashMap<String, Conn>()
    private val saves = Channel<GameSave>(Channel.CONFLATED)
    private var server: ApplicationEngine? = null
    private var tickJob: Job? = null
    private var saveJob: Job? = null
    private var finishedReported = false

    @Volatile
    var port: Int = 0
        private set

    @Volatile
    private var info: DiscoveryInfo? = null
    fun discoveryInfo(): DiscoveryInfo = info ?: engine.discoveryInfo(port)

    /** Démarre le serveur sur le premier port libre de [ports]. Retourne le port utilisé. */
    fun start(ports: IntRange = 8765..8775): Int {
        var lastError: Exception? = null
        for (p in ports) {
            if (!isFree(p)) continue
            try {
                val s = embeddedServer(CIO, port = p, host = "0.0.0.0") {
                    install(WebSockets) {
                        pingPeriodMillis = 15_000
                        timeoutMillis = 30_000
                        maxFrameSize = 256L * 1024
                        masking = false
                    }
                    routing {
                        webSocket("/ws") { serve() }
                    }
                }
                s.start(wait = false)
                server = s
                port = p
                break
            } catch (e: Exception) {
                lastError = e
            }
        }
        check(port != 0) { "Aucun port disponible (${lastError?.message ?: "?"})" }
        info = engine.discoveryInfo(port)
        saveJob = scope.launch {
            for (save in saves) {
                runCatching { onSave(save) }
                if (save.phase == Phase.FINISHED && !finishedReported) {
                    finishedReported = true
                    runCatching { onFinished(save) }
                }
            }
        }
        tickJob = scope.launch {
            while (isActive) {
                delay(tickMs)
                mutex.withLock { if (engine.tick()) afterChange() }
            }
        }
        saves.trySend(engine.export())
        return port
    }

    fun stop() {
        tickJob?.cancel()
        sessions.values.forEach { c -> scope.launch { runCatching { c.session.close() } } }
        sessions.clear()
        runCatching { server?.stop(200, 1000) }
        server = null
        saveJob?.let { j -> scope.launch { delay(500); j.cancel() } }
    }

    private fun isFree(p: Int) = runCatching { ServerSocket(p).use { true } }.getOrDefault(false)

    // ------------------------------------------------------------------ session

    private suspend fun DefaultWebSocketServerSession.serve() {
        val conn = Conn(this)
        try {
            for (frame in incoming) {
                if (frame !is Frame.Text) continue
                val msg = try {
                    json.decodeFromString(ClientMsg.serializer(), frame.readText())
                } catch (e: Exception) {
                    send(conn, ServerMsg.Error(ErrorCode.BAD_REQUEST, "Message illisible."))
                    continue
                }
                handle(conn, msg)
            }
        } finally {
            withContext(NonCancellable) { onClosed(conn) }
        }
    }

    private suspend fun handle(conn: Conn, msg: ClientMsg) {
        when (msg) {
            is ClientMsg.Ping -> send(conn, ServerMsg.Pong)
            is ClientMsg.Join -> mutex.withLock {
                if (msg.protocol != PROTOCOL_VERSION) {
                    return@withLock reject(conn, ErrorCode.PROTOCOL_MISMATCH, "Version de l'application incompatible avec celle de l'hôte.")
                }
                if (!msg.roomCode.trim().equals(engine.roomCode, ignoreCase = true)) {
                    return@withLock reject(conn, ErrorCode.BAD_ROOM_CODE, "Code de salle invalide.")
                }
                when (val out = engine.join(msg.name, msg.avatar, msg.password)) {
                    is Outcome.Err -> reject(conn, out.code, out.message)
                    is Outcome.Ok -> bind(conn, out.value)
                }
            }
            is ClientMsg.Rejoin -> mutex.withLock {
                if (msg.protocol != PROTOCOL_VERSION) {
                    return@withLock reject(conn, ErrorCode.PROTOCOL_MISMATCH, "Version de l'application incompatible avec celle de l'hôte.")
                }
                when (val out = engine.rejoin(msg.token)) {
                    is Outcome.Err -> reject(conn, out.code, out.message)
                    is Outcome.Ok -> bind(conn, out.value)
                }
            }
            else -> {
                val pid = conn.playerId
                if (pid == null) {
                    send(conn, ServerMsg.Error(ErrorCode.NOT_AUTHENTICATED, "Session non authentifiée."))
                } else {
                    command(conn, pid, msg)
                }
            }
        }
    }

    /** Refus d'une tentative d'authentification ; trop d'échecs ferment la connexion. */
    private fun reject(conn: Conn, code: ErrorCode, message: String) {
        conn.failures++
        if (conn.failures >= MAX_AUTH_FAILURES) {
            send(conn, ServerMsg.Error(ErrorCode.TOO_MANY_ATTEMPTS, "Trop de tentatives."))
            scope.launch { runCatching { conn.session.close() } }
        } else {
            send(conn, ServerMsg.Error(code, message))
        }
    }

    private fun bind(conn: Conn, player: PlayerState) {
        sessions.put(player.id, conn)?.let { old -> if (old !== conn) scope.launch { runCatching { old.session.close() } } }
        conn.playerId = player.id
        send(conn, ServerMsg.Welcome(player.id, player.token, engine.viewFor(player.id)))
        afterChange()
    }

    private suspend fun command(conn: Conn, pid: String, msg: ClientMsg) = mutex.withLock {
        var changed = true
        val out: Outcome<*> = when (msg) {
            is ClientMsg.SetReady -> engine.setReady(pid, msg.ready)
            is ClientMsg.UpdateSettings -> engine.updateSettings(pid, msg.settings)
            is ClientMsg.Kick -> engine.kick(pid, msg.playerId).also { r ->
                if (r is Outcome.Ok) sessions.remove(msg.playerId)?.let { c ->
                    send(c, ServerMsg.Kicked)
                    scope.launch { runCatching { c.session.close() } }
                }
            }
            ClientMsg.StartGame -> engine.start(pid)
            is ClientMsg.SyncAnswers -> { changed = false; engine.updateAnswers(pid, msg.answers) }
            is ClientMsg.Finish -> engine.finish(pid, msg.answers)
            is ClientMsg.SubmitReview -> engine.submitReview(pid, msg.sheetId, msg.decisions)
            ClientMsg.NextRound -> engine.nextRound(pid)
            ClientMsg.EndGame -> engine.endGame(pid)
            ClientMsg.Resume -> engine.resume(pid)
            ClientMsg.Leave -> {
                engine.leave(pid)
                sessions.remove(pid)
                scope.launch { runCatching { conn.session.close() } }
                Outcome.Ok(Unit)
            }
            else -> Outcome.Err(ErrorCode.BAD_REQUEST, "Commande inconnue.")
        }
        when (out) {
            is Outcome.Err -> send(conn, ServerMsg.Error(out.code, out.message))
            is Outcome.Ok -> if (changed) afterChange() else Unit
        }
    }

    private suspend fun onClosed(conn: Conn) = mutex.withLock {
        val pid = conn.playerId
        if (pid != null && sessions[pid] === conn) {
            sessions.remove(pid)
            engine.disconnect(pid)
            afterChange()
        }
        Unit
    }

    // ------------------------------------------------------------------ diffusion

    /** À appeler sous verrou après toute modification de l'état. */
    private fun afterChange() {
        for ((pid, c) in sessions) send(c, ServerMsg.State(engine.viewFor(pid)))
        info = engine.discoveryInfo(port)
        saves.trySend(engine.export())
    }

    private fun send(conn: Conn, msg: ServerMsg) {
        runCatching { conn.trySend(json.encodeToString(ServerMsg.serializer(), msg)) }
    }

    companion object {
        private const val MAX_AUTH_FAILURES = 8
    }
}
