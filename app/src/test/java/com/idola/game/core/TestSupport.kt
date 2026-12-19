package com.idola.game.core

import kotlin.random.Random
import kotlin.test.assertTrue

/** Banc d'essai : horloge et identifiants déterministes. */
class Fixture(
    extraPlayers: Int = 0,
    settings: GameSettings = testSettings(),
    password: String? = null,
    seed: Int = 1,
) {
    var now = 0L
    private var counter = 0
    val engine: GameEngine = GameEngine.create(
        roomCode = "ROOM1", settings = settings, password = password, hostName = "Hote", hostAvatar = 0,
        clock = { now }, random = Random(seed), idGen = { "id${counter++}" },
    )
    val host: String get() = engine.hostId
    val others = mutableListOf<String>()

    init {
        repeat(extraPlayers) { addPlayer("Joueur${it + 1}", password) }
    }

    fun addPlayer(name: String, password: String? = null): String {
        val out = engine.join(name, 1, password)
        assertTrue(out is Outcome.Ok, "join a échoué: $out")
        val id = (out as Outcome.Ok).value.id
        others += id
        return id
    }

    val everyone: List<String> get() = listOf(host) + others

    fun readyAll() = others.forEach { engine.setReady(it, true) }

    fun startGame() {
        readyAll()
        assertTrue(engine.start(host) is Outcome.Ok)
    }

    fun answers(vararg pairs: Pair<String, String>) = mapOf(*pairs)

    /** Le joueur [pid] appuie sur FINI avec ces réponses. */
    fun finish(pid: String, answers: Map<String, String> = emptyMap()) {
        assertTrue(engine.finish(pid, answers) is Outcome.Ok)
    }
}

fun testSettings(
    cats: List<String> = listOf("prenom", "pays", "animal"),
    rounds: Int = 3,
    timer: Int = 30,
    animation: Boolean = false,
    extra: (GameSettings) -> GameSettings = { it },
): GameSettings {
    val categories = DefaultCategories.all.map { it.copy(enabled = it.id in cats) }
    return extra(
        GameSettings(
            roomName = "Test", maxPlayers = 6, categories = categories, rounds = rounds,
            timerSeconds = timer, drawAnimation = animation, reviewTimeoutSeconds = 60,
        ),
    )
}

fun <T> Outcome<T>.errCode(): ErrorCode = (this as Outcome.Err).code
