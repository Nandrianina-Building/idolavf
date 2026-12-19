package com.idola.game.net

import com.idola.game.core.ClientMsg
import com.idola.game.core.Decision
import com.idola.game.core.DefaultCategories
import com.idola.game.core.ErrorCode
import com.idola.game.core.GameEngine
import com.idola.game.core.GameSettings
import com.idola.game.core.PROTOCOL_VERSION
import com.idola.game.core.Phase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tests d'intégration du protocole : vrai serveur Ktor et vrais clients WebSocket en local. */
class GameHostIntegrationTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; classDiscriminator = "type" }

    private fun settings() = GameSettings(
        roomName = "Test",
        categories = DefaultCategories.all.map { it.copy(enabled = it.id in setOf("prenom", "pays")) },
        rounds = 2, timerSeconds = 30, drawAnimation = false, reviewTimeoutSeconds = 30,
    )

    private suspend fun waitFor(timeoutMs: Long = 8000, cond: () -> Boolean) {
        withTimeout(timeoutMs) { while (!cond()) delay(25) }
    }

    private class Env(json: Json, password: String? = null, settings: GameSettings) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = GameEngine.create("ABCDE", settings, password, "Hote", 0)
        val host = GameHost(engine, json, scope, tickMs = 100)
        val port = host.start(18765..18900)
        val hostClient = GameClient(json, scope, reconnectDelayMs = 200)
        val guest = GameClient(json, scope, reconnectDelayMs = 200)
        fun close() {
            hostClient.close(); guest.close(); host.stop(); scope.cancel()
        }
    }

    @Test
    fun fullRoundOverRealWebSockets() {
        val env = Env(json, settings = settings())
        try {
            runBlocking {
                env.hostClient.rejoin("127.0.0.1", env.port, env.engine.hostToken, hostSession = true)
                waitFor { env.hostClient.state.value.status == ConnStatus.CONNECTED }
                env.guest.join("127.0.0.1", env.port, ClientMsg.Join(PROTOCOL_VERSION, "abcde", "Anna", 1))
                waitFor { env.guest.state.value.status == ConnStatus.CONNECTED }
                waitFor { env.hostClient.state.value.view?.players?.size == 2 }

                env.guest.send(ClientMsg.SetReady(true))
                waitFor { env.hostClient.state.value.view?.players?.all { it.ready } == true }
                env.hostClient.send(ClientMsg.StartGame)
                waitFor { env.guest.state.value.view?.phase == Phase.PLAYING }
                // la lettre est la même pour tout le monde
                assertEquals(env.hostClient.state.value.view?.letter, env.guest.state.value.view?.letter)

                env.guest.send(ClientMsg.Finish(mapOf("prenom" to "Alice")))
                waitFor { env.hostClient.state.value.view?.phase == Phase.REVIEWING }
                val task = env.hostClient.state.value.view!!.reviewTasks.single()
                env.hostClient.send(ClientMsg.SubmitReview(task.sheetId, mapOf("prenom" to Decision.YES)))
                waitFor { env.guest.state.value.view?.phase == Phase.ROUND_RESULTS }
                val row = env.guest.state.value.view!!.standings.first { it.playerId == env.guest.state.value.myId }
                assertEquals(2, row.total)
            }
        } finally {
            env.close()
        }
    }

    @Test
    fun joinIsRefusedWithBadPasswordBadCodeOrWrongProtocol() {
        val env = Env(json, password = "secret", settings = settings())
        try {
            runBlocking {
                env.guest.join("127.0.0.1", env.port, ClientMsg.Join(PROTOCOL_VERSION, "ABCDE", "Anna", 1, "faux"))
                waitFor { env.guest.state.value.status == ConnStatus.FAILED }
                assertEquals(ErrorCode.BAD_PASSWORD, env.guest.state.value.errorCode)

                env.guest.join("127.0.0.1", env.port, ClientMsg.Join(PROTOCOL_VERSION, "ZZZZZ", "Anna", 1, "secret"))
                waitFor { env.guest.state.value.errorCode == ErrorCode.BAD_ROOM_CODE }

                env.guest.join("127.0.0.1", env.port, ClientMsg.Join(PROTOCOL_VERSION + 1, "ABCDE", "Anna", 1, "secret"))
                waitFor { env.guest.state.value.errorCode == ErrorCode.PROTOCOL_MISMATCH }
            }
        } finally {
            env.close()
        }
    }

    @Test
    fun playerCanReconnectWithSessionToken() {
        val env = Env(json, settings = settings())
        try {
            runBlocking {
                var token: String? = null
                env.guest.onSession = { token = it.token }
                env.guest.join("127.0.0.1", env.port, ClientMsg.Join(PROTOCOL_VERSION, "ABCDE", "Anna", 1))
                waitFor { token != null }
                env.hostClient.rejoin("127.0.0.1", env.port, env.engine.hostToken, hostSession = true)
                waitFor { env.hostClient.state.value.view?.players?.size == 2 }

                env.guest.disconnect() // coupure brutale côté joueur
                waitFor { env.hostClient.state.value.view?.players?.any { !it.connected } == true }

                env.guest.rejoin("127.0.0.1", env.port, token!!)
                waitFor { env.guest.state.value.status == ConnStatus.CONNECTED }
                waitFor { env.hostClient.state.value.view?.players?.all { it.connected } == true }
                assertTrue(env.guest.state.value.view?.players?.size == 2)
            }
        } finally {
            env.close()
        }
    }

    @Test
    fun unauthenticatedCommandsAreRejected() {
        val env = Env(json, settings = settings())
        try {
            runBlocking {
                // un client qui n'a jamais rejoint ne peut pas démarrer la partie
                env.guest.rejoin("127.0.0.1", env.port, "faux-jeton")
                waitFor { env.guest.state.value.status == ConnStatus.FAILED }
                assertEquals(ErrorCode.UNKNOWN_SESSION, env.guest.state.value.errorCode)
                assertEquals(Phase.LOBBY, env.engine.currentPhase)
            }
        } finally {
            env.close()
        }
    }
}
