package com.idola.game.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.idola.game.core.Category
import com.idola.game.core.ClientMsg
import com.idola.game.core.Decision
import com.idola.game.core.DefaultCategories
import com.idola.game.core.DiscoveryInfo
import com.idola.game.core.GameSettings
import com.idola.game.core.PROTOCOL_VERSION
import com.idola.game.core.Phase
import com.idola.game.core.ScoringRules
import com.idola.game.data.AppPrefs
import com.idola.game.data.Feedback
import com.idola.game.data.GameDao
import com.idola.game.data.HistoryRow
import com.idola.game.data.HostController
import com.idola.game.data.PrefsRepository
import com.idola.game.net.ConnStatus
import com.idola.game.net.Discovery
import com.idola.game.net.GameClient
import com.idola.game.net.JoinLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject

private fun <T> kotlinx.coroutines.flow.Flow<T>.eagerly(scope: kotlinx.coroutines.CoroutineScope, initial: T): StateFlow<T> =
    stateIn(scope, SharingStarted.WhileSubscribed(5000), initial)

// ------------------------------------------------------------------ accueil

sealed class ResumeOption {
    data class Hosted(val roomName: String, val round: Int, val totalRounds: Int) : ResumeOption()
    data class Joined(val roomCode: String) : ResumeOption()
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val prefs: PrefsRepository,
    private val dao: GameDao,
    private val client: GameClient,
    private val host: HostController,
) : ViewModel() {
    val prefsState = prefs.prefs.eagerly(viewModelScope, AppPrefs())
    val resumable: StateFlow<ResumeOption?> = combine(dao.observeLatestSave(), prefs.session) { save, session ->
        when {
            save != null -> ResumeOption.Hosted(save.roomName, save.round, save.totalRounds)
            session != null && !session.isHost -> ResumeOption.Joined(session.roomCode)
            else -> null
        }
    }.eagerly(viewModelScope, null)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    fun setNickname(v: String) { viewModelScope.launch { prefs.setNickname(v) } }
    fun setAvatar(v: Int) { viewModelScope.launch { prefs.setAvatar(v) } }
    fun clearError() { error.value = null }

    fun resume(option: ResumeOption, onReady: () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            when (option) {
                is ResumeOption.Hosted -> host.resumeLatest()
                    .onSuccess { onReady() }
                    .onFailure { error.value = it.message ?: "Reprise impossible." }
                is ResumeOption.Joined -> {
                    val s = prefs.session.first()
                    if (s == null) error.value = "Session introuvable." else {
                        client.rejoin(s.host, s.port, s.token)
                        onReady()
                    }
                }
            }
            busy.value = false
        }
    }

    fun forgetResume() {
        viewModelScope.launch {
            dao.deleteAllSaves()
            prefs.saveSession(null)
        }
    }
}

// ------------------------------------------------------------ configuration

data class ConfigState(
    val roomName: String = "Ma salle",
    val maxPlayers: Int = 8,
    val usePassword: Boolean = false,
    val password: String = "",
    val categories: List<Category> = DefaultCategories.all,
    val rounds: Int = 10,
    val timerSeconds: Int = 60,
    val unlimited: Boolean = false,
    val excluded: Set<Char> = setOf('W', 'X', 'Y', 'Z'),
    val drawAnimation: Boolean = true,
    val reviewTimeoutSeconds: Int = 90,
    val revealAuthors: Boolean = true,
    val scoring: ScoringRules = ScoringRules(),
) {
    fun toSettings() = GameSettings(
        roomName = roomName.trim(), maxPlayers = maxPlayers, passwordProtected = usePassword && password.isNotBlank(),
        categories = categories, rounds = rounds, timerSeconds = timerSeconds, unlimited = unlimited,
        excludedLetters = excluded.sorted().joinToString(""), drawAnimation = drawAnimation,
        reviewTimeoutSeconds = reviewTimeoutSeconds, revealAuthors = revealAuthors, scoring = scoring,
    )

    companion object {
        fun from(s: GameSettings) = ConfigState(
            roomName = s.roomName, maxPlayers = s.maxPlayers, usePassword = s.passwordProtected,
            categories = s.categories, rounds = s.rounds, timerSeconds = s.timerSeconds, unlimited = s.unlimited,
            excluded = s.excludedLetters.toSet(), drawAnimation = s.drawAnimation,
            reviewTimeoutSeconds = s.reviewTimeoutSeconds, revealAuthors = s.revealAuthors, scoring = s.scoring,
        )

        fun newCategoryId() = "c_" + UUID.randomUUID().toString().take(8)
    }
}

@HiltViewModel
class CreateRoomViewModel @Inject constructor(
    private val prefs: PrefsRepository,
    private val host: HostController,
) : ViewModel() {
    val config = MutableStateFlow(ConfigState())
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    fun update(c: ConfigState) { config.value = c }

    fun create(onCreated: () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            error.value = null
            val p = prefs.prefs.first()
            val c = config.value
            host.create(c.toSettings(), c.password.takeIf { c.usePassword && it.isNotBlank() }, p.nickname, p.avatar)
                .onSuccess { onCreated() }
                .onFailure { error.value = it.message ?: "Impossible de créer la salle." }
            busy.value = false
        }
    }
}

// -------------------------------------------------------------- rejoindre

data class JoinForm(val code: String = "", val ip: String = "", val port: Int = 8765, val password: String = "")

@HiltViewModel
class JoinViewModel @Inject constructor(
    private val prefs: PrefsRepository,
    private val client: GameClient,
    private val json: Json,
) : ViewModel() {
    val form = MutableStateFlow(JoinForm())
    val rooms = MutableStateFlow<List<DiscoveryInfo>>(emptyList())
    val searching = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val clientState = client.state
    private val connecting = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = combine(connecting, client.state) { c, s ->
        c || s.status == ConnStatus.CONNECTING
    }.eagerly(viewModelScope, false)

    init {
        val st = client.state.value.status
        if (st == ConnStatus.FAILED || st == ConnStatus.KICKED) client.disconnect()
        search()
        viewModelScope.launch {
            client.state.collect { s ->
                if (s.status == ConnStatus.FAILED) {
                    error.value = s.error
                    client.disconnect()
                }
            }
        }
    }

    fun update(f: JoinForm) { form.value = f.copy(code = f.code.uppercase().filter { it.isLetterOrDigit() }.take(8)) }

    fun search() {
        viewModelScope.launch {
            searching.value = true
            rooms.value = Discovery.find(json)
            searching.value = false
        }
    }

    fun pick(info: DiscoveryInfo) {
        form.value = form.value.copy(code = info.code, ip = info.ip, port = info.port)
    }

    fun scanned(text: String): Boolean {
        val link = JoinLink.parse(text) ?: run { error.value = "QR code non reconnu."; return false }
        form.value = form.value.copy(code = link.code, ip = link.ip, port = link.port)
        return true
    }

    fun join() {
        viewModelScope.launch {
            error.value = null
            connecting.value = true
            val p = prefs.prefs.first()
            val f = form.value
            var ip = f.ip.trim()
            var port = f.port
            if (ip.isEmpty()) {
                val found = (rooms.value + Discovery.find(json)).firstOrNull { it.code.equals(f.code, ignoreCase = true) }
                if (found == null) {
                    error.value = "Salle introuvable. Vérifiez le code et le Wi-Fi, ou saisissez l'adresse de l'hôte."
                    connecting.value = false
                    return@launch
                }
                ip = found.ip
                port = found.port
            }
            client.join(ip, port, ClientMsg.Join(PROTOCOL_VERSION, f.code, p.nickname, p.avatar, f.password.ifEmpty { null }))
            connecting.value = false
        }
    }
}

// --------------------------------------------------------------------- salle

@OptIn(FlowPreview::class)
@HiltViewModel
class RoomViewModel @Inject constructor(
    private val client: GameClient,
    private val host: HostController,
    private val prefs: PrefsRepository,
    private val dao: GameDao,
    val feedback: Feedback,
) : ViewModel() {
    val state = client.state
    val events = client.events
    val hostInfo = host.info
    val prefsState = prefs.prefs.eagerly(viewModelScope, AppPrefs())

    val answers = MutableStateFlow<Map<String, String>>(emptyMap())
    /** feuille -> catégorie -> décision (saisie locale du correcteur). */
    val decisions = MutableStateFlow<Map<String, Map<String, Decision>>>(emptyMap())
    private var lastRound = -1
    private var lastTickSecond = -1L

    /** Temps restant décompté localement à partir de la dernière vue reçue. */
    val remainingMs: StateFlow<Long?> = kotlinx.coroutines.flow.flow {
        while (true) {
            val st = client.state.value
            val v = st.view
            val base = v?.phaseRemainingMs
            emit(
                if (v == null || base == null) null
                else if (v.suspended) base
                else (base - (System.currentTimeMillis() - st.receivedAtMs)).coerceAtLeast(0),
            )
            delay(200)
        }
    }.distinctUntilChanged().eagerly(viewModelScope, null)

    init {
        viewModelScope.launch {
            client.state.collect { st ->
                val v = st.view ?: return@collect
                if (v.round != lastRound) {
                    lastRound = v.round
                    answers.value = v.myAnswers
                    decisions.value = emptyMap()
                    if (v.phase == Phase.DRAWING || v.phase == Phase.PLAYING) feedback.reveal()
                } else if (answers.value.isEmpty() && v.myAnswers.isNotEmpty()) {
                    answers.value = v.myAnswers
                }
            }
        }
        viewModelScope.launch {
            answers.debounce(250).collect { a ->
                if (client.state.value.view?.phase == Phase.PLAYING) client.send(ClientMsg.SyncAnswers(a))
            }
        }
        viewModelScope.launch {
            remainingMs.collect { r ->
                val phase = client.state.value.view?.phase
                if (phase == Phase.PLAYING && r != null && r in 1..5000) {
                    val sec = (r + 999) / 1000
                    if (sec != lastTickSecond) { lastTickSecond = sec; feedback.tick() }
                }
            }
        }
    }

    fun setAnswer(categoryId: String, text: String) {
        answers.value = answers.value + (categoryId to text.take(com.idola.game.core.MAX_ANSWER_LENGTH))
    }

    fun decide(sheetId: String, categoryId: String, d: Decision) {
        feedback.tap()
        val cur = decisions.value[sheetId].orEmpty()
        decisions.value = decisions.value + (sheetId to (cur + (categoryId to d)))
    }

    fun addBot() = host.addBot()
    fun setReady(ready: Boolean) = client.send(ClientMsg.SetReady(ready))
    fun startGame() = client.send(ClientMsg.StartGame)
    fun kick(id: String) = client.send(ClientMsg.Kick(id))
    fun updateSettings(s: GameSettings) = client.send(ClientMsg.UpdateSettings(s))
    fun finish() { feedback.success(); client.send(ClientMsg.Finish(answers.value)) }
    fun nextRound() = client.send(ClientMsg.NextRound)
    fun resumeGame() = client.send(ClientMsg.Resume)
    fun endGame() = client.send(ClientMsg.EndGame)
    fun submit(sheetId: String) {
        val d = decisions.value[sheetId] ?: return
        feedback.success()
        client.send(ClientMsg.SubmitReview(sheetId, d))
    }

    fun leave() {
        viewModelScope.launch {
            val phase = client.state.value.view?.phase
            if (host.isHosting) {
                client.disconnect()
                host.stop(deleteSave = phase == Phase.LOBBY || phase == Phase.FINISHED)
            } else {
                client.leave()
            }
            prefs.saveSession(null)
        }
    }

    fun acknowledgeTerminal() = client.disconnect()
}

// ------------------------------------------------------------ paramètres / historique

@HiltViewModel
class SettingsViewModel @Inject constructor(private val prefs: PrefsRepository) : ViewModel() {
    val state = prefs.prefs.eagerly(viewModelScope, AppPrefs())
    fun nickname(v: String) { viewModelScope.launch { prefs.setNickname(v) } }
    fun avatar(v: Int) { viewModelScope.launch { prefs.setAvatar(v) } }
    fun dark(v: Boolean) { viewModelScope.launch { prefs.setDark(v) } }
    fun sound(v: Boolean) { viewModelScope.launch { prefs.setSound(v) } }
    fun volume(v: Float) { viewModelScope.launch { prefs.setVolume(v) } }
    fun animations(v: Boolean) { viewModelScope.launch { prefs.setAnimations(v) } }
    fun vibration(v: Boolean) { viewModelScope.launch { prefs.setVibration(v) } }
    fun textScale(v: Float) { viewModelScope.launch { prefs.setTextScale(v) } }
}

data class HistoryItem(val id: Long, val roomName: String, val finishedAt: Long, val rounds: Int, val rows: List<HistoryRow>)

@HiltViewModel
class HistoryViewModel @Inject constructor(private val dao: GameDao, private val json: Json) : ViewModel() {
    val items: StateFlow<List<HistoryItem>> = dao.observeHistory().map { list ->
        list.map { e ->
            HistoryItem(
                e.id, e.roomName, e.finishedAt, e.rounds,
                runCatching { json.decodeFromString(ListSerializer(HistoryRow.serializer()), e.standingsJson) }.getOrDefault(emptyList()),
            )
        }
    }.eagerly(viewModelScope, emptyList())

    fun clear() { viewModelScope.launch { dao.clearHistory() } }
}
