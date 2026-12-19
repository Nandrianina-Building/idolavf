package com.idola.game.net

import com.idola.game.core.ClientMsg
import com.idola.game.core.ErrorCode
import com.idola.game.core.GameView
import com.idola.game.core.PROTOCOL_VERSION
import com.idola.game.core.ServerMsg
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.coroutineContext

enum class ConnStatus { IDLE, CONNECTING, CONNECTED, RECONNECTING, KICKED, FAILED, CLOSED }

data class ClientState(
    val status: ConnStatus = ConnStatus.IDLE,
    val view: GameView? = null,
    val myId: String? = null,
    /** Instant (horloge locale) de réception de la vue : sert à décompter le temps restant. */
    val receivedAtMs: Long = 0,
    val error: String? = null,
    val errorCode: ErrorCode? = null,
)

/** Données nécessaires pour reprendre une session après une coupure ou un redémarrage. */
@Serializable
data class SessionInfo(
    val host: String,
    val port: Int,
    val roomCode: String,
    val token: String,
    val isHost: Boolean,
)

/**
 * Client WebSocket : maintient la connexion, se reconnecte automatiquement avec le jeton de
 * session et expose l'état de jeu reçu du serveur. JVM pur (testable hors Android).
 */
class GameClient(
    private val json: Json,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val reconnectDelayMs: Long = 2000,
) {
    private val http = HttpClient(CIO) {
        install(WebSockets) { pingInterval = 15_000 }
        engine { endpoint.connectTimeout = 5_000 }
    }
    private val _state = MutableStateFlow(ClientState())
    val state: StateFlow<ClientState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** Messages d'erreur ponctuels (non bloquants) à afficher à l'utilisateur. */
    val events: SharedFlow<String> = _events.asSharedFlow()

    /** Appelé à chaque authentification réussie pour mémoriser la session. */
    @Volatile var onSession: ((SessionInfo) -> Unit)? = null

    private val outbox = Channel<ClientMsg>(Channel.UNLIMITED)
    private var job: Job? = null

    @Volatile private var token: String? = null
    @Volatile private var welcomed = false
    private var isHostSession = false

    fun join(host: String, port: Int, msg: ClientMsg.Join) = start(host, port, msg, hostSession = false)

    fun rejoin(host: String, port: Int, token: String, hostSession: Boolean = false) =
        start(host, port, ClientMsg.Rejoin(PROTOCOL_VERSION, token), hostSession)

    fun send(msg: ClientMsg) {
        outbox.trySend(msg)
    }

    /** Quitte la salle proprement. */
    fun leave() {
        outbox.trySend(ClientMsg.Leave)
        val j = job
        scope.launch {
            delay(200)
            j?.cancel()
            reset(ConnStatus.IDLE)
        }
        job = null
    }

    /** Abandonne sans prévenir le serveur (ex. l'hôte arrête la salle). */
    fun disconnect() {
        job?.cancel()
        job = null
        reset(ConnStatus.IDLE)
    }

    private fun reset(status: ConnStatus) {
        token = null
        welcomed = false
        _state.value = ClientState(status = status)
    }

    private fun start(host: String, port: Int, first: ClientMsg, hostSession: Boolean) {
        job?.cancel()
        welcomed = false
        isHostSession = hostSession
        token = (first as? ClientMsg.Rejoin)?.token
        _state.value = ClientState(status = ConnStatus.CONNECTING)
        job = scope.launch { runSession(host, port, first) }
    }

    private suspend fun runSession(host: String, port: Int, first: ClientMsg) {
        var attempt = 0
        var failuresBeforeWelcome = 0
        while (coroutineContext.isActive) {
            val hello = if (attempt == 0) first else token?.let { ClientMsg.Rejoin(PROTOCOL_VERSION, it) }
            if (hello == null) {
                fail("Connexion impossible.", null)
                return
            }
            var terminal = false
            try {
                http.webSocket(host = host, port = port, path = "/ws") {
                    while (outbox.tryReceive().isSuccess) { /* purge des commandes périmées */ }
                    sendMsg(hello)
                    val writer = launch { for (m in outbox) sendMsg(m) }
                    try {
                        for (frame in incoming) {
                            if (frame is Frame.Text && handle(frame.readText(), host, port)) {
                                terminal = true
                                break
                            }
                        }
                    } finally {
                        writer.cancel()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // coupure ou hôte injoignable : on retente ci-dessous
            }
            if (terminal) return
            if (!welcomed) {
                failuresBeforeWelcome++
                if (failuresBeforeWelcome >= 3 || first is ClientMsg.Join) {
                    fail("Impossible de joindre l'hôte. Vérifiez le Wi-Fi et l'adresse.", null)
                    return
                }
            }
            attempt++
            _state.update { it.copy(status = ConnStatus.RECONNECTING) }
            delay(reconnectDelayMs)
        }
    }

    private suspend fun DefaultClientWebSocketSession.sendMsg(msg: ClientMsg) {
        send(Frame.Text(json.encodeToString(ClientMsg.serializer(), msg)))
    }

    private fun fail(message: String, code: ErrorCode?) {
        _state.update { it.copy(status = ConnStatus.FAILED, error = message, errorCode = code) }
    }

    /** Retourne true si la session doit s'arrêter définitivement. */
    private fun handle(text: String, host: String, port: Int): Boolean {
        val msg = try {
            json.decodeFromString(ServerMsg.serializer(), text)
        } catch (e: Exception) {
            return false
        }
        when (msg) {
            is ServerMsg.Welcome -> {
                welcomed = true
                token = msg.token
                _state.value = ClientState(ConnStatus.CONNECTED, msg.view, msg.playerId, clock())
                onSession?.invoke(SessionInfo(host, port, msg.view.roomCode, msg.token, isHostSession))
            }
            is ServerMsg.State -> _state.update {
                it.copy(status = ConnStatus.CONNECTED, view = msg.view, receivedAtMs = clock(), error = null, errorCode = null)
            }
            is ServerMsg.Error -> {
                val fatal = !welcomed || msg.code == ErrorCode.UNKNOWN_SESSION
                if (fatal) {
                    fail(msg.message, msg.code)
                    return true
                }
                if (msg.code != ErrorCode.WRONG_PHASE && msg.code != ErrorCode.ALREADY_SUBMITTED) {
                    _events.tryEmit(msg.message)
                }
            }
            ServerMsg.Kicked -> {
                _state.update { it.copy(status = ConnStatus.KICKED) }
                return true
            }
            ServerMsg.Pong -> Unit
        }
        return false
    }

    fun close() {
        job?.cancel()
        http.close()
    }
}
