package com.idola.game.data

import android.content.Context
import android.net.wifi.WifiManager
import com.idola.game.core.GameEngine
import com.idola.game.core.GameSave
import com.idola.game.core.GameSettings
import com.idola.game.core.Phase
import com.idola.game.core.StandingRow
import com.idola.game.di.AppScope
import com.idola.game.net.BotPlayer
import com.idola.game.net.Discovery
import com.idola.game.net.GameClient
import com.idola.game.net.GameHost
import com.idola.game.net.JoinLink
import com.idola.game.net.LocalNetwork
import com.idola.game.service.HostService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.asKotlinRandom

@Serializable
data class HistoryRow(val name: String, val avatar: Int, val total: Int, val position: Int)

data class HostInfo(
    val roomCode: String,
    val roomName: String,
    val port: Int,
    val ips: List<String>,
    /** Contenu du QR code (null si aucune adresse réseau locale n'est détectée). */
    val joinLink: String?,
    val passwordProtected: Boolean,
)

/** Cycle de vie de la salle hébergée par ce téléphone : serveur, découverte, service, sauvegarde. */
@Singleton
class HostController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val dao: GameDao,
    private val client: GameClient,
    @AppScope private val scope: CoroutineScope,
) {
    private val _info = MutableStateFlow<HostInfo?>(null)
    val info: StateFlow<HostInfo?> = _info.asStateFlow()

    private var host: GameHost? = null
    private var discoveryJob: Job? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val bots = mutableListOf<BotPlayer>()
    private var roomPassword: String? = null
    private val random = SecureRandom().asKotlinRandom()

    val isHosting: Boolean get() = host != null

    suspend fun create(settings: GameSettings, password: String?, hostName: String, avatar: Int): Result<HostInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                stop()
                roomPassword = password
                val engine = GameEngine.create(newCode(), settings, password, hostName, avatar, random = random)
                launch(engine)
            }
        }

    /** Relance la dernière partie hébergée à partir de sa sauvegarde. */
    suspend fun resumeLatest(): Result<HostInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val saved = dao.latestSave() ?: error("Aucune partie à reprendre.")
            stop()
            val save = json.decodeFromString(GameSave.serializer(), saved.json)
            launch(GameEngine.restore(save, random = random))
        }
    }

    fun stop(deleteSave: Boolean = false) {
        val code = _info.value?.roomCode
        bots.forEach { it.stop() }
        bots.clear()
        host?.stop()
        host = null
        discoveryJob?.cancel()
        discoveryJob = null
        runCatching { multicastLock?.takeIf { it.isHeld }?.release() }
        multicastLock = null
        if (_info.value != null) HostService.stop(context)
        _info.value = null
        if (deleteSave && code != null) scope.launch { dao.deleteSave(code) }
    }

    /** Mode test : ajoute un joueur virtuel à la salle (avant le début de la partie). */
    fun addBot() {
        val info = _info.value ?: return
        val bot = BotPlayer(json, scope, "Bot ${bots.size + 1}", 3 + bots.size)
        bots += bot
        bot.start(info.port, info.roomCode, roomPassword)
    }

    private fun launch(engine: GameEngine): HostInfo {
        val h = GameHost(
            engine = engine, json = json, scope = scope,
            onSave = { save ->
                if (save.phase != Phase.FINISHED) {
                    dao.upsertSave(
                        SavedGameEntity(
                            save.roomCode, save.settings.roomName, save.roundNo, save.settings.rounds,
                            json.encodeToString(GameSave.serializer(), save), save.savedAt,
                        ),
                    )
                }
            },
            onFinished = { save ->
                dao.deleteSave(save.roomCode)
                val rows = GameEngine.restore(save).standings().map { HistoryRow(it.name, it.avatar, it.total, it.position) }
                dao.insertHistory(
                    HistoryEntity(
                        roomName = save.settings.roomName, finishedAt = save.savedAt, rounds = save.results.size,
                        standingsJson = json.encodeToString(ListSerializer(HistoryRow.serializer()), rows),
                    ),
                )
            },
        )
        val port = h.start()
        host = h
        discoveryJob = Discovery.startResponder(scope, json) { h.discoveryInfo() }
        acquireMulticastLock()
        HostService.start(context)
        val ips = LocalNetwork.ipv4Addresses()
        val settings = engine.currentSettings
        val info = HostInfo(
            roomCode = engine.roomCode, roomName = settings.roomName, port = port, ips = ips,
            joinLink = ips.firstOrNull()?.let { JoinLink(it, port, engine.roomCode, settings.passwordProtected).encode() },
            passwordProtected = settings.passwordProtected,
        )
        _info.value = info
        client.rejoin("127.0.0.1", port, engine.hostToken, hostSession = true)
        return info
    }

    private fun acquireMulticastLock() {
        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            multicastLock = wifi.createMulticastLock("idola-discovery").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun newCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..5).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
    }

}
