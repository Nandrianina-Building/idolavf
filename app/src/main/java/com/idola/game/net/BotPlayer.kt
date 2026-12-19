package com.idola.game.net

import com.idola.game.core.ClientMsg
import com.idola.game.core.Decision
import com.idola.game.core.PROTOCOL_VERSION
import com.idola.game.core.Phase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Joueur virtuel pour tester seul : se connecte à la salle locale comme un vrai joueur,
 * se met prêt, remplit sa feuille (sans jamais appuyer sur FINI) et corrige les feuilles reçues.
 */
class BotPlayer(
    json: Json,
    private val scope: CoroutineScope,
    val name: String,
    private val avatar: Int,
) {
    private val client = GameClient(json, scope, reconnectDelayMs = 1000)
    private var job: Job? = null
    private var answeredRound = -1
    private val submitted = mutableSetOf<String>()
    private val suffixes = listOf("ario", "ina", "ola", "exa", "ouna", "iko", "alo")

    fun start(port: Int, roomCode: String, password: String?) {
        client.join("127.0.0.1", port, ClientMsg.Join(PROTOCOL_VERSION, roomCode, name, avatar, password))
        job = scope.launch {
            client.state.collect { st ->
                val v = st.view ?: return@collect
                when (v.phase) {
                    Phase.LOBBY -> {
                        if (v.players.firstOrNull { it.id == v.me }?.ready == false) client.send(ClientMsg.SetReady(true))
                    }
                    Phase.PLAYING -> if (answeredRound != v.round) {
                        answeredRound = v.round
                        val letter = v.letter.orEmpty()
                        val cats = v.settings.activeCategories
                        scope.launch {
                            delay(Random.nextLong(1500, 5000))
                            val answers = cats.filter { Random.nextInt(10) > 0 }
                                .associate { it.id to letter + suffixes.random() }
                            client.send(ClientMsg.SyncAnswers(answers))
                        }
                    }
                    Phase.REVIEWING -> v.reviewTasks.filter { !it.submitted && submitted.add(it.sheetId + it.stage) }.forEach { t ->
                        scope.launch {
                            delay(Random.nextLong(800, 3000))
                            val d = t.items.associate { it.categoryId to pick() }
                            client.send(ClientMsg.SubmitReview(t.sheetId, d))
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun pick(): Decision = when (Random.nextInt(10)) {
        0 -> Decision.NO
        1, 2 -> Decision.TIE
        else -> Decision.YES
    }

    fun stop() {
        job?.cancel()
        client.close()
    }
}
